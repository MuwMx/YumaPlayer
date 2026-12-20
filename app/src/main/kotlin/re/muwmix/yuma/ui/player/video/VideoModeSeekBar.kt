/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.player.player_0.PlayerProgressSlider
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.utils.makeTimeString

private val SeekBottom = 14.dp
private val ChevronSize = 36.dp

@Composable
internal fun BoxScope.VideoSeekRow(
    frame: VideoFrame,
    state: VideoModeState,
    controls: () -> Float,
    trackKey: String,
    accentColor: Color,
    durationMs: Long,
    isPlaying: Boolean,
    positionProvider: () -> Long,
    onSeek: (Long) -> Unit,
    onChevron: () -> Unit,
) {
    val visible by remember(controls) { derivedStateOf { controls() > 0.01f } }
    if (!visible) return

    val maxRange = durationMs.toFloat().coerceAtLeast(1f)
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableFloatStateOf(0f) }
    var playedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(trackKey) {
        isDragging = false
        dragPositionMs = 0f
        playedSeconds = 0L
    }

    LaunchedEffect(trackKey, durationMs, isPlaying) {
        while (true) {
            withFrameNanos { }
            val pos = positionProvider().coerceAtLeast(0L)
            val sec = pos / 1000L
            if (sec != playedSeconds) playedSeconds = sec
            if (!isPlaying) delay(200)
        }
    }

    val shownMs = if (isDragging) dragPositionMs.toLong() else playedSeconds * 1000L
    val sliderValue = (if (isDragging) dragPositionMs else (playedSeconds * 1000L).toFloat()).coerceIn(0f, maxRange)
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
                    .yumaClickable(pressedScale = 0.92f) {
                        state.touched()
                        if (state.controlsShown) onChevron() else state.toggleControls()
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_more),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            TimeText(makeTimeString(shownMs))
            Spacer(modifier = Modifier.weight(1f))
            TimeText(makeTimeString(durationMs))
        }
        PlayerProgressSlider(
            value = sliderValue,
            valueRange = 0f..maxRange,
            onValueChange = { newValue ->
                isDragging = true
                state.touched()
                dragPositionMs = newValue
            },
            onValueChangeStarted = {
                isDragging = true
                state.touched()
            },
            onValueChangeFinished = {
                if (isDragging) {
                    onSeek(dragPositionMs.toLong())
                    isDragging = false
                }
            },
            accentColor = accentColor,
            progressFractionProvider = {
                val pos = if (isDragging) dragPositionMs else positionProvider().toFloat()
                (pos / maxRange).coerceIn(0f, 1f)
            },
            trackKey = trackKey,
            markerMs = null,
            durationMs = durationMs,
            maxRange = maxRange,
            isPlaying = isPlaying,
            modifier = Modifier.fillMaxWidth(),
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
