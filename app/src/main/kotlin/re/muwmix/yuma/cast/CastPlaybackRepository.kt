/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.cast

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.StateFlow

fun interface CastMediaItemResolver {
    fun resolveForCast(mediaItem: MediaItem): MediaItem
}

object CastMediaExtras {
    const val KEY_REQUEST_HEADERS = "re.muwmix.yuma.cast.REQUEST_HEADERS"
    const val KEY_USER_AGENT = "re.muwmix.yuma.cast.USER_AGENT"
}

interface CastPlaybackRepository {
    val screenState: StateFlow<CastScreenState>

    fun createPlayer(
        context: Context,
        localPlayer: ExoPlayer,
        mediaItemResolver: CastMediaItemResolver,
    ): Player

    fun disconnect()

    fun setVolume(volume: Float)
}
