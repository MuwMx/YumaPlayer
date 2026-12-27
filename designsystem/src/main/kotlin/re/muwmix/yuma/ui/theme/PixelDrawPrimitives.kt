/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private inline fun forEachPixelFillRect(
    geometry: PixelBoxGeometry,
    draw: (left: Float, top: Float, width: Float, height: Float) -> Unit,
) {
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx
    val topRows = max(geometry.tlSteps, geometry.trSteps)
    val bottomRows = max(geometry.blSteps, geometry.brSteps)
    val midTop = (topRows * s).coerceAtMost(h)
    val midBottom = (h - bottomRows * s).coerceAtLeast(midTop)
    val hasMiddle = midBottom > midTop

    for (i in 0 until topRows) {
        val y0 = i * s
        val baseY1 = ((i + 1) * s).coerceAtMost(midTop)
        // Overlap 1px downward into the wider row below (or full-width middle) to avoid AA seams.
        val y1 = when {
            i < topRows - 1 -> (baseY1 + 1).coerceAtMost(midTop)
            hasMiddle -> (baseY1 + 1).coerceAtMost(midBottom)
            else -> baseY1
        }
        val left = if (i < geometry.tlSteps) geometry.tlInsets[i] * s else 0
        val right = w - if (i < geometry.trSteps) geometry.trInsets[i] * s else 0
        if (right > left && y1 > y0) {
            draw(left.toFloat(), y0.toFloat(), (right - left).toFloat(), (y1 - y0).toFloat())
        }
    }

    if (hasMiddle) {
        draw(0f, midTop.toFloat(), w.toFloat(), (midBottom - midTop).toFloat())
    }

    for (i in 0 until bottomRows) {
        val baseY0 = (h - (i + 1) * s).coerceAtLeast(midBottom)
        // Overlap 1px upward into the wider row above (or full-width middle) to avoid AA seams.
        val y0 = when {
            i < bottomRows - 1 -> (baseY0 - 1).coerceAtLeast(midBottom)
            hasMiddle -> (baseY0 - 1).coerceAtLeast(midTop)
            else -> baseY0
        }
        val y1 = h - i * s
        val left = if (i < geometry.blSteps) geometry.blInsets[i] * s else 0
        val right = w - if (i < geometry.brSteps) geometry.brInsets[i] * s else 0
        if (right > left && y1 > y0) {
            draw(left.toFloat(), y0.toFloat(), (right - left).toFloat(), (y1 - y0).toFloat())
        }
    }

    if (!hasMiddle && topRows > 0 && bottomRows > 0) {
        val lastTop = topRows - 1
        val lastBot = bottomRows - 1
        val seamLeft = max(
            if (lastTop < geometry.tlSteps) geometry.tlInsets[lastTop] * s else 0,
            if (lastBot < geometry.blSteps) geometry.blInsets[lastBot] * s else 0,
        )
        val seamRight = min(
            w - if (lastTop < geometry.trSteps) geometry.trInsets[lastTop] * s else 0,
            w - if (lastBot < geometry.brSteps) geometry.brInsets[lastBot] * s else 0,
        )
        val seamTop = (midTop - 1).coerceAtLeast(0)
        val seamBottom = (midTop + 1).coerceAtMost(h)
        if (seamRight > seamLeft && seamBottom > seamTop) {
            draw(seamLeft.toFloat(), seamTop.toFloat(), (seamRight - seamLeft).toFloat(), (seamBottom - seamTop).toFloat())
        }
    }
}

internal fun DrawScope.drawPixelFill(
    geometry: PixelBoxGeometry,
    color: Color,
) {
    forEachPixelFillRect(geometry) { left, top, width, height ->
        drawRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(width, height),
        )
    }
}

internal fun DrawScope.drawPixelFill(
    geometry: PixelBoxGeometry,
    brush: Brush,
) {
    forEachPixelFillRect(geometry) { left, top, width, height ->
        drawRect(
            brush = brush,
            topLeft = Offset(left, top),
            size = Size(width, height),
        )
    }
}

internal fun DrawScope.drawPixelRightEdgeShadow(
    geometry: PixelBoxGeometry,
    offsetXPx: Float,
    color: Color,
) {
    if (offsetXPx <= 0f || color.alpha <= 0f) return
    val w = geometry.widthPx
    val h = geometry.heightPx
    val s = geometry.stepPx
    val topRows = geometry.trSteps
    val bottomRows = geometry.brSteps
    val midTop = (topRows * s).coerceAtMost(h)
    val midBottom = (h - bottomRows * s).coerceAtLeast(midTop)

    for (i in 0 until topRows) {
        val y0 = i * s
        val y1 = ((i + 1) * s).coerceAtMost(midTop)
        val rightEdge = w - geometry.trInsets[i] * s
        if (y1 > y0) {
            drawRect(
                color = color,
                topLeft = Offset(rightEdge.toFloat(), y0.toFloat()),
                size = Size(offsetXPx, (y1 - y0).toFloat()),
            )
        }
    }

    if (midBottom > midTop) {
        drawRect(
            color = color,
            topLeft = Offset(w.toFloat(), midTop.toFloat()),
            size = Size(offsetXPx, (midBottom - midTop).toFloat()),
        )
    }

    for (i in 0 until bottomRows) {
        val y0 = (h - (i + 1) * s).coerceAtLeast(midBottom)
        val y1 = h - i * s
        val rightEdge = w - geometry.brInsets[i] * s
        if (y1 > y0) {
            drawRect(
                color = color,
                topLeft = Offset(rightEdge.toFloat(), y0.toFloat()),
                size = Size(offsetXPx, (y1 - y0).toFloat()),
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
    // Only apply inner top highlight on larger containers/sheets so small chips, buttons, and compact cards stay clean.
    if (geometry.heightPx < 72.dp.toPx().roundToInt()) return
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
            val vertH = stepPx - borderPx
            if (vertH > 0) {
                emitRect(currInset, y + borderPx, borderPx, vertH)
            }
        } else {
            emitRect(currInset, y, borderPx, stepPx)
        }
    }
}

fun DrawScope.drawYumaPixelDynamicFill(
    color: Color,
    cornerRadiusDp: Float,
    stepDp: Float,
    layoutDirection: LayoutDirection,
    rectSize: Size = size,
) {
    val geometry = computePixelBoxGeometry(
        size = rectSize,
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

fun DrawScope.drawYumaPixelDynamicFill(
    brush: Brush,
    cornerRadiusDp: Float,
    stepDp: Float,
    layoutDirection: LayoutDirection,
    rectSize: Size = size,
) {
    val geometry = computePixelBoxGeometry(
        size = rectSize,
        density = this,
        layoutDirection = layoutDirection,
        stepDp = stepDp,
        topStartDp = cornerRadiusDp,
        topEndDp = cornerRadiusDp,
        bottomEndDp = cornerRadiusDp,
        bottomStartDp = cornerRadiusDp,
    ) ?: return
    drawPixelFill(geometry, brush)
}

fun DrawScope.drawYumaPixelDynamicBorder(
    borderColor: Color,
    borderWidthDp: Float,
    topHighlightColor: Color,
    cornerRadiusDp: Float,
    stepDp: Float,
    layoutDirection: LayoutDirection,
    rectSize: Size = size,
) {
    val geometry = computePixelBoxGeometry(
        size = rectSize,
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
