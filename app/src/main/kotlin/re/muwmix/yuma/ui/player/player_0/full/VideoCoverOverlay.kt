/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.full

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.player.player_0.LocalCanvasGlassState
import re.muwmix.yuma.ui.player.player_0.LocalCoverMorphState
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.YouTubeVideoSurface
import re.muwmix.yuma.ui.player.video.rememberResolvedTrackVideo
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private const val VIDEO_FADE_MS = 350

@Composable
internal fun VideoCoverOverlay(
    state: PlayerUiState,
    isCoverOverlayVisible: Boolean,
    slideOffset: () -> Float,
    queueFractionProvider: () -> Float,
    lyricsFractionProvider: () -> Float,
    showFullscreenButton: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val resolved = LocalResolvedTrackVideo.current ?: rememberResolvedTrackVideo(state)

    val isCoverSlotVisible by remember(
        state.isImmersiveEnabled,
        isCoverOverlayVisible,
        slideOffset,
        queueFractionProvider,
        lyricsFractionProvider,
    ) {
        derivedStateOf {
            !state.isImmersiveEnabled &&
                !isCoverOverlayVisible &&
                slideOffset() > 0.15f &&
                queueFractionProvider().coerceIn(0f, 1f) < 0.95f &&
                lyricsFractionProvider().coerceIn(0f, 1f) < 0.05f
        }
    }

    val hasLiveBackdrop = state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled
    val keepAliveForLiveBackdrop by remember(
        hasLiveBackdrop,
        state.isImmersiveEnabled,
        slideOffset,
    ) {
        derivedStateOf {
            hasLiveBackdrop &&
                !state.isImmersiveEnabled &&
                slideOffset() > 0.15f
        }
    }

    val omv = resolved.omv
    val streams = resolved.streams
    val activeSession = YouTubeVideoSessions.showing
    val isSameVideo = activeSession != null && activeSession.videoId == omv?.targetVideoId
    val hasFatalFailure = isSameVideo && activeSession.failures > 0
    val hasValidFrame = isSameVideo &&
        activeSession.hasFrame &&
        activeSession.failures == 0
    val shouldPlayVideo = (isCoverSlotVisible || keepAliveForLiveBackdrop) &&
        resolved.hasCandidate &&
        state.isPlaying

    val videoAlpha by animateFloatAsState(
        targetValue = if (hasValidFrame) 1f else 0f,
        animationSpec = tween(durationMillis = VIDEO_FADE_MS),
        label = "VideoCoverFade",
    )

    val shouldMountSurface = (isCoverSlotVisible || keepAliveForLiveBackdrop) &&
        resolved.hasCandidate &&
        !hasFatalFailure

    if (!shouldMountSurface || omv == null || streams == null) return

    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val shape24 = remember { RoundedCornerShape(24.dp) }
    val canvasGlassState = LocalCanvasGlassState.current
    val coverMorphState = LocalCoverMorphState.current
    val isGlassSamplingActive by rememberUpdatedState(
        !state.isImmersiveEnabled && hasValidFrame && isCoverSlotVisible
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelClippedCover(
                        cornerRadiusDp = tokens.cornerRadiusDp,
                        borderColor = Color.Unspecified,
                        borderWidth = 0.dp,
                        tokens = tokens,
                    )
                } else {
                    Modifier.clip(shape24)
                },
            )
            .graphicsLayer {
                alpha = if (isCoverSlotVisible) videoAlpha else 0f
            },
    ) {
        YouTubeVideoSurface(
            videoId = omv.targetVideoId,
            streams = streams,
            positionMap = omv.positionMap,
            lyricsOffsetMs = state.lyricsSyncOffset.toLong(),
            isPlaying = shouldPlayVideo,
            isOverlayVisible = isCoverOverlayVisible,
            slideOffset = slideOffset,
            queueFractionProvider = queueFractionProvider,
            lyricsFractionProvider = lyricsFractionProvider,
            autoCap = autoCap,
            liveBackgroundEnabled = hasLiveBackdrop,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (canvasGlassState != null) {
                        Modifier.glassRoot(
                            state = canvasGlassState,
                            isActive = { isGlassSamplingActive },
                            drawOnScreen = { coverMorphState?.isMorphActive() != true },
                        )
                    } else {
                        Modifier
                    }
                ),
        )

        AnimatedVisibility(
            visible = showFullscreenButton && hasValidFrame && coverMorphState?.isMorphActive() != true,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            Box(
                modifier = Modifier
                    .padding(10.dp)
                    .size(34.dp)
                    .yumaClickable(pressedScale = 0.92f) {
                        YouTubeVideoModeState.enterFullscreen()
                    }
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = colorScheme.surfaceContainerHigh,
                                borderColor = colorScheme.outlineVariant.copy(alpha = tokens.surfaceBorderAlpha),
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(6f),
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.52f))
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fullscreen),
                    contentDescription = stringResource(R.string.video_fullscreen),
                    tint = if (tokens.pixelCornersEnabled) colorScheme.onSurface else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
