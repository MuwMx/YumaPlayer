// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.modifier.modifierLocalConsumer
import androidx.compose.ui.modifier.modifierLocalOf
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

val LocalYumaSurfaceColor = compositionLocalOf { Color.Unspecified }

val LocalYumaInPixelGroup = compositionLocalOf { false }

@Composable
fun rememberYumaPixelActiveSurfaceColor(): Color {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    val accent = MaterialTheme.colorScheme.primaryContainer
    return lerp(base, accent, 0.55f).copy(alpha = 1f)
}

internal val ModifierLocalYumaPressOffset = modifierLocalOf<() -> Offset> { { Offset.Zero } }

internal class YumaPressOffsetHolder {
    var provider: () -> Offset = { Offset.Zero }
}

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
        internal fun computeStepPx(step: Dp, density: Density?): Float =
            (if (density != null) with(density) { step.toPx() } else step.value * 3f)
                .roundToInt()
                .coerceAtLeast(1)
                .toFloat()

        private val EmptyInsets = IntArray(0)
        private val InsetsCache: Array<IntArray> = Array(65) { steps ->
            if (steps <= 0) EmptyInsets else computeCornerInsets(steps)
        }

        internal fun cornerInsets(steps: Int): IntArray = when {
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

    val stepPx = with(density) { stepDp.dp.toPx() }.roundToInt().coerceAtLeast(1)
    val maxRadiusPx = min(w, h) / 2
    val maxSteps = maxRadiusPx / stepPx

    fun dpToSteps(radiusDp: Float): Int {
        if (radiusDp <= 0f || maxSteps <= 0) return 0
        val rawPx = with(density) { radiusDp.dp.toPx() }.coerceIn(0f, maxRadiusPx.toFloat())
        if (rawPx <= 0f) return 0
        return (rawPx / stepPx).roundToInt().coerceIn(0, maxSteps)
    }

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

internal fun DrawScope.drawPixelFill(
    geometry: PixelBoxGeometry,
    color: Color,
) {
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx
    val topRows = max(geometry.tlSteps, geometry.trSteps)
    val bottomRows = max(geometry.blSteps, geometry.brSteps)
    val midTop = (topRows * s).coerceAtMost(h)
    val midBottom = (h - bottomRows * s).coerceAtLeast(midTop)

    for (i in 0 until topRows) {
        val y0 = i * s
        val y1 = ((i + 1) * s).coerceAtMost(midTop)
        val left = if (i < geometry.tlSteps) geometry.tlInsets[i] * s else 0
        val right = w - if (i < geometry.trSteps) geometry.trInsets[i] * s else 0
        if (right > left && y1 > y0) {
            drawRect(
                color = color,
                topLeft = Offset(left.toFloat(), y0.toFloat()),
                size = Size((right - left).toFloat(), (y1 - y0).toFloat()),
            )
        }
    }

    if (midBottom > midTop) {
        drawRect(
            color = color,
            topLeft = Offset(0f, midTop.toFloat()),
            size = Size(w.toFloat(), (midBottom - midTop).toFloat()),
        )
    }

    for (i in 0 until bottomRows) {
        val y0 = (h - (i + 1) * s).coerceAtLeast(midBottom)
        val y1 = h - i * s
        val left = if (i < geometry.blSteps) geometry.blInsets[i] * s else 0
        val right = w - if (i < geometry.brSteps) geometry.brInsets[i] * s else 0
        if (right > left && y1 > y0) {
            drawRect(
                color = color,
                topLeft = Offset(left.toFloat(), y0.toFloat()),
                size = Size((right - left).toFloat(), (y1 - y0).toFloat()),
            )
        }
    }
}

internal fun DrawScope.drawPixelCornerMasks(
    geometry: PixelBoxGeometry,
    maskColor: Color,
) {
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx

    for (i in 0 until geometry.tlSteps) {
        val inset = geometry.tlInsets[i] * s
        if (inset > 0) {
            drawRect(
                color = maskColor,
                topLeft = Offset(0f, (i * s).toFloat()),
                size = Size(inset.toFloat(), s.toFloat()),
            )
        }
    }
    for (i in 0 until geometry.trSteps) {
        val inset = geometry.trInsets[i] * s
        if (inset > 0) {
            drawRect(
                color = maskColor,
                topLeft = Offset((w - inset).toFloat(), (i * s).toFloat()),
                size = Size(inset.toFloat(), s.toFloat()),
            )
        }
    }
    for (i in 0 until geometry.blSteps) {
        val inset = geometry.blInsets[i] * s
        if (inset > 0) {
            drawRect(
                color = maskColor,
                topLeft = Offset(0f, (h - (i + 1) * s).toFloat()),
                size = Size(inset.toFloat(), s.toFloat()),
            )
        }
    }
    for (i in 0 until geometry.brSteps) {
        val inset = geometry.brInsets[i] * s
        if (inset > 0) {
            drawRect(
                color = maskColor,
                topLeft = Offset((w - inset).toFloat(), (h - (i + 1) * s).toFloat()),
                size = Size(inset.toFloat(), s.toFloat()),
            )
        }
    }
}

internal fun DrawScope.drawPixelTopHighlight(
    geometry: PixelBoxGeometry,
    highlightColor: Color,
    borderPx: Int,
) {
    val w = geometry.widthPx
    val s = geometry.stepPx
    val highlightH = (s / 2).coerceAtLeast(1).coerceAtMost(borderPx.coerceAtLeast(1))
    val y = borderPx.coerceAtLeast(0)
    if (y + highlightH > geometry.heightPx) return
    val rowIdx = y / s
    val leftInset = if (rowIdx < geometry.tlSteps) geometry.tlInsets[rowIdx] * s else 0
    val rightInset = if (rowIdx < geometry.trSteps) geometry.trInsets[rowIdx] * s else 0
    val left = leftInset + borderPx
    val right = w - rightInset - borderPx
    if (right > left) {
        drawRect(
            color = highlightColor,
            topLeft = Offset(left.toFloat(), y.toFloat()),
            size = Size((right - left).toFloat(), highlightH.toFloat()),
        )
    }
}

internal fun DrawScope.drawPixelBorder(
    geometry: PixelBoxGeometry,
    borderColor: Color,
    borderPx: Int,
) {
    if (borderPx <= 0 || borderColor.alpha <= 0f) return
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx
    val b = borderPx.coerceAtMost(min(w, h) / 2).coerceAtLeast(1)

    val tl = geometry.tlSteps * s
    val tr = geometry.trSteps * s
    val br = geometry.brSteps * s
    val bl = geometry.blSteps * s

    // Straight edges
    if (w - tl - tr > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset(tl.toFloat(), 0f),
            size = Size((w - tl - tr).toFloat(), b.toFloat()),
        )
    }
    if (w - bl - br > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset(bl.toFloat(), (h - b).toFloat()),
            size = Size((w - bl - br).toFloat(), b.toFloat()),
        )
    }
    if (h - tl - bl > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset(0f, tl.toFloat()),
            size = Size(b.toFloat(), (h - tl - bl).toFloat()),
        )
    }
    if (h - tr - br > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset((w - b).toFloat(), tr.toFloat()),
            size = Size(b.toFloat(), (h - tr - br).toFloat()),
        )
    }

    drawPixelCornerBorder(geometry.tlSteps, geometry.tlInsets, s, b, w, h, flipX = false, flipY = false, borderColor)
    drawPixelCornerBorder(geometry.trSteps, geometry.trInsets, s, b, w, h, flipX = true, flipY = false, borderColor)
    drawPixelCornerBorder(geometry.blSteps, geometry.blInsets, s, b, w, h, flipX = false, flipY = true, borderColor)
    drawPixelCornerBorder(geometry.brSteps, geometry.brInsets, s, b, w, h, flipX = true, flipY = true, borderColor)
}

internal fun DrawScope.drawPixelTopAndSidesBorder(
    geometry: PixelBoxGeometry,
    borderColor: Color,
    borderPx: Int,
) {
    if (borderPx <= 0 || borderColor.alpha <= 0f) return
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx
    val b = borderPx.coerceAtMost(min(w, h) / 2).coerceAtLeast(1)

    val tl = geometry.tlSteps * s
    val tr = geometry.trSteps * s

    if (w - tl - tr > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset(tl.toFloat(), 0f),
            size = Size((w - tl - tr).toFloat(), b.toFloat()),
        )
    }
    if (h - tl > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset(0f, tl.toFloat()),
            size = Size(b.toFloat(), (h - tl).toFloat()),
        )
    }
    if (h - tr > 0) {
        drawRect(
            color = borderColor,
            topLeft = Offset((w - b).toFloat(), tr.toFloat()),
            size = Size(b.toFloat(), (h - tr).toFloat()),
        )
    }

    drawPixelCornerBorder(geometry.tlSteps, geometry.tlInsets, s, b, w, h, flipX = false, flipY = false, borderColor)
    drawPixelCornerBorder(geometry.trSteps, geometry.trInsets, s, b, w, h, flipX = true, flipY = false, borderColor)
}

internal fun DrawScope.drawPixelSegmentedBorder(
    geometry: PixelBoxGeometry,
    position: YumaSegmentPosition,
    borderColor: Color,
    dividerColor: Color,
    borderPx: Int,
    dividerPx: Int,
) {
    if (borderPx <= 0 || borderColor.alpha <= 0f) return
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx
    val b = borderPx.coerceAtMost(min(w, h) / 2).coerceAtLeast(1)

    when (position) {
        YumaSegmentPosition.Single -> drawPixelBorder(geometry, borderColor, borderPx)
        YumaSegmentPosition.First -> {
            drawPixelTopAndSidesBorder(geometry, borderColor, borderPx)
            if (dividerPx > 0 && dividerColor.alpha > 0f && w > b * 2) {
                drawRect(
                    color = dividerColor,
                    topLeft = Offset(b.toFloat(), (h - dividerPx).toFloat()),
                    size = Size((w - b * 2).toFloat(), dividerPx.toFloat()),
                )
            }
        }
        YumaSegmentPosition.Middle -> {
            drawRect(
                color = borderColor,
                topLeft = Offset(0f, 0f),
                size = Size(b.toFloat(), h.toFloat()),
            )
            drawRect(
                color = borderColor,
                topLeft = Offset((w - b).toFloat(), 0f),
                size = Size(b.toFloat(), h.toFloat()),
            )
            if (dividerPx > 0 && dividerColor.alpha > 0f && w > b * 2) {
                drawRect(
                    color = dividerColor,
                    topLeft = Offset(b.toFloat(), (h - dividerPx).toFloat()),
                    size = Size((w - b * 2).toFloat(), dividerPx.toFloat()),
                )
            }
        }
        YumaSegmentPosition.Last -> {
            val bl = geometry.blSteps * s
            val br = geometry.brSteps * s
            if (w - bl - br > 0) {
                drawRect(
                    color = borderColor,
                    topLeft = Offset(bl.toFloat(), (h - b).toFloat()),
                    size = Size((w - bl - br).toFloat(), b.toFloat()),
                )
            }
            if (h - bl > 0) {
                drawRect(
                    color = borderColor,
                    topLeft = Offset(0f, 0f),
                    size = Size(b.toFloat(), (h - bl).toFloat()),
                )
            }
            if (h - br > 0) {
                drawRect(
                    color = borderColor,
                    topLeft = Offset((w - b).toFloat(), 0f),
                    size = Size(b.toFloat(), (h - br).toFloat()),
                )
            }
            drawPixelCornerBorder(geometry.blSteps, geometry.blInsets, s, b, w, h, flipX = false, flipY = true, borderColor)
            drawPixelCornerBorder(geometry.brSteps, geometry.brInsets, s, b, w, h, flipX = true, flipY = true, borderColor)
        }
    }
}

private fun DrawScope.drawPixelCornerBorder(
    steps: Int,
    insets: IntArray,
    stepPx: Int,
    borderPx: Int,
    widthPx: Int,
    heightPx: Int,
    flipX: Boolean,
    flipY: Boolean,
    color: Color,
) {
    if (steps <= 0) return

    fun emitRect(x: Int, y: Int, rectW: Int, rectH: Int) {
        if (rectW <= 0 || rectH <= 0) return
        val rx = if (flipX) widthPx - x - rectW else x
        val ry = if (flipY) heightPx - y - rectH else y
        drawRect(
            color = color,
            topLeft = Offset(rx.toFloat(), ry.toFloat()),
            size = Size(rectW.toFloat(), rectH.toFloat()),
        )
    }

    for (i in 0 until steps) {
        val prevInset = if (i == 0) steps * stepPx else insets[i - 1] * stepPx
        val currInset = insets[i] * stepPx
        val y = i * stepPx
        if (currInset < prevInset) {
            val capW = (prevInset - currInset) + if (i > 0) borderPx else 0
            emitRect(currInset, y, capW, borderPx)
        }
        emitRect(currInset, y, borderPx, stepPx)
    }
}

@Composable
fun rememberYumaCardShape(
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    radiusOverrideDp: Float? = null,
): Shape {
    val radius = radiusOverrideDp ?: tokens.cornerRadiusDp
    val pixelCorners = tokens.pixelCornersEnabled
    return remember(radius, pixelCorners) {
        if (pixelCorners) {
            YumaPixelRectShape(radius, radius, radius, radius)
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
    return remember(radius, pixelCorners) {
        when {
            !pixelCorners && radius >= YumaDesignTokens.ARTIST_CIRCLE_THRESHOLD_DP -> CircleShape
            pixelCorners -> YumaPixelRectShape(radius, radius, radius, radius)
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
    return remember(position, outer, cornerRadiusDp, grouped, alwaysSegmented, pixelCorners, horizontal) {
        val inner = if (!grouped) {
            outer
        } else {
            (6f * (cornerRadiusDp / 16f)).coerceIn(0f, outer)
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
            YumaPixelRectShape(
                topStartDp = topStart,
                topEndDp = topEnd,
                bottomEndDp = bottomEnd,
                bottomStartDp = bottomStart,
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
fun Modifier.yumaPixelSurface(
    backgroundColor: Color,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = Dp.Unspecified,
    cornerRadiusDp: Float? = null,
    topStartRadiusDp: Float? = null,
    topEndRadiusDp: Float? = null,
    bottomEndRadiusDp: Float? = null,
    bottomStartRadiusDp: Float? = null,
    topHighlightColor: Color = Color.Unspecified,
    segmentPosition: YumaSegmentPosition = YumaSegmentPosition.Single,
    dividerColor: Color = Color.Unspecified,
    dividerWidth: Dp = 1.dp,
    openBottom: Boolean = false,
    maskColor: Color = Color.Unspecified,
    drawBorderOnTop: Boolean = false,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Modifier {
    val defaultRadius = cornerRadiusDp ?: tokens.cornerRadiusDp
    val rawTs = topStartRadiusDp ?: defaultRadius
    val rawTe = topEndRadiusDp ?: defaultRadius
    val rawBe = bottomEndRadiusDp ?: defaultRadius
    val rawBs = bottomStartRadiusDp ?: defaultRadius
    val ts = if (openBottom || segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.First) rawTs else 0f
    val te = if (openBottom || segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.First) rawTe else 0f
    val be = if (!openBottom && (segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.Last)) rawBe else 0f
    val bs = if (!openBottom && (segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.Last)) rawBs else 0f
    val stepDp = tokens.pixelStepDp
    val resolvedBorderDp = if (borderWidth == Dp.Unspecified) tokens.borderWidthDp.dp else borderWidth
    val solidBg = backgroundColor.copy(alpha = 1f)
    val effectiveDividerColor = if (dividerColor != Color.Unspecified) {
        dividerColor
    } else if (borderColor != Color.Unspecified) {
        borderColor.copy(alpha = (borderColor.alpha * 0.55f).coerceIn(0f, 1f))
    } else {
        Color.Unspecified
    }
    val drawTopHighlight = openBottom || segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.First
    val resolvedMaskColor = if (drawBorderOnTop) {
        maskColor
            .takeOrElse { LocalYumaSurfaceColor.current }
            .takeOrElse { MaterialTheme.colorScheme.surface }
    } else {
        Color.Unspecified
    }

    return this.drawWithCache {
        val geometry = computePixelBoxGeometry(
            size = size,
            density = this,
            layoutDirection = layoutDirection,
            stepDp = stepDp,
            topStartDp = ts,
            topEndDp = te,
            bottomEndDp = be,
            bottomStartDp = bs,
        )
        val borderPx = if (resolvedBorderDp > 0.dp && borderColor != Color.Unspecified && borderColor.alpha > 0f) {
            resolvedBorderDp.toPx().roundToInt().coerceAtLeast(1)
        } else {
            0
        }
        val dividerPx = if (dividerWidth > 0.dp && effectiveDividerColor != Color.Unspecified && effectiveDividerColor.alpha > 0f) {
            dividerWidth.toPx().roundToInt().coerceAtLeast(1)
        } else {
            0
        }
        if (drawBorderOnTop) {
            onDrawWithContent {
                if (geometry != null) {
                    drawPixelFill(geometry, solidBg)
                }
                drawContent()
                if (geometry == null) return@onDrawWithContent
                drawPixelCornerMasks(geometry, resolvedMaskColor)
                if (drawTopHighlight && topHighlightColor != Color.Unspecified && topHighlightColor.alpha > 0f) {
                    drawPixelTopHighlight(geometry, topHighlightColor, borderPx)
                }
                if (borderPx > 0) {
                    if (openBottom) {
                        drawPixelTopAndSidesBorder(geometry, borderColor, borderPx)
                    } else {
                        drawPixelSegmentedBorder(
                            geometry = geometry,
                            position = segmentPosition,
                            borderColor = borderColor,
                            dividerColor = effectiveDividerColor,
                            borderPx = borderPx,
                            dividerPx = dividerPx,
                        )
                    }
                }
            }
        } else {
            onDrawBehind {
                if (geometry == null) return@onDrawBehind
                drawPixelFill(geometry, solidBg)
                if (drawTopHighlight && topHighlightColor != Color.Unspecified && topHighlightColor.alpha > 0f) {
                    drawPixelTopHighlight(geometry, topHighlightColor, borderPx)
                }
                if (borderPx > 0) {
                    if (openBottom) {
                        drawPixelTopAndSidesBorder(geometry, borderColor, borderPx)
                    } else {
                        drawPixelSegmentedBorder(
                            geometry = geometry,
                            position = segmentPosition,
                            borderColor = borderColor,
                            dividerColor = effectiveDividerColor,
                            borderPx = borderPx,
                            dividerPx = dividerPx,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Modifier.yumaPixelGroupContainer(
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = Dp.Unspecified,
    cornerRadiusDp: Float? = null,
    maskColor: Color = Color.Unspecified,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Modifier {
    if (!tokens.pixelCornersEnabled) return this
    val resolvedBg = (if (backgroundColor != Color.Unspecified) backgroundColor else MaterialTheme.colorScheme.surfaceContainerLow).copy(alpha = 1f)
    val resolvedBorderColor = if (borderColor != Color.Unspecified) {
        borderColor.copy(alpha = (borderColor.alpha * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f))
    } else {
        LocalYumaColors.current.glassBorder.let {
            it.copy(alpha = (it.alpha * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f))
        }
    }
    val resolvedBorderDp = if (borderWidth == Dp.Unspecified) tokens.borderWidthDp.dp else borderWidth
    val resolvedRadiusDp = cornerRadiusDp ?: (tokens.cornerRadiusDp * (20f / 16f)).coerceAtMost(32f)
    val resolvedMaskColor = maskColor
        .takeOrElse { LocalYumaSurfaceColor.current }
        .takeOrElse { MaterialTheme.colorScheme.surface }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val topHighlightColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
    val stepDp = tokens.pixelStepDp
    val shadowShape = remember(resolvedRadiusDp) { RoundedCornerShape(resolvedRadiusDp.dp) }

    return this
        .yumaHardShadow(shape = shadowShape, enabled = tokens.hardShadowEnabled)
        .drawWithCache {
            val geometry = computePixelBoxGeometry(
                size = size,
                density = this,
                layoutDirection = layoutDirection,
                stepDp = stepDp,
                topStartDp = resolvedRadiusDp,
                topEndDp = resolvedRadiusDp,
                bottomEndDp = resolvedRadiusDp,
                bottomStartDp = resolvedRadiusDp,
            )
            val borderPx = if (resolvedBorderDp > 0.dp && resolvedBorderColor.alpha > 0f) {
                resolvedBorderDp.toPx().roundToInt().coerceAtLeast(1)
            } else {
                0
            }
            onDrawWithContent {
                if (geometry != null) {
                    drawPixelFill(geometry, resolvedBg)
                }
                drawContent()
                if (geometry != null) {
                    drawPixelCornerMasks(geometry, resolvedMaskColor)
                    if (topHighlightColor.alpha > 0f) {
                        drawPixelTopHighlight(geometry, topHighlightColor, borderPx)
                    }
                    if (borderPx > 0) {
                        drawPixelBorder(geometry, resolvedBorderColor, borderPx)
                    }
                }
            }
        }
}

@Composable
fun Modifier.yumaPixelSheetSurface(
    containerColor: Color,
    cornerRadiusDp: Float,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Modifier {
    val solidBg = containerColor.copy(alpha = 1f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
    )
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val topHighlightColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
    val borderWidthDp = tokens.borderWidthDp.dp
    val stepDp = tokens.pixelStepDp

    return this.drawWithCache {
        val geometry = computePixelBoxGeometry(
            size = size,
            density = this,
            layoutDirection = layoutDirection,
            stepDp = stepDp,
            topStartDp = cornerRadiusDp,
            topEndDp = cornerRadiusDp,
            bottomEndDp = 0f,
            bottomStartDp = 0f,
        )
        val borderPx = if (borderWidthDp > 0.dp && borderColor.alpha > 0f) {
            borderWidthDp.toPx().roundToInt().coerceAtLeast(1)
        } else {
            0
        }
        onDrawBehind {
            if (geometry == null) return@onDrawBehind
            drawPixelFill(geometry, solidBg)
            if (topHighlightColor.alpha > 0f) {
                drawPixelTopHighlight(geometry, topHighlightColor, borderPx)
            }
            if (borderPx > 0) {
                drawPixelTopAndSidesBorder(geometry, borderColor, borderPx)
            }
        }
    }
}

@Composable
fun Modifier.yumaHardShadow(
    shape: Shape,
    enabled: Boolean,
    offsetX: Dp = 3.dp,
    offsetY: Dp = 3.dp,
    color: Color = Color.Unspecified,
): Modifier {
    if (!enabled) return this
    val tokens = LocalYumaDesignTokens.current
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
    val pressOffsetHolder = remember { YumaPressOffsetHolder() }
    val pixelCorners = tokens.pixelCornersEnabled
    val pixelStepDp = tokens.pixelStepDp
    val fallbackRadiusDp = tokens.cornerRadiusDp

    return this
        .modifierLocalConsumer {
            pressOffsetHolder.provider = ModifierLocalYumaPressOffset.current
        }
        .drawWithCache {
            val dx = offsetX.toPx()
            val dy = offsetY.toPx()
            if (pixelCorners) {
                val radii = resolvePixelCornerRadii(shape, size, this, fallbackRadiusDp)
                val geometry = computePixelBoxGeometry(
                    size = size,
                    density = this,
                    layoutDirection = layoutDirection,
                    stepDp = pixelStepDp,
                    topStartDp = radii[0],
                    topEndDp = radii[1],
                    bottomEndDp = radii[2],
                    bottomStartDp = radii[3],
                )
                onDrawBehind {
                    if (geometry == null) return@onDrawBehind
                    val pressOffset = pressOffsetHolder.provider()
                    translate(left = dx - pressOffset.x, top = dy - pressOffset.y) {
                        drawPixelFill(geometry, resolvedColor)
                    }
                }
            } else {
                val outline = shape.createOutline(size, layoutDirection, this)
                onDrawBehind {
                    val pressOffset = pressOffsetHolder.provider()
                    translate(left = dx - pressOffset.x, top = dy - pressOffset.y) {
                        drawOutline(outline = outline, color = resolvedColor)
                    }
                }
            }
        }
}

@Composable
fun Modifier.yumaCoverBorder(
    shape: Shape,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    maskColor: Color = Color.Unspecified,
    cornerRadiusDp: Float? = null,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = Dp.Unspecified,
): Modifier {
    val resolvedBorderWidth = if (borderWidth != Dp.Unspecified) borderWidth else tokens.borderWidthDp.dp
    val resolvedBorderColor = if (borderColor != Color.Unspecified) {
        borderColor
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
        )
    }
    val hasBorder = resolvedBorderWidth > 0.dp && resolvedBorderColor.alpha > 0f &&
        (borderColor != Color.Unspecified || tokens.surfaceBorderAlpha > 0f)

    if (tokens.pixelCornersEnabled) {
        val resolvedMaskColor = maskColor
            .takeOrElse { LocalYumaSurfaceColor.current }
            .takeOrElse { MaterialTheme.colorScheme.surface }
        val pixelStepDp = tokens.pixelStepDp
        val fallbackRadiusDp = cornerRadiusDp ?: tokens.cornerRadiusDp
        return this.drawWithCache {
            val radii = if (cornerRadiusDp != null) {
                floatArrayOf(cornerRadiusDp, cornerRadiusDp, cornerRadiusDp, cornerRadiusDp)
            } else {
                resolvePixelCornerRadii(shape, size, this, fallbackRadiusDp)
            }
            val geometry = computePixelBoxGeometry(
                size = size,
                density = this,
                layoutDirection = layoutDirection,
                stepDp = pixelStepDp,
                topStartDp = radii[0],
                topEndDp = radii[1],
                bottomEndDp = radii[2],
                bottomStartDp = radii[3],
            )
            val borderPx = if (hasBorder) resolvedBorderWidth.toPx().roundToInt().coerceAtLeast(1) else 0
            onDrawWithContent {
                drawContent()
                if (geometry == null) return@onDrawWithContent
                drawPixelCornerMasks(geometry, resolvedMaskColor)
                if (borderPx > 0) {
                    drawPixelBorder(geometry, resolvedBorderColor, borderPx)
                }
            }
        }
    }

    if (!hasBorder) return this
    return this.border(
        width = resolvedBorderWidth,
        color = resolvedBorderColor,
        shape = shape,
    )
}

fun DrawScope.drawYumaPixelDynamicFill(
    color: Color,
    cornerRadiusDp: Float,
    stepDp: Float,
    layoutDirection: LayoutDirection,
) {
    val geometry = computePixelBoxGeometry(
        size = size,
        density = this,
        layoutDirection = layoutDirection,
        stepDp = stepDp,
        topStartDp = cornerRadiusDp,
        topEndDp = cornerRadiusDp,
        bottomEndDp = cornerRadiusDp,
        bottomStartDp = cornerRadiusDp,
    ) ?: return
    drawPixelFill(geometry, color.copy(alpha = 1f))
}

fun DrawScope.drawYumaPixelDynamicBorder(
    borderColor: Color,
    borderWidthDp: Float,
    topHighlightColor: Color,
    cornerRadiusDp: Float,
    stepDp: Float,
    layoutDirection: LayoutDirection,
) {
    val geometry = computePixelBoxGeometry(
        size = size,
        density = this,
        layoutDirection = layoutDirection,
        stepDp = stepDp,
        topStartDp = cornerRadiusDp,
        topEndDp = cornerRadiusDp,
        bottomEndDp = cornerRadiusDp,
        bottomStartDp = cornerRadiusDp,
    ) ?: return
    val borderPx = if (borderWidthDp > 0f && borderColor.alpha > 0f) {
        borderWidthDp.dp.toPx().roundToInt().coerceAtLeast(1)
    } else {
        0
    }
    if (topHighlightColor.alpha > 0f) {
        drawPixelTopHighlight(geometry, topHighlightColor, borderPx)
    }
    if (borderPx > 0) {
        drawPixelBorder(geometry, borderColor, borderPx)
    }
}

fun DrawScope.drawYumaPixelTopCornerMasks(
    maskColor: Color,
    cornerRadiusDp: Float,
    stepDp: Float,
    layoutDirection: LayoutDirection,
) {
    val geometry = computePixelBoxGeometry(
        size = size,
        density = this,
        layoutDirection = layoutDirection,
        stepDp = stepDp,
        topStartDp = cornerRadiusDp,
        topEndDp = cornerRadiusDp,
        bottomEndDp = 0f,
        bottomStartDp = 0f,
    ) ?: return
    drawPixelCornerMasks(geometry, maskColor)
}
