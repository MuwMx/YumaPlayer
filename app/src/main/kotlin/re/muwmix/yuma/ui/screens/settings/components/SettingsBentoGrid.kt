/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

@file:OptIn(ExperimentalSharedTransitionApi::class)

package re.muwmix.yuma.ui.screens.settings.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.R
import re.muwmix.yuma.SettingsLayout
import re.muwmix.yuma.ui.component.MarqueeText
import re.muwmix.yuma.ui.component.rememberPreferenceIconShape
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.screens.settings.SettingsGroup
import re.muwmix.yuma.ui.screens.settings.SettingsItem
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.scrollCurveItem
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private val ToggleSegmentWidth = 34.dp
private val ToggleSegmentHeight = 28.dp
private val ToggleContainerPadding = 3.dp
private val BentoTileGap = 8.dp
private val BentoTileMinHeight = 114.dp
private val BentoWideMinHeight = 84.dp
private val BentoTileIconBoxSize = 42.dp
private val BentoTileIconSize = 22.dp

@Composable
fun SettingsLayoutToggle(
    selectedLayout: SettingsLayout,
    animationLevel: AnimationLevel,
    onLayoutChange: (SettingsLayout) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val pillShape = if (tokens.pixelCornersEnabled) {
        rememberYumaCardShape(tokens = tokens)
    } else {
        RoundedCornerShape(50)
    }
    val density = LocalDensity.current
    val segmentWidthPx = with(density) { ToggleSegmentWidth.toPx() }
    val targetFraction = if (selectedLayout == SettingsLayout.BENTO) 1f else 0f

    val indicatorFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = when (animationLevel) {
            AnimationLevel.FULL -> spring(dampingRatio = 0.82f, stiffness = 420f)
            AnimationLevel.REDUCED -> tween(durationMillis = 140)
            AnimationLevel.OFF -> snap()
        },
        label = "settingsLayoutToggleIndicator",
    )

    Box(
        modifier = modifier
            .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
            .yumaGlassCard(
                shape = pillShape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
                position = YumaSegmentPosition.Single,
                drawBorderOnTop = tokens.pixelCornersEnabled,
            )
            .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(pillShape))
            .padding(ToggleContainerPadding),
    ) {
        Box(
            modifier = Modifier
                .size(width = ToggleSegmentWidth, height = ToggleSegmentHeight)
                .graphicsLayer {
                    translationX = indicatorFraction * segmentWidthPx
                }
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = colors.chipSelectedBackground.copy(alpha = 1f),
                            cornerRadiusDp = (tokens.cornerRadiusDp * 0.55f).coerceAtMost(8f),
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .clip(pillShape)
                            .background(colors.chipSelectedBackground)
                    },
                ),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            LayoutToggleSegment(
                iconRes = R.drawable.list,
                label = "List",
                isSelected = selectedLayout == SettingsLayout.LIST,
                selectedTint = colors.chipSelectedContent,
                unselectedTint = colors.textSecondary,
                onClick = { onLayoutChange(SettingsLayout.LIST) },
            )
            LayoutToggleSegment(
                iconRes = R.drawable.grid_view,
                label = "Bento",
                isSelected = selectedLayout == SettingsLayout.BENTO,
                selectedTint = colors.chipSelectedContent,
                unselectedTint = colors.textSecondary,
                onClick = { onLayoutChange(SettingsLayout.BENTO) },
            )
        }
    }
}

@Composable
private fun LayoutToggleSegment(
    iconRes: Int,
    label: String,
    isSelected: Boolean,
    selectedTint: Color,
    unselectedTint: Color,
    onClick: () -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val pillShape = if (tokens.pixelCornersEnabled) {
        rememberYumaCardShape(tokens = tokens)
    } else {
        RoundedCornerShape(50)
    }
    Box(
        modifier = Modifier
            .size(width = ToggleSegmentWidth, height = ToggleSegmentHeight)
            .semantics {
                role = Role.Tab
                selected = isSelected
                contentDescription = label
            }
            .yumaClickable(pressedScale = 0.94f, onClick = onClick)
            .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(pillShape)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (isSelected) selectedTint else unselectedTint,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
fun SettingsBentoGrid(
    groups: List<SettingsGroup>,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    animationLevel: AnimationLevel,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        groups.forEachIndexed { groupIndex, group ->
            SettingsSectionLabel(
                text = group.title,
                modifier = Modifier
                    .padding(
                        top = if (groupIndex == 0) 0.dp else SettingsDimensions.SectionSpacing,
                        bottom = SettingsDimensions.SectionHeaderBottomPadding,
                    )
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
            )

            val items = group.items
            if (items.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.SegmentedGroupHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(BentoTileGap),
                ) {
                    val hasHeroTile = items.size % 2 == 1
                    val pairedStartIndex = if (hasHeroTile) 1 else 0

                    if (hasHeroTile) {
                        val heroItem = items.first()
                        SettingsBentoTile(
                            item = heroItem,
                            isWide = true,
                            modifier = Modifier.settingsLayoutMorphElement(
                                itemKey = heroItem.key,
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                animationLevel = animationLevel,
                            ),
                        )
                    }

                    val pairedItems = items.subList(pairedStartIndex, items.size)
                    pairedItems.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(BentoTileGap),
                        ) {
                            rowItems.forEach { item ->
                                SettingsBentoTile(
                                    item = item,
                                    isWide = false,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .settingsLayoutMorphElement(
                                            itemKey = item.key,
                                            sharedTransitionScope = sharedTransitionScope,
                                            animatedVisibilityScope = animatedVisibilityScope,
                                            animationLevel = animationLevel,
                                        ),
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBentoTile(
    item: SettingsItem,
    isWide: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
    )
    val effectiveAccent = if (item.accentColor.isSpecified) item.accentColor else MaterialTheme.colorScheme.primary
    val iconContentCandidate = contentColorFor(effectiveAccent)
    val iconContentColor = if (iconContentCandidate.isSpecified) iconContentCandidate else colors.textPrimary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .scrollCurveItem()
            .focusable()
            .containerTransformSource(
                key = item.transformKey,
                cornerRadius = SettingsDimensions.SegmentedCornerLarge,
            )
            .yumaClickable(pressedScale = 0.96f, onClick = item.onClick)
            .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled)
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
                position = YumaSegmentPosition.Single,
            )
            .clip(shape),
    ) {
        Icon(
            painter = item.iconRes?.let { painterResource(id = it) } ?: item.icon,
            contentDescription = null,
            tint = effectiveAccent.copy(alpha = SettingsDimensions.BackgroundGlyphAlpha),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 18.dp, y = 18.dp)
                .size(60.dp)
                .graphicsLayer { rotationZ = -12f },
        )
        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = BentoWideMinHeight)
                    .padding(
                        horizontal = SettingsDimensions.SegmentedItemPaddingHorizontal,
                        vertical = SettingsDimensions.SegmentedItemPaddingVertical,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BentoIconBadge(
                    item = item,
                    effectiveAccent = effectiveAccent,
                    iconContentColor = iconContentColor,
                    boxSize = SettingsDimensions.SegmentedIconBoxSize,
                    iconSize = SettingsDimensions.SegmentedIconSize,
                )

                Spacer(modifier = Modifier.width(SettingsDimensions.SegmentedIconSpacing))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    MarqueeText(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        ),
                        maxLines = 1,
                    )
                    item.subtitle?.let { subtitle ->
                        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedRowSpacing))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.showUpdateIndicator) effectiveAccent else colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                item.badge?.let { badge ->
                    Spacer(modifier = Modifier.width(SettingsDimensions.SegmentedBadgeSpacing))
                    BentoStatusBadge(text = badge)
                }

                Spacer(modifier = Modifier.width(SettingsDimensions.RowChevronSpacing))
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_right),
                    contentDescription = null,
                    modifier = Modifier.size(SettingsDimensions.ChevronSize),
                    tint = colors.textSecondary.copy(alpha = SettingsDimensions.RowChevronAlpha),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = BentoTileMinHeight)
                    .padding(SettingsDimensions.SpaceL),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    BentoIconBadge(
                        item = item,
                        effectiveAccent = effectiveAccent,
                        iconContentColor = iconContentColor,
                        boxSize = BentoTileIconBoxSize,
                        iconSize = BentoTileIconSize,
                    )
                    item.badge?.let { badge ->
                        BentoStatusBadge(text = badge)
                    }
                }

                Spacer(modifier = Modifier.height(SettingsDimensions.SpaceM))

                Column(verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedRowSpacing)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    item.subtitle?.let { subtitle ->
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (item.showUpdateIndicator) effectiveAccent else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoIconBadge(
    item: SettingsItem,
    effectiveAccent: Color,
    iconContentColor: Color,
    boxSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
) {
    val tokens = LocalYumaDesignTokens.current
    val iconShape = rememberPreferenceIconShape(item.title)
    Box(modifier = Modifier.size(boxSize)) {
        Box(
            modifier = Modifier
                .size(boxSize)
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = effectiveAccent.copy(alpha = 1f),
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                            ),
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = (tokens.cornerRadiusDp * 0.65f).coerceAtMost(10f),
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                            .clip(iconShape)
                            .background(effectiveAccent)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = item.icon,
                contentDescription = null,
                tint = iconContentColor,
                modifier = Modifier.size(iconSize),
            )
        }
        if (item.showUpdateIndicator) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(SettingsDimensions.BadgeSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error),
            )
        }
    }
}

@Composable
private fun BentoStatusBadge(text: String) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val badgeShape = RoundedCornerShape(SettingsDimensions.SegmentedBadgeCornerPercent)
    Box(
        modifier = Modifier
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = colors.buttonSecondary.copy(alpha = 1f),
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                        ),
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = (tokens.cornerRadiusDp * 0.65f).coerceAtMost(10f),
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(badgeShape)
                        .background(colors.buttonSecondary)
                },
            )
            .padding(
                horizontal = SettingsDimensions.BadgePaddingH,
                vertical = SettingsDimensions.BadgePaddingV,
            ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun Modifier.settingsLayoutMorphElement(
    itemKey: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    animationLevel: AnimationLevel,
): Modifier {
    if (animationLevel == AnimationLevel.OFF || sharedTransitionScope == null || animatedVisibilityScope == null) {
        return this
    }
    val boundsTransform = BoundsTransform { _, _ ->
        when (animationLevel) {
            AnimationLevel.FULL -> spring(
                dampingRatio = 0.85f,
                stiffness = 380f,
                visibilityThreshold = Rect.VisibilityThreshold,
            )
            AnimationLevel.REDUCED -> tween(durationMillis = 160)
            AnimationLevel.OFF -> snap()
        }
    }
    return with(sharedTransitionScope) {
        this@settingsLayoutMorphElement.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "settings-morph-$itemKey"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = boundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}
