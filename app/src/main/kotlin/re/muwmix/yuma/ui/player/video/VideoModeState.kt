/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

internal enum class VideoPane { LYRICS, QUEUE }

internal enum class VideoSeekSide { BACKWARD, FORWARD }

internal data class VideoSeekFlash(
    val side: VideoSeekSide,
    val token: Long,
)

@Stable
internal class VideoFrame {
    val pane = Animatable(0f)
    var activePane by mutableStateOf(VideoPane.LYRICS)
    var controlsShown by mutableStateOf(true)
    var seekFlash by mutableStateOf<VideoSeekFlash?>(null)
    var showQualitySheet by mutableStateOf(false)

    val isPaneOpen: Boolean
        get() = pane.targetValue > 0.5f

    suspend fun openPane(target: VideoPane) {
        activePane = target
        pane.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
    }

    suspend fun closePane() {
        pane.animateTo(0f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
    }

    suspend fun togglePane(target: VideoPane) {
        if (isPaneOpen && activePane == target) {
            closePane()
        } else {
            openPane(target)
        }
    }

    fun toggleControls() {
        controlsShown = !controlsShown
    }

    fun flashSeek(side: VideoSeekSide) {
        seekFlash = VideoSeekFlash(side = side, token = System.nanoTime())
    }
}

@Composable
internal fun rememberVideoFrame(trackUrl: String): VideoFrame =
    remember(trackUrl) { VideoFrame() }
