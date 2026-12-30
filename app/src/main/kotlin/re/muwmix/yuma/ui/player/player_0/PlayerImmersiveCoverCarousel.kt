/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.YouTubeVideoSurface
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.yumaClickable

internal const val CoverParallax = 0.3f

@Composable
internal fun PlayerImmersiveCoverCarousel(
    carousel: SongCarousel,
    state: PlayerUiState,
    canvasState: PlayerCanvasState,
    immersiveTransitionAlphaProvider: () -> Float,
    queueArtworkFade: Float,
    isCanvasActive: Boolean,
    expansionFractionProvider: () -> Float = { 1f },
    lyricsFractionProvider: () -> Float,
    queueFractionProvider: () -> Float,
    modifier: Modifier = Modifier,
    backgroundRootCoordinates: LayoutCoordinates? = null,
    likeBurst: LikeBurstState? = null,
    onAction: (PlayerAction) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coverMorphState = LocalCoverMorphState.current
    val resolvedVideo = LocalResolvedTrackVideo.current
    val canvasGlassState = LocalCanvasGlassState.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    val placeholder = painterResource(id = state.placeholderResId)

    val configuration = LocalConfiguration.current
    val fallbackScreenWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    var isCanvasReady by remember(state.trackUrl) { mutableStateOf(false) }
    var artworkWidthPx by remember { mutableFloatStateOf(0f) }
    val measuredWidthPx = artworkWidthPx.roundToInt()
    val (targetWidthPx, targetHeightPx) = remember(measuredWidthPx, fallbackScreenWidthPx) {
        computeCoverTargetSize(
            widthPx = measuredWidthPx,
            fallbackScreenWidthPx = fallbackScreenWidthPx,
            aspectRatio = ImmersiveCoverAspectRatio,
        )
    }

    PrefetchAlbumNeighbors(
        carousel = carousel,
        widthPx = measuredWidthPx,
        aspectRatio = ImmersiveCoverAspectRatio,
    )

    val currentIsLyricsVisible by rememberUpdatedState(state.isLyricsVisible)
    val currentIsImmersiveEnabled by rememberUpdatedState(state.isImmersiveEnabled)
    val isOverlayVisible by remember(lyricsFractionProvider) {
        derivedStateOf { currentIsLyricsVisible || lyricsFractionProvider() > 0.5f }
    }
    val isImmersiveSwipeEnabled by remember(lyricsFractionProvider, queueFractionProvider) {
        derivedStateOf {
            currentIsImmersiveEnabled &&
                !currentIsLyricsVisible &&
                lyricsFractionProvider() < 0.05f &&
                queueFractionProvider() < 0.05f
        }
    }
    val combinedArtworkFadeProvider = remember(immersiveTransitionAlphaProvider, queueArtworkFade) {
        { immersiveTransitionAlphaProvider() * queueArtworkFade }
    }

    val omv = resolvedVideo?.omv
    val streams = resolvedVideo?.streams
    val activeVideoSession = YouTubeVideoSessions.showing
    val isSameVideo = activeVideoSession != null && omv != null && activeVideoSession.videoId == omv.targetVideoId
    val hasFatalVideoFailure = isSameVideo && activeVideoSession.failures > 0
    val hasValidVideoFrame = isSameVideo && activeVideoSession.hasFrame && activeVideoSession.failures == 0
    val isCurrentVideoActive = state.isImmersiveEnabled &&
        resolvedVideo != null &&
        resolvedVideo.hasCandidate &&
        !hasFatalVideoFailure &&
        omv != null &&
        streams != null

    var showVideoFullscreen by remember(state.trackUrl) { mutableStateOf(false) }
    LaunchedEffect(showVideoFullscreen, isCurrentVideoActive) {
        if (!isCurrentVideoActive) {
            showVideoFullscreen = false
        } else if (showVideoFullscreen) {
            delay(3000L)
            showVideoFullscreen = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
            .onSizeChanged { artworkWidthPx = it.width.toFloat() }
    ) {
        for (slot in carousel.slots) {
            key(slot.uid) {
                val slotUrl = slot.artworkUri?.trim()?.takeIf(String::isNotBlank)
                var holdOverUrl by remember { mutableStateOf(slotUrl) }
                LaunchedEffect(slotUrl) {
                    if (slotUrl != null) {
                        holdOverUrl = slotUrl
                    }
                }
                val slotRequest = remember(slotUrl, holdOverUrl, targetWidthPx, targetHeightPx) {
                    buildCoverImageRequest(
                        context = context,
                        url = slotUrl,
                        targetWidthPx = targetWidthPx,
                        targetHeightPx = targetHeightPx,
                        holdOverUrl = holdOverUrl,
                    )
                }
                val slotPainter = rememberAsyncImagePainter(model = slotRequest)
                val slotPainterState by slotPainter.state.collectAsState()
                val isPlaceholderFallback =
                    slotUrl == null || slotPainterState is AsyncImagePainter.State.Error
                val isCurrent = slot.step == carousel.step
                val isVideoActive = isCurrent && isCurrentVideoActive
                val isVideoReady = isVideoActive && hasValidVideoFrame
                val videoAlphaState = animateFloatAsState(
                    targetValue = if (isVideoReady) 1f else 0f,
                    animationSpec = tween(durationMillis = 350),
                    label = "CarouselVideoFade",
                )
                val isVideoFullyVisible by remember(isVideoReady) {
                    derivedStateOf { isVideoReady && videoAlphaState.value >= 0.999f }
                }
                val hideCoverBehindLiveMedia = isCurrent && (
                    (isCanvasActive && isCanvasReady) || isVideoFullyVisible
                )

                val showCover = !hideCoverBehindLiveMedia
                val videoOmv = if (isVideoActive) omv else null
                val videoStreams = if (isVideoActive) streams else null
                val showVideo = videoOmv != null && videoStreams != null
                if (showCover || showVideo) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val o = carousel.offsetOf(slot)
                                alpha = if (abs(o) >= 1f) 0f else combinedArtworkFadeProvider()
                                translationX = o * size.width
                                clip = true
                            }
                            .artworkBottomFade(combinedArtworkFadeProvider)
                    ) {
                        if (showCover) {
                            if (isPlaceholderFallback) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val o = carousel.offsetOf(slot)
                                            val hideForMorph = isCurrent && state.isImmersiveEnabled && (coverMorphState?.isMorphActive() == true)
                                            alpha = if (hideForMorph) 0f else 1f
                                            translationX = -o * size.width * CoverParallax
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        painter = placeholder,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(0.5f),
                                        contentScale = ContentScale.Fit,
                                    )
                                }
                            } else {
                                Image(
                                    painter = slotPainter,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val o = carousel.offsetOf(slot)
                                            val hideForMorph = isCurrent && state.isImmersiveEnabled && (coverMorphState?.isMorphActive() == true)
                                            alpha = if (hideForMorph) 0f else 1f
                                            translationX = -o * size.width * CoverParallax
                                        },
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter
                                )
                            }
                        }
                        if (showVideo) {
                            YouTubeVideoSurface(
                                videoId = videoOmv.targetVideoId,
                                streams = videoStreams,
                                positionMap = videoOmv.positionMap,
                                lyricsOffsetMs = state.lyricsSyncOffset.toLong(),
                                isPlaying = state.isPlaying,
                                isOverlayVisible = isOverlayVisible,
                                slideOffset = expansionFractionProvider,
                                queueFractionProvider = queueFractionProvider,
                                lyricsFractionProvider = lyricsFractionProvider,
                                autoCap = autoCap,
                                liveBackgroundEnabled = state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = videoAlphaState.value
                                    }
                                    .then(
                                        if (canvasGlassState != null) {
                                            Modifier.glassRoot(
                                                state = canvasGlassState,
                                                isActive = { isCurrent && state.isImmersiveEnabled && hasValidVideoFrame },
                                                drawOnScreen = { coverMorphState?.isMorphActive() != true },
                                            )
                                        } else {
                                            Modifier
                                        }
                                    ),
                            )
                        }
                    }
                }
            }
        }

        if (isCanvasActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val o = carousel.playingOffset
                        alpha = if (abs(o) >= 1f) 0f else (1f - abs(o)).coerceIn(0f, 1f)
                        translationX = o * size.width
                        clip = true
                    }
                    .artworkBottomFade(combinedArtworkFadeProvider)
            ) {
                PlayerCanvasArtworkHost(
                    state = state,
                    canvasState = canvasState,
                    immersiveTransitionAlphaProvider = combinedArtworkFadeProvider,
                    lyricsFractionProvider = lyricsFractionProvider,
                    queueFractionProvider = queueFractionProvider,
                    onReadyChange = { isCanvasReady = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val o = carousel.playingOffset
                            translationX = -o * size.width * CoverParallax
                        }
                )
            }
        }

        var rootBounds by remember { mutableStateOf(Rect.Zero) }
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .carouselDragGesture(
                    carousel = carousel,
                    enabled = isImmersiveSwipeEnabled,
                    spacingPxProvider = {
                        artworkWidthPx.takeIf { it > 0f }
                            ?: with(density) { 360.dp.toPx() }
                    },
                    flingThresholdPx = with(density) { 400.dp.toPx() },
                    onNext = { carousel.swipeSkip?.invoke(true) },
                    onPrevious = { carousel.swipeSkip?.invoke(false) },
                )
                .then(
                    if (isImmersiveSwipeEnabled && (likeBurst != null || isCurrentVideoActive)) {
                        Modifier
                            .onGloballyPositioned { rootBounds = it.boundsInRoot() }
                            .pointerInput(likeBurst, isCurrentVideoActive) {
                                detectTapGestures(
                                    onTap = if (isCurrentVideoActive) {
                                        { showVideoFullscreen = !showVideoFullscreen }
                                    } else {
                                        null
                                    },
                                    onDoubleTap = if (likeBurst != null) {
                                        { pos ->
                                            likeBurst.likeFromDoubleTap(rootBounds.topLeft + pos, state.isLiked) {
                                                onAction(PlayerAction.Like)
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                    } else Modifier
                )
        )

        AnimatedVisibility(
            visible = showVideoFullscreen && isCurrentVideoActive && hasValidVideoFrame && isImmersiveSwipeEnabled,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .yumaClickable(pressedScale = 0.92f) {
                        showVideoFullscreen = false
                        YouTubeVideoModeState.enterFullscreen()
                    }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_fullscreen),
                    contentDescription = stringResource(R.string.video_fullscreen),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
