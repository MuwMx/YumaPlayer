/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.theme

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.modifier.modifierLocalConsumer
import androidx.compose.ui.modifier.modifierLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

val LocalYumaSurfaceColor = compositionLocalOf { Color.Unspecified }
val LocalYumaArtworkSurfaceColor = compositionLocalOf { Color.Unspecified }
val LocalYumaArtworkAccentColor = compositionLocalOf { Color.Unspecified }

@Composable
fun rememberYumaPixelOnColor(backgroundColor: Color): Color =
    if (backgroundColor.luminance() > 0.5f) Color.Black else Color.White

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
                        drawPixelBorder(geometry, borderColor, borderPx)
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
                        drawPixelBorder(geometry, borderColor, borderPx)
                    }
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
    offsetX: Dp = 2.dp,
    offsetY: Dp = 2.dp,
    color: Color = Color.Unspecified,
    segmentPosition: YumaSegmentPosition = YumaSegmentPosition.Single,
): Modifier {
    if (!enabled) return this
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val surfaceColor = LocalYumaSurfaceColor.current
        .takeOrElse { colorScheme.surface }
        .copy(alpha = 1f)
    val resolvedColor = if (color == Color.Unspecified) {
        val isDark = colorScheme.surface.luminance() < 0.5f
        if (isDark) {
            lerp(surfaceColor, lerp(colorScheme.outline, colorScheme.primary, 0.35f), 0.55f).copy(alpha = 1f)
        } else {
            lerp(surfaceColor, colorScheme.onSurface, 0.38f).copy(alpha = 1f)
        }
    } else if (color.alpha < 1f) {
        lerp(surfaceColor, color.copy(alpha = 1f), color.alpha).copy(alpha = 1f)
    } else {
        color.copy(alpha = 1f)
    }
    val pressOffsetHolder = remember { YumaPressOffsetHolder() }
    val pixelCorners = tokens.pixelCornersEnabled
    val pixelStepDp = tokens.pixelStepDp
    val fallbackRadiusDp = tokens.cornerRadiusDp
    val isRightEdgeOnly = segmentPosition == YumaSegmentPosition.First || segmentPosition == YumaSegmentPosition.Middle

    return this
        .modifierLocalConsumer {
            pressOffsetHolder.provider = ModifierLocalYumaPressOffset.current
        }
        .drawWithCache {
            val dx = offsetX.toPx()
            val dy = offsetY.toPx()
            if (pixelCorners) {
                val radii = resolvePixelCornerRadii(shape, size, this, fallbackRadiusDp)
                val ts = if (segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.First) radii[0] else 0f
                val te = if (segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.First) radii[1] else 0f
                val be = if (segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.Last) radii[2] else 0f
                val bs = if (segmentPosition == YumaSegmentPosition.Single || segmentPosition == YumaSegmentPosition.Last) radii[3] else 0f
                val geometry = computePixelBoxGeometry(
                    size = size,
                    density = this,
                    layoutDirection = layoutDirection,
                    stepDp = pixelStepDp,
                    topStartDp = ts,
                    topEndDp = te,
                    bottomEndDp = be,
                    bottomStartDp = bs,
                )
                onDrawBehind {
                    if (geometry == null) return@onDrawBehind
                    val pressOffset = pressOffsetHolder.provider()
                    val sx = (dx - pressOffset.x).coerceAtLeast(0f)
                    val sy = (dy - pressOffset.y).coerceAtLeast(0f)
                    if (isRightEdgeOnly) {
                        if (sx > 0f) {
                            drawPixelRightEdgeShadow(geometry, sx, resolvedColor)
                        }
                    } else if (sx > 0f || sy > 0f) {
                        translate(left = sx, top = sy) {
                            drawPixelFill(geometry, resolvedColor)
                        }
                    }
                }
            } else {
                val outline = shape.createOutline(size, layoutDirection, this)
                onDrawBehind {
                    val pressOffset = pressOffsetHolder.provider()
                    val sx = (dx - pressOffset.x).coerceAtLeast(0f)
                    val sy = (dy - pressOffset.y).coerceAtLeast(0f)
                    if (sx > 0f || sy > 0f) {
                        translate(left = sx, top = sy) {
                            drawOutline(outline = outline, color = resolvedColor)
                        }
                    }
                }
            }
        }
}

@Composable
fun Modifier.yumaPixelClippedCover(
    cornerRadiusDp: Float,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = Dp.Unspecified,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
): Modifier {
    val density = LocalDensity.current
    val stepDp = tokens.pixelStepDp
    val clippedShape = remember(cornerRadiusDp, stepDp, density) {
        PixelCornerShape(
            corner = cornerRadiusDp.dp,
            step = stepDp.dp,
            density = density,
        )
    }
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

    return this
        .clip(clippedShape)
        .then(
            if (hasBorder) {
                Modifier.drawWithCache {
                    val geometry = computePixelBoxGeometry(
                        size = size,
                        density = this,
                        layoutDirection = layoutDirection,
                        stepDp = stepDp,
                        topStartDp = cornerRadiusDp,
                        topEndDp = cornerRadiusDp,
                        bottomEndDp = cornerRadiusDp,
                        bottomStartDp = cornerRadiusDp,
                    )
                    val borderPx = resolvedBorderWidth.toPx().roundToInt().coerceAtLeast(1)
                    onDrawWithContent {
                        drawContent()
                        if (geometry != null && borderPx > 0) {
                            drawPixelBorder(geometry, resolvedBorderColor, borderPx)
                        }
                    }
                }
            } else {
                Modifier
            },
        )
}

@Composable
fun Modifier.yumaCoverBorder(
    shape: Shape,
    tokens: YumaDesignTokens = LocalYumaDesignTokens.current,
    maskColor: Color = Color.Unspecified,
    cornerRadiusDp: Float? = null,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = Dp.Unspecified,
    useTrueClip: Boolean = false,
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
        val pixelStepDp = tokens.pixelStepDp
        val fallbackRadiusDp = cornerRadiusDp ?: tokens.cornerRadiusDp
        if (useTrueClip) {
            val density = LocalDensity.current
            val clippedShape = remember(shape, cornerRadiusDp, fallbackRadiusDp, pixelStepDp, density) {
                val r = when {
                    cornerRadiusDp != null -> floatArrayOf(cornerRadiusDp, cornerRadiusDp, cornerRadiusDp, cornerRadiusDp)
                    shape is YumaPixelRectShape -> floatArrayOf(shape.topStartDp, shape.topEndDp, shape.bottomEndDp, shape.bottomStartDp)
                    else -> floatArrayOf(fallbackRadiusDp, fallbackRadiusDp, fallbackRadiusDp, fallbackRadiusDp)
                }
                PixelCornerShape(
                    topStart = r[0].dp,
                    topEnd = r[1].dp,
                    bottomEnd = r[2].dp,
                    bottomStart = r[3].dp,
                    step = pixelStepDp.dp,
                    density = density,
                )
            }
            return this
                .clip(clippedShape)
                .then(
                    if (hasBorder) {
                        Modifier.drawWithCache {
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
                            val borderPx = resolvedBorderWidth.toPx().roundToInt().coerceAtLeast(1)
                            onDrawWithContent {
                                drawContent()
                                if (geometry != null && borderPx > 0) {
                                    drawPixelBorder(geometry, resolvedBorderColor, borderPx)
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                )
        }
        val resolvedMaskColor = maskColor
            .takeOrElse { LocalYumaSurfaceColor.current }
            .takeOrElse { MaterialTheme.colorScheme.surface }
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
