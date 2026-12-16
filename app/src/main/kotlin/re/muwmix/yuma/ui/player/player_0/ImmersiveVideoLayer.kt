// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.player.player_0

import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import re.muwmix.yuma.constants.VideoResizeMode
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.glass.DownscaledBlur
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.component.glass.drawGlassNode
import re.muwmix.yuma.ui.component.glass.glassNodeHasContent
import re.muwmix.yuma.ui.component.glass.glassNodeHeight
import re.muwmix.yuma.ui.component.glass.glassNodeWidth
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.YouTubeVideoSurface
import re.muwmix.yuma.ui.player.video.rememberResolvedTrackVideo
import re.muwmix.yuma.ui.state.PlayerUiState

private const val IMMERSIVE_VIDEO_FADE_MS = 350
private const val MIRROR_BLUR_RADIUS_PX = 90f

@Composable
internal fun ImmersiveVideoLayer(
    state: PlayerUiState,
    isOverlayVisible: Boolean,
    expansionFractionProvider: () -> Float,
    lyricsFractionProvider: () -> Float,
    queueFractionProvider: () -> Float,
    immersiveAlphaProvider: () -> Float,
    queueArtworkFadeProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val resolved = LocalResolvedTrackVideo.current ?: rememberResolvedTrackVideo(state)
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
    val isSameVideo = activeSession != null && activeSession.videoId == omv?.targetVideoId
    val hasFatalFailure = isSameVideo && activeSession.failures > 0
    val hasValidFrame = isSameVideo &&
        activeSession.hasFrame &&
        activeSession.failures == 0

    val videoAlpha by animateFloatAsState(
        targetValue = if (hasValidFrame) 1f else 0f,
        animationSpec = tween(durationMillis = IMMERSIVE_VIDEO_FADE_MS),
        label = "ImmersiveVideoFade",
    )

    val shouldMountSurface = isLayerVisible &&
        resolved.hasCandidate &&
        !hasFatalFailure

    if (!shouldMountSurface || omv == null || streams == null) return

    val rawAspect = if (isSameVideo && activeSession.aspect > 0f) {
        activeSession.aspect.coerceIn(0.5f, 2.4f)
    } else {
        16f / 9f
    }
    val videoAspect by animateFloatAsState(
        targetValue = rawAspect,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "ImmersiveVideoAspect",
    )

    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    val canvasGlassState = LocalCanvasGlassState.current
    val glassConfig = LocalGlassConfig.current
    val isGlassActive by rememberUpdatedState(state.isImmersiveEnabled && hasValidFrame)
    var videoHeightPx by remember { mutableFloatStateOf(0f) }

    val mirrorMask = remember {
        Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.72f),
            0.35f to Color.Black.copy(alpha = 0.42f),
            0.75f to Color.Black.copy(alpha = 0.14f),
            1.0f to Color.Transparent,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = (videoAlpha * immersiveAlphaProvider() * queueArtworkFadeProvider()).coerceIn(0f, 1f)
            },
    ) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !glassConfig.disableBlur &&
            canvasGlassState != null &&
            hasValidFrame
        ) {
            DownscaledBlur(
                radius = { MIRROR_BLUR_RADIUS_PX },
                tileMode = Shader.TileMode.CLAMP,
                mask = mirrorMask,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .aspectRatio(videoAspect)
                    .graphicsLayer {
                        translationY = (videoHeightPx - 2f).coerceAtLeast(0f)
                    },
            ) { fullSize ->
                val node = canvasGlassState.renderNode
                if (node == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@DownscaledBlur
                if (!glassNodeHasContent(node)) return@DownscaledBlur
                val nodeWidth = glassNodeWidth(node).toFloat()
                val nodeHeight = glassNodeHeight(node).toFloat()
                if (nodeWidth <= 0f || nodeHeight <= 0f) return@DownscaledBlur

                withTransform({
                    scale(
                        scaleX = 1.04f,
                        scaleY = -1.04f,
                        pivot = Offset(fullSize.width / 2f, fullSize.height / 2f),
                    )
                    scale(
                        scaleX = fullSize.width / nodeWidth,
                        scaleY = fullSize.height / nodeHeight,
                        pivot = Offset.Zero,
                    )
                }) {
                    drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) }
                }
            }
        }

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
            resizeMode = VideoResizeMode.FIT,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .aspectRatio(videoAspect)
                .onSizeChanged { videoHeightPx = it.height.toFloat() }
                .then(
                    if (canvasGlassState != null) {
                        Modifier.glassRoot(
                            state = canvasGlassState,
                            isActive = { isGlassActive },
                        )
                    } else {
                        Modifier
                    }
                )
                .artworkBottomFade(1f),
        )
    }
}
