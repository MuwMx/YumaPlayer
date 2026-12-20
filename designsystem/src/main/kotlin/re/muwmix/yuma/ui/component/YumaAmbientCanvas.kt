/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import re.muwmix.yuma.ui.theme.LocalDisableAnimations
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews

enum class YumaCanvasPreset { None, AuroraField, PixelSnow, AuroraSnow, SignalFlow, DotGrid }

@Immutable
private data class SnowParticle(
    val baseX: Float,
    val startY: Float,
    val sizeDp: Float,
    val speedY: Float,
    val swayFreq: Float,
    val swayAmpDp: Float,
    val swayPhase: Float,
    val alpha: Float,
)

private const val SNOW_PARTICLE_COUNT = 44
private const val TICK_INTERVAL_NS = 33_000_000L
private const val MAX_TICK_DT_SEC = 0.1f
private const val DOT_GRID_BUCKET_COUNT = 8
private const val TIME_WRAP_SEC = 3600f
private const val SIGNAL_ROW_COUNT = 6

private val PureBlackColor = Color(0xFF000000)

private val AuroraFallbackColors = listOf(
    Color(0xFF5B8DEF),
    Color(0xFF9B7EDE),
    Color(0xFF3EC6B8),
    Color(0xFFF2A65A),
)

private fun Color.isMutedNeutral(): Boolean {
    val maxChannel = maxOf(red, green, blue)
    val minChannel = minOf(red, green, blue)
    return maxChannel - minChannel < 0.07f
}

private fun createSnowPool(): Array<SnowParticle> = Array(SNOW_PARTICLE_COUNT) { index ->
    val h1 = ((index * 2654435761L) and 0xFFFFL) / 65535f
    val h2 = (((index + 17) * 2246822519L) and 0xFFFFL) / 65535f
    val h3 = (((index + 53) * 3266489917L) and 0xFFFFL) / 65535f
    SnowParticle(
        baseX = h1,
        startY = h2,
        sizeDp = 2f + h3 * 2f,
        speedY = 0.07f + h1 * 0.08f,
        swayFreq = 0.8f + h2 * 0.9f,
        swayAmpDp = 6f + h3 * 10f,
        swayPhase = h1 * 6.28318f,
        alpha = 0.22f + h2 * 0.36f,
    )
}

@Composable
fun YumaAmbientCanvas(
    preset: YumaCanvasPreset,
    isPlaying: Boolean,
    pureBlack: Boolean,
    isObscured: Boolean,
    modifier: Modifier = Modifier,
    brightness: Float = 0.5f,
    dotGridWave: Boolean = false,
) {
    val disableAnimations = LocalDisableAnimations.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentIsPlaying by rememberUpdatedState(isPlaying)

    val timeState = remember { mutableFloatStateOf(0f) }
    val playBlendState = remember { mutableFloatStateOf(if (isPlaying) 1f else 0f) }
    val snowPool = remember { createSnowPool() }

    val shouldAnimate = preset != YumaCanvasPreset.None &&
        (preset != YumaCanvasPreset.DotGrid || dotGridWave) &&
        !isObscured &&
        !disableAnimations

    LaunchedEffect(lifecycleOwner, shouldAnimate, preset) {
        if (!shouldAnimate) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastTickNanos = -1L
            while (true) {
                val frameNanos = withFrameNanos { it }
                if (lastTickNanos < 0L) {
                    lastTickNanos = frameNanos
                    continue
                }
                val elapsedNs = frameNanos - lastTickNanos
                if (elapsedNs < TICK_INTERVAL_NS) continue
                lastTickNanos = frameNanos

                val targetPlay = if (currentIsPlaying) 1f else 0f
                val nextBlend = playBlendState.floatValue + (targetPlay - playBlendState.floatValue) * 0.08f
                playBlendState.floatValue = nextBlend

                val speedScale = if (preset == YumaCanvasPreset.DotGrid) {
                    1f
                } else {
                    0.45f + nextBlend * 0.55f
                }
                val tickDtSec = (elapsedNs * 1e-9f).coerceIn(0f, MAX_TICK_DT_SEC)
                timeState.floatValue = (timeState.floatValue + tickDtSec * speedScale) % TIME_WRAP_SEC
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val brightnessFactor = brightness.coerceIn(0f, 1.5f)
    val primaryColor = colorScheme.primary
    val secondaryColor = colorScheme.secondary
    val tertiaryColor = colorScheme.tertiary
    val containerColor = colorScheme.primaryContainer
    val hasDynamicPalette = !primaryColor.isMutedNeutral() || !secondaryColor.isMutedNeutral() ||
        !tertiaryColor.isMutedNeutral() || !containerColor.isMutedNeutral()
    val backgroundColor = if (pureBlack && !hasDynamicPalette) PureBlackColor else colorScheme.background
    val auroraColors = listOf(primaryColor, secondaryColor, tertiaryColor, containerColor).mapIndexed { index, color ->
        if (color.isMutedNeutral()) AuroraFallbackColors[index] else color
    }
    val snowColor = colorScheme.onBackground
    val signalColor = colorScheme.primary
    val dotGridColor = colorScheme.onSurface.copy(alpha = (0.10f * brightnessFactor).coerceIn(0f, 1f))
    val dotGridWaveColor = primaryColor.copy(alpha = (0.55f * brightnessFactor).coerceIn(0f, 1f))

    Box(
        modifier = modifier
            .clipToBounds()
            .drawWithCache {
                val blobRadius = max(size.width, size.height).coerceAtLeast(1f) * 0.55f
                val blobAlpha = ((if (pureBlack && !hasDynamicPalette) 0.18f else 0.24f) * brightnessFactor).coerceIn(0f, 1f)
                val auroraBrushes = listOf(
                    auroraColors[0].copy(alpha = blobAlpha),
                    auroraColors[1].copy(alpha = blobAlpha * 0.85f),
                    auroraColors[2].copy(alpha = blobAlpha * 0.8f),
                    auroraColors[3].copy(alpha = blobAlpha * 0.7f),
                ).map { centerColor ->
                    Brush.radialGradient(
                        colors = listOf(centerColor, centerColor.copy(alpha = 0f)),
                        center = Offset.Zero,
                        radius = blobRadius,
                    )
                }

                val stepPx = 14.dp.toPx().coerceAtLeast(4f)
                val dotRadiusPx = 1.8.dp.toPx()
                val cols = (size.width / stepPx).toInt().coerceAtLeast(1)
                val rowSpacing = size.height / (SIGNAL_ROW_COUNT + 1)
                val baseAmpPx = 6.dp.toPx()
                val activeAmpPx = 16.dp.toPx()

                val dotGridStepPx = 18.dp.toPx().coerceAtLeast(4f)
                val dotGridRadiusPx = 1.5.dp.toPx()
                val dotGridDiameterPx = dotGridRadiusPx * 2f
                val dotGridCols = (size.width / dotGridStepPx).toInt()
                val dotGridRows = (size.height / dotGridStepPx).toInt()
                val dotGridColCount = dotGridCols + 1
                val dotGridDotCount = dotGridColCount * (dotGridRows + 1)
                val dotGridHalfStep = dotGridStepPx * 0.5f
                val dotGridOffsets: List<Offset> = List(dotGridDotCount) { index ->
                    val row = index / dotGridColCount
                    val col = index % dotGridColCount
                    Offset(col * dotGridStepPx + dotGridHalfStep, row * dotGridStepPx + dotGridHalfStep)
                }
                val dotGridPhases = FloatArray(dotGridDotCount) { index ->
                    val row = index / dotGridColCount
                    val col = index % dotGridColCount
                    col * 0.22f + row * 0.18f
                }
                val dotGridBucketColors = Array(DOT_GRID_BUCKET_COUNT) { bucket ->
                    lerp(dotGridColor, dotGridWaveColor, bucket / (DOT_GRID_BUCKET_COUNT - 1).toFloat())
                }
                val dotGridBucketDiameters = FloatArray(DOT_GRID_BUCKET_COUNT) { bucket ->
                    val highlight = bucket / (DOT_GRID_BUCKET_COUNT - 1).toFloat()
                    dotGridDiameterPx * (1f + highlight * 0.7f)
                }
                val dotGridBuckets = Array(DOT_GRID_BUCKET_COUNT) { bucket ->
                    val capacity = if (bucket == 0) dotGridDotCount else dotGridDotCount / DOT_GRID_BUCKET_COUNT + 1
                    ArrayList<Offset>(capacity)
                }

                onDrawBehind {
                    drawRect(color = backgroundColor)
                    if (preset == YumaCanvasPreset.None) return@onDrawBehind

                    fun drawAurora(t: Float) {
                        for (i in 0 until 4) {
                            val phase = i * 1.57f
                            val cx = size.width * (0.5f + 0.30f * cos(t * (0.42f + i * 0.09f) + phase))
                            val cy = size.height * (0.5f + 0.28f * sin(t * (0.34f + i * 0.08f) + phase * 1.3f))
                            withTransform({ translate(cx, cy) }) {
                                drawCircle(
                                    brush = auroraBrushes[i],
                                    radius = blobRadius,
                                    center = Offset.Zero,
                                    blendMode = BlendMode.Plus,
                                )
                            }
                        }
                    }

                    fun drawSnow(t: Float) {
                        for (i in 0 until SNOW_PARTICLE_COUNT) {
                            val p = snowPool[i]
                            val yFrac = (p.startY + t * p.speedY) % 1f
                            val xPx = p.baseX * size.width +
                                sin(t * p.swayFreq + p.swayPhase) * p.swayAmpDp * density
                            val yPx = yFrac * size.height
                            val pxSize = p.sizeDp * density
                            drawRect(
                                color = snowColor.copy(alpha = (p.alpha * brightnessFactor).coerceIn(0f, 1f)),
                                topLeft = Offset(xPx, yPx),
                                size = Size(pxSize, pxSize),
                            )
                        }
                    }

                    when (preset) {
                        YumaCanvasPreset.None -> Unit
                        YumaCanvasPreset.AuroraField -> drawAurora(timeState.floatValue)
                        YumaCanvasPreset.PixelSnow -> drawSnow(timeState.floatValue)
                        YumaCanvasPreset.AuroraSnow -> {
                            val t = timeState.floatValue
                            drawAurora(t)
                            drawSnow(t)
                        }

                        YumaCanvasPreset.SignalFlow -> {
                            val t = timeState.floatValue
                            val playBlend = playBlendState.floatValue
                            val speed = 1.2f + playBlend * 2.4f
                            val amplitude = baseAmpPx + playBlend * activeAmpPx
                            for (row in 0 until SIGNAL_ROW_COUNT) {
                                val baseY = rowSpacing * (row + 1)
                                for (col in 0..cols) {
                                    val x = col * stepPx + stepPx * 0.5f
                                    val wave = sin(col * 0.35f + t * speed + row * 0.75f)
                                    val y = baseY + wave * amplitude
                                    val alpha = (0.14f + playBlend * 0.24f) + 0.12f * ((wave + 1f) * 0.5f)
                                    drawCircle(
                                        color = signalColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                                        radius = dotRadiusPx,
                                        center = Offset(x, y),
                                    )
                                }
                            }
                        }

                        YumaCanvasPreset.DotGrid -> {
                            if (!dotGridWave) {
                                if (dotGridOffsets.isNotEmpty()) {
                                    drawPoints(
                                        points = dotGridOffsets,
                                        pointMode = PointMode.Points,
                                        color = dotGridColor,
                                        strokeWidth = dotGridDiameterPx,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            } else {
                                for (bucket in dotGridBuckets) bucket.clear()
                                val tPhase = timeState.floatValue * 1.15f
                                for (index in 0 until dotGridDotCount) {
                                    val wave = sin(dotGridPhases[index] - tPhase)
                                    val highlight = ((wave - 0.55f) * 2.2222223f).coerceIn(0f, 1f)
                                    val bucket = (highlight * 7f + 0.5f).toInt().coerceIn(0, DOT_GRID_BUCKET_COUNT - 1)
                                    dotGridBuckets[bucket].add(dotGridOffsets[index])
                                }
                                for (bucket in 0 until DOT_GRID_BUCKET_COUNT) {
                                    val points = dotGridBuckets[bucket]
                                    if (points.isNotEmpty()) {
                                        drawPoints(
                                            points = points,
                                            pointMode = PointMode.Points,
                                            color = dotGridBucketColors[bucket],
                                            strokeWidth = dotGridBucketDiameters[bucket],
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
    )
}

@ThemePreviews
@Composable
private fun YumaAmbientCanvasPreview() {
    TestThemeWrapper {
        Column(modifier = Modifier.padding(12.dp)) {
            YumaAmbientCanvas(
                preset = YumaCanvasPreset.AuroraField,
                isPlaying = true,
                pureBlack = false,
                isObscured = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
            )
            YumaAmbientCanvas(
                preset = YumaCanvasPreset.PixelSnow,
                isPlaying = true,
                pureBlack = true,
                isObscured = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
            )
            YumaAmbientCanvas(
                preset = YumaCanvasPreset.SignalFlow,
                isPlaying = true,
                pureBlack = false,
                isObscured = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
            )
        }
    }
}
