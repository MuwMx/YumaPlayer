/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import kotlin.math.abs
import re.muwmix.yuma.constants.VideoResizeMode
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.component.glass.glassRoot
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.YouTubeVideoSurface
import re.muwmix.yuma.ui.state.PlayerUiState

internal const val CoverParallax = 0.3f

@Composable
internal fun PlayerImmersiveCoverCarousel(
    carousel: SongCarousel,
    state: PlayerUiState,
    canvasState: PlayerCanvasState,
    immersiveTransitionAlpha: Float,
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

    var isCanvasReady by remember(state.trackUrl) { mutableStateOf(false) }
    var artworkWidthPx by remember { mutableFloatStateOf(0f) }

    val currentIsLyricsVisible by rememberUpdatedState(state.isLyricsVisible)
    val isOverlayVisible by remember(lyricsFractionProvider) {
        derivedStateOf { currentIsLyricsVisible || lyricsFractionProvider() > 0.5f }
    }
    val isImmersiveSwipeEnabled = state.isImmersiveEnabled &&
        !state.isLyricsVisible &&
        lyricsFractionProvider() < 0.05f &&
        queueFractionProvider() < 0.05f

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
                val slotRequest = remember(slotUrl, holdOverUrl) {
                    ImageRequest.Builder(context)
                        .data(slotUrl)
                        .apply {
                            if (slotUrl != null) {
                                memoryCacheKey(slotUrl)
                                diskCacheKey(slotUrl)
                            }
                            if (holdOverUrl != null && holdOverUrl != slotUrl) {
                                placeholderMemoryCacheKey(holdOverUrl)
                            }
                        }
                        .build()
                }
                val slotPainter = rememberAsyncImagePainter(model = slotRequest)
                val isCurrent = slot.step == carousel.step
                val omv = resolvedVideo?.omv
                val streams = resolvedVideo?.streams
                val activeVideoSession = YouTubeVideoSessions.showing
                val isSameVideo = activeVideoSession != null && omv != null && activeVideoSession.videoId == omv.targetVideoId
                val hasFatalVideoFailure = isSameVideo && activeVideoSession.failures > 0
                val hasValidVideoFrame = isSameVideo && activeVideoSession.hasFrame && activeVideoSession.failures == 0
                val isVideoActive = isCurrent &&
                    state.isImmersiveEnabled &&
                    resolvedVideo != null &&
                    resolvedVideo.hasCandidate &&
                    !hasFatalVideoFailure &&
                    omv != null &&
                    streams != null
                val isVideoReady = isVideoActive && hasValidVideoFrame

                if (!(isCurrent && ((isCanvasActive && isCanvasReady) || isVideoReady))) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val o = carousel.offsetOf(slot)
                                val hideForMorph = isCurrent && state.isImmersiveEnabled && (coverMorphState?.isMorphActive() == true)
                                alpha = if (abs(o) >= 1f || hideForMorph) 0f else immersiveTransitionAlpha * queueArtworkFade
                                translationX = o * size.width
                                clip = true
                            }
                            .artworkBottomFade(immersiveTransitionAlpha * queueArtworkFade)
                    ) {
                        Image(
                            painter = slotPainter,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val o = carousel.offsetOf(slot)
                                    translationX = -o * size.width * CoverParallax
                                },
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter
                        )
                    }
                }
                if (isVideoActive && omv != null && streams != null) {
                    val videoAlpha by animateFloatAsState(
                        targetValue = if (hasValidVideoFrame) 1f else 0f,
                        animationSpec = tween(durationMillis = 350),
                        label = "CarouselVideoFade",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val o = carousel.offsetOf(slot)
                                alpha = if (abs(o) >= 1f) 0f else videoAlpha * immersiveTransitionAlpha * queueArtworkFade
                                translationX = o * size.width
                                clip = true
                            }
                            .artworkBottomFade(immersiveTransitionAlpha * queueArtworkFade)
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
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (canvasGlassState != null) {
                                        Modifier.glassRoot(
                                            state = canvasGlassState,
                                            isActive = { isCurrent && state.isImmersiveEnabled && hasValidVideoFrame },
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

        if (isCanvasActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val o = carousel.playingOffset
                        val f = expansionFractionProvider().coerceIn(0f, 1f)
                        val canvasFade = ((f - 0.65f) / 0.35f).coerceIn(0f, 1f)
                        alpha = if (abs(o) >= 1f) 0f else (1f - abs(o)).coerceIn(0f, 1f) * canvasFade
                        translationX = o * size.width
                        clip = true
                    }
                    .artworkBottomFade(immersiveTransitionAlpha * queueArtworkFade)
            ) {
                PlayerCanvasArtworkHost(
                    state = state,
                    canvasState = canvasState,
                    immersiveTransitionAlpha = immersiveTransitionAlpha * queueArtworkFade,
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
                    if (isImmersiveSwipeEnabled && likeBurst != null) {
                        Modifier
                            .onGloballyPositioned { rootBounds = it.boundsInRoot() }
                            .pointerInput(likeBurst) {
                                detectTapGestures(
                                    onDoubleTap = { pos ->
                                        likeBurst.likeFromDoubleTap(rootBounds.topLeft + pos, state.isLiked) {
                                            onAction(PlayerAction.Like)
                                        }
                                    }
                                )
                            }
                    } else Modifier
                )
        )
    }
}
