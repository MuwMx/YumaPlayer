/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package re.muwmix.yuma.playback.engine

import re.muwmix.yuma.playback.PlaybackTiming
import re.muwmix.yuma.playback.history.remotePlaybackTrackingUrl

import re.muwmix.yuma.playback.MusicService

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.MainThread
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.*
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.firstOrNull
import re.muwmix.yuma.constants.*
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.*
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.moriextractor.StreamingExtractionManager
import re.muwmix.yuma.playback.crossfade.isFullyCached
import re.muwmix.yuma.playback.resolvers.LosslessStreamResolver
import re.muwmix.yuma.playback.resolvers.StreamUrlCache
import re.muwmix.yuma.playback.resolvers.effectiveSource
import re.muwmix.yuma.playback.resolvers.resolveExtractorCookies
import re.muwmix.yuma.playback.resolvers.resolveExtractorGvsToken
import re.muwmix.yuma.playback.resolvers.resolveExtractorPoToken
import re.muwmix.yuma.playback.resolvers.resolveFlacKeyMetadataLength
import re.muwmix.yuma.playback.resolvers.resolvePreservedFlacContentLength
import re.muwmix.yuma.playback.resolvers.shouldBypassFlac
import re.muwmix.yuma.playback.resolvers.toYouTubeWatchUrl
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.utils.StreamUrlCache as YouTubeStreamUrlCache
import re.muwmix.yuma.utils.AuthScopedCacheValue
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.resolver.PinnedStreamFormat
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.isLowDataModeActive
import re.muwmix.yuma.utils.retryWithoutPlaybackLoginContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "StreamPrefetcher"
private const val EXTRACTOR_CACHE_FINGERPRINT_PREFIX = "archivetune_extractor:"
private const val EXTRACTOR_CACHE_TTL_MS = 5 * 60 * 1000L

internal class PrefetchCacheSpec(
    val downloadCache: Cache,
    val extractorPlaybackUrlCache: ConcurrentHashMap<String, AuthScopedCacheValue>, val losslessUrlCache: StreamUrlCache,
    val remotePlaybackTrackingUrlCache: ConcurrentHashMap<String, String>, val contentLengthCache: ConcurrentHashMap<String, Long>,
    val audioNormalizationFactorCache: ConcurrentHashMap<String, Float>,
)

internal class PrefetchDataSourceFactories(val mediaOkHttpClient: OkHttpClient, val extractorMediaOkHttpClient: OkHttpClient)

internal class StreamPrefetcher(
    private val cacheSpec: PrefetchCacheSpec,
    private val dataSourceFactories: PrefetchDataSourceFactories,
    private val scope: CoroutineScope,
    private val delegate: Delegate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    interface Delegate {
        val context: Context
        val isPlaying: Boolean; val nextMediaItemIndex: Int; val mediaItemCount: Int; val repeatMode: Int
        fun getMediaItemAt(index: Int): MediaItem?
        val connectivityManager: ConnectivityManager?; fun isLowDataModeActive(): Boolean; fun isTrackFullyCached(mediaId: String): Boolean
        fun isSourceFullyCached(mediaId: String, source: PlaybackSource): Boolean
        fun pinnedStreamFormat(mediaId: String): PinnedStreamFormat?
        val isLowDataEnabled: Boolean; val currentPlaybackSource: PlaybackSource; val preferredStreamClient: PlayerStreamClient
        val audioQuality: AudioQuality; val enableMemoryCache: Boolean
        val database: MusicDatabase; val streamingExtractionManager: StreamingExtractionManager
        val losslessStreamResolver: LosslessStreamResolver; val dataStore: DataStore<Preferences>
        fun createTransientSong(metadata: MediaMetadata): Song
        fun calculateAudioNormalization(format: FormatEntity): Float
        fun kickOffTrackAnalysis(mediaId: String, mediaItem: MediaItem?)
    }

    private var prefetchJob: Job? = null; private val prefetchTimelineGeneration = AtomicLong(0L)
    private val resolvingPrefetchMediaIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var activePrefetchMediaId: String? = null; @Volatile private var activeCacheWriter: CacheWriter? = null
    @Volatile private var pendingNextTarget: Pair<String, MediaItem>? = null

    fun cancelPrefetch() {
        prefetchTimelineGeneration.incrementAndGet()
        activePrefetchMediaId?.let { id ->
            if (re.muwmix.yuma.BuildConfig.DEBUG) {
                PlaybackTiming.markPrefetchEnd(id)
            }
        }
        activePrefetchMediaId = null
        pendingNextTarget = null
        activeCacheWriter?.cancel(); activeCacheWriter = null
        prefetchJob?.cancel(); prefetchJob = null
        resolvingPrefetchMediaIds.clear()
    }

    private fun extractPrefetchableMediaId(mediaItem: MediaItem?): String? {
        if (mediaItem == null) return null
        val mediaId = mediaItem.mediaId.ifBlank { mediaItem.metadata?.id.orEmpty() }
        if (mediaId.isBlank() || mediaId.isLocalMediaId() || mediaId.startsWith("/") || mediaId.contains(".m3u8", ignoreCase = true)) return null
        if (SpotifyPlaceholders.isPlaceholder(mediaId)) return null
        val directUri = mediaItem.localConfiguration?.uri
        if (directUri != null) {
            val scheme = directUri.scheme?.lowercase(Locale.US)
            if (scheme in setOf("content", "file", "android.resource")) return null
            if ((scheme == "http" || scheme == "https") && directUri.toString().let { it.contains(".m3u8", true) || it.contains("manifest", true) }) return null
        }
        return mediaId
    }

    private data class NetworkPrefetchState(
        val connectivityManager: ConnectivityManager,
        val isMetered: Boolean,
        val bypassFlac: Boolean,
        val effectiveSource: PlaybackSource,
    )

    private fun resolveNetworkPrefetchState(): NetworkPrefetchState? {
        val cm = delegate.connectivityManager ?: return null
        val activeNetwork = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return null
        val isMetered = cm.isActiveNetworkMetered || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        if (isMetered && delegate.isLowDataModeActive()) return null
        val bypassFlac = shouldBypassFlac(lowData = delegate.isLowDataEnabled, metered = isMetered)
        val effectiveSource = effectiveSource(source = delegate.currentPlaybackSource, shouldBypassFlac = bypassFlac)
        return NetworkPrefetchState(cm, isMetered, bypassFlac, effectiveSource)
    }

    @MainThread
    fun prefetchAround(currentIndex: Int) {
        if (!delegate.isPlaying) return
        val netState = resolveNetworkPrefetchState() ?: return
        val itemCount = delegate.mediaItemCount

        val currentItem = if (currentIndex in 0 until itemCount) {
            runCatching { delegate.getMediaItemAt(currentIndex) }.getOrNull()
        } else null
        val currentId = extractPrefetchableMediaId(currentItem)
        val currentTarget = if (currentId != null && currentItem != null && !delegate.isSourceFullyCached(currentId, netState.effectiveSource)) {
            currentId to currentItem
        } else null

        val nextIndex = delegate.nextMediaItemIndex
        val nextItem = if (nextIndex != C.INDEX_UNSET && nextIndex in 0 until itemCount && delegate.repeatMode != REPEAT_MODE_ONE && nextIndex != currentIndex) {
            runCatching { delegate.getMediaItemAt(nextIndex) }.getOrNull()
        } else null
        val nextId = extractPrefetchableMediaId(nextItem)
        val nextTarget = if (nextId != null && nextItem != null && !delegate.isSourceFullyCached(nextId, netState.effectiveSource)) {
            nextId to nextItem
        } else null

        if (currentTarget != null) {
            pendingNextTarget = nextTarget
            startPrefetch(currentTarget.first, currentTarget.second, netState)
        } else if (nextTarget != null) {
            pendingNextTarget = null
            startPrefetch(nextTarget.first, nextTarget.second, netState)
        }
    }

    @MainThread
    fun prefetchMedia(
        mediaId: String,
        nextMediaItem: MediaItem,
    ) {
        if (!delegate.isPlaying) return
        val netState = resolveNetworkPrefetchState() ?: return
        if (delegate.isSourceFullyCached(mediaId, netState.effectiveSource)) return
        pendingNextTarget = null
        startPrefetch(mediaId, nextMediaItem, netState)
    }

    private fun startPrefetch(
        initialMediaId: String,
        initialMediaItem: MediaItem,
        initialNetState: NetworkPrefetchState,
    ) {
        if (activePrefetchMediaId == initialMediaId && prefetchJob?.isActive == true) return
        val preservedNext = pendingNextTarget
        cancelPrefetch()
        pendingNextTarget = preservedNext
        val targetGeneration = prefetchTimelineGeneration.get()
        val streamClient = delegate.preferredStreamClient
        val quality = delegate.audioQuality

        prefetchJob = scope.launch {
            var currentId = initialMediaId
            var currentItem = initialMediaItem
            var netState = initialNetState
            while (targetGeneration == prefetchTimelineGeneration.get() && isActive) {
                if (!resolvingPrefetchMediaIds.add(currentId)) break
                activePrefetchMediaId = currentId
                if (re.muwmix.yuma.BuildConfig.DEBUG) {
                    PlaybackTiming.markPrefetchStart(currentId)
                }
                try {
                    withContext(ioDispatcher) {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                        cacheMediaItem(currentId, currentItem, targetGeneration, netState, streamClient, quality)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                } finally {
                    if (re.muwmix.yuma.BuildConfig.DEBUG) {
                        PlaybackTiming.markPrefetchEnd(currentId)
                    }
                    if (activePrefetchMediaId == currentId) activePrefetchMediaId = null
                    resolvingPrefetchMediaIds.remove(currentId)
                }

                val followUp = pendingNextTarget ?: break
                pendingNextTarget = null
                if (followUp.first == currentId) break
                if (!delegate.isPlaying) break
                val followUpNetState = withContext(ioDispatcher) {
                    val state = resolveNetworkPrefetchState() ?: return@withContext null
                    if (delegate.isSourceFullyCached(followUp.first, state.effectiveSource)) return@withContext null
                    state
                } ?: break
                currentId = followUp.first
                currentItem = followUp.second
                netState = followUpNetState
            }
        }
    }

    private suspend fun cacheMediaItem(
        mediaId: String,
        mediaItem: MediaItem,
        targetGeneration: Long,
        netState: NetworkPrefetchState,
        streamClient: PlayerStreamClient,
        quality: AudioQuality,
    ) {
        val cm = netState.connectivityManager
        val isMetered = netState.isMetered
        val bypassFlac = netState.bypassFlac
        val effectiveSource = netState.effectiveSource
        val skipLosslessForNetwork = effectiveSource == PlaybackSource.FLAC &&
            delegate.context.isLowDataModeActive(delegate.dataStore.get(LosslessWifiOnlyKey, false))
        val metadata = mediaItem.metadata
        val cacheKey = "${mediaId}_${effectiveSource.name}"

        if (targetGeneration != prefetchTimelineGeneration.get() || !currentCoroutineContext().isActive) return
        var downloadUrl: String? = null; var targetCacheKey = streamCacheKey(mediaId, effectiveSource); var downloadClient = dataSourceFactories.mediaOkHttpClient
        val requestHeaders = mutableMapOf<String, String>()

        if (streamClient == PlayerStreamClient.ARCHIVETUNE_EXTRACTOR) {
            val authState = YouTube.currentPlaybackAuthState()
            val streamUrl = delegate.streamingExtractionManager.extractAudioUrl(mediaId.toYouTubeWatchUrl(), authState.resolveExtractorPoToken(), authState.resolveExtractorCookies(), authState.resolveExtractorGvsToken())
            if (targetGeneration != prefetchTimelineGeneration.get() || !currentCoroutineContext().isActive) return
            val cacheValue = AuthScopedCacheValue(streamUrl, System.currentTimeMillis() + EXTRACTOR_CACHE_TTL_MS, EXTRACTOR_CACHE_FINGERPRINT_PREFIX + authState.fingerprint)
            cacheSpec.extractorPlaybackUrlCache[mediaId] = cacheValue
            downloadUrl = streamUrl
            targetCacheKey = ytStreamCacheKey(mediaId)
            downloadClient = dataSourceFactories.extractorMediaOkHttpClient
        } else {
            var resolvedFlac = false
            if (!bypassFlac && effectiveSource == PlaybackSource.FLAC && !skipLosslessForNetwork) {
                val flacQuality = delegate.dataStore.get(FlacStreamingQualityKey, FlacQuality.CD.name).toEnum(FlacQuality.CD)
                val song = delegate.database.song(mediaId).firstOrNull() ?: metadata?.let { delegate.createTransientSong(it) }
                if (song != null) {
                    val cachedFlac = if (delegate.enableMemoryCache) cacheSpec.losslessUrlCache.get(cacheKey) else null
                    val flacResult = cachedFlac ?: delegate.losslessStreamResolver.resolve(song, flacQuality)
                    if (flacResult != null && flacResult.url.isNotBlank()) {
                        if (targetGeneration != prefetchTimelineGeneration.get() || !currentCoroutineContext().isActive) return
                        if (delegate.enableMemoryCache) {
                            cacheSpec.losslessUrlCache.put("${mediaId}_${PlaybackSource.FLAC.name}", flacResult)
                        }
                        if (flacResult.origin in listOf("squid", "kennyy", "arcod", "qobuz", "qbdlx")) {
                            requestHeaders["User-Agent"] = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
                            requestHeaders["Referer"] = "https://music.youtube.com/"
                        }
                        val flacTargetKey = flacStreamCacheKey(mediaId)
                        val flacFormatId = "${mediaId}_${PlaybackSource.FLAC.name}"
                        val inMemoryLength = cacheSpec.contentLengthCache[flacTargetKey]
                        val metadataLength = resolveFlacKeyMetadataLength(flacTargetKey, listOf(cacheSpec.downloadCache))
                        val externalLength = inMemoryLength?.takeIf { it > 0L } ?: metadataLength

                        delegate.database.transaction {
                            val existing = getFormatById(flacFormatId)
                            val preservedLength = resolvePreservedFlacContentLength(
                                targetKey = flacTargetKey,
                                existingLength = existing?.contentLength,
                                inMemoryLength = externalLength,
                            )
                            if (preservedLength > 0L) {
                                cacheSpec.contentLengthCache[flacTargetKey] = preservedLength
                            }
                            val flacFormat = FormatEntity(
                                id = flacFormatId,
                                itag = 0,
                                mimeType = "audio/flac",
                                codecs = flacResult.codec ?: "flac",
                                bitrate = flacResult.bitrateKbps ?: 0,
                                sampleRate = flacResult.sampleRateHz,
                                contentLength = preservedLength,
                                loudnessDb = existing?.loudnessDb,
                                perceptualLoudnessDb = existing?.perceptualLoudnessDb,
                                playbackUrl = flacResult.url,
                                bitsPerSample = flacResult.bitsPerSample ?: existing?.bitsPerSample,
                            )
                            upsert(flacFormat)
                        }
                        resolvedFlac = true; downloadUrl = flacResult.url; targetCacheKey = flacTargetKey
                    }
                }
            }
            if (!resolvedFlac && effectiveSource == PlaybackSource.FLAC && !skipLosslessForNetwork &&
                delegate.dataStore.get(LosslessOnlyModeKey, false)
            ) {
                return
            }
            if (!resolvedFlac) {
                val authFingerprint = YouTube.currentPlaybackAuthState().fingerprint
                val cached = YouTubeStreamUrlCache.getValidCachedStreamUrl(mediaId, authFingerprint)
                val storedFormat = if (cached != null) {
                    delegate.database.getFormatById("${mediaId}_${PlaybackSource.YT_MUSIC.name}")
                } else null
                if (cached != null && storedFormat != null && storedFormat.itag == cached.itag) {
                    downloadUrl = cached.url
                    targetCacheKey = ytStreamCacheKey(mediaId)
                } else {
                    val res = delegate.context.retryWithoutPlaybackLoginContext {
                        YTPlayerUtils.playerResponseForPlayback(mediaId, null, if (bypassFlac) AudioQuality.LOW else quality, cm, streamClient, isMetered, delegate.pinnedStreamFormat(mediaId))
                    }.getOrNull()
                    if (res != null) {
                        if (targetGeneration != prefetchTimelineGeneration.get() || !currentCoroutineContext().isActive) return
                        res.playbackTracking?.remotePlaybackTrackingUrl()?.let { cacheSpec.remotePlaybackTrackingUrlCache[mediaId] = it }
                        val format = res.format
                        val len = format.contentLength ?: 0L
                        val codecs = format.mimeType.substringAfter("codecs=", "").removeSurrounding("\"").substringBefore("\"")
                        if (len > 0L) {
                            cacheSpec.contentLengthCache[ytStreamCacheKey(mediaId)] = len
                        }
                        val formatEntity = FormatEntity(id = "${mediaId}_${PlaybackSource.YT_MUSIC.name}", itag = format.itag, mimeType = format.mimeType.split(";")[0], codecs = codecs, bitrate = format.bitrate, sampleRate = format.audioSampleRate, contentLength = len, loudnessDb = res.audioConfig?.loudnessDb, perceptualLoudnessDb = res.audioConfig?.perceptualLoudnessDb, playbackUrl = res.playbackTracking?.videostatsPlaybackUrl?.baseUrl)
                        cacheSpec.audioNormalizationFactorCache[mediaId] = delegate.calculateAudioNormalization(formatEntity)
                        delegate.database.query { upsert(formatEntity) }
                        YouTubeStreamUrlCache.putCachedStreamUrl(
                            mediaId = mediaId,
                            url = res.streamUrl,
                            itag = format.itag,
                            expiresInSeconds = res.streamExpiresInSeconds,
                            authFingerprint = res.authFingerprint,
                        )
                        downloadUrl = res.streamUrl
                        targetCacheKey = ytStreamCacheKey(mediaId)
                    }
                }
            }
        }

        if (targetGeneration != prefetchTimelineGeneration.get() || !currentCoroutineContext().isActive) return
        val cache = cacheSpec.downloadCache

        if (downloadUrl.isNullOrBlank() || delegate.isSourceFullyCached(mediaId, effectiveSource)) {
            if (delegate.isSourceFullyCached(mediaId, effectiveSource)) delegate.kickOffTrackAnalysis(mediaId, mediaItem)
            return
        }

        val dataSpec = DataSpec.Builder().setUri(downloadUrl.toUri()).setKey(targetCacheKey).apply {
            if (requestHeaders.isNotEmpty()) setHttpRequestHeaders(requestHeaders)
        }.build()
        val cacheDataSource = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(OkHttpDataSource.Factory(downloadClient))
            .setCacheWriteDataSinkFactory(CacheDataSink.Factory().setCache(cache).setBufferSize(256 * 1024))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource()

        val writer = CacheWriter(cacheDataSource, dataSpec, ByteArray(128 * 1024), null).also { activeCacheWriter = it }
        Timber.tag(TAG).d("Prefetch start: mediaId=$mediaId, key=$targetCacheKey")
        try {
            writer.cache()
            if (targetGeneration == prefetchTimelineGeneration.get() && currentCoroutineContext().isActive) {
                Timber.tag(TAG).d("Prefetch finish: mediaId=$mediaId, key=$targetCacheKey")
                if (delegate.isTrackFullyCached(mediaId)) delegate.kickOffTrackAnalysis(mediaId, mediaItem)
            }
        } finally {
            if (activeCacheWriter === writer) activeCacheWriter = null
            runCatching { cacheDataSource.close() }
        }
    }
}
