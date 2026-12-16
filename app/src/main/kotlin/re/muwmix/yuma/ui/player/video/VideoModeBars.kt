/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.player.rememberDeviceMusicVolumeController
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import kotlin.math.sin

private val VolumeLength = 100.dp
private val VolumeTouch = 40.dp
private const val SEEK_FLASH_HOLD_MS = 420L

@Composable
internal fun BoxScope.VideoVolumeBar(state: VideoModeState, controls: () -> Float) {
    val visible by remember(controls) { derivedStateOf { controls() > 0.01f } }
    if (!visible) return
    val volume = rememberDeviceMusicVolumeController()
    var held by remember { mutableStateOf(false) }
    val label = stringResource(R.string.video_mode_volume)
    val density = LocalDensity.current
    val cutout = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    Box(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = (cutout - 6.dp).coerceAtLeast(2.dp))
            .size(VolumeTouch, VolumeLength + 24.dp)
            .semantics { contentDescription = label }
            .graphicsLayer { alpha = controls() }
            .pointerInput(volume) {
                val inset = 12.dp.toPx()
                fun level(y: Float) = (1f - (y - inset) / (size.height - inset * 2f)).coerceIn(0f, 1f)
                detectVerticalDragGestures(
                    onDragStart = {
                        held = true
                        state.touched()
                        volume.setVolumeFraction(level(it.y))
                    },
                    onDragEnd = { held = false },
                    onDragCancel = { held = false },
                ) { change, _ ->
                    change.consume()
                    state.touched()
                    volume.setVolumeFraction(level(change.position.y))
                }
            }
            .pointerInput(volume) {
                val inset = 12.dp.toPx()
                detectTapGestures { offset ->
                    state.touched()
                    volume.setVolumeFraction((1f - (offset.y - inset) / (size.height - inset * 2f)).coerceIn(0f, 1f))
                }
            }
            .drawBehind {
                val thickness = (if (held) 7.dp else 4.dp).toPx()
                val length = VolumeLength.toPx()
                val left = (size.width - thickness) / 2f
                val top = (size.height - length) / 2f
                val radius = CornerRadius(thickness / 2f)
                drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(left, top), Size(thickness, length), radius)
                val filled = length * volume.volumeFraction.coerceIn(0f, 1f)
                drawRoundRect(Color.White, Offset(left, top + length - filled), Size(thickness, filled), radius)
            },
    )
}

@Composable
internal fun BoxScope.VideoSeekFlash(frame: VideoFrame, state: VideoModeState) {
    val flash = state.seekFlash
    val shown = remember { arrayOfNulls<SeekFlash>(1) }
    if (flash != null) shown[0] = flash
    val last = shown[0] ?: return
    val glow = remember { Animatable(0f) }
    LaunchedEffect(flash) {
        if (flash == null) return@LaunchedEffect
        glow.animateTo(1f, tween(140, easing = FastOutSlowInEasing))
        delay(SEEK_FLASH_HOLD_MS)
        glow.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
        if (state.seekFlash === flash) state.seekFlash = null
    }
    val paneWidth = with(LocalDensity.current) { frame.paneWidth.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(if (last.forward) Alignment.CenterEnd else Alignment.CenterStart)
            .fillMaxHeight()
            .width(frame.width * 0.32f)
            .graphicsLayer {
                alpha = glow.value
                if (last.forward) translationX = -paneWidth * state.pane.value
            }
            .drawBehind {
                val radius = size.height * 0.95f
                val x = if (last.forward) size.width + radius * 0.35f else -radius * 0.35f
                drawCircle(Color.White.copy(alpha = 0.14f), radius = radius, center = Offset(x, size.height / 2f))
            },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.fast_forward),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White),
                modifier = Modifier
                    .size(30.dp)
                    .graphicsLayer { if (!last.forward) scaleX = -1f },
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = pluralStringResource(R.plurals.video_mode_seek_seconds, last.seconds, last.seconds),
                color = Color.White,
                fontFamily = LocalArchiveTuneFontFamily.current,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun VideoLoadingIndicator(
    loading: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
) {
    val alpha = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) {
            delay(350L)
            spinning = true
            alpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        } else {
            alpha.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
            spinning = false
        }
    }
    if (!spinning) return
    var timeMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { timeMs = it - start }
    }
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                this.alpha = alpha.value
                val grow = 0.85f + 0.15f * alpha.value
                scaleX = grow
                scaleY = grow
            },
    ) {
        val stroke = 2.6.dp.toPx()
        val t = timeMs / 1_100f
        val sweep = 360f * (0.12f + 0.50f * (0.5f + 0.5f * sin(t * 2.4f)))
        drawCircle(Color.Black.copy(alpha = 0.28f), radius = this.size.minDimension / 2f + stroke * 2.2f)
        val inset = stroke / 2f
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawCircle(Color.White.copy(alpha = 0.18f), radius = arcSize.minDimension / 2f, style = Stroke(stroke))
        rotate(degrees = (t * 360f) % 360f) {
            drawArc(
                color = Color.White,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}
