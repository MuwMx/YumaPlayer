/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.aicontentfilter

import android.content.Context
import android.util.AtomicFile
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.AiContentFilterEnabledKey
import re.muwmix.yuma.constants.AiContentFilterIncludeModerateKey
import re.muwmix.yuma.constants.AiContentFilterLastUpdatedKey
import re.muwmix.yuma.constants.AiContentFilterSpotifyLastAttemptKey
import re.muwmix.yuma.constants.SpotifyConnectedKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.constants.UseSpotifySearchKey
import re.muwmix.yuma.utils.dataStore
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class AiContentFilterRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val httpClient: OkHttpClient,
    ) {
        private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val cacheDirectory = File(context.filesDir, CACHE_DIRECTORY_NAME)
        private val blocklistFile = AtomicFile(File(cacheDirectory, BLOCKLIST_FILE_NAME))
        private val warnlistFile = AtomicFile(File(cacheDirectory, WARNLIST_FILE_NAME))
        private val spotifyBlocklistFile = AtomicFile(File(cacheDirectory, SPOTIFY_BLOCKLIST_FILE_NAME))
        private val refreshMutex = Mutex()
        private val cacheStatus =
            MutableStateFlow(
                AiContentFilterStatus(
                    blocklistCount = 0,
                    warnlistCount = 0,
                    lastUpdatedEpochMillis = 0L,
                ),
            )

        @Volatile private var cachedLists: AiChannelLists? = null

        fun observeSettings(): Flow<AiContentFilterSettings> =
            context.dataStore.data
                .map { preferences ->
                    AiContentFilterSettings(
                        enabled = preferences[AiContentFilterEnabledKey] ?: false,
                        includeModerateConfidence = preferences[AiContentFilterIncludeModerateKey] ?: false,
                    )
                }.distinctUntilChanged()

        fun observeStatus(): Flow<AiContentFilterStatus> =
            combine(
                cacheStatus,
                context.dataStore.data.map { preferences ->
                    preferences[AiContentFilterLastUpdatedKey] ?: 0L
                },
            ) { status, lastUpdated ->
                status.copy(lastUpdatedEpochMillis = lastUpdated)
            }.distinctUntilChanged()

        suspend fun getSettings(): AiContentFilterSettings =
            withContext(Dispatchers.IO) {
                val preferences = context.dataStore.data.first()
                AiContentFilterSettings(
                    enabled = preferences[AiContentFilterEnabledKey] ?: false,
                    includeModerateConfidence = preferences[AiContentFilterIncludeModerateKey] ?: false,
                )
            }

        suspend fun setEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[AiContentFilterEnabledKey] = enabled
            }
        }

        suspend fun setIncludeModerateConfidence(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[AiContentFilterIncludeModerateKey] = enabled
            }
        }

        suspend fun loadLists(): AiChannelLists =
            withContext(Dispatchers.IO) {
                cachedLists ?: readCachedLists().also { lists ->
                    cachedLists = lists
                    cacheStatus.value = lists.toStatus(cacheStatus.value.lastUpdatedEpochMillis)
                }
            }

        fun triggerBackgroundRefreshIfStale() {
            backgroundScope.launch {
                try {
                    refreshIfStale(force = false)
                } catch (e: Exception) {
                    Timber.w(e, "Background AI content filter refresh failed")
                }
            }
        }

        suspend fun refreshIfStale(force: Boolean = false): AiContentFilterRefreshResult =
            withContext(Dispatchers.IO) {
                refreshMutex.withLock {
                    val preferences = context.dataStore.data.first()
                    val enabled = preferences[AiContentFilterEnabledKey] ?: false
                    if (!enabled && !force) {
                        return@withLock AiContentFilterRefreshResult.Success(
                            loadLists().toStatus(cacheStatus.value.lastUpdatedEpochMillis),
                        )
                    }

                    val spotifyMode = isSpotifyMode(preferences)
                    val lastUpdated = preferences[AiContentFilterLastUpdatedKey] ?: 0L
                    val lastSpotifyAttemptMs =
                        preferences[AiContentFilterSpotifyLastAttemptKey] ?: 0L
                    val now = System.currentTimeMillis()
                    val cached = loadLists()
                    val hasBlocklist = cached.blocklistIds.isNotEmpty() || cached.blocklistNames.isNotEmpty()
                    val hasSpotifyCache = spotifyBlocklistFile.baseFile.exists()
                    val needsSpotifyDownload =
                        shouldDownloadSpotifyList(
                            spotifyMode = spotifyMode,
                            hasSpotifyCache = hasSpotifyCache,
                            lastSpotifyAttemptMs = lastSpotifyAttemptMs,
                            nowMs = now,
                            force = force,
                            backoffMillis = SPOTIFY_RETRY_BACKOFF_MILLIS,
                        )
                    if (!force && hasBlocklist && !needsSpotifyDownload && now - lastUpdated < REFRESH_INTERVAL_MILLIS) {
                        return@withLock AiContentFilterRefreshResult.Success(cached.toStatus(lastUpdated))
                    }

                    val fetchSpotify = spotifyMode && (force || hasSpotifyCache || needsSpotifyDownload)
                    val (downloadedBlocklist, downloadedWarnlist, downloadedSpotify) =
                        coroutineScope {
                            val blocklist = async { downloadList(YTM_BLOCKLIST_URL) }
                            val warnlist = async { downloadList(YTM_WARNLIST_URL) }
                            val spotify = if (fetchSpotify) async { downloadList(SPOTIFY_BLOCKLIST_URL) } else null
                            Triple(blocklist.await(), warnlist.await(), spotify?.await())
                        }
                    if (downloadedBlocklist == null && downloadedWarnlist == null && downloadedSpotify == null) {
                        if (fetchSpotify) {
                            recordSpotifyAttemptFailure(now)
                        }
                        return@withLock if (hasBlocklist) {
                            AiContentFilterRefreshResult.Success(cached.toStatus(lastUpdated))
                        } else {
                            AiContentFilterRefreshResult.Unavailable
                        }
                    }

                    val parsedBlocklist = downloadedBlocklist?.let(::parseYouTubeBlocklistJson)?.takeIf { it.isNotEmpty() }
                    val parsedWarnlist = downloadedWarnlist?.let(::parseYouTubeBlocklistJson)?.takeIf { it.isNotEmpty() }
                    val parsedSpotify = downloadedSpotify?.let(::parseSpotifyCsv)?.takeIf { it.isNotEmpty() }

                    val storedBlocklist = parsedBlocklist?.takeIf { writeAtomic(blocklistFile, downloadedBlocklist.orEmpty()) }
                    val storedWarnlist = parsedWarnlist?.takeIf { writeAtomic(warnlistFile, downloadedWarnlist.orEmpty()) }
                    val storedSpotify = parsedSpotify?.takeIf { writeAtomic(spotifyBlocklistFile, downloadedSpotify.orEmpty()) }

                    if (storedBlocklist == null && storedWarnlist == null && storedSpotify == null) {
                        if (fetchSpotify) {
                            recordSpotifyAttemptFailure(now)
                        }
                        return@withLock if (hasBlocklist) {
                            AiContentFilterRefreshResult.Success(cached.toStatus(lastUpdated))
                        } else {
                            AiContentFilterRefreshResult.Unavailable
                        }
                    }

                    val effectiveYtmBlocklist =
                        storedBlocklist ?: readAtomic(blocklistFile)?.let(::parseYouTubeBlocklistJson) ?: ParsedBlocklist()
                    val effectiveWarnlist =
                        storedWarnlist ?: readAtomic(warnlistFile)?.let(::parseYouTubeBlocklistJson) ?: ParsedBlocklist()
                    val effectiveSpotify =
                        storedSpotify ?: readAtomic(spotifyBlocklistFile)?.let(::parseSpotifyCsv) ?: ParsedBlocklist()

                    val refreshed = combineLists(effectiveYtmBlocklist, effectiveWarnlist, effectiveSpotify)
                    cachedLists = refreshed
                    val updatedAt = System.currentTimeMillis()
                    context.dataStore.edit { prefs ->
                        prefs[AiContentFilterLastUpdatedKey] = updatedAt
                        if (fetchSpotify) {
                            prefs[AiContentFilterSpotifyLastAttemptKey] =
                                if (storedSpotify != null) 0L else updatedAt
                        }
                    }
                    refreshed
                        .toStatus(updatedAt)
                        .also { status ->
                            cacheStatus.value = status
                        }.let(AiContentFilterRefreshResult::Success)
                }
            }

        private fun isSpotifyMode(preferences: Preferences): Boolean =
            (preferences[UseSpotifyHomeKey] ?: false) ||
                (preferences[UseSpotifySearchKey] ?: false) ||
                (preferences[SpotifyConnectedKey] ?: false)

        private fun readCachedLists(): AiChannelLists {
            val ytmBlocklist = readAtomic(blocklistFile)?.let(::parseYouTubeBlocklistJson) ?: ParsedBlocklist()
            val ytmWarnlist = readAtomic(warnlistFile)?.let(::parseYouTubeBlocklistJson) ?: ParsedBlocklist()
            val spotifyBlocklist = readAtomic(spotifyBlocklistFile)?.let(::parseSpotifyCsv) ?: ParsedBlocklist()
            return combineLists(ytmBlocklist, ytmWarnlist, spotifyBlocklist)
        }

        private fun combineLists(
            ytmBlocklist: ParsedBlocklist,
            ytmWarnlist: ParsedBlocklist,
            spotifyBlocklist: ParsedBlocklist,
        ): AiChannelLists =
            AiChannelLists(
                blocklistIds = ytmBlocklist.ids + spotifyBlocklist.ids,
                blocklistNames = ytmBlocklist.names + spotifyBlocklist.names,
                warnlistIds = ytmWarnlist.ids,
                warnlistNames = ytmWarnlist.names,
                blocklistCount = ytmBlocklist.entryCount + spotifyBlocklist.entryCount,
                warnlistCount = ytmWarnlist.entryCount,
            )

        private fun readAtomic(file: AtomicFile): String? =
            try {
                if (!file.baseFile.exists()) return null
                file.readFully().toString(Charsets.UTF_8)
            } catch (exception: IOException) {
                Timber.w(exception, "Failed to read AI content filter cache")
                null
            }

        private fun writeAtomic(
            file: AtomicFile,
            value: String,
        ): Boolean =
            try {
                cacheDirectory.mkdirs()
                val output = file.startWrite()
                try {
                    output.write(value.toByteArray(Charsets.UTF_8))
                    file.finishWrite(output)
                    true
                } catch (exception: IOException) {
                    file.failWrite(output)
                    throw exception
                }
            } catch (exception: IOException) {
                Timber.w(exception, "Failed to store AI content filter cache")
                false
            }

        private suspend fun recordSpotifyAttemptFailure(timestamp: Long) {
            context.dataStore.edit { preferences ->
                preferences[AiContentFilterSpotifyLastAttemptKey] = timestamp
            }
        }

        private suspend fun downloadList(url: String): String? =
            suspendCancellableCoroutine { continuation ->
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .get()
                        .build()
                val call = httpClient.newCall(request)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(
                    object : Callback {
                        override fun onFailure(
                            call: Call,
                            e: IOException,
                        ) {
                            if (!call.isCanceled()) {
                                Timber.w(e, "Failed to update AI content filter lists")
                            }
                            continuation.resume(null)
                        }

                        override fun onResponse(
                            call: Call,
                            response: Response,
                        ) {
                            val result =
                                try {
                                    response.use(::readResponse)
                                } catch (exception: IOException) {
                                    Timber.w(exception, "Failed to read AI content filter response")
                                    null
                                }
                            continuation.resume(result)
                        }
                    },
                )
            }

        private fun readResponse(response: Response): String? {
            if (!response.isSuccessful) {
                Timber.w("AI content filter request failed with HTTP %d", response.code)
                return null
            }
            val body = response.body
            val contentLength = body.contentLength()
            if (contentLength > MAX_RESPONSE_BYTES) {
                Timber.w("AI content filter response exceeded the size limit")
                return null
            }

            return body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_SIZE_BYTES)
                var totalBytes = 0
                while (true) {
                    val bytesRead = input.read(buffer)
                    if (bytesRead < 0) break
                    totalBytes += bytesRead
                    if (totalBytes > MAX_RESPONSE_BYTES) {
                        Timber.w("AI content filter response exceeded the size limit")
                        return null
                    }
                    output.write(buffer, 0, bytesRead)
                }
                output.toString(Charsets.UTF_8.name())
            }
        }

        private fun AiChannelLists.toStatus(lastUpdatedEpochMillis: Long) =
            AiContentFilterStatus(
                blocklistCount = blocklistCount,
                warnlistCount = warnlistCount,
                lastUpdatedEpochMillis = lastUpdatedEpochMillis,
            )

        companion object {
            private const val CACHE_DIRECTORY_NAME = "ai_content_filter"
            private const val BLOCKLIST_FILE_NAME = "aimusic_blocklist.json"
            private const val WARNLIST_FILE_NAME = "aimusic_suspects.json"
            private const val SPOTIFY_BLOCKLIST_FILE_NAME = "spotify_ai_artists.csv"
            private const val YTM_BLOCKLIST_URL =
                "https://github.com/mankidev/aimusic-blocklist/releases/latest/download/blocklist.json"
            private const val YTM_WARNLIST_URL =
                "https://github.com/mankidev/aimusic-blocklist/releases/latest/download/suspects.json"
            private const val SPOTIFY_BLOCKLIST_URL =
                "https://raw.githubusercontent.com/CennoxX/spotify-ai-blocker/main/SpotifyAiArtists.csv"
            private const val USER_AGENT = "YumaPlayer-AiContentFilter"
            private const val MAX_RESPONSE_BYTES = 15 * 1024 * 1024
            private const val BUFFER_SIZE_BYTES = 8 * 1024
            private const val REFRESH_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L
        }
    }

/** Retry window after a failed Spotify blocklist download before bypassing the 24h cache again. */
internal const val SPOTIFY_RETRY_BACKOFF_MILLIS = 6 * 60 * 60 * 1000L

internal fun shouldDownloadSpotifyList(
    spotifyMode: Boolean,
    hasSpotifyCache: Boolean,
    lastSpotifyAttemptMs: Long,
    nowMs: Long,
    force: Boolean,
    backoffMillis: Long = SPOTIFY_RETRY_BACKOFF_MILLIS,
): Boolean {
    if (!spotifyMode) return false
    if (force) return true
    if (hasSpotifyCache) return false
    if (lastSpotifyAttemptMs <= 0L) return true
    if (nowMs < lastSpotifyAttemptMs) return true
    return nowMs - lastSpotifyAttemptMs >= backoffMillis
}

internal fun normalizeChannelKey(value: String): String? =
    value
        .trim()
        .removePrefix("@")
        .asSequence()
        .filter(Char::isLetterOrDigit)
        .joinToString(separator = "")
        .lowercase()
        .takeIf { it.isNotBlank() }
