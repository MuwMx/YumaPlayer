/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

private const val SNAKE_SIDE_STEPS = 8
private const val SNAKE_PIXEL_COUNT = SNAKE_SIDE_STEPS * 4
private const val SNAKE_HALF_SIDE = SNAKE_SIDE_STEPS / 2
private const val BREATH_HALF_CYCLE_MS = 1200

// Precomputed clockwise grid coordinates starting at top-center (4, 0) to avoid draw-phase allocations.
private val SNAKE_GRID_X = IntArray(SNAKE_PIXEL_COUNT) { index ->
    when {
        index < SNAKE_HALF_SIDE -> SNAKE_HALF_SIDE + index
        index < SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS -> SNAKE_SIDE_STEPS
        index < SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS * 2 -> SNAKE_SIDE_STEPS - (index - (SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS))
        index < SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS * 3 -> 0
        else -> index - (SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS * 3)
    }
}

private val SNAKE_GRID_Y = IntArray(SNAKE_PIXEL_COUNT) { index ->
    when {
        index < SNAKE_HALF_SIDE -> 0
        index < SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS -> index - SNAKE_HALF_SIDE
        index < SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS * 2 -> SNAKE_SIDE_STEPS
        index < SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS * 3 -> SNAKE_SIDE_STEPS - (index - (SNAKE_HALF_SIDE + SNAKE_SIDE_STEPS * 2))
        else -> 0
    }
}

@Composable
internal fun Modifier.miniPlayerPixelSnake(
    progressProvider: () -> Float,
    isPlaying: Boolean,
    isVisible: Boolean,
): Modifier {
    val colorScheme = MaterialTheme.colorScheme
    val accentColor = colorScheme.primary
    val tailColor = lerp(colorScheme.surfaceContainerHigh, accentColor, 0.35f)
    val unfilledColor = colorScheme.onSurface.copy(alpha = 0.14f)
    val breath = remember { Animatable(0f) }

    LaunchedEffect(isPlaying, isVisible) {
        if (isPlaying && isVisible) {
            while (true) {
                breath.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = BREATH_HALF_CYCLE_MS, easing = FastOutSlowInEasing),
                )
                breath.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = BREATH_HALF_CYCLE_MS, easing = FastOutSlowInEasing),
                )
            }
        }
    }

    return this.drawBehind {
        val progress = progressProvider().coerceIn(0f, 1f)
        val filledCount = (progress * SNAKE_PIXEL_COUNT).toInt().coerceIn(0, SNAKE_PIXEL_COUNT)
        val headIndex = if (filledCount > 0) filledCount - 1 else -1
        val pulse = breath.value

        val pixelPx = 3.dp.toPx()
        val inset = ((4.dp.toPx() - pixelPx) * 0.5f).coerceAtLeast(0f)
        val stepX = (size.width - inset * 2f - pixelPx).coerceAtLeast(1f) / SNAKE_SIDE_STEPS
        val stepY = (size.height - inset * 2f - pixelPx).coerceAtLeast(1f) / SNAKE_SIDE_STEPS
        val pixelSize = Size(pixelPx, pixelPx)

        for (i in 0 until SNAKE_PIXEL_COUNT) {
            val left = inset + SNAKE_GRID_X[i] * stepX
            val top = inset + SNAKE_GRID_Y[i] * stepY
            val color = when {
                i == headIndex -> lerp(accentColor, Color.White, 0.24f + 0.18f * pulse)
                i < headIndex -> {
                    val trailT = if (headIndex > 0) i.toFloat() / headIndex.toFloat() else 1f
                    val breathBoost = 0.14f * pulse * trailT
                    lerp(tailColor, accentColor, (0.25f + 0.75f * trailT + breathBoost).coerceIn(0f, 1f))
                }
                else -> unfilledColor
            }
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = pixelSize,
            )
        }
    }
}
