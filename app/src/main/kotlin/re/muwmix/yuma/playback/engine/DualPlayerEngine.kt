/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.engine

import androidx.media3.exoplayer.ExoPlayer
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.playback.MusicService

internal fun MusicService.prepareNext(target: CrossfadeTarget): ExoPlayer? {
    val success = playerEngineHolder.controller.prepareNext(target)
    return if (success) transitionDeck?.player as? ExoPlayer else null
}
