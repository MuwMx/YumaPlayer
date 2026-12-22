/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.engine

import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.service.resolvePlaybackDataSpec

import android.media.MediaCodecList
import android.net.Uri
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import re.muwmix.yuma.cast.CastMediaExtras
import re.muwmix.yuma.playback.engine.ResolvedUrlRoutingDataSource
import re.muwmix.yuma.playback.engine.SchemeRoutingDataSource
import re.muwmix.yuma.playback.resolvers.formatIdForSource
import re.muwmix.yuma.utils.StreamClientUtils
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
                upstream = OkHttpDataSource.Factory(playerEngineHolder.mediaOkHttpClient),
                chunkBytes = STREAM_CHUNK_BYTES,
            ),
        )
    val extractorMediaFactory =
        DefaultDataSource.Factory(
            applicationContext,
            OkHttpDataSource.Factory(playerEngineHolder.extractorMediaOkHttpClient),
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

internal fun MusicService.createMediaSourceFactory() =
    DefaultMediaSourceFactory(
        createDataSourceFactory(),
        DefaultExtractorsFactory(),
    )

internal fun MusicService.resolveMediaItemForCast(mediaItem: MediaItem): MediaItem {
    val uri = mediaItem.localConfiguration?.uri ?: return mediaItem
    if (uri.shouldBypassYouTubeResolver()) return mediaItem
    val cacheKey = mediaItem.localConfiguration?.customCacheKey ?: mediaItem.mediaId
    val dataSpec =
        DataSpec
            .Builder()
            .setUri(uri)
            .setKey(cacheKey)
            .build()
    val preferMp4 = true
    val resolvedDataSpec =
        resolvePlaybackDataSpec(
            dataSpec = dataSpec,
            allowCacheShortCircuit = false,
            preferMp4 = preferMp4,
        )
    val resolvedUri = resolvedDataSpec.uri
    val mediaId = extractMediaIdFromCacheKey(resolvedDataSpec.key ?: cacheKey)
    val actualSource = actualPlaybackSources.value[mediaId] ?: currentPlaybackSource
    val queryMimeType =
        resolvedUri.getQueryParameter("mime")
            ?.substringBefore(";")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    val resolvedMimeType =
        (if (preferMp4 && queryMimeType != null) {
            queryMimeType
        } else {
            runCatching { database.getFormatById(formatIdForSource(mediaId, actualSource))?.mimeType }
                .getOrNull()
                ?.substringBefore(";")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: queryMimeType
        })
            ?: mediaItem.localConfiguration?.mimeType?.substringBefore(";")?.trim()?.takeIf { it.isNotEmpty() }
            ?: resolvedUri.path
                ?.substringAfterLast('.', "")
                ?.takeIf { it.isNotBlank() }
                ?.lowercase(Locale.US)
                ?.let(MimeTypeMap.getSingleton()::getMimeTypeFromExtension)

    val headers = LinkedHashMap<String, String>()
    headers.putAll(resolvedDataSpec.httpRequestHeaders)
    val host = resolvedUri.host?.lowercase(Locale.US).orEmpty()
    val isYouTubeMediaHost =
        host.endsWith("googlevideo.com") ||
            host.endsWith("googleusercontent.com") ||
            host.endsWith("youtube.com") ||
            host.endsWith("youtube-nocookie.com") ||
            host.endsWith("ytimg.com")
    if (isYouTubeMediaHost) {
        val profile = StreamClientUtils.resolveRequestProfile(resolvedUri.toString())
        headers["User-Agent"] = profile.userAgent
        profile.origin?.let { headers["Origin"] = it }
        profile.referer?.let { headers["Referer"] = it }
    }

    val updatedExtras =
        Bundle(mediaItem.mediaMetadata.extras ?: Bundle()).apply {
            if (headers.isNotEmpty()) {
                val headersBundle = Bundle().apply {
                    headers.forEach { (key, value) -> putString(key, value) }
                }
                putBundle(CastMediaExtras.KEY_REQUEST_HEADERS, headersBundle)
                headers["User-Agent"]?.let { putString(CastMediaExtras.KEY_USER_AGENT, it) }
            }
        }

    return mediaItem
        .buildUpon()
        .setUri(resolvedUri)
        .apply {
            if (resolvedMimeType != null) setMimeType(resolvedMimeType)
        }.setMediaMetadata(
            mediaItem.mediaMetadata
                .buildUpon()
                .setExtras(updatedExtras)
                .build(),
        ).build()
}

internal fun MusicService.isExtractorPlaybackUri(uri: Uri): Boolean {
    val url = uri.toString()
    return playerEngineHolder.extractorPlaybackUrlCache.values.any { it.url == url } ||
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
