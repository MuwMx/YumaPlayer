/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.constants.VideoQualityKey
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.menu.player.VideoQualityPickerSheet
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import re.muwmix.yuma.utils.rememberEnumPreference

private const val SEEK_STEP_MS = 10_000L
private const val SEEK_FLASH_MS = 650L
private val VERTICAL_DISMISS_THRESHOLD = 48.dp

@Composable
internal fun VideoModeScreen(
    state: PlayerUiState,
    queueState: QueueUiState,
    playbackProgress: StateFlow<Long>,
    onAction: (PlayerAction) -> Unit,
    onSeek: (Float) -> Unit,
    onSeekStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolved = rememberResolvedTrackVideo(state)
    val isOmvAvailable = YouTubeVideoModeState.isOmvAvailable(state.trackUrl)

    LaunchedEffect(state.trackUrl, resolved.isEnabled, isOmvAvailable) {
        if (state.trackUrl.isBlank() || !resolved.isEnabled || !isOmvAvailable) {
            YouTubeVideoModeState.exitFullscreen()
        }
    }

    val frame = rememberVideoFrame(state.trackUrl)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    val (videoQuality, onVideoQualityChange) = rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val dragY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { VERTICAL_DISMISS_THRESHOLD.toPx() }

    BackHandler(enabled = true) {
        if (frame.isPaneOpen) {
            scope.launch { frame.closePane() }
        } else {
            YouTubeVideoModeState.exitFullscreen()
        }
    }

    LaunchedEffect(frame.seekFlash?.token) {
        if (frame.seekFlash != null) {
            delay(SEEK_FLASH_MS)
            frame.seekFlash = null
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val paneWidth = (maxWidth * 0.42f).coerceIn(280.dp, 380.dp)
        val paneWidthPx = with(density) { paneWidth.toPx() }.coerceAtLeast(1f)
        val slidePx = paneWidthPx * 0.5f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = -slidePx * frame.pane.value
                    translationY = dragY.value.coerceAtLeast(0f)
                }
                .pointerInput(state.trackUrl, state.durationMs) {
                    detectTapGestures(
                        onTap = { frame.toggleControls() },
                        onDoubleTap = { offset ->
                            val isForward = offset.x >= size.width * 0.5f
                            val current = playbackProgress.value
                            val duration = state.durationMs.coerceAtLeast(1L)
                            val target = if (isForward) {
                                (current + SEEK_STEP_MS).coerceAtMost(duration)
                            } else {
                                (current - SEEK_STEP_MS).coerceAtLeast(0L)
                            }
                            onSeekStarted()
                            onSeek(target.toFloat())
                            frame.flashSeek(if (isForward) VideoSeekSide.FORWARD else VideoSeekSide.BACKWARD)
                        },
                    )
                }
                .pointerInput(dismissThresholdPx) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (dragY.value > dismissThresholdPx) {
                                    YouTubeVideoModeState.exitFullscreen()
                                } else {
                                    dragY.animateTo(0f, tween(durationMillis = 220))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragY.animateTo(0f, tween(durationMillis = 220)) }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                dragY.snapTo((dragY.value + dragAmount).coerceAtLeast(0f))
                            }
                        },
                    )
                },
        ) {
            val omv = resolved.omv
            val streams = resolved.streams
            if (omv != null && streams != null) {
                YouTubeVideoSurface(
                    videoId = omv.targetVideoId,
                    streams = streams,
                    positionMap = omv.positionMap,
                    lyricsOffsetMs = state.lyricsSyncOffset.toLong(),
                    isPlaying = state.isPlaying,
                    isOverlayVisible = false,
                    slideOffset = { 1f },
                    queueFractionProvider = { 0f },
                    lyricsFractionProvider = { 0f },
                    autoCap = autoCap,
                    resizeMode = resolved.resizeMode,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            SeekFlashOverlay(
                seekFlash = frame.seekFlash,
                modifier = Modifier.fillMaxSize(),
            )
        }

        VideoModeControls(
            state = state,
            frame = frame,
            playbackProgress = playbackProgress,
            onAction = onAction,
            onClose = { YouTubeVideoModeState.exitFullscreen() },
            onSeek = onSeek,
            onSeekStarted = onSeekStarted,
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(24.dp)
                .fillMaxHeight()
                .pointerInput(frame, paneWidthPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (frame.pane.value > 0.25f) {
                                    frame.openPane(frame.activePane)
                                } else {
                                    frame.closePane()
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val delta = -dragAmount / paneWidthPx
                            scope.launch {
                                frame.pane.snapTo((frame.pane.value + delta).coerceIn(0f, 1f))
                            }
                        },
                    )
                },
        )

        VideoModePane(
            frame = frame,
            paneWidth = paneWidth,
            state = state,
            queueState = queueState,
            playbackProgress = playbackProgress,
            onAction = onAction,
            onSeek = onSeek,
            onSeekStarted = onSeekStarted,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }

    VideoQualityPickerSheet(
        visible = frame.showQualitySheet,
        selectedQuality = videoQuality,
        onSelect = { selected ->
            onVideoQualityChange(selected)
            YouTubeVideoSessions.showing?.setQuality(selected, autoCap)
            frame.showQualitySheet = false
        },
        onDismiss = { frame.showQualitySheet = false },
    )
}
