// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class PixelCornerShape(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomEnd: Dp,
    val bottomStart: Dp,
    val step: Dp = 3.dp,
) : Shape {

    constructor(corner: Dp, step: Dp = 3.dp) : this(corner, corner, corner, corner, step)

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val stepPx = with(density) { step.toPx() }.roundToInt().coerceAtLeast(1).toFloat()
        val maxRadius = min(w, h) / 2f

        fun Dp.toSnappedSteps(): Int {
            val rawPx = with(density) { toPx() }.coerceIn(0f, maxRadius)
            val steps = (rawPx / stepPx).roundToInt()
            val clampedPx = (steps * stepPx).coerceIn(0f, maxRadius)
            return (clampedPx / stepPx).toInt()
        }

        val tlSteps: Int
        val trSteps: Int
        val brSteps: Int
        val blSteps: Int
        if (layoutDirection == LayoutDirection.Ltr) {
            tlSteps = topStart.toSnappedSteps()
            trSteps = topEnd.toSnappedSteps()
            brSteps = bottomEnd.toSnappedSteps()
            blSteps = bottomStart.toSnappedSteps()
        } else {
            tlSteps = topEnd.toSnappedSteps()
            trSteps = topStart.toSnappedSteps()
            brSteps = bottomStart.toSnappedSteps()
            blSteps = bottomEnd.toSnappedSteps()
        }

        val tl = tlSteps * stepPx
        val tr = trSteps * stepPx
        val br = brSteps * stepPx
        val bl = blSteps * stepPx

        val path = Path().apply {
            // Start at top edge after top-left corner
            moveTo(tl, 0f)
            // Top edge to start of top-right corner
            lineTo(w - tr, 0f)

            // Top-right corner (clockwise, top-to-bottom)
            if (trSteps > 0) {
                val insets = cornerInsets(trSteps)
                for (i in 0 until trSteps) {
                    val x = w - insets[i] * stepPx
                    lineTo(x, i * stepPx)
                    lineTo(x, (i + 1) * stepPx)
                }
                lineTo(w, tr)
            }

            // Right edge to start of bottom-right corner
            lineTo(w, h - br)

            // Bottom-right corner (clockwise, top-to-bottom)
            if (brSteps > 0) {
                val insets = cornerInsets(brSteps)
                for (i in brSteps - 1 downTo 0) {
                    val x = w - insets[i] * stepPx
                    val rowTop = h - (i + 1) * stepPx
                    val rowBottom = h - i * stepPx
                    lineTo(x, rowTop)
                    lineTo(x, rowBottom)
                }
                lineTo(w - br, h)
            }

            // Bottom edge to start of bottom-left corner
            lineTo(bl, h)

            // Bottom-left corner (clockwise, bottom-to-top)
            if (blSteps > 0) {
                val insets = cornerInsets(blSteps)
                for (i in 0 until blSteps) {
                    val x = insets[i] * stepPx
                    val rowBottom = h - i * stepPx
                    val rowTop = h - (i + 1) * stepPx
                    lineTo(x, rowBottom)
                    lineTo(x, rowTop)
                }
                lineTo(0f, h - bl)
            }

            // Left edge to start of top-left corner
            lineTo(0f, tl)

            // Top-left corner (clockwise, bottom-to-top)
            if (tlSteps > 0) {
                val insets = cornerInsets(tlSteps)
                for (i in tlSteps - 1 downTo 0) {
                    val x = insets[i] * stepPx
                    val rowBottom = (i + 1) * stepPx
                    val rowTop = i * stepPx
                    lineTo(x, rowBottom)
                    lineTo(x, rowTop)
                }
                lineTo(tl, 0f)
            }

            close()
        }

        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PixelCornerShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            step == other.step
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + step.hashCode()
        return result
    }

    companion object {
        /**
         * Horizontal inset in step units for each row from the outer edge (0) to the
         * straight edge (steps - 1), producing a crisp symmetric stair-step curve.
         */
        private fun cornerInsets(steps: Int): IntArray {
            if (steps <= 0) return IntArray(0)
            if (steps == 1) return intArrayOf(1)
            val result = IntArray(steps)
            val r = steps.toDouble()
            for (i in 0 until steps) {
                val dy = r - i - 0.5
                val dx = sqrt((r * r - dy * dy).coerceAtLeast(0.0))
                result[i] = (steps - dx.roundToInt()).coerceIn(0, steps)
            }
            // Ensure the outermost row always forms a visible step notch
            if (result[0] == 0) result[0] = 1
            return result
        }
    }
}

@Composable
fun rememberYumaCardShape(
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    radiusOverrideDp: Float? = null,
): Shape {
    val radius = radiusOverrideDp ?: tokens.cornerRadiusDp
    val pixelCorners = tokens.pixelCornersEnabled
    val pixelStep = tokens.pixelStepDp
    return remember(radius, pixelCorners, pixelStep) {
        if (pixelCorners) {
            PixelCornerShape(corner = radius.dp, step = pixelStep.dp)
        } else {
            RoundedCornerShape(radius.dp)
        }
    }
}

@Composable
fun rememberYumaArtistShape(
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Shape {
    val radius = tokens.artistCornerRadiusDp
    val pixelCorners = tokens.pixelCornersEnabled
    val pixelStep = tokens.pixelStepDp
    return remember(radius, pixelCorners, pixelStep) {
        when {
            !pixelCorners && radius >= YumaDesignTokens.ARTIST_CIRCLE_THRESHOLD_DP -> CircleShape
            pixelCorners -> PixelCornerShape(corner = radius.dp, step = pixelStep.dp)
            else -> RoundedCornerShape(radius.dp)
        }
    }
}

@Composable
fun rememberYumaGroupedShape(
    position: YumaSegmentPosition,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    radiusOverrideDp: Float? = null,
    horizontal: Boolean = false,
): Shape {
    val outer = radiusOverrideDp ?: tokens.cornerRadiusDp
    val grouped = tokens.cardSpacingDp <= 0.01f
    val pixelCorners = tokens.pixelCornersEnabled
    val pixelStep = tokens.pixelStepDp
    return remember(position, outer, grouped, pixelCorners, pixelStep, horizontal) {
        val inner = when {
            !grouped -> outer
            pixelCorners -> 0f
            else -> 2f.coerceAtMost(outer)
        }

        val topStart: Float
        val topEnd: Float
        val bottomEnd: Float
        val bottomStart: Float

        if (!grouped || position == YumaSegmentPosition.Single) {
            topStart = outer
            topEnd = outer
            bottomEnd = outer
            bottomStart = outer
        } else if (horizontal) {
            when (position) {
                YumaSegmentPosition.First -> {
                    topStart = outer
                    topEnd = inner
                    bottomEnd = inner
                    bottomStart = outer
                }
                YumaSegmentPosition.Middle -> {
                    topStart = inner
                    topEnd = inner
                    bottomEnd = inner
                    bottomStart = inner
                }
                YumaSegmentPosition.Last -> {
                    topStart = inner
                    topEnd = outer
                    bottomEnd = outer
                    bottomStart = inner
                }
                YumaSegmentPosition.Single -> {
                    topStart = outer
                    topEnd = outer
                    bottomEnd = outer
                    bottomStart = outer
                }
            }
        } else {
            when (position) {
                YumaSegmentPosition.First -> {
                    topStart = outer
                    topEnd = outer
                    bottomEnd = inner
                    bottomStart = inner
                }
                YumaSegmentPosition.Middle -> {
                    topStart = inner
                    topEnd = inner
                    bottomEnd = inner
                    bottomStart = inner
                }
                YumaSegmentPosition.Last -> {
                    topStart = inner
                    topEnd = inner
                    bottomEnd = outer
                    bottomStart = outer
                }
                YumaSegmentPosition.Single -> {
                    topStart = outer
                    topEnd = outer
                    bottomEnd = outer
                    bottomStart = outer
                }
            }
        }

        if (pixelCorners) {
            PixelCornerShape(
                topStart = topStart.dp,
                topEnd = topEnd.dp,
                bottomEnd = bottomEnd.dp,
                bottomStart = bottomStart.dp,
                step = pixelStep.dp,
            )
        } else {
            RoundedCornerShape(
                topStart = topStart.dp,
                topEnd = topEnd.dp,
                bottomEnd = bottomEnd.dp,
                bottomStart = bottomStart.dp,
            )
        }
    }
}

fun Modifier.yumaHardShadow(
    shape: Shape,
    enabled: Boolean,
    offsetX: Dp = 4.dp,
    offsetY: Dp = 4.dp,
    color: Color = Color.Black.copy(alpha = 0.55f),
): Modifier {
    if (!enabled) return this
    return this.drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        translate(left = offsetX.toPx(), top = offsetY.toPx()) {
            drawOutline(outline = outline, color = color)
        }
    }
}
