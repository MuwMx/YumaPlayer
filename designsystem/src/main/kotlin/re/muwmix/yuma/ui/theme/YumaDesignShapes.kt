// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class PixelCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    val stepPx: Float,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    constructor(
        topStart: Dp,
        topEnd: Dp,
        bottomEnd: Dp,
        bottomStart: Dp,
        step: Dp = 3.dp,
        density: Density? = null,
    ) : this(
        topStart = CornerSize(topStart),
        topEnd = CornerSize(topEnd),
        bottomEnd = CornerSize(bottomEnd),
        bottomStart = CornerSize(bottomStart),
        stepPx = computeStepPx(step, density),
    )

    constructor(
        corner: Dp,
        step: Dp = 3.dp,
        density: Density? = null,
    ) : this(corner, corner, corner, corner, step, density)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val w = size.width
        val h = size.height
        val quantizedStep = stepPx.roundToInt().coerceAtLeast(1).toFloat()
        val maxRadius = min(w, h) / 2f

        fun Float.toSnappedSteps(): Int {
            val rawPx = coerceIn(0f, maxRadius)
            if (rawPx <= 0f) return 0
            val steps = (rawPx / quantizedStep).roundToInt()
            val clampedPx = (steps * quantizedStep).coerceIn(0f, maxRadius)
            return (clampedPx / quantizedStep).toInt()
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

        val tl = tlSteps * quantizedStep
        val tr = trSteps * quantizedStep
        val br = brSteps * quantizedStep
        val bl = blSteps * quantizedStep

        val path = Path().apply {
            // Start at top edge after top-left corner
            moveTo(tl, 0f)
            // Top edge to start of top-right corner
            lineTo(w - tr, 0f)

            // Top-right corner (clockwise, top-to-bottom)
            if (trSteps > 0) {
                val insets = cornerInsets(trSteps)
                for (i in 0 until trSteps) {
                    val x = w - insets[i] * quantizedStep
                    lineTo(x, i * quantizedStep)
                    lineTo(x, (i + 1) * quantizedStep)
                }
                lineTo(w, tr)
            }

            // Right edge to start of bottom-right corner
            lineTo(w, h - br)

            // Bottom-right corner (clockwise, top-to-bottom)
            if (brSteps > 0) {
                val insets = cornerInsets(brSteps)
                for (i in brSteps - 1 downTo 0) {
                    val x = w - insets[i] * quantizedStep
                    val rowTop = h - (i + 1) * quantizedStep
                    val rowBottom = h - i * quantizedStep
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
                    val x = insets[i] * quantizedStep
                    val rowBottom = h - i * quantizedStep
                    val rowTop = h - (i + 1) * quantizedStep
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
                    val x = insets[i] * quantizedStep
                    val rowBottom = (i + 1) * quantizedStep
                    val rowTop = i * quantizedStep
                    lineTo(x, rowBottom)
                    lineTo(x, rowTop)
                }
                lineTo(tl, 0f)
            }

            close()
        }

        return Outline.Generic(path)
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): PixelCornerShape = PixelCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
        stepPx = stepPx,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PixelCornerShape) return false
        return topStart == other.topStart &&
            topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart &&
            stepPx == other.stepPx
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + stepPx.hashCode()
        return result
    }

    companion object {
        private fun computeStepPx(step: Dp, density: Density?): Float =
            (if (density != null) with(density) { step.toPx() } else step.value * 3f)
                .roundToInt()
                .coerceAtLeast(1)
                .toFloat()

        private val EmptyInsets = IntArray(0)
        private val InsetsCache: Array<IntArray> = Array(65) { steps ->
            if (steps <= 0) EmptyInsets else computeCornerInsets(steps)
        }

        private fun cornerInsets(steps: Int): IntArray = when {
            steps <= 0 -> EmptyInsets
            steps < InsetsCache.size -> InsetsCache[steps]
            else -> computeCornerInsets(steps)
        }

        /**
         * Horizontal inset in step units for each row from the outer edge (0) to the
         * straight edge (steps - 1), producing a crisp symmetric stair-step curve.
         */
        private fun computeCornerInsets(steps: Int): IntArray {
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
    val density = LocalDensity.current
    return remember(radius, pixelCorners, pixelStep, density) {
        if (pixelCorners) {
            PixelCornerShape(corner = radius.dp, step = pixelStep.dp, density = density)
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
    val density = LocalDensity.current
    return remember(radius, pixelCorners, pixelStep, density) {
        when {
            !pixelCorners && radius >= YumaDesignTokens.ARTIST_CIRCLE_THRESHOLD_DP -> CircleShape
            pixelCorners -> PixelCornerShape(corner = radius.dp, step = pixelStep.dp, density = density)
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
    alwaysSegmented: Boolean = false,
): Shape {
    val outer = radiusOverrideDp ?: tokens.cornerRadiusDp
    val cornerRadiusDp = tokens.cornerRadiusDp
    val grouped = alwaysSegmented || tokens.cardSpacingDp <= 0.01f
    val pixelCorners = tokens.pixelCornersEnabled
    val pixelStep = tokens.pixelStepDp
    val density = LocalDensity.current
    return remember(position, outer, cornerRadiusDp, grouped, alwaysSegmented, pixelCorners, pixelStep, horizontal, density) {
        val inner = when {
            !grouped -> outer
            pixelCorners -> 0f
            else -> (6f * (cornerRadiusDp / 16f)).coerceIn(0f, outer)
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
                density = density,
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

@Composable
fun Modifier.yumaHardShadow(
    shape: Shape,
    enabled: Boolean,
    offsetX: Dp = 4.dp,
    offsetY: Dp = 4.dp,
    color: Color = Color.Unspecified,
): Modifier {
    if (!enabled) return this
    val resolvedColor = if (color == Color.Unspecified) {
        val colorScheme = MaterialTheme.colorScheme
        val isDark = colorScheme.surface.luminance() < 0.5f
        if (isDark) {
            lerp(colorScheme.outline, colorScheme.primary, 0.35f).copy(alpha = 0.65f)
        } else {
            colorScheme.onSurface.copy(alpha = 0.42f)
        }
    } else {
        color
    }
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val dx = offsetX.toPx()
        val dy = offsetY.toPx()
        onDrawBehind {
            translate(left = dx, top = dy) {
                drawOutline(outline = outline, color = resolvedColor)
            }
        }
    }
}

@Composable
fun Modifier.yumaCoverBorder(
    shape: Shape,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Modifier {
    if (tokens.borderWidthDp <= 0f || tokens.surfaceBorderAlpha <= 0f) return this
    return this.border(
        width = tokens.borderWidthDp.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f)),
        shape = shape,
    )
}
