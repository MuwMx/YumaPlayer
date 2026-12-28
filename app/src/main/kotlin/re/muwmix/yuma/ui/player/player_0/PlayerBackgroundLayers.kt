/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.player.ambient.AmbientBackdrop
import re.muwmix.yuma.ui.player.ambient.FollowPicture
import re.muwmix.yuma.ui.player.ambient.LocalAmbientColors
import re.muwmix.yuma.ui.player.ambient.rememberAmbientColors
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.state.PlayerUiState

@Composable
fun PlayerBackgroundLayers(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    canvasState: PlayerCanvasState = rememberPlayerCanvasState(state.trackUrl, state.title, state.artist),
    gradientColor: Color = Color(state.gradientColor),
    expansionFractionProvider: () -> Float = { 1f },
    lyricsFractionProvider: () -> Float = { if (state.isLyricsVisible) 1f else 0f },
    queueFractionProvider: () -> Float = { 0f },
    isVideoActive: Boolean = false,
    onColorsExtracted: (vibrant: Int, darkMuted: Int, gradient: Int) -> Unit = { _, _, _ -> },
    likeBurst: LikeBurstState? = null,
    onAction: (PlayerAction) -> Unit = {},
) {
    val currentState by rememberUpdatedState(state)
    val currentCanvasState by rememberUpdatedState(canvasState)
    val currentExpansionProvider by rememberUpdatedState(expansionFractionProvider)
    val currentLyricsProvider by rememberUpdatedState(lyricsFractionProvider)
    val currentQueueProvider by rememberUpdatedState(queueFractionProvider)
    val currentIsVideoActive by rememberUpdatedState(isVideoActive)

    val sharedCanvasController = LocalCanvasPlaybackController.current
    val hasSharedCanvasController = sharedCanvasController != null
    val isCanvasActive by remember(hasSharedCanvasController) {
        derivedStateOf {
            !currentIsVideoActive &&
                hasSharedCanvasController &&
                currentCanvasState.isCanvasEnabled &&
                currentCanvasState.artwork != null &&
                currentExpansionProvider() > 0.05f
        }
    }
    val isCanvasVideoReady = sharedCanvasController?.isVideoReady == true
    val isLiveMediaReady = (state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled) &&
        ((isCanvasActive && isCanvasVideoReady) || isVideoActive)
    val effectiveLiveBackground = state.isLiveBackgroundEnabled || isLiveMediaReady
    val currentEffectiveLiveBackground by rememberUpdatedState(effectiveLiveBackground)

    val blurOverlayAlphaState = animateFloatAsState(
        targetValue = if (state.isBlurBackgroundEnabled && !effectiveLiveBackground) 1f else 0f,
        animationSpec = tween(500),
        label = "BlurOverlayTransition"
    )

    val isOverlayVisible by remember {
        derivedStateOf {
            currentState.isLyricsVisible || currentLyricsProvider() > 0.5f
        }
    }

    val isLayerOnScreen by remember {
        derivedStateOf { currentExpansionProvider() > 0.005f }
    }

    val needsBlur by remember {
        derivedStateOf {
            !currentEffectiveLiveBackground &&
                (currentState.isBlurBackgroundEnabled || blurOverlayAlphaState.value > 0.005f) &&
                isLayerOnScreen
        }
    }

    val immersiveTransitionAlphaState = animateFloatAsState(
        targetValue = if (state.isImmersiveEnabled && !isOverlayVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "ImmersiveThemeTransition"
    )
    val immersiveTransitionAlphaProvider = remember(immersiveTransitionAlphaState) {
        { immersiveTransitionAlphaState.value }
    }

    val carousel = LocalSongCarousel.current
    val coverMorphState = LocalCoverMorphState.current
    val currentCoverUrl by rememberUpdatedState(state.coverUrl)
    val targetUrl by remember(carousel) {
        derivedStateOf {
            val closestSlot = carousel?.slots?.minByOrNull { abs(carousel.offsetOf(it)) }
            closestSlot?.artworkUri?.trim()?.takeIf(String::isNotBlank)
                ?: currentCoverUrl.trim().takeIf(String::isNotBlank)
        }
    }
    val nextTargetUrl by remember(carousel) {
        derivedStateOf {
            carousel?.slots
                ?.firstOrNull { it.step == carousel.step + 1 }
                ?.artworkUri
                ?.trim()
                ?.takeIf(String::isNotBlank)
        }
    }
    val prevTargetUrl by remember(carousel) {
        derivedStateOf {
            carousel?.slots
                ?.firstOrNull { it.step == carousel.step - 1 }
                ?.artworkUri
                ?.trim()
                ?.takeIf(String::isNotBlank)
        }
    }

    key(state.trackUrl) {
        PlayerPaletteExtractor(
            targetUrl = targetUrl,
            trackUrl = state.trackUrl,
            nextUrl = nextTargetUrl,
            prevUrl = prevTargetUrl,
            onColorsExtracted = onColorsExtracted
        )
    }

    val animatedBgColorState: State<Color> = animateColorAsState(
        targetValue = gradientColor,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "VibrantGradientColor"
    )

    val glowTransitionState = animateFloatAsState(
        targetValue = if (state.isAlbumCoverGlowEnabled) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "GlowInvertedBackgroundTransition"
    )
    val hasGlowScrim by remember {
        derivedStateOf { glowTransitionState.value > 0.01f }
    }

    val ambientColors = LocalAmbientColors.current ?: rememberAmbientColors()
    FollowPicture(colors = ambientColors, url = targetUrl.takeIf { effectiveLiveBackground })

    var backgroundRootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val canvasGlassState = LocalCanvasGlassState.current
    val glassConfig = LocalGlassConfig.current
    val isFullScreenCanvasBackdrop = state.isImmersiveEnabled || coverMorphState != null
    val isCanvasBlurMode = state.isBlurBackgroundEnabled &&
            !glassConfig.disableBlur &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            canvasGlassState != null
    val isVideoOrCanvasWanted = (isCanvasActive || isVideoActive) && isFullScreenCanvasBackdrop
    val isVideoOrCanvasReady = isCanvasVideoReady || isVideoActive

    val canvasMirrorVideoAlphaState = animateFloatAsState(
        targetValue = if (isCanvasBlurMode && isVideoOrCanvasWanted && isVideoOrCanvasReady) 1f else 0f,
        animationSpec = tween(durationMillis = 650),
        label = "CanvasLiveBlurAlpha",
    )
    val currentIsCanvasBlurMode by rememberUpdatedState(isCanvasBlurMode)
    val currentCanvasGlassState by rememberUpdatedState(canvasGlassState)
    val mirrorOverlayFraction: () -> Float = remember {
        {
            val queueFadeFraction = ((currentQueueProvider() - 0.85f) / 0.10f).coerceIn(0f, 1f)
            maxOf(currentLyricsProvider(), queueFadeFraction)
        }
    }
    val effectiveCanvasMirrorAlpha: () -> Float = remember {
        {
            val glass = currentCanvasGlassState
            if (!currentIsCanvasBlurMode || glass == null || !glass.hasContent) {
                0f
            } else {
                val sheetFade = canvasSheetFade(currentExpansionProvider())
                val overlayFade = (1f - mirrorOverlayFraction()).coerceIn(0f, 1f)
                (canvasMirrorVideoAlphaState.value * sheetFade * overlayFade).coerceIn(0f, 1f)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF080808))
            .onGloballyPositioned { backgroundRootCoordinates = it }
    ) {
        if (!effectiveLiveBackground) {
            PlayerGradientBackdrop(
                carousel = carousel,
                colorProvider = { animatedBgColorState.value },
                glowTransition = glowTransitionState.value
            )
        }

        if (effectiveLiveBackground) {
            AmbientBackdrop(
                colors = ambientColors,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - effectiveCanvasMirrorAlpha()).coerceIn(0f, 1f)
                    },
                running = isLayerOnScreen,
                speedMultiplier = if (isLiveMediaReady) 2.2f else 1f,
            )
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - effectiveCanvasMirrorAlpha()).coerceIn(0f, 1f)
                    }
                    .background(Color.Black.copy(alpha = 0.30f))
            )
            if (hasGlowScrim) {
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val glowScrim = Brush.verticalGradient(
                                0.0f to Color(0xFF080808).copy(alpha = 0.85f),
                                0.45f to Color(0xFF080808).copy(alpha = 0.65f),
                                0.85f to Color.Transparent,
                                startY = 0f,
                                endY = size.height,
                            )
                            onDrawBehind {
                                val currentGlow = glowTransitionState.value
                                if (currentGlow > 0.01f) {
                                    drawRect(brush = glowScrim, alpha = currentGlow)
                                }
                            }
                        }
                )
            }
        }

        LaunchedEffect(
            state.isBlurBackgroundEnabled,
            state.isLiveBackgroundEnabled,
            state.isPlaying,
            isCanvasActive,
            isCanvasVideoReady,
            isVideoActive,
            isLayerOnScreen,
        ) {
            if (!(state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled) ||
                !state.isPlaying ||
                !isLayerOnScreen ||
                ((!isCanvasActive || !isCanvasVideoReady) && !isVideoActive)
            ) {
                ambientColors.endLive()
            }
        }

        if (!isLayerOnScreen) {
            return@Box
        }

        val isBlurBackdropVisible by remember {
            derivedStateOf { (1f - effectiveCanvasMirrorAlpha()) > 0.005f }
        }

        if (!effectiveLiveBackground && isBlurBackdropVisible) {
            PlayerBlurBackdrop(
                carousel = carousel,
                targetUrl = targetUrl,
                needsBlur = needsBlur,
                blurOverlayAlphaProvider = remember(blurOverlayAlphaState) {
                    { blurOverlayAlphaState.value }
                },
                modifier = Modifier.graphicsLayer {
                    alpha = (1f - effectiveCanvasMirrorAlpha()).coerceIn(0f, 1f)
                },
            )
        }

        if (isCanvasBlurMode) {
            CanvasLiveBlurLayer(
                canvasGlassState = canvasGlassState,
                wanted = isVideoOrCanvasWanted,
                isVideoReady = isVideoOrCanvasReady,
                expansionFractionProvider = expansionFractionProvider,
                overlayFractionProvider = mirrorOverlayFraction,
                upright = state.isImmersiveEnabled,
                coverRectProvider = { coverMorphState?.immersiveRect() },
                magnifyProvider = { 1f },
                videoAlphaProvider = remember(canvasMirrorVideoAlphaState) {
                    { canvasMirrorVideoAlphaState.value }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (needsBlur || isCanvasBlurMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = maxOf(blurOverlayAlphaState.value, effectiveCanvasMirrorAlpha()).coerceIn(0f, 1f)
                    }
                    .background(Color.Black.copy(alpha = 0.35f)),
            )
        }

        val queueArtworkFade by remember {
            derivedStateOf {
                (1f - (currentQueueProvider() - 0.45f) / (0.85f - 0.45f)).coerceIn(0f, 1f)
            }
        }
        val combinedFadeProvider = remember(immersiveTransitionAlphaProvider, queueArtworkFade) {
            { immersiveTransitionAlphaProvider() * queueArtworkFade }
        }

        if (carousel != null && carousel.slots.isNotEmpty()) {
            PlayerImmersiveCoverCarousel(
                carousel = carousel,
                state = state,
                canvasState = canvasState,
                immersiveTransitionAlphaProvider = immersiveTransitionAlphaProvider,
                queueArtworkFade = queueArtworkFade,
                isCanvasActive = isCanvasActive,
                expansionFractionProvider = expansionFractionProvider,
                lyricsFractionProvider = lyricsFractionProvider,
                queueFractionProvider = queueFractionProvider,
                backgroundRootCoordinates = backgroundRootCoordinates,
                modifier = Modifier.align(Alignment.TopCenter),
                likeBurst = likeBurst,
                onAction = onAction
            )
        } else if (state.isImmersiveEnabled && LocalResolvedTrackVideo.current?.hasCandidate == true) {
            ImmersiveVideoLayer(
                state = state,
                isOverlayVisible = isOverlayVisible,
                expansionFractionProvider = expansionFractionProvider,
                lyricsFractionProvider = lyricsFractionProvider,
                queueFractionProvider = queueFractionProvider,
                immersiveAlphaProvider = immersiveTransitionAlphaProvider,
                queueArtworkFadeProvider = { queueArtworkFade },
            )
        } else {
            val painters = rememberPlayerBackgroundPainters(
                targetUrl = targetUrl,
                needsBlur = needsBlur
            )
            var isCanvasReady by remember(state.trackUrl) { mutableStateOf(false) }

            val painter = painters.currentClearPainter
            if (painter != null && !(isCanvasActive && isCanvasReady)) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.75f)
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            val hideForMorph = currentState.isImmersiveEnabled && (coverMorphState?.isMorphActive() == true)
                            alpha = if (hideForMorph) 0f else 1f
                        }
                        .artworkBottomFade(combinedFadeProvider),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter
                )
            }

            if (isCanvasActive) {
                PlayerCanvasArtworkHost(
                    state = state,
                    canvasState = canvasState,
                    immersiveTransitionAlphaProvider = combinedFadeProvider,
                    lyricsFractionProvider = lyricsFractionProvider,
                    queueFractionProvider = queueFractionProvider,
                    onReadyChange = { isCanvasReady = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.75f)
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                            val f = currentExpansionProvider().coerceIn(0f, 1f)
                            alpha = liveMediaMorphFade(f)
                        }
                        .artworkBottomFade(combinedFadeProvider)
                )
            }
        }

        if (state.isImmersiveEnabled) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = immersiveTransitionAlphaState.value * queueArtworkFade
                    }
                    .drawWithCache {
                        val topHeightPx = 116.dp.toPx().coerceAtMost(size.height)
                        val bottomHeightPx = 240.dp.toPx().coerceAtMost(size.height)
                        val bottomStartY = (size.height - bottomHeightPx).coerceAtLeast(0f)
                        val topScrim = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.42f),
                            1f to Color.Transparent,
                            startY = 0f,
                            endY = topHeightPx,
                        )
                        val bottomScrim = Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.55f),
                            startY = bottomStartY,
                            endY = size.height,
                        )
                        onDrawBehind {
                            drawRect(
                                brush = topScrim,
                                size = Size(size.width, topHeightPx),
                            )
                            drawRect(
                                brush = bottomScrim,
                                topLeft = Offset(0f, bottomStartY),
                                size = Size(size.width, bottomHeightPx),
                            )
                        }
                    }
            )
        }
    }
}
