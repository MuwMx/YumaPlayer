/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.isActive
import re.muwmix.yuma.ui.haptics.LocalYumaHaptics
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalDisableAnimations
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.YumaMotion

private const val StardustCount = 24

private class StardustParticle(
    var normX: Float,
    var normY: Float,
    val vx: Float,
    val vy: Float,
    val radiusScale: Float,
    val alpha: Float,
    var phase: Float,
    val twinkleSpeed: Float,
)

private fun wrapNorm(v: Float): Float = if (v < 0f) 1f else if (v > 1f) 0f else v

@Composable
fun YumaElasticSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    stardust: Boolean = false,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    steps: Int = 0,
) {
    val haptics = LocalYumaHaptics.current
    val disableAnimations = LocalDisableAnimations.current
    val snappySpec = YumaMotion.snappySpec<Float>()
    val thumbOuterColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val thumbShadowColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f)
    val particleColor = MaterialTheme.colorScheme.onPrimary

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val targetFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }
    var widthPx by remember { mutableIntStateOf(0) }
    var stretchTargetPx by remember { mutableFloatStateOf(0f) }

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentFraction by rememberUpdatedState(targetFraction)

    val displayFraction by animateFloatAsState(targetFraction, if (isDragging) snap() else snappySpec, label = "ElasticSliderFraction")
    val animatedStretchPx by animateFloatAsState(if (isDragging) stretchTargetPx else 0f, if (isDragging) snap() else snappySpec, label = "ElasticSliderStretch")

    val particles = remember {
        val rng = Random(42)
        val twoPi = (2.0 * PI).toFloat()
        List(StardustCount) {
            val radiusScale = 0.6f + rng.nextFloat() * 0.8f
            val depth = 0.5f + radiusScale * 0.45f
            StardustParticle(
                normX = rng.nextFloat(),
                normY = rng.nextFloat(),
                vx = (0.05f + rng.nextFloat() * 0.08f) * depth,
                vy = (rng.nextFloat() - 0.5f) * 0.70f,
                radiusScale = radiusScale,
                alpha = 0.35f + rng.nextFloat() * 0.65f,
                phase = rng.nextFloat() * twoPi,
                twinkleSpeed = 2.0f + rng.nextFloat() * 3.0f,
            )
        }
    }
    var particleFrame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(stardust, isDragging, disableAnimations) {
        if (!stardust || !isDragging || disableAnimations) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1e9f).coerceAtMost(0.05f)
                lastNanos = nanos
                for (i in particles.indices) {
                    val p = particles[i]
                    p.normX = wrapNorm(p.normX + p.vx * dt)
                    p.normY = wrapNorm(p.normY + p.vy * dt)
                    p.phase += p.twinkleSpeed * dt
                }
                particleFrame++
            }
        }
    }

    val gestureModifier = if (!enabled) Modifier else Modifier.pointerInput(valueRange, steps) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var prevBounded = currentFraction

            fun handlePointer(x: Float) {
                val w = widthPx.toFloat().coerceAtLeast(1f)
                val raw = x / w
                val bounded = raw.coerceIn(0f, 1f)
                val snapped = if (steps > 0) {
                    val intervals = steps + 1
                    (bounded * intervals).roundToInt() / intervals.toFloat()
                } else {
                    bounded
                }
                val over = if (raw < 0f) raw else if (raw > 1f) raw - 1f else 0f
                stretchTargetPx = sign(over) * min(SettingsDimensions.SliderMaxStretch.toPx(), abs(over) * 0.45f * w)
                val crossed = if (steps > 0) {
                    snapped != prevBounded
                } else {
                    (prevBounded > 0f && bounded == 0f) ||
                        (prevBounded < 1f && bounded == 1f) ||
                        (prevBounded < 0.5f && bounded >= 0.5f) ||
                        (prevBounded > 0.5f && bounded <= 0.5f)
                }
                if (crossed) haptics.segmentTick()
                prevBounded = snapped
                currentOnValueChange(valueRange.start + snapped * span)
            }

            val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                change.consume()
            }
            if (dragStart != null) {
                isDragging = true
                handlePointer(dragStart.position.x)
                horizontalDrag(dragStart.id) { change ->
                    change.consume()
                    handlePointer(change.position.x)
                }
                isDragging = false
                stretchTargetPx = 0f
                currentOnFinished?.invoke()
            } else {
                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                if (up != null && !up.pressed && !up.isConsumed) {
                    up.consume()
                    handlePointer(up.position.x)
                    stretchTargetPx = 0f
                    currentOnFinished?.invoke()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SettingsDimensions.SliderHeight)
            .onSizeChanged { widthPx = it.width }
            .semantics(mergeDescendants = true) {
                if (!enabled) disabled()
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { target ->
                    currentOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    currentOnFinished?.invoke()
                    true
                }
            }
            .then(gestureModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val maxStretchPx = SettingsDimensions.SliderMaxStretch.toPx().coerceAtLeast(1f)
                    val stretchRatio = (abs(animatedStretchPx) / maxStretchPx).coerceIn(0f, 1f)
                    translationX = animatedStretchPx
                    scaleX = 1f + stretchRatio * 0.05f
                    transformOrigin = TransformOrigin(if (animatedStretchPx < 0f) 1f else 0f, 0.5f)
                }
                .drawWithCache {
                    val trackHeightPx = SettingsDimensions.SliderTrackHeight.toPx()
                    val trackRadius = CornerRadius(trackHeightPx / 2f)
                    val thumbRadiusPx = SettingsDimensions.SliderThumbRadius.toPx()
                    val thumbInnerPx = SettingsDimensions.SliderThumbInnerRadius.toPx()
                    val dotBaseRadiusPx = 1.6.dp.toPx()
                    val usableWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                    val trackLeft = thumbRadiusPx
                    val trackTop = (size.height - trackHeightPx) / 2f
                    val centerY = size.height / 2f
                    val activeBrush = Brush.horizontalGradient(
                        colors = listOf(activeTrackColor.copy(alpha = 0.78f), activeTrackColor),
                        startX = trackLeft,
                        endX = trackLeft + usableWidth,
                    )
                    onDrawBehind {
                        @Suppress("UNUSED_EXPRESSION")
                        particleFrame
                        val alphaMul = if (enabled) 1f else SettingsDimensions.SliderDisabledAlpha
                        val filledWidth = usableWidth * displayFraction.coerceIn(0f, 1f)
                        val thumbX = trackLeft + filledWidth
                        drawRoundRect(
                            color = inactiveTrackColor.copy(alpha = inactiveTrackColor.alpha * alphaMul),
                            topLeft = Offset(trackLeft, trackTop),
                            size = Size(usableWidth, trackHeightPx),
                            cornerRadius = trackRadius,
                        )
                        if (filledWidth > 0.5f) {
                            drawRoundRect(activeBrush, Offset(trackLeft, trackTop), Size(filledWidth, trackHeightPx), trackRadius, alpha = alphaMul)
                            if (stardust && isDragging) {
                                val fadePx = trackHeightPx * 1.4f
                                for (i in particles.indices) {
                                    val p = particles[i]
                                    val relX = p.normX * usableWidth
                                    if (relX <= 0f || relX >= filledWidth) continue
                                    val leftFade = (relX / fadePx).coerceIn(0f, 1f)
                                    val rightFade = ((filledWidth - relX) / fadePx).coerceIn(0f, 1f)
                                    val yFade = (p.normY / 0.2f).coerceIn(0f, 1f) * ((1f - p.normY) / 0.2f).coerceIn(0f, 1f)
                                    val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(p.phase))
                                    val a = p.alpha * alphaMul * leftFade * rightFade * yFade * twinkle
                                    if (a > 0.01f) {
                                        drawCircle(
                                            particleColor,
                                            dotBaseRadiusPx * p.radiusScale * (0.85f + 0.25f * twinkle),
                                            Offset(trackLeft + relX, trackTop + p.normY * trackHeightPx),
                                            a,
                                        )
                                    }
                                }
                            }
                        }
                        drawCircle(thumbShadowColor, thumbRadiusPx + 1.dp.toPx(), Offset(thumbX, centerY + 1.dp.toPx()), alphaMul)
                        drawCircle(thumbOuterColor, thumbRadiusPx, Offset(thumbX, centerY), alphaMul)
                        drawCircle(activeTrackColor, thumbInnerPx, Offset(thumbX, centerY), alphaMul)
                    }
                },
        )
    }
}

@ThemePreviews
@Composable
private fun YumaElasticSliderPreview() {
    TestThemeWrapper {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            YumaElasticSlider(value = 0.35f, onValueChange = {})
            YumaElasticSlider(value = 0.65f, onValueChange = {}, stardust = true)
            YumaElasticSlider(value = 0.5f, onValueChange = {}, enabled = false)
        }
    }
}
