/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.download

import re.muwmix.yuma.playback.ExoDownloadService

import re.muwmix.yuma.playback.MusicService

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadProgress
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.AudioQualityKey
import re.muwmix.yuma.constants.FlacDownloadQualityKey
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.LosslessOnlyModeKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.playback.engine.playerCacheEvictionKeys
import re.muwmix.yuma.playback.engine.validateLegacyCacheKey
import java.util.Locale
import re.muwmix.yuma.playback.resolvers.LosslessStreamResolver
import re.muwmix.yuma.playback.resolvers.StreamUrl
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.di.DownloadCache
import re.muwmix.yuma.di.PlayerCache
import re.muwmix.yuma.R
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.playback.engine.ChunkedDataSource
import re.muwmix.yuma.playback.engine.STREAM_CHUNK_BYTES
import re.muwmix.yuma.playback.resolvers.formatIdForSource
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.utils.AuthScopedCacheValue
import re.muwmix.yuma.utils.ProxyAuth
import re.muwmix.yuma.utils.StreamClientUtils
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync
import re.muwmix.yuma.utils.isLosslessEnabled
import re.muwmix.yuma.utils.isLowDataModeActive
import re.muwmix.yuma.utils.retryWithoutPlaybackLoginContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.IOException
import java.time.LocalDateTime
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadFailureReason {
    MATCH_FAILED,
    TIMED_OUT,
    STREAM_FAILED,
}

@Immutable
data class DownloadBatchSummary(
    val completed: Int,
    val failed: Int,
    val timestampMs: Long,
    val matchFailed: Int = 0,
)

@Singleton
class DownloadUtil
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        val database: MusicDatabase,
        val databaseProvider: DatabaseProvider,
        @DownloadCache val downloadCache: Cache,
        @PlayerCache val playerCache: Cache,
        private val losslessStreamResolver: dagger.Lazy<LosslessStreamResolver>,
    ) {
        private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
        private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val songUrlCache = ConcurrentHashMap<String, AuthScopedCacheValue>()
        private val downloadExecutor = Executors.newFixedThreadPool(DEFAULT_MAX_PARALLEL_DOWNLOADS)
        private val downloadPreloadLock = Any()
        private var downloadPreloadTargetId: String? = null
        private var downloadPreloadJob: Job? = null

        private val mediaOkHttpClient: OkHttpClient by lazy {
            OkHttpClient
                .Builder()
                .proxy(YouTube.streamOkHttpProxy)
                .proxyAuthenticator(ProxyAuth.proxyAuthenticator)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .dispatcher(
                    okhttp3.Dispatcher().apply {
                        maxRequests = MAX_DOWNLOAD_HTTP_REQUESTS
                        maxRequestsPerHost = DEFAULT_MAX_PARALLEL_DOWNLOADS
                    },
                ).connectionPool(
                    ConnectionPool(
                        MAX_IDLE_DOWNLOAD_CONNECTIONS,
                        DOWNLOAD_CONNECTION_KEEP_ALIVE_MINUTES,
                        TimeUnit.MINUTES,
                    ),
                ).addInterceptor { chain ->
                    val request = chain.request()
                    val host = request.url.host
                    val isYouTubeMediaHost =
                        host.endsWith("googlevideo.com") ||
                            host.endsWith("googleusercontent.com") ||
                            host.endsWith("youtube.com") ||
                            host.endsWith("youtube-nocookie.com") ||
                            host.endsWith("ytimg.com")

                    if (!isYouTubeMediaHost) {
                        if (isMonochromeHost(host)) {
                            return@addInterceptor chain.proceed(
                                request.newBuilder()
                                    .header("User-Agent", MONOCHROME_BROWSER_USER_AGENT)
                                    .build(),
                            )
                        }
                        return@addInterceptor chain.proceed(request)
                    }

                    val requestProfile = StreamClientUtils.resolveRequestProfile(request.url)
                    chain.proceed(
                        StreamClientUtils
                            .applyRequestProfile(
                                request.newBuilder(),
                                requestProfile,
                            ).build(),
                    )
                }.build()
        }

        val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())
        val completedDownloadIds = MutableStateFlow<Set<String>>(emptySet())
        private val _failureReasons = MutableStateFlow<Map<String, DownloadFailureReason>>(emptyMap())
        val failureReasons: StateFlow<Map<String, DownloadFailureReason>> = _failureReasons.asStateFlow()
        private val lastResolveFailures = ConcurrentHashMap<String, DownloadFailureReason>()
        private val pendingFlacDownloadFormats = ConcurrentHashMap<String, StreamUrl>()
        @Volatile
        var activePlayingMediaId: String? = null
        private val _batchSummary = MutableStateFlow<DownloadBatchSummary?>(null)
        val batchSummary: StateFlow<DownloadBatchSummary?> = _batchSummary.asStateFlow()
        private val batchLock = Any()
        private val batchCompletedIds = mutableSetOf<String>()
        private val batchFailedIds = mutableSetOf<String>()
        private val batchMatchFailedIds = mutableSetOf<String>()

        fun dismissBatchSummary() {
            _batchSummary.value = null
        }

        private suspend fun resolveDownloadAudioQuality(lowDataModeActive: Boolean): AudioQuality =
            if (lowDataModeActive) {
                AudioQuality.LOW
            } else {
                context.dataStore.getAsync(AudioQualityKey, AudioQuality.AUTO.name).toEnum(AudioQuality.AUTO)
            }

        private suspend fun resolveDownloadDataSpec(dataSpec: DataSpec): DataSpec {
            val mediaId = dataSpec.key ?: error("No media id")
            val youtubeId =
                if (SpotifyPlaceholders.isPlaceholder(mediaId)) {
                    SpotifyPlaceholders.resolve(mediaId, database, force = false)?.id
                        ?: run {
                            lastResolveFailures[mediaId] = DownloadFailureReason.MATCH_FAILED
                            throw IOException("Unable to match Spotify track: $mediaId")
                        }
                } else {
                    mediaId
                }
            val length = if (dataSpec.length >= 0) dataSpec.length else 1
            val losslessEnabled = isLosslessDownloadEnabled()
            if (playerCache.isCached(mediaId, dataSpec.position, length) &&
                (!losslessEnabled || validateLegacyCacheKey(playerCache, mediaId, PlaybackSource.FLAC))
            ) {
                lastResolveFailures.remove(mediaId)
                return dataSpec
            }

            if (losslessEnabled) {
                val flacStream = resolveFlacForDownload(mediaId, youtubeId)
                if (flacStream != null && flacStream.url.isNotBlank()) {
                    pendingFlacDownloadFormats[mediaId] = flacStream
                    lastResolveFailures.remove(mediaId)
                    Timber.tag(TAG).i("Resolved FLAC download for %s via %s", mediaId, flacStream.origin)
                    return dataSpec.withUri(flacStream.url.toUri())
                }
                if (context.dataStore.getAsync(LosslessOnlyModeKey, false)) {
                    throw IOException("Lossless stream unavailable (FLAC-only mode)")
                }
            }
            val lowDataModeActive = context.isLowDataModeActive()
            val requestedAudioQuality = resolveDownloadAudioQuality(lowDataModeActive)
            val streamCacheKey = buildSongUrlCacheKey(youtubeId, requestedAudioQuality)
            val authFingerprint = YouTube.currentPlaybackAuthState().fingerprint
            songUrlCache[streamCacheKey]
                ?.takeIf {
                    it.isValidFor(
                        authFingerprint = authFingerprint,
                        minimumRemainingMs = YTPlayerUtils.STREAM_URL_EXPIRY_SAFETY_MS,
                    )
                }?.let {
                    lastResolveFailures.remove(mediaId)
                    return dataSpec.withUri(it.url.toUri())
                }
            val playbackData: YTPlayerUtils.PlaybackData =
                run {
                    for (attempt in 1..RESOLVE_MAX_ATTEMPTS) {
                        try {
                            return@run withContext(Dispatchers.IO) {
                                context.retryWithoutPlaybackLoginContext {
                                    YTPlayerUtils.playerResponseForDownload(
                                        youtubeId,
                                        audioQuality = requestedAudioQuality,
                                        connectivityManager = connectivityManager,
                                        networkMetered = lowDataModeActive,
                                    )
                                }
                            }.getOrThrow()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            if (attempt == RESOLVE_MAX_ATTEMPTS) throw e
                            delay(RESOLVE_RETRY_BASE_DELAY_MS * attempt)
                        }
                    }
                    error("Unreachable")
                }
            persistPlaybackMetadata(mediaId, playbackData)

            val streamUrl = playbackData.streamUrl

            songUrlCache[streamCacheKey] =
                AuthScopedCacheValue(
                    url = streamUrl,
                    expiresAtMs = System.currentTimeMillis() + (playbackData.streamExpiresInSeconds * 1000L),
                    authFingerprint = playbackData.authFingerprint,
                )
            lastResolveFailures.remove(mediaId)
            return dataSpec.withUri(streamUrl.toUri())
        }

        private val dataSourceFactory =
            ResolvingDataSource.Factory(
                CacheDataSource
                    .Factory()
                    .setCache(playerCache)
                    .setUpstreamDataSourceFactory(
                        ChunkedDataSource.Factory(
                            upstream = OkHttpDataSource.Factory(mediaOkHttpClient),
                            chunkBytes = STREAM_CHUNK_BYTES,
                        ),
                    ).setCacheWriteDataSinkFactory(null),
            ) { dataSpec ->
                val future = CompletableFuture<DataSpec>()
                val resolveJob =
                    downloadScope.launch(Dispatchers.IO) {
                        try {
                            future.complete(resolveDownloadDataSpec(dataSpec))
                        } catch (e: Throwable) {
                            future.completeExceptionally(e)
                        }
                    }
                try {
                    future.get(DOWNLOAD_RESOLVE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                } catch (e: TimeoutException) {
                    resolveJob.cancel()
                    dataSpec.key?.let { lastResolveFailures[it] = DownloadFailureReason.TIMED_OUT }
                    throw IOException("Timed out resolving download stream for ${dataSpec.key}", e)
                } catch (e: ExecutionException) {
                    val cause = e.cause ?: e
                    dataSpec.key?.let { key ->
                        lastResolveFailures.putIfAbsent(key, classifyException(cause))
                    }
                    if (cause is IOException) throw cause
                    if (cause is RuntimeException) throw cause
                    throw IOException(cause)
                } catch (e: InterruptedException) {
                    resolveJob.cancel()
                    Thread.currentThread().interrupt()
                    throw IOException("Interrupted resolving download stream", e)
                }
            }

        val downloadNotificationHelper =
            DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

        val downloadManager: DownloadManager =
            DownloadManager(
                context,
                databaseProvider,
                downloadCache,
                dataSourceFactory,
                downloadExecutor,
            ).apply {
                maxParallelDownloads = DEFAULT_MAX_PARALLEL_DOWNLOADS
                minRetryCount = DEFAULT_MIN_RETRY_COUNT
                addListener(
                    object : DownloadManager.Listener {
                        override fun onInitialized(downloadManager: DownloadManager) {
                            updateNextDownloadPreload(downloadManager)
                        }

                        override fun onDownloadChanged(
                            downloadManager: DownloadManager,
                            download: Download,
                            finalException: Exception?,
                        ) {
                            val downloadId = download.request.id
                            val snapshot = download.toProgressSnapshot()
                            downloads.update { map ->
                                map.toMutableMap().apply {
                                    set(downloadId, snapshot)
                                }
                            }
                            if (download.state == Download.STATE_COMPLETED) {
                                completedDownloadIds.update { it + downloadId }
                                clearFailureReason(downloadId)
                                lastResolveFailures.remove(downloadId)
                                pendingFlacDownloadFormats.remove(downloadId)?.let { flacStream ->
                                    persistFlacDownloadMetadata(downloadId, flacStream)
                                }
                                downloadScope.launch(Dispatchers.IO) {
                                    if (activePlayingMediaId == downloadId) {
                                        Timber.tag(TAG).d("Skipping playerCache eviction for currently playing track %s", downloadId)
                                        return@launch
                                    }
                                    playerCacheEvictionKeys(downloadId).forEach { key ->
                                        runCatching { playerCache.removeResource(key) }
                                            .onFailure { Timber.tag(TAG).w(it, "Failed to evict playerCache key=%s", key) }
                                    }
                                }
                                synchronized(batchLock) {
                                    batchFailedIds.remove(downloadId)
                                    batchMatchFailedIds.remove(downloadId)
                                    batchCompletedIds.add(downloadId)
                                }
                            } else if (download.state == Download.STATE_FAILED) {
                                val reason = classifyDownloadFailure(finalException, downloadId)
                                Timber.tag(TAG).e(
                                    finalException,
                                    "Download failed: id=%s, reason=%s, failureReason=%d, bytesDownloaded=%d",
                                    downloadId,
                                    reason,
                                    download.failureReason,
                                    download.bytesDownloaded,
                                )
                                pendingFlacDownloadFormats.remove(downloadId)
                                invalidateCachedStreamUrls(downloadId)
                                completedDownloadIds.update { it - downloadId }
                                _failureReasons.update { it + (downloadId to reason) }
                                synchronized(batchLock) {
                                    batchCompletedIds.remove(downloadId)
                                    batchFailedIds.add(downloadId)
                                    if (reason == DownloadFailureReason.MATCH_FAILED) {
                                        batchMatchFailedIds.add(downloadId)
                                    } else {
                                        batchMatchFailedIds.remove(downloadId)
                                    }
                                }
                            } else {
                                if (download.state == Download.STATE_STOPPED) {
                                    completedDownloadIds.update { it - downloadId }
                                }
                                clearFailureReason(downloadId)
                            }
                            updateNextDownloadPreload(downloadManager)
                        }

                        override fun onIdle(downloadManager: DownloadManager) {
                            val summary =
                                synchronized(batchLock) {
                                    val completed = batchCompletedIds.size
                                    val failed = batchFailedIds.size
                                    val matchFailed = batchMatchFailedIds.size
                                    batchCompletedIds.clear()
                                    batchFailedIds.clear()
                                    batchMatchFailedIds.clear()
                                    if (completed + failed > 0) {
                                        DownloadBatchSummary(
                                            completed = completed,
                                            failed = failed,
                                            timestampMs = System.currentTimeMillis(),
                                            matchFailed = matchFailed,
                                        )
                                    } else {
                                        null
                                    }
                                } ?: return
                            _batchSummary.value = summary
                            postBatchSummaryNotification(summary)
                        }

                        override fun onDownloadRemoved(
                            downloadManager: DownloadManager,
                            download: Download,
                        ) {
                            val downloadId = download.request.id
                            downloads.update { map -> map - downloadId }
                            completedDownloadIds.update { it - downloadId }
                            clearFailureReason(downloadId)
                            lastResolveFailures.remove(downloadId)
                            pendingFlacDownloadFormats.remove(downloadId)
                            clearDownloadMetadata(downloadId)
                            updateNextDownloadPreload(downloadManager)
                        }
                    },
                )
            }

        init {
            downloadScope.launch {
                val result = mutableMapOf<String, Download>()
                val completed = mutableSetOf<String>()
                val cursor = downloadManager.downloadIndex.getDownloads()
                while (cursor.moveToNext()) {
                    val download = cursor.download.toProgressSnapshot()
                    result[download.request.id] = download
                    if (download.state == Download.STATE_COMPLETED) {
                        completed.add(download.request.id)
                    }
                }
                downloads.value = result
                completedDownloadIds.value = completed
                updateNextDownloadPreload(downloadManager)
            }
            downloadScope.launch {
                var previousFingerprint: String? = null
                YouTube.authStateFlow
                    .map { it.fingerprint }
                    .distinctUntilChanged()
                    .collect { fingerprint ->
                        if (previousFingerprint != null && previousFingerprint != fingerprint) {
                            songUrlCache.clear()
                        }
                        previousFingerprint = fingerprint
                    }
            }
        }

        fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

        private fun Download.toProgressSnapshot(): Download {
            val progressSnapshot =
                DownloadProgress().apply {
                    bytesDownloaded = this@toProgressSnapshot.bytesDownloaded
                    percentDownloaded = this@toProgressSnapshot.percentDownloaded
                }
            return Download(
                request,
                state,
                startTimeMs,
                updateTimeMs,
                contentLength,
                stopReason,
                failureReason,
                progressSnapshot,
            )
        }

        private fun buildSongUrlCacheKey(
            mediaId: String,
            requestedAudioQuality: AudioQuality,
        ): String = "$mediaId:${requestedAudioQuality.name}"

        private fun invalidateCachedStreamUrls(mediaId: String) {
            for (quality in AudioQuality.entries) {
                songUrlCache.remove(buildSongUrlCacheKey(mediaId, quality))
            }
        }

        private fun persistPlaybackMetadata(
            mediaId: String,
            playbackData: YTPlayerUtils.PlaybackData,
        ) {
            downloadScope.launch {
                runCatching {
                    val format = playbackData.format
                    val contentLength = format.contentLength ?: 0L
                    val resolvedCodecs =
                        format.mimeType
                            .substringAfter("codecs=", "")
                            .removeSurrounding("\"")
                            .substringBefore("\"")

                    database.query {
                        upsert(
                            FormatEntity(
                                id = formatIdForSource(mediaId, PlaybackSource.YT_MUSIC),
                                itag = format.itag,
                                mimeType = format.mimeType.split(";")[0],
                                codecs = resolvedCodecs,
                                bitrate = format.bitrate,
                                sampleRate = format.audioSampleRate,
                                contentLength = contentLength,
                                loudnessDb = playbackData.audioConfig?.loudnessDb,
                                perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                                playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
                            ),
                        )

                        val now = LocalDateTime.now()
                        val existing = getSongByIdBlocking(mediaId)?.song

                        val updatedSong =
                            if (existing != null) {
                                if (existing.dateDownload == null) existing.copy(dateDownload = now) else existing
                            } else {
                                SongEntity(
                                    id = mediaId,
                                    title = playbackData.videoDetails?.title ?: context.getString(R.string.unknown),
                                    duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                                    thumbnailUrl =
                                        playbackData.videoDetails
                                            ?.thumbnail
                                            ?.thumbnails
                                            ?.lastOrNull()
                                            ?.url,
                                    dateDownload = now,
                                )
                            }

                        upsert(updatedSong)

                        val thumbnailUrl =
                            getSongByIdBlocking(mediaId)?.song?.thumbnailUrl
                                ?: playbackData.videoDetails?.thumbnail?.thumbnails?.lastOrNull()?.url
                        if (!thumbnailUrl.isNullOrBlank()) {
                            SingletonImageLoader.get(context).enqueue(
                                ImageRequest.Builder(context)
                                    .data(thumbnailUrl)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .memoryCachePolicy(CachePolicy.DISABLED)
                                    .build(),
                            )
                        }
                    }
                }
            }
        }

        private fun updateNextDownloadPreload(downloadManager: DownloadManager) {
            val currentDownloads = downloadManager.currentDownloads
            val activeDownloadCount =
                currentDownloads.count { download ->
                    download.state == Download.STATE_DOWNLOADING ||
                        download.state == Download.STATE_RESTARTING
                }
            val nextTargetId =
                if (activeDownloadCount >= DEFAULT_MAX_PARALLEL_DOWNLOADS) {
                    currentDownloads
                        .firstOrNull { download -> download.state == Download.STATE_QUEUED }
                        ?.request
                        ?.id
                } else {
                    null
                }
            val jobs =
                synchronized(downloadPreloadLock) {
                    if (downloadPreloadTargetId == nextTargetId) return

                    val previousJob = downloadPreloadJob
                    val nextJob =
                        nextTargetId?.let { mediaId ->
                            downloadScope.launch(start = CoroutineStart.LAZY) {
                                try {
                                    preloadStreamUrl(mediaId)
                                } catch (exception: CancellationException) {
                                    throw exception
                                } catch (_: Exception) {
                                } finally {
                                    val runningJob = currentCoroutineContext()[Job]
                                    synchronized(downloadPreloadLock) {
                                        if (downloadPreloadJob === runningJob) {
                                            downloadPreloadJob = null
                                        }
                                    }
                                }
                            }
                        }

                    downloadPreloadTargetId = nextTargetId
                    downloadPreloadJob = nextJob
                    previousJob to nextJob
                }
            jobs.first?.cancel()
            jobs.second?.start()
        }

        private fun postBatchSummaryNotification(summary: DownloadBatchSummary) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val (title, baseText, iconRes) =
                when {
                    summary.failed == 0 ->
                        Triple(
                            context.getString(R.string.download_complete),
                            context.resources.getQuantityString(R.plurals.n_song, summary.completed, summary.completed),
                            R.drawable.download,
                        )

                    summary.completed == 0 ->
                        Triple(
                            context.getString(R.string.download_failed_state),
                            context.resources.getQuantityString(R.plurals.n_song, summary.failed, summary.failed),
                            R.drawable.error,
                        )

                    else ->
                        Triple(
                            context.getString(R.string.downloads),
                            "${context.getString(R.string.download_complete)}: ${summary.completed} · ${
                                context.getString(R.string.download_failed_state)
                            }: ${summary.failed}",
                            R.drawable.download,
                        )
                }
            val text =
                if (summary.matchFailed > 0) {
                    "$baseText · ${context.getString(R.string.download_batch_match_failed_suffix, summary.matchFailed)}"
                } else {
                    baseText
                }
            val notification =
                NotificationCompat
                    .Builder(context, ExoDownloadService.CHANNEL_ID)
                    .setSmallIcon(iconRes)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
            try {
                NotificationManagerCompat.from(context).notify(BATCH_SUMMARY_NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Missing POST_NOTIFICATIONS permission
            }
        }

        private suspend fun preloadStreamUrl(mediaId: String) {
            if (playerCache.isCached(mediaId, 0, 1)) return
            val youtubeId =
                if (SpotifyPlaceholders.isPlaceholder(mediaId)) {
                    SpotifyPlaceholders.resolve(mediaId, database, force = false)?.id ?: return
                } else {
                    mediaId
                }
            val lowDataModeActive = context.isLowDataModeActive()
            val requestedAudioQuality = resolveDownloadAudioQuality(lowDataModeActive)
            val streamCacheKey = buildSongUrlCacheKey(youtubeId, requestedAudioQuality)
            val authFingerprint = YouTube.currentPlaybackAuthState().fingerprint
            if (songUrlCache[streamCacheKey]?.isValidFor(authFingerprint, YTPlayerUtils.STREAM_URL_EXPIRY_SAFETY_MS) == true) {
                return
            }
            val playbackData =
                withContext(Dispatchers.IO) {
                    context.retryWithoutPlaybackLoginContext {
                        YTPlayerUtils.playerResponseForDownload(
                            youtubeId,
                            audioQuality = requestedAudioQuality,
                            connectivityManager = connectivityManager,
                            networkMetered = lowDataModeActive,
                        )
                    }
                }.getOrNull() ?: return
            persistPlaybackMetadata(mediaId, playbackData)
            songUrlCache[streamCacheKey] =
                AuthScopedCacheValue(
                    url = playbackData.streamUrl,
                    expiresAtMs = System.currentTimeMillis() + (playbackData.streamExpiresInSeconds * 1000L),
                    authFingerprint = playbackData.authFingerprint,
                )
        }

        private fun clearFailureReason(mediaId: String) {
            _failureReasons.update { map ->
                if (mediaId in map) map - mediaId else map
            }
        }

        private fun classifyDownloadFailure(
            finalException: Throwable?,
            mediaId: String,
        ): DownloadFailureReason {
            val fromException = finalException?.let(::classifyExceptionOrNull)
            return fromException ?: lastResolveFailures[mediaId] ?: DownloadFailureReason.STREAM_FAILED
        }

        private fun classifyException(throwable: Throwable): DownloadFailureReason =
            classifyExceptionOrNull(throwable) ?: DownloadFailureReason.STREAM_FAILED

        private fun classifyExceptionOrNull(throwable: Throwable): DownloadFailureReason? {
            for (cause in generateSequence(throwable) { it.cause }) {
                val message = cause.message.orEmpty()
                if (cause is TimeoutException || message.contains("Timed out resolving download stream")) {
                    return DownloadFailureReason.TIMED_OUT
                }
                if (message.contains("Unable to match Spotify track")) {
                    return DownloadFailureReason.MATCH_FAILED
                }
            }
            return null
        }

        private suspend fun isLosslessDownloadEnabled(): Boolean = context.isLosslessEnabled()

        private suspend fun resolveFlacForDownload(
            mediaId: String,
            youtubeId: String,
        ): StreamUrl? {
            val song =
                database.song(mediaId).firstOrNull()
                    ?: (if (youtubeId != mediaId) database.song(youtubeId).firstOrNull() else null)
                    ?: return null
            val quality =
                context.dataStore
                    .getAsync(FlacDownloadQualityKey, FlacQuality.HI_RES.name)
                    .toEnum(FlacQuality.HI_RES)
            return runCatching {
                losslessStreamResolver.get().resolve(song, quality)
            }.onFailure {
                Timber.tag(TAG).w(it, "FLAC download resolution failed for %s; falling back to YT", mediaId)
            }.getOrNull()
        }

        private fun persistFlacDownloadMetadata(
            mediaId: String,
            streamUrl: StreamUrl,
        ) {
            downloadScope.launch {
                runCatching {
                    val estimatedBitrate = (streamUrl.bitrateKbps ?: 1411) * 1000
                    database.query {
                        upsert(
                            FormatEntity(
                                id = formatIdForSource(mediaId, PlaybackSource.FLAC),
                                itag = 0,
                                mimeType = "audio/flac",
                                codecs = "flac",
                                bitrate = estimatedBitrate,
                                sampleRate = streamUrl.sampleRateHz ?: 44100,
                                contentLength = 0L,
                                loudnessDb = null,
                                perceptualLoudnessDb = null,
                                playbackUrl = null,
                                bitsPerSample = streamUrl.bitsPerSample ?: 16,
                            ),
                        )
                        val existing = getSongByIdBlocking(mediaId)?.song
                        if (existing != null && existing.dateDownload == null) {
                            upsert(existing.copy(dateDownload = LocalDateTime.now()))
                        }
                    }
                }.onFailure {
                    Timber.tag(TAG).w(it, "Failed to persist FLAC download metadata for %s", mediaId)
                }
            }
        }

        private fun clearDownloadMetadata(mediaId: String) {
            downloadScope.launch {
                runCatching {
                    val flacFormatId = formatIdForSource(mediaId, PlaybackSource.FLAC)
                    database.query {
                        deleteFormatById(flacFormatId)
                        val existing = getSongByIdBlocking(mediaId)?.song
                        if (existing != null && existing.dateDownload != null) {
                            upsert(existing.copy(dateDownload = null))
                        }
                    }
                }.onFailure {
                    Timber.tag(TAG).w(it, "Failed to clear download metadata for %s", mediaId)
                }
            }
        }

        companion object {
            private const val TAG = "DownloadUtil"
            internal const val MONOCHROME_BROWSER_USER_AGENT =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

            internal fun isMonochromeHost(host: String): Boolean {
                val normalized = host.lowercase(Locale.US)
                return normalized == "monochrome.st" || normalized.endsWith(".monochrome.st")
            }

            private const val DEFAULT_MAX_PARALLEL_DOWNLOADS = 3
            private const val DEFAULT_MIN_RETRY_COUNT = 2
            private const val MAX_IDLE_DOWNLOAD_CONNECTIONS = 12
            private const val MAX_DOWNLOAD_HTTP_REQUESTS = 24
            private const val DOWNLOAD_CONNECTION_KEEP_ALIVE_MINUTES = 5L
            private const val DOWNLOAD_RESOLVE_TIMEOUT_SECONDS = 35L
            private const val RESOLVE_MAX_ATTEMPTS = 3
            private const val RESOLVE_RETRY_BASE_DELAY_MS = 750L
            private const val BATCH_SUMMARY_NOTIFICATION_ID = 2001
        }
    }
