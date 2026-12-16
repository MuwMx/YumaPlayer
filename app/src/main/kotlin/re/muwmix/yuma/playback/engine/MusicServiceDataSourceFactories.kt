/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.engine

import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.service.resolvePlaybackDataSpec

import android.media.MediaCodecList
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import re.muwmix.yuma.playback.video.VideoModeState
import timber.log.Timber
import androidx.media3.extractor.DefaultExtractorsFactory
import re.muwmix.yuma.playback.engine.ResolvedUrlRoutingDataSource
import re.muwmix.yuma.playback.engine.SchemeRoutingDataSource
import re.muwmix.yuma.utils.isLowDataModeActive
import java.util.Locale

internal fun MusicService.createPlayerCacheDataSourceFactory(cacheWriteEnabled: Boolean): CacheDataSource.Factory =
    CacheDataSource
        .Factory()
        .setCache(playerCache)
        .setUpstreamDataSourceFactory(createResolvedUpstreamDataSourceFactory())
        .apply {
            if (!cacheWriteEnabled) {
                setCacheWriteDataSinkFactory(null)
            }
        }.setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

internal fun MusicService.createCacheDataSource(): CacheDataSource.Factory =
    CacheDataSource
        .Factory()
        .setCache(downloadCache)
        .setUpstreamDataSourceFactory(
            DataSource.Factory {
                createPlayerCacheDataSourceFactory(
                    cacheWriteEnabled = !applicationContext.isLowDataModeActive(),
                ).createDataSource()
            },
        ).setCacheWriteDataSinkFactory(null)
        .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

internal fun MusicService.createDataSourceFactory(): DataSource.Factory {
    val cachedFactory =
        ResolvingDataSource.Factory(createCacheDataSource()) { dataSpec ->
            resolvePlaybackDataSpec(
                dataSpec = dataSpec,
                allowCacheShortCircuit = true,
            )
        }
    val directFactory = createResolvedUpstreamDataSourceFactory()

    return DataSource.Factory {
        SchemeRoutingDataSource(
            cachedFactory = cachedFactory,
            directFactory = directFactory,
        )
    }
}

internal fun MusicService.createResolvedUpstreamDataSourceFactory(): DataSource.Factory {
    val youtubeMediaFactory =
        DefaultDataSource.Factory(
            applicationContext,
            ChunkedDataSource.Factory(
                upstream = OkHttpDataSource.Factory(mediaOkHttpClient),
                chunkBytes = STREAM_CHUNK_BYTES,
            ),
        )
    val extractorMediaFactory =
        DefaultDataSource.Factory(
            applicationContext,
            OkHttpDataSource.Factory(extractorMediaOkHttpClient),
        )
    val routingFactory =
        DataSource.Factory {
            ResolvedUrlRoutingDataSource(
                defaultFactory = youtubeMediaFactory,
                extractorFactory = extractorMediaFactory,
                shouldUseExtractorFactory = ::isExtractorPlaybackUri,
            )
        }

    return ResolvingDataSource.Factory(routingFactory) { dataSpec ->
        resolvePlaybackDataSpec(
            dataSpec = dataSpec,
            allowCacheShortCircuit = false,
        )
    }
}

@OptIn(UnstableApi::class)
internal fun MusicService.createMediaSourceFactory(): MediaSource.Factory {
    val audioFactory =
        DefaultMediaSourceFactory(
            createDataSourceFactory(),
            DefaultExtractorsFactory(),
        )
    return VideoModeMediaSourceFactory(
        audioFactory = audioFactory,
        activeVideoProvider = { mediaId -> videoModeController.activeVideoStreamFor(mediaId) },
    )
}

@OptIn(UnstableApi::class)
private class VideoModeMediaSourceFactory(
    private val audioFactory: MediaSource.Factory,
    private val activeVideoProvider: (mediaId: String) -> VideoModeState.Active?,
) : MediaSource.Factory {
    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider,
    ): MediaSource.Factory {
        audioFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): MediaSource.Factory {
        audioFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = audioFactory.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val activeVideo =
            activeVideoProvider(mediaItem.mediaId)
                ?: return audioFactory.createMediaSource(mediaItem)

        val videoHttpFactory =
            DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .apply {
                    if (activeVideo.clientUserAgent.isNotBlank()) {
                        setUserAgent(activeVideo.clientUserAgent)
                    }
                }
        val videoMediaItem =
            mediaItem
                .buildUpon()
                .setUri(activeVideo.streamUrl)
                .build()
        val videoSource =
            ProgressiveMediaSource.Factory(videoHttpFactory, DefaultExtractorsFactory())
                .createMediaSource(videoMediaItem)

        if (activeVideo.isProgressive) {
            android.util.Log.i(
                "VideoMediaSource",
                "Created progressive video MediaSource for ${mediaItem.mediaId} (${activeVideo.qualityLabel})",
            )
            Timber.tag("VideoMediaSource").i(
                "Created progressive video MediaSource for %s (%s)",
                mediaItem.mediaId,
                activeVideo.qualityLabel,
            )
            return videoSource
        }

        val audioSource = audioFactory.createMediaSource(mediaItem)
        android.util.Log.i(
            "VideoMediaSource",
            "Created MergingMediaSource (audio+video) for ${mediaItem.mediaId} -> ${activeVideo.targetVideoId} (${activeVideo.qualityLabel})",
        )
        Timber.tag("VideoMediaSource").i(
            "Created MergingMediaSource (audio+video) for %s -> %s (%s)",
            mediaItem.mediaId,
            activeVideo.targetVideoId,
            activeVideo.qualityLabel,
        )
        return MergingMediaSource(
            /* adjustPeriodTimeOffsets = */ true,
            audioSource,
            videoSource,
        )
    }
}

internal fun MusicService.resolveMediaItemForCast(mediaItem: MediaItem): MediaItem {
    val uri = mediaItem.localConfiguration?.uri ?: return mediaItem
    if (uri.shouldBypassYouTubeResolver()) return mediaItem
    val dataSpec =
        DataSpec
            .Builder()
            .setUri(uri)
            .setKey(mediaItem.localConfiguration?.customCacheKey ?: mediaItem.mediaId)
            .build()
    val resolvedDataSpec =
        resolvePlaybackDataSpec(
            dataSpec = dataSpec,
            allowCacheShortCircuit = false,
        )
    return if (resolvedDataSpec.uri == uri) {
        mediaItem
    } else {
        mediaItem
            .buildUpon()
            .setUri(resolvedDataSpec.uri)
            .build()
    }
}

internal fun MusicService.isExtractorPlaybackUri(uri: Uri): Boolean {
    val url = uri.toString()
    return extractorPlaybackUrlCache.values.any { it.url == url } ||
        uri.path?.startsWith("/api/play/") == true
}

internal fun Uri.shouldBypassPlayerCache(): Boolean {
    val normalizedScheme = scheme?.lowercase(Locale.US)
    return normalizedScheme == "content" ||
        normalizedScheme == "file" ||
        normalizedScheme == "android.resource"
}

internal fun deviceSupportsMimeType(mimeType: String): Boolean =
    runCatching {
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        codecList.codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
    }.getOrDefault(false)
