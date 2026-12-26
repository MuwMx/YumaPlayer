/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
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
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w <= 0 || h <= 0) return Outline.Rectangle(Rect.Zero)
        val stepPxInt = quantizePixelStepPx(stepPx)
        val quantizedStep = stepPxInt.toFloat()
        val maxRadiusPx = min(w, h) / 2
        val wf = w.toFloat()
        val hf = h.toFloat()

        fun Float.toSnappedSteps(): Int =
            computeSnappedCornerSteps(this, stepPxInt, maxRadiusPx)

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
            moveTo(tl, 0f)
            lineTo(wf - tr, 0f)

            if (trSteps > 0) {
                val insets = cornerInsets(trSteps)
                for (i in 0 until trSteps) {
                    val x = wf - insets[i] * quantizedStep
                    lineTo(x, i * quantizedStep)
                    lineTo(x, (i + 1) * quantizedStep)
                }
                lineTo(wf, tr)
            }

            lineTo(wf, hf - br)

            if (brSteps > 0) {
                val insets = cornerInsets(brSteps)
                for (i in brSteps - 1 downTo 0) {
                    val x = wf - insets[i] * quantizedStep
                    val rowTop = hf - (i + 1) * quantizedStep
                    val rowBottom = hf - i * quantizedStep
                    lineTo(x, rowTop)
                    lineTo(x, rowBottom)
                }
                lineTo(wf - br, hf)
            }

            lineTo(bl, hf)

            if (blSteps > 0) {
                val insets = cornerInsets(blSteps)
                for (i in 0 until blSteps) {
                    val x = insets[i] * quantizedStep
                    val rowBottom = hf - i * quantizedStep
                    val rowTop = hf - (i + 1) * quantizedStep
                    lineTo(x, rowBottom)
                    lineTo(x, rowTop)
                }
                lineTo(0f, hf - bl)
            }

            lineTo(0f, tl)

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
        internal fun computeStepPx(step: Dp, density: Density?): Float =
            quantizePixelStepPx(if (density != null) with(density) { step.toPx() } else step.value * 3f).toFloat()

        private val EmptyInsets = IntArray(0)
        private val InsetsCache: Array<IntArray> = Array(65) { steps ->
            if (steps <= 0) EmptyInsets else computeCornerInsets(steps)
        }

        internal fun cornerInsets(steps: Int): IntArray = when {
            steps <= 0 -> EmptyInsets
            steps < InsetsCache.size -> InsetsCache[steps]
            else -> computeCornerInsets(steps)
        }

        private fun computeCornerInsets(steps: Int): IntArray {
            if (steps == 1) return intArrayOf(1)
            val result = IntArray(steps)
            val r = steps.toDouble()
            for (i in 0 until steps) {
                val dy = r - i - 0.5
                val dx = sqrt((r * r - dy * dy).coerceAtLeast(0.0))
                result[i] = (steps - dx.roundToInt()).coerceIn(0, steps)
            }
            if (result[0] == 0) result[0] = 1
            return result
        }
    }
}

internal class PixelBoxGeometry(
    val widthPx: Int,
    val heightPx: Int,
    val stepPx: Int,
    val tlSteps: Int,
    val trSteps: Int,
    val brSteps: Int,
    val blSteps: Int,
    val tlInsets: IntArray,
    val trInsets: IntArray,
    val brInsets: IntArray,
    val blInsets: IntArray,
)

internal fun quantizePixelStepPx(stepPx: Float): Int =
    stepPx.roundToInt().coerceAtLeast(1)

internal fun computeSnappedCornerSteps(
    rawRadiusPx: Float,
    stepPx: Int,
    maxRadiusPx: Int,
): Int {
    val maxSteps = maxRadiusPx / stepPx
    if (rawRadiusPx <= 0f || maxSteps <= 0) return 0
    val clampedRaw = rawRadiusPx.coerceIn(0f, maxRadiusPx.toFloat())
    return (clampedRaw / stepPx).roundToInt().coerceIn(0, maxSteps)
}

internal fun computePixelBoxGeometry(
    size: Size,
    density: Density,
    layoutDirection: LayoutDirection,
    stepDp: Float,
    topStartDp: Float,
    topEndDp: Float,
    bottomEndDp: Float,
    bottomStartDp: Float,
): PixelBoxGeometry? {
    val w = size.width.roundToInt()
    val h = size.height.roundToInt()
    if (w <= 0 || h <= 0) return null

    val stepPx = quantizePixelStepPx(with(density) { stepDp.dp.toPx() })
    val maxRadiusPx = min(w, h) / 2

    fun dpToSteps(radiusDp: Float): Int =
        computeSnappedCornerSteps(with(density) { radiusDp.dp.toPx() }, stepPx, maxRadiusPx)

    val tlSteps: Int
    val trSteps: Int
    val brSteps: Int
    val blSteps: Int
    if (layoutDirection == LayoutDirection.Ltr) {
        tlSteps = dpToSteps(topStartDp)
        trSteps = dpToSteps(topEndDp)
        brSteps = dpToSteps(bottomEndDp)
        blSteps = dpToSteps(bottomStartDp)
    } else {
        tlSteps = dpToSteps(topEndDp)
        trSteps = dpToSteps(topStartDp)
        brSteps = dpToSteps(bottomStartDp)
        blSteps = dpToSteps(bottomEndDp)
    }

    return PixelBoxGeometry(
        widthPx = w,
        heightPx = h,
        stepPx = stepPx,
        tlSteps = tlSteps,
        trSteps = trSteps,
        brSteps = brSteps,
        blSteps = blSteps,
        tlInsets = PixelCornerShape.cornerInsets(tlSteps),
        trInsets = PixelCornerShape.cornerInsets(trSteps),
        brInsets = PixelCornerShape.cornerInsets(brSteps),
        blInsets = PixelCornerShape.cornerInsets(blSteps),
    )
}

internal data class YumaPixelRectShape(
    val topStartDp: Float,
    val topEndDp: Float,
    val bottomEndDp: Float,
    val bottomStartDp: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = Outline.Rectangle(Rect(Offset.Zero, size))
}

internal fun resolvePixelCornerRadii(
    shape: Shape,
    size: Size,
    density: Density,
    fallbackRadiusDp: Float,
): FloatArray {
    if (shape is YumaPixelRectShape) {
        return floatArrayOf(shape.topStartDp, shape.topEndDp, shape.bottomEndDp, shape.bottomStartDp)
    }
    if (shape is CornerBasedShape) {
        val densityPx = density.density.coerceAtLeast(0.001f)
        val ts = shape.topStart.toPx(size, density) / densityPx
        val te = shape.topEnd.toPx(size, density) / densityPx
        val be = shape.bottomEnd.toPx(size, density) / densityPx
        val bs = shape.bottomStart.toPx(size, density) / densityPx
        return floatArrayOf(ts, te, be, bs)
    }
    return floatArrayOf(fallbackRadiusDp, fallbackRadiusDp, fallbackRadiusDp, fallbackRadiusDp)
}
