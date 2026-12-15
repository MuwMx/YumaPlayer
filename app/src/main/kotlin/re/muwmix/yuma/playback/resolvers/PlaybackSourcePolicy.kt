/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.resolvers

import re.muwmix.yuma.constants.AudioQuality
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.SongCacheQuality

internal data class ResolvedPlaybackSourcePlan(
    val effectiveSource: PlaybackSource,
    val flacQualityOverride: FlacQuality?,
    val ytQualityOverride: AudioQuality?,
)

internal fun shouldBypassFlac(lowData: Boolean, metered: Boolean): Boolean =
    lowData && metered

internal fun effectiveSource(
    source: PlaybackSource,
    shouldBypassFlac: Boolean,
): PlaybackSource = if (shouldBypassFlac) PlaybackSource.YT_MUSIC else source

internal fun resolvePlaybackSourcePlan(
    currentSource: PlaybackSource,
    shouldBypassFlac: Boolean,
    isFlacFullyCached: Boolean,
    maxSongCacheSize: Int,
    lowDataEnabled: Boolean,
    songCacheQuality: SongCacheQuality,
): ResolvedPlaybackSourcePlan {
    val effective =
        if (currentSource == PlaybackSource.YT_MUSIC) {
            PlaybackSource.YT_MUSIC
        } else {
            effectiveSource(
                source = currentSource,
                shouldBypassFlac = shouldBypassFlac && !isFlacFullyCached,
            )
        }
    val isSongCachingActive = maxSongCacheSize != 0 && !lowDataEnabled
    val flacOverride =
        if (isSongCachingActive && effective == PlaybackSource.FLAC) {
            songCacheQuality.toFlacQualityOrNull()
        } else {
            null
        }
    val ytOverride =
        if (isSongCachingActive && effective == PlaybackSource.YT_MUSIC && !shouldBypassFlac) {
            songCacheQuality.toAudioQualityOrNull()
        } else {
            null
        }
    return ResolvedPlaybackSourcePlan(
        effectiveSource = effective,
        flacQualityOverride = flacOverride,
        ytQualityOverride = ytOverride,
    )
}

internal fun updateActualPlaybackSources(
    current: Map<String, PlaybackSource>,
    mediaId: String,
    source: PlaybackSource,
    currentPlayingId: String?,
): Map<String, PlaybackSource> {
    if (mediaId.isBlank()) return current
    val updated = LinkedHashMap<String, PlaybackSource>(current)
    updated.remove(mediaId)
    updated[mediaId] = source
    while (updated.size > 32) {
        val oldest = updated.keys.firstOrNull { it != currentPlayingId } ?: break
        updated.remove(oldest)
    }
    return updated
}
