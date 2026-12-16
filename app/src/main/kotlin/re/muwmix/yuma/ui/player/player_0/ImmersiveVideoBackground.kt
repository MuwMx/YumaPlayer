/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import re.muwmix.yuma.constants.VideoResizeMode
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.player.video.YouTubeVideoSurface
import re.muwmix.yuma.ui.player.video.rememberResolvedTrackVideo
import re.muwmix.yuma.ui.state.PlayerUiState

private const val IMMERSIVE_VIDEO_FADE_MS = 350

@Composable
internal fun ImmersiveVideoBackground(
    state: PlayerUiState,
    isOverlayVisible: Boolean,
    expansionFractionProvider: () -> Float,
    lyricsFractionProvider: () -> Float,
    queueFractionProvider: () -> Float,
    immersiveAlphaProvider: () -> Float,
    queueArtworkFadeProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val resolved = rememberResolvedTrackVideo(state)
    val omv = resolved.omv
    val streams = resolved.streams

    val isLayerVisible by remember(
        state.isImmersiveEnabled,
        isOverlayVisible,
        expansionFractionProvider,
        queueFractionProvider,
        lyricsFractionProvider,
    ) {
        derivedStateOf {
            state.isImmersiveEnabled &&
                !isOverlayVisible &&
                expansionFractionProvider() > 0.95f &&
                queueFractionProvider().coerceIn(0f, 1f) < 0.05f &&
                lyricsFractionProvider().coerceIn(0f, 1f) < 0.05f
        }
    }

    val activeSession = YouTubeVideoSessions.showing
    val hasValidFrame = activeSession != null &&
        activeSession.videoId == omv?.targetVideoId &&
        activeSession.hasFrame &&
        activeSession.failures == 0

    val shouldPlayVideo = resolved.isEnabled &&
        omv != null &&
        streams != null &&
        state.isPlaying &&
        isLayerVisible

    val videoAlpha by animateFloatAsState(
        targetValue = if (shouldPlayVideo && hasValidFrame) 1f else 0f,
        animationSpec = tween(durationMillis = IMMERSIVE_VIDEO_FADE_MS),
        label = "ImmersiveVideoFade",
    )

    val shouldMountSurface = isLayerVisible &&
        resolved.isEnabled &&
        omv != null &&
        streams != null &&
        (state.isPlaying || videoAlpha > 0.01f)

    if (!shouldMountSurface) return

    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = (videoAlpha * immersiveAlphaProvider() * queueArtworkFadeProvider()).coerceIn(0f, 1f)
            },
    ) {
        YouTubeVideoSurface(
            videoId = omv.targetVideoId,
            streams = streams,
            positionMap = omv.positionMap,
            lyricsOffsetMs = state.lyricsSyncOffset.toLong(),
            isPlaying = state.isPlaying,
            isOverlayVisible = isOverlayVisible,
            slideOffset = expansionFractionProvider,
            queueFractionProvider = queueFractionProvider,
            lyricsFractionProvider = lyricsFractionProvider,
            autoCap = autoCap,
            resizeMode = VideoResizeMode.FILL,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
