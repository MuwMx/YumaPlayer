/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.utils

import android.widget.Toast
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.constants.SpotifySyncLikesKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import re.muwmix.yuma.spotify.SpotifySync
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncLikes
@Inject
constructor(
    private val state: SyncState,
    private val dislikeStore: DislikeStore,
) {
    private val ytmSongMutexes = ConcurrentHashMap<String, Mutex>()
    private val latestYtmLikeVersions = ConcurrentHashMap<String, AtomicInteger>()
    private val latestYtmLikeStates = ConcurrentHashMap<String, Boolean>()
    private val shownSpotifySyncHint = AtomicBoolean(false)
        fun likeSong(
            s: SongEntity,
            source: LikeSource,
            explicitSpotifyId: String? = null,
        ) {
            if (s.isLocal) return
            if (s.liked) {
                dislikeStore.setDislikedOptimistic(s.id, false)
            }
            state.syncScope.launch {
                if (s.liked) {
                    dislikeStore.setDisliked(s.id, false)
                }
                when (source) {
                    LikeSource.SPOTIFY -> {
                        val prefs = state.context.dataStore.data.first()
                        val isSpotifyLikesSyncEnabled = prefs[SpotifySyncLikesKey] ?: false
                        if (isSpotifyLikesSyncEnabled) {
                            SpotifySync.syncLikeForSong(
                                state.context,
                                state.database,
                                s,
                                s.likedSpotify,
                                explicitSpotifyId,
                            )
                        } else if (s.likedSpotify && (prefs[UseSpotifyHomeKey] == true || prefs[SpotifyConnectedKey] == true)) {
                            Timber.w("Skipping Spotify like sync for %s - Sync Spotify Likes is disabled", s.id)
                            val isYouTubeLoggedIn = hasYouTubeLoginCookie(prefs[InnerTubeCookieKey])
                            if (!isYouTubeLoggedIn && shownSpotifySyncHint.compareAndSet(false, true)) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        state.context,
                                        R.string.spotify_sync_likes_disabled_hint,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }
                    }
                    LikeSource.YTM -> {
                        val isSpotifyLikesSyncEnabled =
                            state.context.dataStore.data.first()[SpotifySyncLikesKey] ?: false
                        if (isSpotifyLikesSyncEnabled) {
                            val explicitClean = LikeSourceResolver.extractCleanSpotifyId(explicitSpotifyId)
                                ?.takeIf(LikeSourceResolver::isValidSpotifyId)
                            val storedMatch = if (explicitClean == null) {
                                state.database.getSpotifyMatchByYouTubeId(s.id)
                            } else {
                                null
                            }
                            val storedClean = LikeSourceResolver.extractCleanSpotifyId(storedMatch?.spotifyId)
                                ?.takeIf(LikeSourceResolver::isValidSpotifyId)
                            val targetSpotifyId = explicitClean ?: storedClean
                            if (targetSpotifyId != null) {
                                Timber.d(
                                    "Mirroring YTM like to Spotify for %s -> %s (liked=%s)",
                                    s.id,
                                    targetSpotifyId,
                                    s.likedYtm,
                                )
                            } else if (storedMatch != null) {
                                Timber.w(
                                    "Invalid stored spotifyId=%s for YTM song %s — attempting fallback Spotify resolution",
                                    storedMatch.spotifyId,
                                    s.id,
                                )
                            } else {
                                Timber.d(
                                    "No stored Spotify match for YTM song %s — attempting fallback Spotify resolution",
                                    s.id,
                                )
                            }
                            SpotifySync.syncLikeForSong(
                                state.context,
                                state.database,
                                s,
                                s.likedYtm,
                                targetSpotifyId,
                            )
                        }
                        if (!state.isLoggedIn() || !state.isYtmSyncEnabled()) {
                            Timber.w("Skipping likeSong - user not logged in or YTM sync disabled")
                            return@launch
                        }
                        val gen = state.syncGeneration.get()
                        if (!state.isSyncStillEnabled(gen)) return@launch

                        state.markYtmLikeMutated(s.id)
                        latestYtmLikeStates[s.id] = s.likedYtm
                        val version = latestYtmLikeVersions
                            .computeIfAbsent(s.id) { AtomicInteger(0) }
                            .incrementAndGet()
                        val mutex = ytmSongMutexes.computeIfAbsent(s.id) { Mutex() }

                        mutex.withLock {
                            if (!state.isSyncStillEnabled(gen)) return@withLock
                            val currentVersion = latestYtmLikeVersions[s.id]?.get() ?: version
                            if (version != currentVersion) return@withLock
                            val targetLiked = latestYtmLikeStates[s.id] ?: s.likedYtm
                            state.markYtmLikeMutated(s.id)
                            YouTube.likeVideo(s.id, targetLiked)
                                .onFailure { e ->
                                    Timber.w(e, "Failed to sync YTM like for %s (liked=%s)", s.id, targetLiked)
                                }
                        }
                    }
                }
            }
        }

        fun dislikeSong(
            songId: String,
            disliked: Boolean,
        ) {
            if (songId.isBlank()) return
            Timber.i("SyncLikes: dislikeSong start songId=%s disliked=%s", songId, disliked)
            dislikeStore.setDislikedOptimistic(songId, disliked)
            state.syncScope.launch {
                dislikeStore.setDisliked(songId, disliked)
                val isLocal = songId.isLocalMediaId()
                val isSpotify = LikeSourceResolver.isSpotifyId(songId, isLocal)
                if (disliked) {
                    state.database.withTransaction {
                        val entity = getSongById(songId)?.song
                        if (entity != null && (entity.liked || entity.likedYtm || entity.likedSpotify)) {
                            update(
                                entity.copy(
                                    liked = false,
                                    likedYtm = false,
                                    likedSpotify = false,
                                    likedDate = null,
                                ),
                            )
                            Timber.i("SyncLikes: cleared local like for songId=%s", songId)
                        }
                    }
                }
                if (isLocal || isSpotify) return@launch
                if (!state.isLoggedIn() || !state.isYtmSyncEnabled()) {
                    Timber.w("Skipping dislikeSong - user not logged in or YTM sync disabled")
                    return@launch
                }
                val gen = state.syncGeneration.get()
                if (!state.isSyncStillEnabled(gen)) return@launch

                state.markYtmLikeMutated(songId)
                val version = latestYtmLikeVersions
                    .computeIfAbsent(songId) { AtomicInteger(0) }
                    .incrementAndGet()
                val mutex = ytmSongMutexes.computeIfAbsent(songId) { Mutex() }

                mutex.withLock {
                    if (!state.isSyncStillEnabled(gen)) return@withLock
                    val currentVersion = latestYtmLikeVersions[songId]?.get() ?: version
                    if (version != currentVersion) return@withLock
                    state.markYtmLikeMutated(songId)
                    val result = if (disliked) {
                        YouTube.dislikeVideo(songId)
                    } else {
                        YouTube.likeVideo(songId, like = false)
                    }
                    result
                        .onSuccess {
                            Timber.i("SyncLikes: synced YTM dislike songId=%s disliked=%s", songId, disliked)
                        }
                        .onFailure { e ->
                            Timber.w(e, "Failed to sync YTM dislike for %s (disliked=%s)", songId, disliked)
                        }
                }
            }
        }

        fun likeSongs(songs: List<SongEntity>, source: LikeSource? = null) {
            val nonLocal = songs.filterNot { it.isLocal }.distinctBy { it.id }
            if (nonLocal.isEmpty()) return
            state.syncScope.launch {
                val (spotifyTargets, ytmTargets) = if (source != null) {
                    when (source) {
                        LikeSource.SPOTIFY -> nonLocal to emptyList<SongEntity>()
                        LikeSource.YTM -> emptyList<SongEntity>() to nonLocal
                    }
                } else {
                    nonLocal.partition { s ->
                        LikeSourceResolver.isSpotifyId(s.id, s.isLocal)
                    }
                }

                if (spotifyTargets.isNotEmpty()) {
                    val isSpotifyLikesSyncEnabled =
                        state.context.dataStore.data
                            .map { it[SpotifySyncLikesKey] ?: false }
                            .first()
                    if (isSpotifyLikesSyncEnabled) {
                        SpotifySync.syncLikeForSongs(state.context, state.database, spotifyTargets)
                    }
                }

                if (ytmTargets.isEmpty()) return@launch

                if (!state.isLoggedIn() || !state.isYtmSyncEnabled()) {
                    Timber.w("Skipping likeSongs - user not logged in or YTM sync disabled")
                    return@launch
                }
                val gen = state.syncGeneration.get()
                ytmTargets.chunked(8).forEach { batch ->
                    if (!state.isSyncStillEnabled(gen)) return@launch
                    coroutineScope {
                        batch.map { song ->
                            async {
                                if (!state.isSyncStillEnabled(gen)) return@async
                                state.markYtmLikeMutated(song.id)
                                YouTube.likeVideo(song.id, song.likedYtm)
                            }
                        }.awaitAll()
                    }
                }
            }
        }
    }
