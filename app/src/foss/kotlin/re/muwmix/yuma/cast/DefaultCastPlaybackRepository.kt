/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.cast

import android.content.Context
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class DefaultCastPlaybackRepository(
    context: Context,
) : CastPlaybackRepository {
    override val screenState: StateFlow<CastScreenState> = MutableStateFlow(CastScreenState.Empty)

    override fun createPlayer(
        context: Context,
        localPlayer: Player,
        mediaItemResolver: CastMediaItemResolver,
    ): Player = localPlayer

    override fun disconnect() = Unit

    override fun setVolume(volume: Float) = Unit
}
