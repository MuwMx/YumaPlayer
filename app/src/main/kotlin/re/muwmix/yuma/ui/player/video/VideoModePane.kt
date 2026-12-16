/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.BlurEffectCache
import re.muwmix.yuma.ui.component.lyrics.LocalYumaLyricsScrollState
import re.muwmix.yuma.ui.component.lyrics.YumaLyricsScrollState
import re.muwmix.yuma.ui.player.lyrics_0.LyricsColumn
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.queue_0.QueueScreen
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.QueueUiState
import re.muwmix.yuma.ui.theme.yumaClickable

@Composable
internal fun VideoModePane(
    frame: VideoFrame,
    paneWidth: Dp,
    state: PlayerUiState,
    queueState: QueueUiState,
    playbackProgress: StateFlow<Long>,
    onAction: (PlayerAction) -> Unit,
    onSeek: (Float) -> Unit,
    onSeekStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val paneWidthPx = with(density) { paneWidth.toPx() }.coerceAtLeast(1f)
    val yumaScrollState = remember { YumaLyricsScrollState() }
    val paneShape = remember { RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp) }

    Row(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                val p = frame.pane.value.coerceIn(0f, 1f)
                translationX = paneWidthPx * (1f - p)
                alpha = if (p <= 0.005f) 0f else 1f
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight()
                .pointerInput(frame, paneWidthPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (frame.pane.value > 0.45f) {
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
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(140.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f)),
            )
        }

        Box(
            modifier = Modifier
                .width(paneWidth)
                .fillMaxHeight()
                .clip(paneShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = BlurEffectCache.get(28f)
                    }
                    .background(Color.Black.copy(alpha = 0.72f)),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 14.dp, start = 12.dp, end = 12.dp, bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PaneTabChip(
                        label = stringResource(R.string.lyrics),
                        selected = frame.activePane == VideoPane.LYRICS,
                        onClick = { scope.launch { frame.openPane(VideoPane.LYRICS) } },
                        modifier = Modifier.weight(1f),
                    )
                    PaneTabChip(
                        label = stringResource(R.string.queue),
                        selected = frame.activePane == VideoPane.QUEUE,
                        onClick = { scope.launch { frame.openPane(VideoPane.QUEUE) } },
                        modifier = Modifier.weight(1f),
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (frame.activePane) {
                        VideoPane.LYRICS -> {
                            CompositionLocalProvider(LocalYumaLyricsScrollState provides yumaScrollState) {
                                LyricsColumn(
                                    state = state,
                                    animateProgressProvider = { frame.pane.value },
                                    playbackProgress = playbackProgress,
                                    onCloseClick = { scope.launch { frame.closePane() } },
                                    onMoreClick = { frame.showQualitySheet = true },
                                    onSearchClick = { onAction(PlayerAction.SearchLyrics) },
                                    onAction = onAction,
                                    onLineClick = { timeMs -> onSeek(timeMs.toFloat()) },
                                    onSeek = onSeek,
                                    onSeekStarted = onSeekStarted,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        VideoPane.QUEUE -> {
                            QueueScreen(
                                state = queueState,
                                onAction = onAction,
                                contentPadding = PaddingValues(bottom = 12.dp),
                                queueFractionProvider = { frame.pane.value },
                                isSheetActive = true,
                                onCloseClick = { scope.launch { frame.closePane() } },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .clip(CircleShape)
            .background(
                if (selected) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.70f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
