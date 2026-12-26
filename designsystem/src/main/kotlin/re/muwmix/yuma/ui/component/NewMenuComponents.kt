/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalMarqueeEnabled
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaInPixelGroup
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaGroupedShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelGroupContainer
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Composable
fun NewActionButton(
    icon: @Composable () -> Unit,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPrimary: Boolean = false,
    backgroundColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
) {
    val colors = LocalYumaColors.current
    val baseContainerColor = when {
        backgroundColor.isSpecified -> backgroundColor
        isPrimary -> colors.chipSelectedBackground
        else -> colors.buttonSecondary
    }
    val baseContentColor = when {
        contentColor.isSpecified -> contentColor
        isPrimary -> colors.chipSelectedContent
        else -> colors.textPrimary
    }
    val containerColor = if (enabled) {
        baseContainerColor
    } else {
        baseContainerColor.copy(alpha = baseContainerColor.alpha * SettingsDimensions.AlphaDisabled)
    }
    val actionContentColor = if (enabled) {
        baseContentColor
    } else {
        baseContentColor.copy(alpha = baseContentColor.alpha * SettingsDimensions.AlphaDisabled)
    }
    val tokens = LocalYumaDesignTokens.current
    val buttonShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.RadiusL.value / 16f)).coerceAtMost(32f),
    )

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 46.dp)
                .yumaClickable(enabled = enabled, pressedScale = 0.96f, onClick = onClick)
                .yumaHardShadow(shape = buttonShape, enabled = tokens.hardShadowEnabled)
                .yumaGlassCard(
                    shape = buttonShape,
                    backgroundColor = containerColor,
                    borderColor = colors.glassBorder,
                )
                .clip(buttonShape)
                .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides actionContentColor) {
                    icon()
                }
            }

            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = actionContentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = if (LocalMarqueeEnabled.current) Modifier.basicMarquee() else Modifier,
            )
        }
    }
}

@Composable
fun NewMenuItem(
    headlineContent: @Composable () -> Unit,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    supportingContent: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    index: Int = 0,
    count: Int = 1,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val position = remember(index, count) { yumaSegmentPosition(index, count) }
    val shape = rememberYumaGroupedShape(
        position = position,
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
        alwaysSegmented = true,
    )
    val colors = LocalYumaColors.current
    val isLast = index == count - 1
    val itemBackgroundColor = colors.sheetSurfaceElevated

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = if (tokens.pixelCornersEnabled || isLast) 0.dp else SettingsDimensions.SegmentedItemGap)
            .yumaClickable(enabled = enabled && onClick != null, pressedScale = 0.985f, onClick = onClick ?: {})
            .yumaGlassCard(
                shape = shape,
                backgroundColor = itemBackgroundColor,
                position = position,
            )
            .clip(shape)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingContent != null) {
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    leadingContent()
                }
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                ProvideTextStyle(MaterialTheme.typography.titleMedium.copy(color = colors.textPrimary)) {
                    headlineContent()
                }
                if (supportingContent != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary)) {
                        supportingContent()
                    }
                }
            }

            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    trailingContent()
                }
            }
        }
    }
}

@Composable
fun NewMenuSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = colors.textSecondary,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 12.dp),
    )
}

@Composable
fun NewActionGrid(
    actions: List<NewAction>,
    modifier: Modifier = Modifier,
    columns: Int = 3,
) {
    if (actions.isEmpty()) return

    val columnCount = columns.coerceAtLeast(1)
    val rows = actions.chunked(columnCount)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { action ->
                    NewActionButton(
                        icon = action.icon,
                        text = action.text,
                        onClick = action.onClick,
                        modifier = Modifier.weight(1f),
                        enabled = action.enabled,
                        isPrimary = action.isPrimary,
                        backgroundColor = action.backgroundColor,
                        contentColor = action.contentColor,
                    )
                }

                if (rows.size > 1) {
                    repeat(columnCount - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

data class NewAction(
    val icon: @Composable () -> Unit,
    val text: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val isPrimary: Boolean = false,
    val backgroundColor: Color = Color.Unspecified,
    val contentColor: Color = Color.Unspecified,
)

@Composable
fun NewMenuContent(
    headerContent: @Composable (() -> Unit)? = null,
    actionGrid: @Composable (() -> Unit)? = null,
    menuItems: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        headerContent?.invoke()
        actionGrid?.invoke()
        menuItems?.invoke()
    }
}

@Composable
fun NewIconButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backgroundColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val iconShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (12f / 16f)).coerceAtMost(32f),
    )
    val containerColor = if (backgroundColor.isSpecified) backgroundColor else colors.buttonSecondary
    val iconContentColor = if (contentColor.isSpecified) contentColor else colors.textPrimary

    Box(
        modifier = modifier
            .size(40.dp)
            .yumaClickable(enabled = enabled, onClick = onClick)
            .yumaHardShadow(shape = iconShape, enabled = tokens.hardShadowEnabled)
            .yumaGlassCard(
                shape = iconShape,
                backgroundColor = containerColor,
            )
            .clip(iconShape),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides iconContentColor) {
            icon()
        }
    }
}

@Composable
fun NewMenuContainer(
    content: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
    ) {
        content()
    }
}

@Composable
fun MenuSurfaceSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val colors = LocalYumaColors.current
    val groupCornerDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val groupSurfaceColor = colors.sheetSurfaceElevated.copy(alpha = 1f)
    val parentSurfaceColor = LocalYumaSurfaceColor.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .yumaPixelGroupContainer(
                backgroundColor = colors.sheetSurfaceElevated,
                borderColor = colors.glassBorder,
                cornerRadiusDp = groupCornerDp,
                tokens = tokens,
            ),
    ) {
        CompositionLocalProvider(
            LocalYumaInPixelGroup provides tokens.pixelCornersEnabled,
            LocalYumaSurfaceColor provides if (tokens.pixelCornersEnabled) groupSurfaceColor else parentSurfaceColor,
        ) {
            content()
        }
    }
}
