/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import re.muwmix.yuma.constants.SliderStyle
import re.muwmix.yuma.constants.SliderStyleKey
import re.muwmix.yuma.ui.theme.LocalDisableAnimations
import re.muwmix.yuma.utils.rememberEnumPreference
import kotlin.random.Random

private const val StardustParticleCount = 48
private const val PixelWaveCycleMs = 1600
private const val PixelWaveHalfWidth = 0.28f

private fun pixelWaveStrength(position: Float, wavePos: Float): Float {
    val waveDist = abs(position - wavePos)
    val wrapped = if (waveDist < 0.5f) waveDist else 1f - waveDist
    val t = (1f - wrapped / PixelWaveHalfWidth).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class StardustDriftParticle(
    var normX: Float,
    var normY: Float,
    val vx: Float,
    val vy: Float,
    val radiusScale: Float,
    val alpha: Float,
    var phase: Float,
    val twinkleSpeed: Float,
)

private class StardustDrawCache {
    var cachedWidth: Float = -1f
    var cachedAccent: Color = Color.Unspecified
    var activeBrush: Brush? = null
    var cachedGlowRadius: Float = -1f
    var glowBrush: Brush? = null
    var cachedClipHeight: Float = -1f
    var cachedClipWidth: Float = -1f
    val capsulePath: Path = Path()
}

private fun wrapUnit(v: Float): Float = if (v < 0f) 1f else if (v > 1f) 0f else v

@Composable
internal fun PlayerProgressSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeStarted: () -> Unit,
    onValueChangeFinished: () -> Unit,
    accentColor: Color,
    progressFractionProvider: () -> Float,
    trackKey: String,
    markerMs: Long?,
    durationMs: Long,
    maxRange: Float,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
) {
    val sliderStyle by rememberEnumPreference(SliderStyleKey, defaultValue = SliderStyle.Stardust)
    val isStardust = sliderStyle == SliderStyle.Stardust
    val isPixel = sliderStyle == SliderStyle.Pixel
    val disableAnimations = LocalDisableAnimations.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isPressed by remember { mutableStateOf(false) }
    var isDragged by remember { mutableStateOf(false) }
    val isInteracting = isPressed || isDragged

    val pixelInteractionScale by animateFloatAsState(
        targetValue = if (isInteracting) 1.2f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "PlayerProgressSliderPixelScale",
    )

    val pixelWavePhase = remember { Animatable(0f) }
    LaunchedEffect(lifecycleOwner, isPixel, disableAnimations, isPlaying) {
        if (!isPixel || disableAnimations || !isPlaying) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                pixelWavePhase.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = PixelWaveCycleMs,
                        easing = LinearEasing,
                    ),
                )
                pixelWavePhase.snapTo(0f)
            }
        }
    }

    val trackHeight by animateDpAsState(
        targetValue = if (isStardust) {
            if (isInteracting) 15.dp else 10.dp
        } else {
            if (isInteracting) 7.dp else 4.dp
        },
        animationSpec = tween(durationMillis = 250),
        label = "PlayerProgressSliderTrackHeight",
    )

    val particles = remember(isStardust) {
        if (!isStardust) {
            emptyList()
        } else {
            val rng = Random(42)
            val twoPi = (2.0 * PI).toFloat()
            List(StardustParticleCount) {
                StardustDriftParticle(
                    normX = rng.nextFloat(),
                    normY = rng.nextFloat(),
                    vx = (rng.nextFloat() - 0.5f) * 0.08f,
                    vy = (rng.nextFloat() - 0.5f) * 0.22f,
                    radiusScale = 0.55f + rng.nextFloat() * 0.85f,
                    alpha = 0.30f + rng.nextFloat() * 0.65f,
                    phase = rng.nextFloat() * twoPi,
                    twinkleSpeed = 1.8f + rng.nextFloat() * 2.8f,
                )
            }
        }
    }
    var particleFrame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lifecycleOwner, isStardust, disableAnimations, isPlaying) {
        if (!isStardust || disableAnimations || !isPlaying) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1e9f).coerceAtMost(0.05f)
                    lastNanos = nanos
                    for (i in particles.indices) {
                        val p = particles[i]
                        p.normX = wrapUnit(p.normX + p.vx * dt)
                        p.normY = wrapUnit(p.normY + p.vy * dt)
                        p.phase += p.twinkleSpeed * dt
                    }
                    particleFrame++
                }
            }
        }
    }
    val stardustCache = remember { StardustDrawCache() }
    val stardustGlowColors = remember { listOf(Color.White.copy(alpha = 0.28f), Color.Transparent) }

    val targetMarkerStart = if (markerMs != null && durationMs > 0L && maxRange > 0f) {
        (markerMs / maxRange).coerceIn(0f, 1f)
    } else {
        1f
    }
    val markerStartAnimatable = remember(trackKey, durationMs) { Animatable(targetMarkerStart) }
    LaunchedEffect(trackKey, durationMs, targetMarkerStart) {
        markerStartAnimatable.animateTo(
            targetValue = targetMarkerStart,
            animationSpec = tween(durationMillis = 220, easing = LinearEasing),
        )
    }

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeStarted by rememberUpdatedState(onValueChangeStarted)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val currentValueRange by rememberUpdatedState(valueRange)

    val rangeSpan = valueRange.endInclusive - valueRange.start
    val currentFraction = if (rangeSpan > 0f) {
        ((value - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerSeekBarDefaults.TouchTargetHeight)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(currentFraction, 0f..1f)
            }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isPressed = true
                                    val released = tryAwaitRelease()
                                    isPressed = false
                                    if (released) {
                                        currentOnValueChangeFinished()
                                    }
                                },
                                onTap = { offset ->
                                    currentOnValueChangeStarted()
                                    val range = currentValueRange
                                    val span = range.endInclusive - range.start
                                    val fraction = if (size.width > 0) (offset.x / size.width.toFloat()).coerceIn(0f, 1f) else 0f
                                    val newValue = if (span > 0f) (range.start + fraction * span).coerceIn(range) else range.start
                                    currentOnValueChange(newValue)
                                    currentOnValueChangeFinished()
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isPressed = false
                                    isDragged = true
                                    currentOnValueChangeStarted()
                                    val range = currentValueRange
                                    val span = range.endInclusive - range.start
                                    val fraction = if (size.width > 0) (offset.x / size.width.toFloat()).coerceIn(0f, 1f) else 0f
                                    val newValue = if (span > 0f) (range.start + fraction * span).coerceIn(range) else range.start
                                    currentOnValueChange(newValue)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val range = currentValueRange
                                    val span = range.endInclusive - range.start
                                    val fraction = if (size.width > 0) (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) else 0f
                                    val newValue = if (span > 0f) (range.start + fraction * span).coerceIn(range) else range.start
                                    currentOnValueChange(newValue)
                                },
                                onDragEnd = {
                                    isDragged = false
                                    currentOnValueChangeFinished()
                                },
                                onDragCancel = {
                                    isDragged = false
                                    currentOnValueChangeFinished()
                                },
                            )
                        }
                } else Modifier
            ),
    ) {
        val animatedMarkerStart = markerStartAnimatable.value

        if (isPixel) {
            if (size.width <= 0f) return@Canvas
            val fraction = progressFractionProvider().coerceIn(0f, 1f)
            val wavePos = pixelWavePhase.value
            val centerY = size.height * 0.5f

            val scale = pixelInteractionScale
            val targetPitchPx = 11.dp.toPx()
            val count = (size.width / targetPitchPx).roundToInt().coerceIn(22, 44)
            val approxStep = if (count > 1) size.width / count else size.width
            val maxBasePx = (approxStep * 0.72f).coerceIn(5.dp.toPx(), 10.dp.toPx())
            val edgeInset = maxBasePx * 0.5f
            val usableWidth = (size.width - maxBasePx).coerceAtLeast(0f)
            val stepX = if (count > 1) usableWidth / (count - 1) else 0f
            val maxPx = (maxBasePx * scale).coerceAtMost(
                minOf(
                    stepX.takeIf { it > 0f }?.times(0.88f) ?: (maxBasePx * scale),
                    size.height * 0.85f,
                ),
            )
            val basePx = maxPx * 0.625f

            val hasProgress = fraction > 0.001f
            val rawPos = fraction * (count - 1).coerceAtLeast(1)
            val fullIdx = rawPos.toInt().coerceIn(0, count - 1)
            val slotFrac = (rawPos - fullIdx).coerceIn(0f, 1f)
            val markerStartX = size.width * animatedMarkerStart
            val hasMarker = animatedMarkerStart < 0.999f

            val headColor = lerp(accentColor, Color.White, 0.45f)
            val tailColor = accentColor.copy(alpha = 0.42f)
            val unfilledColor = Color.White.copy(alpha = 0.22f)
            val markerUnfilledColor = accentColor.copy(alpha = 0.45f)

            for (i in 0 until count) {
                val cx = edgeInset + i * stepX
                val color: Color
                val pixelPx: Float
                if (!hasProgress) {
                    color = if (hasMarker && cx >= markerStartX) markerUnfilledColor else unfilledColor
                    pixelPx = basePx
                } else if (i < fullIdx) {
                    val trailT = if (fullIdx > 0) i.toFloat() / fullIdx else 1f
                    val wave = pixelWaveStrength(trailT, wavePos)
                    val nearHead = ((trailT - 0.85f) / 0.15f).coerceIn(0f, 1f)
                    val crest = maxOf(wave, nearHead * 0.55f)
                    val baseColor = lerp(tailColor, accentColor, (0.28f + 0.72f * trailT).coerceIn(0f, 1f))
                    color = lerp(baseColor, headColor, crest * 0.50f)
                    pixelPx = basePx + (maxPx - basePx) * crest
                } else if (i == fullIdx) {
                    val wave = pixelWaveStrength(1f, wavePos)
                    val handoff = ((slotFrac - 0.5f) / 0.5f).coerceIn(0f, 1f)
                    val headBaseColor = lerp(accentColor, headColor, 0.72f + 0.28f * wave)
                    color = lerp(headBaseColor, accentColor, handoff * 0.45f)
                    val headBasePx = maxPx * (0.94f + 0.06f * wave)
                    val settledPx = basePx + (maxPx - basePx) * maxOf(wave, 0.55f)
                    pixelPx = headBasePx + (settledPx - headBasePx) * handoff
                } else if (i == fullIdx + 1 && slotFrac > 0.02f) {
                    val targetUnfilled = if (hasMarker && cx >= markerStartX) markerUnfilledColor else unfilledColor
                    color = lerp(targetUnfilled, headColor, slotFrac)
                    pixelPx = basePx + (maxPx - basePx) * slotFrac
                } else {
                    color = if (hasMarker && cx >= markerStartX) markerUnfilledColor else unfilledColor
                    pixelPx = basePx
                }
                val halfPx = pixelPx * 0.5f
                drawRect(
                    color = color,
                    topLeft = Offset(cx - halfPx, centerY - halfPx),
                    size = Size(pixelPx, pixelPx),
                )
            }
            return@Canvas
        }

        val trackHeightPx = trackHeight.toPx()
        val top = (size.height - trackHeightPx) / 2f

        drawRoundRect(
            color = Color.White.copy(alpha = 0.2f),
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeightPx),
            cornerRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f),
        )

        if (animatedMarkerStart < 0.999f) {
            val startX = size.width * animatedMarkerStart
            drawRoundRect(
                color = accentColor.copy(alpha = 0.45f),
                topLeft = Offset(startX, top),
                size = Size(size.width - startX, trackHeightPx),
                cornerRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f),
            )
        }

        val fraction = progressFractionProvider()
        val fillWidth = size.width * fraction
        val cornerRadius = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)

        if (isStardust) {
            @Suppress("UNUSED_EXPRESSION")
            particleFrame

            val activeWidth = size.width.coerceAtLeast(1f)
            val activeBrush =
                if (stardustCache.activeBrush != null &&
                    stardustCache.cachedWidth == activeWidth &&
                    stardustCache.cachedAccent == accentColor
                ) {
                    stardustCache.activeBrush!!
                } else {
                    val brightExcess = ((accentColor.luminance() - 0.45f) / 0.55f).coerceIn(0f, 1f)
                    val startMul = 0.45f - brightExcess * 0.17f
                    val midMul = 1f - brightExcess * 0.48f
                    val endMul = 1f - brightExcess * 0.42f
                    val endColor = lerp(
                        lerp(Color.Black, accentColor, endMul),
                        Color.White,
                        0.08f * (1f - brightExcess),
                    )
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0f to lerp(Color.Black, accentColor, startMul),
                            0.60f to lerp(Color.Black, accentColor, midMul),
                            1f to endColor,
                        ),
                        startX = 0f,
                        endX = activeWidth,
                    ).also {
                        stardustCache.cachedWidth = activeWidth
                        stardustCache.cachedAccent = accentColor
                        stardustCache.activeBrush = it
                    }
                }

            val glowRadius = trackHeightPx * 0.65f
            val glowBrush =
                if (stardustCache.glowBrush != null && stardustCache.cachedGlowRadius == glowRadius) {
                    stardustCache.glowBrush!!
                } else {
                    Brush.radialGradient(
                        colors = stardustGlowColors,
                        center = Offset.Zero,
                        radius = glowRadius,
                    ).also {
                        stardustCache.cachedGlowRadius = glowRadius
                        stardustCache.glowBrush = it
                    }
                }

            if (stardustCache.cachedClipHeight != trackHeightPx || stardustCache.cachedClipWidth != size.width) {
                stardustCache.cachedClipHeight = trackHeightPx
                stardustCache.cachedClipWidth = size.width
                stardustCache.capsulePath.reset()
                stardustCache.capsulePath.addRoundRect(
                    RoundRect(0f, top, size.width, top + trackHeightPx, cornerRadius),
                )
            }

            clipPath(stardustCache.capsulePath) {
                if (fillWidth > 0.5f) {
                    drawRoundRect(
                        brush = activeBrush,
                        topLeft = Offset(0f, top),
                        size = Size(fillWidth, trackHeightPx),
                        cornerRadius = cornerRadius,
                    )
                    val baseParticleRadius = 1.4.dp.toPx()
                    val particleReveal = ((fraction - 0.04f) / 0.25f).coerceIn(0f, 1f)
                    if (particleReveal > 0f) {
                        val fadePx = trackHeightPx * 1.2f
                        clipRect(left = 0f, top = top, right = fillWidth, bottom = top + trackHeightPx) {
                            for (i in particles.indices) {
                                val p = particles[i]
                                val px = p.normX * size.width
                                if (px <= 0f || px >= fillWidth) continue
                                val leftFade = (px / fadePx).coerceIn(0f, 1f)
                                val rightFade = ((fillWidth - px) / fadePx).coerceIn(0f, 1f)
                                val yFade = (p.normY / 0.2f).coerceIn(0f, 1f) * ((1f - p.normY) / 0.2f).coerceIn(0f, 1f)
                                val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(p.phase))
                                val a = p.alpha * 0.85f * particleReveal * leftFade * rightFade * yFade * twinkle
                                if (a > 0.01f) {
                                    drawCircle(
                                        color = Color.White,
                                        radius = baseParticleRadius * p.radiusScale * (0.85f + 0.25f * twinkle),
                                        center = Offset(px, top + p.normY * trackHeightPx),
                                        alpha = a,
                                    )
                                }
                            }
                        }
                    }
                    val tipX = (fillWidth.coerceIn(0f, size.width) - trackHeightPx * 0.5f).coerceAtLeast(0f)
                    val centerY = size.height / 2f
                    translate(left = tipX, top = centerY) {
                        drawCircle(
                            brush = glowBrush,
                            radius = glowRadius,
                            center = Offset.Zero,
                        )
                        drawCircle(
                            color = Color.White,
                            radius = trackHeightPx * 0.32f,
                            center = Offset.Zero,
                        )
                    }
                }
            }
        } else {
            drawRoundRect(
                color = if (isInteracting) accentColor else Color.White,
                topLeft = Offset(0f, top),
                size = Size(fillWidth, trackHeightPx),
                cornerRadius = cornerRadius,
            )
        }
    }
}
