/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.playback.history

import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.LastLocalListenedAtEpochSecondsKey
import moe.rukamori.archivetune.constants.ServerQueueSyncKey
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import moe.rukamori.archivetune.utils.reportException
import timber.log.Timber

internal class ServerQueueSyncCoordinator(
    private val service: MusicService,
) {
    private companion object {
        const val TAG = "ServerQueueSync"
        const val FOREGROUND_THROTTLE_MS = 30_000L
        const val LOCAL_LISTEN_GRACE_SECONDS = 60L
        const val LOCAL_LISTEN_PERSIST_INTERVAL_SECONDS = 15L
    }

    @Volatile
    private var lastCheckElapsedMs: Long = 0L

    @Volatile
    private var lastLocalListenedAtEpochSeconds: Long = 0L

    @Volatile
    private var lastPersistedLocalListenEpochSeconds: Long = 0L

    private var syncJob: Job? = null

    fun markLocalPlaybackActive() {
        val nowEpochSeconds = System.currentTimeMillis() / 1000L
        lastLocalListenedAtEpochSeconds = nowEpochSeconds
        if (nowEpochSeconds - lastPersistedLocalListenEpochSeconds >= LOCAL_LISTEN_PERSIST_INTERVAL_SECONDS) {
            lastPersistedLocalListenEpochSeconds = nowEpochSeconds
            service.ioScope.launch {
                runCatching {
                    service.dataStore.edit { prefs ->
                        prefs[LastLocalListenedAtEpochSecondsKey] = nowEpochSeconds
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    reportException(error)
                }
            }
        }
    }

    fun scheduleSyncIfIdle(
        reason: String,
        forceCheck: Boolean = false,
    ) {
        if (syncJob?.isActive == true) {
            Timber.i("[%s] skipped (%s): sync already in progress", TAG, reason)
            return
        }
        syncJob =
            service.scope.launch {
                try {
                    syncIfIdleInternal(reason, forceCheck)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Timber.w(e, "[%s] unexpected error (%s)", TAG, reason)
                }
            }
    }

    private suspend fun syncIfIdleInternal(
        reason: String,
        forceCheck: Boolean,
    ) {
        if (!service.queueRestoreCompleted.value) {
            Timber.i("[%s] skipped (%s): queue restore not completed", TAG, reason)
            return
        }

        val syncEnabled = withContext(Dispatchers.IO) { service.dataStore.get(ServerQueueSyncKey, true) }
        if (!syncEnabled) {
            Timber.i("[%s] skipped (%s): disabled in settings", TAG, reason)
            return
        }
        if (YouTube.cookie == null) {
            Timber.i("[%s] skipped (%s): not logged into YouTube", TAG, reason)
            return
        }

        if (isPlayerBusy()) {
            Timber.i(
                "[%s] skipped (%s): player not idle (isPlaying=%s, state=%d)",
                TAG,
                reason,
                service.player.isPlaying,
                service.player.playbackState,
            )
            return
        }

        val nowElapsedMs = SystemClock.elapsedRealtime()
        if (!forceCheck && lastCheckElapsedMs > 0L && nowElapsedMs - lastCheckElapsedMs < FOREGROUND_THROTTLE_MS) {
            Timber.i("[%s] skipped (%s): throttled", TAG, reason)
            return
        }
        lastCheckElapsedMs = nowElapsedMs

        val result = withContext(Dispatchers.IO) { YouTube.serverQueue() }
        if (result.isFailure) {
            Timber.w(result.exceptionOrNull(), "[%s] failed (%s)", TAG, reason)
            return
        }

        val serverQueue = result.getOrNull()
        if (serverQueue == null || serverQueue.tracks.isEmpty()) {
            Timber.i("[%s] skipped (%s): empty server queue", TAG, reason)
            return
        }

        if (isPlayerBusy()) {
            Timber.i("[%s] skipped (%s): player became active during fetch", TAG, reason)
            return
        }

        val safeIndex = serverQueue.currentIndex.coerceIn(serverQueue.tracks.indices)
        val targetSong = serverQueue.tracks[safeIndex]
        val currentId = service.currentMediaMetadata.value?.id
        if (targetSong.id == currentId) {
            Timber.i("[%s] skipped (%s): already on target track %s", TAG, reason, targetSong.id)
            return
        }

        val watchedAtEpochSeconds = serverQueue.watchedAtEpochSeconds
        if (watchedAtEpochSeconds != null) {
            val localEpoch = resolveLastLocalListenedAtEpochSeconds()
            if (watchedAtEpochSeconds <= localEpoch + LOCAL_LISTEN_GRACE_SECONDS) {
                Timber.i(
                    "[%s] skipped (%s): server watchedAt=%d not newer than local=%d+%d",
                    TAG,
                    reason,
                    watchedAtEpochSeconds,
                    localEpoch,
                    LOCAL_LISTEN_GRACE_SECONDS,
                )
                return
            }
        }

        val mediaItems = serverQueue.tracks.map { it.toMediaItem() }
        val queue =
            ListQueue(
                items = mediaItems,
                startIndex = safeIndex,
                position = 0L,
            )
        Timber.i(
            "[%s] adopted (%s): track=%s (%s) index=%d/%d",
            TAG,
            reason,
            targetSong.id,
            targetSong.title,
            safeIndex,
            mediaItems.size,
        )
        service.playQueue(queue, playWhenReady = false)
    }

    private fun isPlayerBusy(): Boolean =
        service.player.isPlaying || service.player.playbackState == Player.STATE_BUFFERING

    private suspend fun resolveLastLocalListenedAtEpochSeconds(): Long {
        val inMemory = lastLocalListenedAtEpochSeconds
        if (inMemory > 0L) return inMemory
        val persisted = withContext(Dispatchers.IO) { service.dataStore.get(LastLocalListenedAtEpochSecondsKey, 0L) }
        if (persisted > 0L) {
            lastLocalListenedAtEpochSeconds = persisted
        }
        return persisted
    }
}
