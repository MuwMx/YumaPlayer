/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import re.muwmix.yuma.constants.NavigationTabSlotPaddingVertical
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.computePixelBoxGeometry
import re.muwmix.yuma.ui.theme.drawPixelBorder
import re.muwmix.yuma.ui.theme.drawPixelFill
import re.muwmix.yuma.ui.theme.drawPixelTopHighlight
import re.muwmix.yuma.ui.theme.rememberYumaPixelActiveSurfaceColor

private const val PillFillAlpha = 0.15f
private const val PillBorderAlpha = 0.55f
private val PillBorderWidth = 0.5.dp

@Composable
internal fun NavigationDragSelectorOverlay(
    selectorState: NavigationTabSelectorState,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val tokens = LocalYumaDesignTokens.current
    if (tokens.pixelCornersEnabled) {
        val fillColor = rememberYumaPixelActiveSurfaceColor()
        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
        )
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val topHighlightColor = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
        val borderWidthDp = tokens.borderWidthDp.dp
        val stepDp = tokens.pixelStepDp
        val outerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(18f)
        val selectorRadiusDp = (outerRadiusDp - 4f).coerceAtLeast(stepDp)

        Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val verticalPaddingPx = NavigationTabSlotPaddingVertical.toPx()
                    val height = (size.height - (verticalPaddingPx * 2f)).coerceAtLeast(0f)
                    val borderPx = if (borderWidthDp > 0.dp && borderColor.alpha > 0f) {
                        borderWidthDp.toPx().roundToInt().coerceAtLeast(1)
                    } else {
                        0
                    }

                    onDrawBehind {
                        if (selectorState.tabWidthPx > 0f && selectorState.selectorWidthAnimatable.value > 0f) {
                            val currentWidth = selectorState.selectorWidthAnimatable.value
                            val currentX = selectorState.selectorXAnimatable.value
                            val left = currentX - currentWidth / 2f
                            val geometry = computePixelBoxGeometry(
                                size = Size(currentWidth, height),
                                density = this,
                                layoutDirection = layoutDirection,
                                stepDp = stepDp,
                                topStartDp = selectorRadiusDp,
                                topEndDp = selectorRadiusDp,
                                bottomEndDp = selectorRadiusDp,
                                bottomStartDp = selectorRadiusDp,
                            ) ?: return@onDrawBehind

                            drawContext.canvas.save()
                            drawContext.canvas.translate(left, verticalPaddingPx)
                            try {
                                drawPixelFill(geometry, fillColor)
                                if (topHighlightColor.alpha > 0f) {
                                    drawPixelTopHighlight(geometry, topHighlightColor, borderPx)
                                }
                                if (borderPx > 0) {
                                    drawPixelBorder(geometry, borderColor, borderPx)
                                }
                            } finally {
                                drawContext.canvas.restore()
                            }
                        }
                    }
                },
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val verticalPaddingPx = NavigationTabSlotPaddingVertical.toPx()
                val height = (size.height - (verticalPaddingPx * 2f)).coerceAtLeast(0f)
                val cornerRadius = CornerRadius(height / 2f, height / 2f)
                val borderStroke = Stroke(width = PillBorderWidth.toPx())
                val borderInset = borderStroke.width / 2f
                val fillColor = accentColor.copy(alpha = PillFillAlpha)
                val borderColor = accentColor.copy(alpha = PillBorderAlpha)

                onDrawBehind {
                    if (selectorState.tabWidthPx > 0f && selectorState.selectorWidthAnimatable.value > 0f) {
                        val currentWidth = selectorState.selectorWidthAnimatable.value
                        val currentX = selectorState.selectorXAnimatable.value
                        val left = currentX - currentWidth / 2f

                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(left, verticalPaddingPx),
                            size = Size(currentWidth, height),
                            cornerRadius = cornerRadius,
                        )
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(left + borderInset, verticalPaddingPx + borderInset),
                            size = Size(
                                (currentWidth - borderStroke.width).coerceAtLeast(0f),
                                (height - borderStroke.width).coerceAtLeast(0f),
                            ),
                            cornerRadius = cornerRadius,
                            style = borderStroke,
                        )
                    }
                }
            },
    )
}

@Composable
internal fun NavigationDragSelectorOverlay(
    dragState: NavigationBarGestureState,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    NavigationDragSelectorOverlay(
        selectorState = dragState.selectorState,
        modifier = modifier,
        accentColor = accentColor,
    )
}
