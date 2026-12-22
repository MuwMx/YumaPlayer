/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.resolvers

import re.muwmix.yuma.playback.engine.*

import androidx.core.net.toUri
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import re.muwmix.yuma.constants.AudioNormalizationKey
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackConstants
import re.muwmix.yuma.playback.audio.calculateAudioNormalizationFactor
import re.muwmix.yuma.playback.history.remotePlaybackTrackingUrl
import re.muwmix.yuma.playback.engine.ytStreamCacheKey
import re.muwmix.yuma.utils.AuthScopedCacheValue
import re.muwmix.yuma.utils.StreamUrlCache
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.resolver.PinnedStreamFormat
import timber.log.Timber

internal fun formatIdForSource(mediaId: String, source: PlaybackSource): String =
    "${mediaId}_${source.name}"

internal fun isFlacFormat(format: FormatEntity): Boolean =
    format.mimeType.contains("flac", ignoreCase = true) ||
        format.codecs.contains("flac", ignoreCase = true) ||
        format.codecs.contains("alac", ignoreCase = true) ||
        format.itag == 0

internal fun FormatEntity.matchesSource(source: PlaybackSource): Boolean =
    when (source) {
        PlaybackSource.FLAC -> isFlacFormat(this)
        PlaybackSource.YT_MUSIC -> !isFlacFormat(this)
    }

internal fun MusicDatabase.formatForSource(
    mediaId: String?,
    source: PlaybackSource,
): Flow<FormatEntity?> {
    if (mediaId == null) return flowOf(null)
    if (mediaId.isLocalMediaId()) return format(mediaId)

    val scopedId = formatIdForSource(mediaId, source)
    return format(scopedId).flatMapLatest { scoped ->
        if (scoped != null) {
            flowOf(scoped)
        } else {
            format(mediaId).map { legacy ->
                legacy?.takeIf { it.matchesSource(source) }
            }
        }
    }
}

internal suspend fun MusicDatabase.getFormatForSource(
    mediaId: String,
    source: PlaybackSource,
): FormatEntity? {
    if (mediaId.isLocalMediaId()) return format(mediaId).firstOrNull()
    val scopedId = formatIdForSource(mediaId, source)
    val scoped = format(scopedId).firstOrNull()
    if (scoped != null) return scoped
    val legacy = format(mediaId).firstOrNull()
    return legacy?.takeIf { it.matchesSource(source) }
}

internal suspend fun MusicDatabase.getFormatsForSources(
    mediaIds: Collection<String>,
    batchSize: Int = 500,
): Map<Pair<String, PlaybackSource>, FormatEntity> {
    if (mediaIds.isEmpty()) return emptyMap()
    val distinctIds = mediaIds.distinct()
    val formatIds =
        distinctIds
            .flatMap { mediaId ->
                listOf(
                    formatIdForSource(mediaId, PlaybackSource.YT_MUSIC),
                    formatIdForSource(mediaId, PlaybackSource.FLAC),
                    mediaId,
                )
            }.distinct()
    val formatsById =
        formatIds
            .chunked(batchSize)
            .flatMap { batch -> getFormatsByIds(batch) }
            .associateBy { it.id }
    val result = mutableMapOf<Pair<String, PlaybackSource>, FormatEntity>()
    distinctIds.forEach { mediaId ->
        val isLocal = mediaId.isLocalMediaId()
        PlaybackSource.entries.forEach { source ->
            val format =
                if (isLocal) {
                    formatsById[mediaId]
                } else {
                    formatsById[formatIdForSource(mediaId, source)]
                        ?: formatsById[mediaId]?.takeIf { it.matchesSource(source) }
                }
            if (format != null) {
                result[mediaId to source] = format
            }
        }
    }
    return result
}

internal fun MusicService.pinnedStreamFormat(videoId: String): PinnedStreamFormat? {
    val hasCachedBytes =
        listOf(ytStreamCacheKey(videoId), legacyDataKey(videoId, PlaybackSource.YT_MUSIC)).any { key ->
            downloadCache.getCachedSpans(key).isNotEmpty() || playerCache.getCachedSpans(key).isNotEmpty()
        }
    if (!hasCachedBytes) return null
    val format = database.getFormatById(formatIdForSource(videoId, PlaybackSource.YT_MUSIC)) ?: return null
    if (!format.matchesSource(PlaybackSource.YT_MUSIC)) return null
    return PinnedStreamFormat(itag = format.itag, contentLength = format.contentLength)
}

internal fun MusicService.persistPlaybackFormat(
    dataSpec: DataSpec,
    mediaId: String,
    networkCacheKey: String,
    knownContentLength: Long?,
    playbackData: YTPlayerUtils.PlaybackData,
): DataSpec {
    playbackData.playbackTracking
        ?.remotePlaybackTrackingUrl()
        ?.let { playerEngineHolder.remotePlaybackTrackingUrlCache[mediaId] = it }
    val format = playbackData.format
    val loudnessDb = playbackData.audioConfig?.loudnessDb
    val perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb
    val resolvedContentLength = format.contentLength ?: knownContentLength ?: 0L
    val resolvedCodecs =
        format.mimeType
            .substringAfter("codecs=", "")
            .removeSurrounding("\"")
            .substringBefore("\"")
    resolvedContentLength.takeIf { it > 0L }?.let {
        playerEngineHolder.contentLengthCache[ytStreamCacheKey(mediaId)] = it
    }

    Timber
        .tag(
            "AudioNormalization",
        ).d("Storing format for $mediaId with loudnessDb: $loudnessDb, perceptualLoudnessDb: $perceptualLoudnessDb")
    if (loudnessDb == null && perceptualLoudnessDb == null) {
        Timber.tag("AudioNormalization").w("No loudness data available from YouTube for video: $mediaId")
    }

    val formatEntity =
        FormatEntity(
            id = formatIdForSource(mediaId, PlaybackSource.YT_MUSIC),
            itag = format.itag,
            mimeType = format.mimeType.split(";")[0],
            codecs = resolvedCodecs,
            bitrate = format.bitrate,
            sampleRate = format.audioSampleRate,
            contentLength = resolvedContentLength,
            loudnessDb = loudnessDb,
            perceptualLoudnessDb = perceptualLoudnessDb,
            playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
        )
    val resolvedNormalizationFactor = calculateAudioNormalizationFactor(formatEntity, normalizeAudio = true)
    audioPolicyHolder.audioNormalizationFactorCache[mediaId] = resolvedNormalizationFactor
    scope.launch {
        if (currentMediaMetadata.value?.id == mediaId &&
            dataStore.get(AudioNormalizationKey, true)
        ) {
            normalizeFactor.value = resolvedNormalizationFactor
        }
    }

    database.query {
        upsert(
            formatEntity,
        )
    }
    scope.launch(Dispatchers.IO) { recoverSong(mediaId, playbackData) }

    val streamUrl = playbackData.streamUrl

    StreamUrlCache.putCachedStreamUrl(
        mediaId = mediaId,
        url = streamUrl,
        itag = format.itag,
        expiresInSeconds = playbackData.streamExpiresInSeconds,
        authFingerprint = playbackData.authFingerprint,
    )
    val targetDataKey = resolveTargetDataKey(mediaId, PlaybackSource.YT_MUSIC)
    val specWithKey = if (dataSpec.key != targetDataKey) dataSpec.buildUpon().setKey(targetDataKey).build() else dataSpec
    val resolvedDataSpec = specWithKey.withUri(streamUrl.toUri())
    val length =
        resolveStreamChunkLength(
            requestedLength = dataSpec.length,
            position = dataSpec.position,
            knownContentLength = knownContentLength ?: format.contentLength,
            chunkLength = PlaybackConstants.CHUNK_LENGTH,
            mimeType = format.mimeType,
        )
    return length?.let { nonNullLength ->
        resolvedDataSpec.subrange(0L, nonNullLength)
    } ?: resolvedDataSpec
}
