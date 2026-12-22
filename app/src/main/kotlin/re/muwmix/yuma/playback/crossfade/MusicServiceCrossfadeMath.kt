/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.crossfade

import re.muwmix.yuma.playback.MusicService

import androidx.media3.common.MediaItem
import re.muwmix.yuma.extensions.metadata

@Deprecated("Use re.muwmix.yuma.audiodsp.effectiveCrossfadeDuration directly")
internal fun MusicService.effectiveCrossfadeDuration(duration: Long): Long? =
    re.muwmix.yuma.audiodsp.effectiveCrossfadeDuration(duration, crossfadeState.crossfadeDurationMs)

@Deprecated("Use re.muwmix.yuma.audiodsp.isGaplessAlbumTransition directly")
internal fun MusicService.isGaplessAlbumTransition(
    currentItem: MediaItem,
    targetItem: MediaItem,
): Boolean {
    val currentAlbum =
        currentItem.metadata
            ?.album
            ?.id
            ?.takeIf { it.isNotBlank() }
            ?: currentItem.metadata
                ?.album
                ?.title
                ?.takeIf { it.isNotBlank() }
            ?: currentItem.mediaMetadata.albumTitle
                ?.toString()
                ?.takeIf { it.isNotBlank() }
    val targetAlbum =
        targetItem.metadata
            ?.album
            ?.id
            ?.takeIf { it.isNotBlank() }
            ?: targetItem.metadata
                ?.album
                ?.title
                ?.takeIf { it.isNotBlank() }
            ?: targetItem.mediaMetadata.albumTitle
                ?.toString()
                ?.takeIf { it.isNotBlank() }
    return re.muwmix.yuma.audiodsp.isGaplessAlbumTransition(currentAlbum, targetAlbum)
}

@Deprecated("Use re.muwmix.yuma.audiodsp.requiredStartBufferMs directly")
internal fun MusicService.requiredCrossfadeStartBufferMs(durationMs: Long): Long =
    re.muwmix.yuma.audiodsp.requiredStartBufferMs(crossfadeState.crossfadeDurationMs)
