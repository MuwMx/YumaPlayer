/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.component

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
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.constants.NavigationTabSlotPaddingVertical

private const val PillFillAlpha = 0.15f
private const val PillBorderAlpha = 0.55f
private val PillBorderWidth = 0.5.dp

@Composable
internal fun NavigationDragSelectorOverlay(
    selectorState: NavigationTabSelectorState,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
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
