/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package moe.rukamori.archivetune.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.max
import moe.rukamori.archivetune.ui.haptics.LocalYumaHaptics
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.YumaMotion

private val ContainerCornerRadius = 22.dp
private val PillCornerRadius = 16.dp
private val ContainerPadding = 6.dp
private val BorderWidth = 0.5.dp
private const val InactiveTabAlpha = 0.45f
private const val PillFillAlpha = 0.15f
private const val PillBorderAlpha = 0.55f
private const val PillGlowAlpha = 0.24f

@Composable
fun <T> FluidTabsContainer(
    items: List<T>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    tabContent: @Composable (item: T, isSelected: Boolean) -> Unit,
) {
    val haptics = LocalYumaHaptics.current
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val outlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val liquidSpec = YumaMotion.liquidTabSpec<Float>()
    val safeSelectedIndex = if (items.isEmpty()) 0 else selectedIndex.coerceIn(0, items.lastIndex)

    val animatedIndex by animateFloatAsState(
        targetValue = safeSelectedIndex.toFloat(),
        animationSpec = liquidSpec,
        label = "FluidTabPillIndex",
    )

    Box(
        modifier = modifier
            .drawWithCache {
                val containerRadius = CornerRadius(ContainerCornerRadius.toPx())
                val borderStroke = Stroke(width = BorderWidth.toPx())
                val inset = borderStroke.width / 2f
                val borderSize = Size(
                    (size.width - borderStroke.width).coerceAtLeast(0f),
                    (size.height - borderStroke.width).coerceAtLeast(0f),
                )
                onDrawBehind {
                    drawRoundRect(color = surfaceColor, cornerRadius = containerRadius)
                    drawRoundRect(
                        color = outlineColor,
                        topLeft = Offset(inset, inset),
                        size = borderSize,
                        cornerRadius = containerRadius,
                        style = borderStroke,
                    )
                }
            }
            .padding(ContainerPadding),
    ) {
        if (items.isNotEmpty()) {
            val itemCount = items.size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .drawWithCache {
                        val pillWidth = size.width / itemCount.toFloat()
                        val pillHeight = size.height
                        val pillRadius = CornerRadius(PillCornerRadius.toPx())
                        val borderStroke = Stroke(width = BorderWidth.toPx())
                        val inset = borderStroke.width / 2f
                        val pillSize = Size(pillWidth, pillHeight)
                        val borderSize = Size(
                            (pillWidth - borderStroke.width).coerceAtLeast(0f),
                            (pillHeight - borderStroke.width).coerceAtLeast(0f),
                        )
                        val fillColor = accentColor.copy(alpha = PillFillAlpha)
                        val borderColor = accentColor.copy(alpha = PillBorderAlpha)
                        val glowBrush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = PillGlowAlpha), accentColor.copy(alpha = 0f)),
                            center = Offset(pillWidth / 2f, pillHeight / 2f),
                            radius = max(pillWidth, pillHeight) * 0.7f,
                        )
                        onDrawBehind {
                            translate(left = animatedIndex * pillWidth) {
                                drawRoundRect(brush = glowBrush, size = pillSize, cornerRadius = pillRadius)
                                drawRoundRect(color = fillColor, size = pillSize, cornerRadius = pillRadius)
                                drawRoundRect(
                                    color = borderColor,
                                    topLeft = Offset(inset, inset),
                                    size = borderSize,
                                    cornerRadius = pillRadius,
                                    style = borderStroke,
                                )
                            }
                        }
                    },
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == safeSelectedIndex
                    val tabAlpha by animateFloatAsState(
                        targetValue = if (isSelected) 1f else InactiveTabAlpha,
                        animationSpec = liquidSpec,
                        label = "FluidTabAlpha",
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .selectable(
                                selected = isSelected,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (index != safeSelectedIndex) {
                                        haptics.segmentTick()
                                        onSelect(index)
                                    }
                                },
                            )
                            .graphicsLayer { alpha = tabAlpha }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        tabContent(item, isSelected)
                    }
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun FluidTabsContainerPreview() {
    TestThemeWrapper {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FluidTabsContainer(
                items = listOf("Glyphs", "Lights", "Sound"),
                selectedIndex = 0,
                onSelect = {},
            ) { label, isSelected ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
