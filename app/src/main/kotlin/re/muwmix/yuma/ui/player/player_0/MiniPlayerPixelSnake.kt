/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.theme.LocalYumaArtworkSurfaceColor
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import kotlin.math.abs

private const val SNAKE_SIDE_STEPS = 8
private const val SNAKE_PIXEL_COUNT = 28

// Precomputed clockwise stepped-corner coordinates starting at top-center (4, 0).
// The 4 extreme corners (0,0), (8,0), (8,8), (0,8) are omitted so all pixels stay
// strictly outside the 40.dp inner cover within the 4.dp outer margin.
private val SNAKE_GRID_X = intArrayOf(
    4, 5, 6, 7,
    8, 8, 8, 8, 8, 8, 8,
    7, 6, 5, 4, 3, 2, 1,
    0, 0, 0, 0, 0, 0, 0,
    1, 2, 3,
)

private val SNAKE_GRID_Y = intArrayOf(
    0, 0, 0, 0,
    1, 2, 3, 4, 5, 6, 7,
    8, 8, 8, 8, 8, 8, 8,
    7, 6, 5, 4, 3, 2, 1,
    0, 0, 0,
)

@Composable
internal fun Modifier.miniPlayerPixelSnake(
    progressProvider: () -> Float,
    isPlaying: Boolean,
    isVisible: Boolean,
): Modifier {
    val colorScheme = MaterialTheme.colorScheme
    val effectiveBg = LocalYumaArtworkSurfaceColor.current
        .takeOrElse { LocalYumaSurfaceColor.current }
        .takeOrElse { colorScheme.surfaceContainerHigh }
        .copy(alpha = 1f)
    val onBg = rememberYumaPixelOnColor(effectiveBg)
    val rawAccent = colorScheme.primary
    val contrastDiff = abs(rawAccent.luminance() - effectiveBg.luminance())
    val accentColor = if (contrastDiff < 0.35f) {
        lerp(rawAccent, onBg, 0.55f)
    } else {
        lerp(rawAccent, onBg, 0.20f)
    }
    val headColor = lerp(accentColor, onBg, 0.45f)
    val tailColor = lerp(effectiveBg, accentColor, 0.42f)
    val unfilledColor = onBg.copy(alpha = 0.28f)
    val startIdleColor = onBg.copy(alpha = 0.50f)
    val startAnchorColor = lerp(accentColor, onBg, 0.58f)
    val wavePhase = remember { Animatable(0f) }

    LaunchedEffect(isPlaying, isVisible) {
        if (isPlaying && isVisible) {
            while (true) {
                wavePhase.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = PixelWaveCycleMs,
                        easing = LinearEasing,
                    ),
                )
                wavePhase.snapTo(0f)
            }
        }
    }

    return this.drawBehind {
        val progress = progressProvider().coerceIn(0f, 1f)
        val hasProgress = progress > 0.001f
        val rawPos = pixelRawPosition(progress, SNAKE_PIXEL_COUNT)
        val fullIdx = pixelFullIndex(rawPos, SNAKE_PIXEL_COUNT)
        val slotFrac = pixelSlotFraction(rawPos, fullIdx)
        val wavePos = wavePhase.value

        val basePx = 2.4.dp.toPx()
        val maxPx = 3.8.dp.toPx()
        val startMinPx = 3.1.dp.toPx()
        val trackMarginPx = 4.dp.toPx()
        val halfTrack = trackMarginPx * 0.5f
        val stepX = (size.width - trackMarginPx).coerceAtLeast(1f) / SNAKE_SIDE_STEPS
        val stepY = (size.height - trackMarginPx).coerceAtLeast(1f) / SNAKE_SIDE_STEPS

        for (i in 0 until SNAKE_PIXEL_COUNT) {
            val centerX = halfTrack + SNAKE_GRID_X[i] * stepX
            val centerY = halfTrack + SNAKE_GRID_Y[i] * stepY

            val color: androidx.compose.ui.graphics.Color
            val pixelPx: Float
            when {
                !hasProgress -> {
                    color = if (i == 0) startIdleColor else unfilledColor
                    pixelPx = if (i == 0) startMinPx else basePx
                }

                i < fullIdx -> {
                    val trailT = if (fullIdx > 0) i.toFloat() / fullIdx.toFloat() else 1f
                    val wave = pixelWaveStrength(trailT, wavePos)
                    val nearHead = ((i - (fullIdx - 3)).toFloat() / 3f).coerceIn(0f, 1f)
                    val crest = maxOf(wave, nearHead * 0.55f)
                    val baseColor = lerp(tailColor, accentColor, (0.28f + 0.72f * trailT).coerceIn(0f, 1f))
                    val waveColor = lerp(baseColor, headColor, crest * 0.55f)
                    color = if (i == 0) lerp(waveColor, startAnchorColor, 0.50f) else waveColor
                    val scaledPx = basePx + (maxPx - basePx) * crest
                    pixelPx = if (i == 0) maxOf(scaledPx, startMinPx) else scaledPx
                }

                i == fullIdx -> {
                    val wave = pixelWaveStrength(1f, wavePos)
                    val handoff = pixelHeadHandoff(slotFrac)
                    val headBaseColor = lerp(accentColor, headColor, 0.72f + 0.28f * wave)
                    val blendedHeadColor = lerp(headBaseColor, accentColor, handoff * 0.45f)
                    color = if (i == 0) lerp(blendedHeadColor, startAnchorColor, 0.50f * handoff) else blendedHeadColor
                    val headBasePx = basePx + (maxPx - basePx) * (0.78f + 0.22f * wave)
                    val settledPx = basePx + (maxPx - basePx) * maxOf(wave, 0.55f)
                    val scaledPx = headBasePx + (settledPx - headBasePx) * handoff
                    pixelPx = if (i == 0) maxOf(scaledPx, startMinPx) else scaledPx
                }

                i == fullIdx + 1 && slotFrac > 0.02f -> {
                    color = lerp(unfilledColor, headColor, slotFrac)
                    pixelPx = basePx + (maxPx - basePx) * slotFrac
                }

                else -> {
                    color = unfilledColor
                    pixelPx = basePx
                }
            }

            val halfPx = pixelPx * 0.5f
            drawRect(
                color = color,
                topLeft = Offset(centerX - halfPx, centerY - halfPx),
                size = Size(pixelPx, pixelPx),
            )
        }
    }
}
