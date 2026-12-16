/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.rememberDeviceMusicVolumeController
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.yumaClickable

private const val CONTROLS_AUTO_HIDE_MS = 3_500L

@Composable
internal fun VideoModeControls(
    state: PlayerUiState,
    frame: VideoFrame,
    playbackProgress: StateFlow<Long>,
    onAction: (PlayerAction) -> Unit,
    onClose: () -> Unit,
    onSeek: (Float) -> Unit,
    onSeekStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val volumeController = rememberDeviceMusicVolumeController()

    LaunchedEffect(frame.controlsShown, state.isPlaying, frame.showQualitySheet, frame.pane.targetValue) {
        if (frame.controlsShown && state.isPlaying && !frame.showQualitySheet && frame.pane.targetValue < 0.05f) {
            delay(CONTROLS_AUTO_HIDE_MS)
            frame.controlsShown = false
        }
    }

    AnimatedVisibility(
        visible = frame.controlsShown,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.65f),
                        0.32f to Color.Black.copy(alpha = 0.22f),
                        0.68f to Color.Black.copy(alpha = 0.25f),
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                VideoControlIconButton(
                    iconRes = R.drawable.close,
                    contentDescription = stringResource(R.string.video_exit_fullscreen),
                    onClick = onClose,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoControlIconButton(
                        iconRes = R.drawable.ic_lyrics,
                        contentDescription = stringResource(R.string.lyrics),
                        onClick = { scope.launch { frame.togglePane(VideoPane.LYRICS) } },
                    )
                    VideoControlIconButton(
                        iconRes = R.drawable.queue_music,
                        contentDescription = stringResource(R.string.queue),
                        onClick = { scope.launch { frame.togglePane(VideoPane.QUEUE) } },
                    )
                    VideoControlIconButton(
                        iconRes = R.drawable.slow_motion_video,
                        contentDescription = stringResource(R.string.video_quality_title),
                        onClick = { frame.showQualitySheet = true },
                    )
                }
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                VideoControlIconButton(
                    iconRes = R.drawable.skip_previous,
                    contentDescription = null,
                    size = 48.dp,
                    iconSize = 28.dp,
                    onClick = { onAction(PlayerAction.SkipPrevious) },
                )
                VideoControlIconButton(
                    iconRes = if (state.isPlaying) R.drawable.pause else R.drawable.play,
                    contentDescription = null,
                    size = 62.dp,
                    iconSize = 32.dp,
                    onClick = { onAction(PlayerAction.PlayPause) },
                )
                VideoControlIconButton(
                    iconRes = R.drawable.skip_next,
                    contentDescription = null,
                    size = 48.dp,
                    iconSize = 28.dp,
                    onClick = { onAction(PlayerAction.SkipNext) },
                )
            }

            VideoVolumeBar(
                controller = volumeController,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 20.dp),
            )

            VideoBottomBar(
                state = state,
                playbackProgress = playbackProgress,
                onSeek = onSeek,
                onSeekStarted = onSeekStarted,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun VideoControlIconButton(
    iconRes: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    size: Dp = 42.dp,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .yumaClickable(pressedScale = 0.90f, onClick = onClick)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}
