/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.player_0.full

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.player.player_0.FullPlayerMotionState
import re.muwmix.yuma.ui.player.player_0.LocalCanvasPlaybackController
import re.muwmix.yuma.ui.player.player_0.LocalCoverMorphState
import re.muwmix.yuma.ui.player.player_0.PlayerCanvasState
import re.muwmix.yuma.ui.player.player_0.PlayerCoverCard
import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.player.player_0.PlayerCoverGlow
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.playerArtworkFade
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.constants.DisablePlayerCoverAnimationsKey
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.constants.AutoPlayVideoModeKey
import re.muwmix.yuma.constants.VideoKeepScreenOnKey
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.constants.VideoQualityKey
import re.muwmix.yuma.constants.VideoResizeMode
import re.muwmix.yuma.constants.VideoResizeModeKey
import re.muwmix.yuma.constants.YouTubeVideoEnabledKey
import re.muwmix.yuma.ui.player.video.FullscreenYouTubeVideoDialog
import re.muwmix.yuma.ui.player.video.YouTubeVideoPlayer
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun FullPlayerCoverSlot(
    state: PlayerUiState,
    playbackProgress: StateFlow<Long>,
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
    val (youtubeVideoEnabled) = rememberPreference(YouTubeVideoEnabledKey, defaultValue = true)
    val (videoResizeMode) = rememberEnumPreference(VideoResizeModeKey, defaultValue = VideoResizeMode.FIT)
    val (autoPlayVideoMode) = rememberPreference(AutoPlayVideoModeKey, defaultValue = false)
    val (videoKeepScreenOn) = rememberPreference(VideoKeepScreenOnKey, defaultValue = true)

    val canPlayYouTubeVideo =
        youtubeVideoEnabled &&
            state.trackUrl.isNotBlank() &&
            !state.trackUrl.isLocalMediaId()
    val mainPlayer = LocalPlayerConnection.current?.localPlayer
    val isVideoActive = canPlayYouTubeVideo && state.isVideoMode
    var isFullscreenVideo by remember(state.trackUrl) { mutableStateOf(false) }

    LaunchedEffect(state.trackUrl, autoPlayVideoMode, youtubeVideoEnabled) {
        if (youtubeVideoEnabled && autoPlayVideoMode && canPlayYouTubeVideo && !state.isVideoMode) {
            onAction(PlayerAction.SetVideoMode(true))
        }
    }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp)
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
                .aspectRatio(1f)
                .onSizeChanged { size ->
                    cardWidthPx = if (size.width > 0) size.width.toFloat() else 0f
                }
                .graphicsLayer {
                    val isCoverVisible = (!state.isImmersiveEnabled || isVideoActive) && !motionState.isOverlayVisible
                    val effectiveScale = if (isVideoActive) 1f else playPauseScaleState.value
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
                    val hideForMorph = !state.isImmersiveEnabled && !isVideoActive && (coverMorphState?.isMorphActive() == true)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = kinematics.scale
                    scaleY = kinematics.scale
                    translationY = kinematics.translationY
                    alpha = if (hideForMorph) 0f else kinematics.alpha
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .playerArtworkFade(queueFractionProvider)
            ) {
                if (!isVideoActive) {
                    PlayerCoverGlow(
                        coverUrl = state.coverUrl,
                        enabled = isCoverGlowEnabled,
                        modifier = Modifier.fillMaxSize(),
                    )

                    PlayerCoverCard(
                        coverUrl = state.coverUrl,
                        placeholderResId = state.placeholderResId,
                        gestureEnabled = motionState.coverGestureEnabled,
                        mediaId = state.trackUrl,
                        songTitle = state.title,
                        artistName = state.artist,
                        isPlaying = state.isPlaying,
                        canvasHostEnabled = !state.isImmersiveEnabled && isSharedCanvasMounted,
                        canvasState = canvasState,
                        onNext = { onAction(PlayerAction.Next) },
                        onPrevious = { onAction(PlayerAction.SkipPrevious) },
                        onDoubleTap = likeBurst?.let { burst ->
                            { position ->
                                burst.likeFromDoubleTap(position, state.isLiked) {
                                    onAction(PlayerAction.Like)
                                }
                            }
                        }
                    )
                } else {
                    val isVideoCardVisible by remember(slideOffset, queueFractionProvider, lyricsFractionProvider, isFullscreenVideo) {
                        derivedStateOf {
                            !isFullscreenVideo &&
                                slideOffset() > 0.25f &&
                                queueFractionProvider() < 0.7f &&
                                lyricsFractionProvider() < 0.7f
                        }
                    }
                    YouTubeVideoPlayer(
                        player = mainPlayer,
                        videoModeState = state.videoModeState,
                        coverUrl = state.coverUrl,
                        isPlaying = state.isPlaying,
                        resizeMode = videoResizeMode,
                        keepScreenOn = videoKeepScreenOn,
                        isVisible = isVideoCardVisible,
                        onRetry = { onAction(PlayerAction.SetVideoMode(true)) },
                        onSwitchToSong = { onAction(PlayerAction.SetVideoMode(false)) },
                        onAction = onAction,
                        onToggleFullscreen = { isFullscreenVideo = true },
                        cornerRadius = 24.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    if (isVideoActive && isFullscreenVideo) {
        FullscreenYouTubeVideoDialog(
            player = mainPlayer,
            videoModeState = state.videoModeState,
            coverUrl = state.coverUrl,
            title = state.title,
            isPlaying = state.isPlaying,
            resizeMode = videoResizeMode,
            keepScreenOn = videoKeepScreenOn,
            onRetry = { onAction(PlayerAction.SetVideoMode(true)) },
            onAction = onAction,
            onSwitchToSong = { onAction(PlayerAction.SetVideoMode(false)) },
            onDismiss = { isFullscreenVideo = false },
        )
    }
}
