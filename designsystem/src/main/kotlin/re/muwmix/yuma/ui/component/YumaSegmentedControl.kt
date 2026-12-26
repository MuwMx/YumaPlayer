/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.YumaMotion
import re.muwmix.yuma.ui.theme.computePixelBoxGeometry
import re.muwmix.yuma.ui.theme.drawPixelFill
import re.muwmix.yuma.ui.theme.rememberYumaPixelActiveSurfaceColor
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun <T> YumaSegmentedControl(
    items: List<T>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    icon: (@Composable (T, Boolean) -> Unit)? = null,
) {
    if (items.isEmpty()) return

    val animationsDisabled = LocalAnimationsDisabled.current
    val haptics = LocalHapticFeedback.current
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val colorScheme = MaterialTheme.colorScheme
    val pillShape = RoundedCornerShape(50)
    val outerCornerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(18f)
    val indicatorCornerRadiusDp = (outerCornerRadiusDp - 4f).coerceAtLeast(tokens.pixelStepDp)
    val activePixelSurfaceColor = rememberYumaPixelActiveSurfaceColor()
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    val indicatorPosition by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (animationsDisabled) snap() else YumaMotion.liquidTabSpec(),
        label = "YumaSegmentedIndicator",
    )

    Box(
        modifier =
            modifier
                .height(SettingsDimensions.YumaSegmentedControlHeight)
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = colorScheme.surfaceContainerHigh,
                            borderColor = colorScheme.outlineVariant.copy(
                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                            ),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = outerCornerRadiusDp,
                            tokens = tokens,
                        )
                    } else {
                        Modifier.yumaGlassCard(
                            shape = pillShape,
                            backgroundColor = colors.glassBackground,
                            borderColor = colors.glassBorder,
                        )
                    },
                )
                .padding(SettingsDimensions.YumaSegmentedControlPadding)
                .drawBehind {
                    val segmentWidth = size.width / items.size
                    val indicatorLeft = indicatorPosition * segmentWidth
                    if (tokens.pixelCornersEnabled) {
                        val geometry = computePixelBoxGeometry(
                            size = Size(segmentWidth, size.height),
                            density = this,
                            layoutDirection = layoutDirection,
                            stepDp = tokens.pixelStepDp,
                            topStartDp = indicatorCornerRadiusDp,
                            topEndDp = indicatorCornerRadiusDp,
                            bottomEndDp = indicatorCornerRadiusDp,
                            bottomStartDp = indicatorCornerRadiusDp,
                        )
                        if (geometry != null) {
                            translate(left = indicatorLeft, top = 0f) {
                                drawPixelFill(geometry, activePixelSurfaceColor)
                            }
                        }
                    } else {
                        drawRoundRect(
                            color = colorScheme.primary,
                            topLeft = Offset(indicatorLeft, 0f),
                            size = Size(segmentWidth, size.height),
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                val targetContentColor = when {
                    selected && tokens.pixelCornersEnabled -> colorScheme.onPrimaryContainer
                    selected -> colorScheme.onPrimary
                    else -> colorScheme.onSurfaceVariant
                }
                val contentColor by animateColorAsState(
                    targetValue = targetContentColor,
                    animationSpec = if (animationsDisabled) snap() else YumaMotion.liquidTabSpec(),
                    label = "YumaSegmentedContent",
                )
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .yumaClickable(
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(item)
                                    }
                                },
                            )
                            .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(pillShape))
                            .semantics {
                                role = Role.Tab
                                this.selected = selected
                            }
                            .padding(horizontal = SettingsDimensions.YumaChipPaddingH),
                    horizontalArrangement =
                        Arrangement.spacedBy(
                            SettingsDimensions.YumaChipIconSpacing,
                            Alignment.CenterHorizontally,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) {
                        CompositionLocalProvider(LocalContentColor provides contentColor) {
                            icon(item, selected)
                        }
                    }
                    Text(
                        text = label(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun YumaSegmentedControlPreview() {
    TestThemeWrapper {
        YumaSegmentedControl(
            items = listOf("Explore", "Suggestions"),
            selectedItem = "Explore",
            onSelect = {},
            label = { it },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
        )
    }
}
