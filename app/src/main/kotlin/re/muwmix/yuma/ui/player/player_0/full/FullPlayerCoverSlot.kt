/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0.full

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.player.player_0.FullPlayerMotionState
import re.muwmix.yuma.ui.player.player_0.LocalCanvasPlaybackController
import re.muwmix.yuma.ui.player.player_0.LocalCoverMorphState
import re.muwmix.yuma.ui.player.player_0.LocalSongCarousel
import re.muwmix.yuma.ui.player.player_0.PlayerCanvasState
import re.muwmix.yuma.ui.player.player_0.PlayerCoverCard
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.player.player_0.PlayerCoverGlow
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.playerArtworkFade
import re.muwmix.yuma.ui.player.video.LocalResolvedTrackVideo
import re.muwmix.yuma.ui.player.video.rememberResolvedTrackVideo
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.DisablePlayerCoverAnimationsKey
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun FullPlayerCoverSlot(
    state: PlayerUiState,
    canvasState: PlayerCanvasState,
    motionState: FullPlayerMotionState,
    rootCoordinates: LayoutCoordinates?,
    rootHeightPx: Float,
    safeWidthPx: Float,
    capsuleHeaderHeightPx: Float,
    toolbarTopInRoot: Float,
    slideOffset: () -> Float,
    queueFractionProvider: () -> Float,
    lyricsFractionProvider: () -> Float = { 0f },
    onAction: (PlayerAction) -> Unit,
    likeBurst: LikeBurstState? = null,
    modifier: Modifier = Modifier,
) {
    val globalDisableAnimations = LocalAnimationsDisabled.current
    val (disableCoverAnimationsPref) = rememberPreference(DisablePlayerCoverAnimationsKey, defaultValue = false)
    val disableCoverAnimations = globalDisableAnimations || disableCoverAnimationsPref

    val playPauseScaleState = rememberCoverPlayPauseScale(
        isPlaying = state.isPlaying,
        disabled = disableCoverAnimations,
    )
    val coverMorphState = LocalCoverMorphState.current
    val isSharedCanvasMounted = LocalCanvasPlaybackController.current != null

    val isCoverGlowEnabled by remember(
        state.isAlbumCoverGlowEnabled,
        state.isPlaying,
        state.isImmersiveEnabled,
        motionState.isOverlayVisible,
        slideOffset,
        queueFractionProvider,
        lyricsFractionProvider,
    ) {
        derivedStateOf {
            val isCoverVisible = !state.isImmersiveEnabled && !motionState.isOverlayVisible
            isCoverVisible &&
                    state.isAlbumCoverGlowEnabled &&
                    state.isPlaying &&
                    slideOffset() > 0.95f &&
                    queueFractionProvider().coerceIn(0f, 1f) < 0.05f &&
                    lyricsFractionProvider().coerceIn(0f, 1f) < 0.05f
        }
    }

    var cardWidthPx by remember { mutableFloatStateOf(0f) }
    var cardTopInRoot by remember { mutableFloatStateOf(0f) }

    val resolvedVideo = LocalResolvedTrackVideo.current ?: rememberResolvedTrackVideo(state)
    val isSheetSettled by remember(slideOffset) {
        derivedStateOf { slideOffset() >= 0.99f }
    }
    val isQueueOpen by remember(queueFractionProvider) {
        derivedStateOf { queueFractionProvider().coerceIn(0f, 1f) > 0.05f }
    }
    val activeSession = YouTubeVideoSessions.showing
    val hasValidVideoAspect = !state.isImmersiveEnabled &&
        !motionState.isOverlayVisible &&
        resolvedVideo.hasCandidate &&
        activeSession != null &&
        activeSession.videoId == resolvedVideo.omv?.targetVideoId &&
        activeSession.hasFrame &&
        activeSession.failures == 0 &&
        activeSession.aspect > 0f

    var settledTargetAspect by remember { mutableFloatStateOf(1f) }
    if (isSheetSettled) {
        settledTargetAspect = if (hasValidVideoAspect && !isQueueOpen) {
            activeSession.aspect.coerceIn(1f, 4f / 3f)
        } else {
            1f
        }
    }
    val cardAspectRatio by animateFloatAsState(
        targetValue = settledTargetAspect,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "CardVideoAspectRatio",
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (isSheetSettled && hasValidVideoAspect && !isQueueOpen) 4.dp else 22.dp,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "CoverHorizontalPadding",
    )
    var showVideoFullscreen by remember(state.trackUrl) { mutableStateOf(false) }
    LaunchedEffect(showVideoFullscreen, hasValidVideoAspect) {
        if (!hasValidVideoAspect) {
            showVideoFullscreen = false
        } else if (showVideoFullscreen) {
            delay(3000L)
            showVideoFullscreen = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPadding)
            .onGloballyPositioned { slotCoords ->
                if (rootCoordinates != null && rootCoordinates.isAttached && slotCoords.isAttached) {
                    val top = rootCoordinates.localPositionOf(slotCoords, Offset.Zero).y
                    cardTopInRoot = top
                    if (top > 0f) {
                        coverMorphState?.updateCardTopPx(top)
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(cardAspectRatio)
                    .onSizeChanged { size ->
                        cardWidthPx = if (size.width > 0) size.width.toFloat() else 0f
                    }
                    .onGloballyPositioned { cardCoords ->
                        if (!state.isImmersiveEnabled &&
                            coverMorphState != null &&
                            !coverMorphState.isMorphActive() &&
                            rootCoordinates != null &&
                            rootCoordinates.isAttached &&
                            cardCoords.isAttached
                        ) {
                            val topLeft = rootCoordinates.localPositionOf(cardCoords, Offset.Zero)
                            val w = cardCoords.size.width.toFloat()
                            val h = cardCoords.size.height.toFloat()
                            if (w > 0f && h > 0f) {
                                coverMorphState.updateCardRect(
                                    Rect(
                                        left = topLeft.x,
                                        top = topLeft.y,
                                        right = topLeft.x + w,
                                        bottom = topLeft.y + h,
                                    )
                                )
                            }
                        }
                    }
                    .graphicsLayer {
                        val isCoverVisible = !state.isImmersiveEnabled && !motionState.isOverlayVisible
                        val effectiveScale = playPauseScaleState.value
                        coverMorphState?.updateFullCardScale(playPauseScaleState.value)

                        val kinematics = calculateCoverKinematics(
                            q = queueFractionProvider().coerceIn(0f, 1f),
                            playPauseScale = effectiveScale,
                            isCoverVisible = isCoverVisible,
                            safeWidthPx = safeWidthPx,
                            cardWidthPx = cardWidthPx,
                            cardTopInRoot = cardTopInRoot,
                            toolbarTopInRoot = toolbarTopInRoot,
                            rootHeightPx = rootHeightPx,
                            capsuleHeaderHeightPx = capsuleHeaderHeightPx,
                            extraLiftPx = 40.dp.toPx(),
                            gapPx = 16.dp.toPx(),
                        )
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX = kinematics.scale
                        scaleY = kinematics.scale
                        translationY = kinematics.translationY
                        alpha = kinematics.alpha
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .playerArtworkFade(queueFractionProvider)
                ) {
                    if (isCoverGlowEnabled) {
                        val isCanvasGlassActive = !state.isImmersiveEnabled &&
                            isSharedCanvasMounted &&
                            canvasState.isCanvasEnabled &&
                            canvasState.artwork != null &&
                            LocalCanvasPlaybackController.current?.isVideoReady == true
                        val preferLiveGlass = hasValidVideoAspect || isCanvasGlassActive
                        val carousel = LocalSongCarousel.current
                        if (carousel != null && carousel.slots.isNotEmpty()) {
                            for (slot in carousel.slots) {
                                key(slot.uid) {
                                    val slotUrl = slot.artworkUri?.trim()?.takeIf(String::isNotBlank)
                                    PlayerCoverGlow(
                                        coverUrl = slotUrl,
                                        enabled = true,
                                        preferLiveGlass = preferLiveGlass && slot.step == carousel.step,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                val hideForMorph = !state.isImmersiveEnabled && (coverMorphState?.isMorphActive() == true)
                                                alpha = if (hideForMorph) 0f else carousel.crossfadeAlpha(slot)
                                            },
                                    )
                                }
                            }
                        } else {
                            PlayerCoverGlow(
                                coverUrl = state.coverUrl,
                                enabled = true,
                                preferLiveGlass = preferLiveGlass,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val hideForMorph = !state.isImmersiveEnabled && (coverMorphState?.isMorphActive() == true)
                                        alpha = if (hideForMorph) 0f else 1f
                                    },
                            )
                        }
                    }

                    PlayerCoverCard(
                        coverUrl = state.coverUrl,
                        placeholderResId = state.placeholderResId,
                        gestureEnabled = motionState.coverGestureEnabled,
                        mediaId = state.trackUrl,
                        songTitle = state.title,
                        artistName = state.artist,
                        isPlaying = state.isPlaying,
                        canvasHostEnabled = !state.isImmersiveEnabled && isSharedCanvasMounted,
                        isLiveFrameColorsEnabled = state.isBlurBackgroundEnabled || state.isLiveBackgroundEnabled,
                        canvasState = canvasState,
                        aspectRatio = cardAspectRatio,
                        onNext = { onAction(PlayerAction.Next) },
                        onPrevious = { onAction(PlayerAction.SkipPrevious) },
                        onTap = if (hasValidVideoAspect) {
                            { showVideoFullscreen = !showVideoFullscreen }
                        } else {
                            null
                        },
                        onDoubleTap = likeBurst?.let { burst ->
                            { position ->
                                burst.likeFromDoubleTap(position, state.isLiked) {
                                    onAction(PlayerAction.Like)
                                }
                            }
                        },
                        videoOverlay = if (!state.isImmersiveEnabled) {
                            {
                                VideoCoverOverlay(
                                    state = state,
                                    isCoverOverlayVisible = motionState.isOverlayVisible,
                                    slideOffset = slideOffset,
                                    queueFractionProvider = queueFractionProvider,
                                    lyricsFractionProvider = lyricsFractionProvider,
                                    showFullscreenButton = showVideoFullscreen,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}
