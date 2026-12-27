/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.media3.ui.AspectRatioFrameLayout
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.player.ambient.LocalAmbientColors
import re.muwmix.yuma.ui.player.canvas.playback.CanvasPlaybackController
import re.muwmix.yuma.ui.player.canvas.ui.CanvasArtworkPlayer
import re.muwmix.yuma.ui.state.PlayerUiState

internal val LocalCanvasPlaybackController = staticCompositionLocalOf<CanvasPlaybackController?> { null }

@Composable
internal fun PlayerCanvasArtworkHost(
    state: PlayerUiState,
    canvasState: PlayerCanvasState,
    immersiveTransitionAlpha: Float,
    lyricsFractionProvider: () -> Float,
    queueFractionProvider: () -> Float,
    modifier: Modifier = Modifier,
    requireImmersive: Boolean = true,
    onReadyChange: (Boolean) -> Unit = {},
) {
    val sharedController = LocalCanvasPlaybackController.current
    val canvasGlassState = LocalCanvasGlassState.current
    val coverMorphState = LocalCoverMorphState.current
    DisposableEffect(canvasGlassState) {
        onDispose { canvasGlassState?.discard() }
    }
    val ambientColors = LocalAmbientColors.current
    val hasLiveBackdrop = state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled
    val canPlayCanvas by remember(
        state.isPlaying,
        state.isImmersiveEnabled,
        hasLiveBackdrop,
        immersiveTransitionAlpha,
        requireImmersive,
    ) {
        derivedStateOf {
            state.isPlaying &&
                (hasLiveBackdrop ||
                    (lyricsFractionProvider() < 0.05f && queueFractionProvider() <= 0.80f)) &&
                (!requireImmersive || (state.isImmersiveEnabled && (hasLiveBackdrop || immersiveTransitionAlpha > 0.05f)))
        }
    }

    if ((!requireImmersive || state.isImmersiveEnabled) && canvasState.isCanvasEnabled && canvasState.artwork != null) {
        key(state.trackUrl) {
            var isLocalVideoReady by remember { mutableStateOf(false) }
            CanvasArtworkPlayer(
                primaryUrl = canvasState.primaryUrl,
                fallbackUrl = canvasState.fallbackUrl,
                isPlaying = canPlayCanvas,
                modifier = modifier.then(
                    if (canvasGlassState != null) {
                        Modifier.glassRoot(
                            state = canvasGlassState,
                            isActive = {
                                canPlayCanvas && (sharedController?.isVideoReady ?: isLocalVideoReady)
                            },
                            drawOnScreen = { coverMorphState?.isMorphActive() != true },
                        )
                    } else {
                        Modifier
                    }
                ),
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                onReadyChange = { ready ->
                    isLocalVideoReady = ready
                    onReadyChange(ready)
                },
                externalController = sharedController,
                onFrameColors = if (hasLiveBackdrop && state.isPlaying) {
                    ambientColors?.let { it::live }
                } else {
                    null
                },
            )
        }
    }
}
