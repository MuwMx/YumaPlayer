/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.utils.makeTimeString

private val SeekBottom = 14.dp
private val SeekTouch = 28.dp
private val SeekThickness = 5.dp
private val ChevronSize = 30.dp

@Composable
internal fun BoxScope.VideoSeekRow(
    frame: VideoFrame,
    state: VideoModeState,
    controls: () -> Float,
    durationMs: Long,
    isPlaying: Boolean,
    positionProvider: () -> Long,
    onSeek: (Long) -> Unit,
    onChevron: () -> Unit,
) {
    val visible by remember(controls) { derivedStateOf { controls() > 0.01f } }
    if (!visible) return

    val safeDuration = durationMs.coerceAtLeast(1L)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var playedSeconds by remember { mutableLongStateOf(positionProvider() / 1000L) }
    val fill = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(safeDuration, isPlaying) {
        while (true) {
            withFrameNanos { }
            val pos = positionProvider().coerceAtLeast(0L)
            fill.floatValue = (pos.toFloat() / safeDuration).coerceIn(0f, 1f)
            val sec = pos / 1000L
            if (sec != playedSeconds) playedSeconds = sec
            if (!isPlaying) delay(200)
        }
    }

    val shownMs = dragFraction?.let { (it * safeDuration).toLong() } ?: (playedSeconds * 1000L)
    val moreLabel = stringResource(R.string.more_options)

    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(start = frame.edgeStart, end = frame.edgeEnd, bottom = SeekBottom)
            .graphicsLayer { alpha = controls() },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(ChevronSize)
                    .semantics { contentDescription = moreLabel }
                    .yumaClickable(pressedScale = 0.9f) {
                        state.touched()
                        if (state.controlsShown) onChevron() else state.toggleControls()
                    }
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.expand_less),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            TimeText(makeTimeString(shownMs))
            Spacer(modifier = Modifier.weight(1f))
            TimeText(makeTimeString(durationMs))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SeekTouch)
                .pointerInput(safeDuration) {
                    fun fraction(x: Float): Float = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    detectHorizontalDragGestures(
                        onDragStart = {
                            state.touched()
                            dragFraction = fraction(it.x)
                        },
                        onDragEnd = {
                            dragFraction?.let { onSeek((it * safeDuration).toLong()) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        change.consume()
                        state.touched()
                        dragFraction = fraction(change.position.x)
                    }
                }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        state.touched()
                        val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeek((fraction * safeDuration).toLong())
                    }
                }
                .drawBehind {
                    val thickness = (if (dragFraction != null) 7.dp else SeekThickness).toPx()
                    val top = (size.height - thickness) / 2f
                    val radius = CornerRadius(thickness / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.3f),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, thickness),
                        cornerRadius = radius,
                    )
                    val played = (dragFraction ?: fill.floatValue).coerceIn(0f, 1f)
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, top),
                        size = Size(size.width * played, thickness),
                        cornerRadius = radius,
                    )
                },
        )
    }
}

@Composable
private fun TimeText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White,
        fontFamily = LocalArchiveTuneFontFamily.current,
        fontSize = 15.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier,
    )
}
