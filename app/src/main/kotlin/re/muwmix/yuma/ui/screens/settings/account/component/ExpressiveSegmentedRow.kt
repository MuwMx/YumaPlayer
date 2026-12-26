/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalMarqueeEnabled
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.LocalPreferenceGroupPosition
import re.muwmix.yuma.ui.component.PreferenceGroupPosition
import re.muwmix.yuma.ui.component.rememberPreferenceIconShape
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

private val RowIconSize = 42.dp

@Composable
fun ExpressiveSegmentedRow(
    icon: Painter,
    title: String,
    subtitle: String? = null,
    selectedValue: Boolean,
    onValueSelected: (Boolean) -> Unit,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val groupPosition = LocalPreferenceGroupPosition.current
    val segmentPosition = when (groupPosition) {
        null,
        PreferenceGroupPosition.Single -> YumaSegmentPosition.Single
        PreferenceGroupPosition.First -> YumaSegmentPosition.First
        PreferenceGroupPosition.Middle -> YumaSegmentPosition.Middle
        PreferenceGroupPosition.Last -> YumaSegmentPosition.Last
    }

    val shape = when (groupPosition) {
        null,
        PreferenceGroupPosition.Single -> RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
        PreferenceGroupPosition.First -> RoundedCornerShape(
            topStart = SettingsDimensions.SegmentedCornerLarge,
            topEnd = SettingsDimensions.SegmentedCornerLarge,
            bottomEnd = SettingsDimensions.SegmentedCornerSmall,
            bottomStart = SettingsDimensions.SegmentedCornerSmall,
        )
        PreferenceGroupPosition.Middle -> RoundedCornerShape(SettingsDimensions.SegmentedCornerSmall)
        PreferenceGroupPosition.Last -> RoundedCornerShape(
            topStart = SettingsDimensions.SegmentedCornerSmall,
            topEnd = SettingsDimensions.SegmentedCornerSmall,
            bottomEnd = SettingsDimensions.SegmentedCornerLarge,
            bottomStart = SettingsDimensions.SegmentedCornerLarge,
        )
    }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaHardShadow(
                    shape = shape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                    segmentPosition = segmentPosition,
                )
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = colors.glassBackground,
                    borderColor = colors.glassBorder,
                    position = segmentPosition,
                )
                .clip(shape)
                .padding(
                    horizontal = SettingsDimensions.RowHorizontalPadding,
                    vertical = SettingsDimensions.RowVerticalPadding,
                ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemPaddingVertical)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.RowIconSpacing),
            ) {
                ExpressiveRowIcon(
                    icon = icon,
                    title = title,
                    tint = MaterialTheme.colorScheme.primary,
                )

                val marqueeEnabled = LocalMarqueeEnabled.current
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = if (marqueeEnabled) TextOverflow.Clip else TextOverflow.Ellipsis,
                        modifier = if (marqueeEnabled) Modifier.basicMarquee() else Modifier,
                    )
                    subtitle?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = 1,
                            overflow = if (marqueeEnabled) TextOverflow.Clip else TextOverflow.Ellipsis,
                            modifier = if (marqueeEnabled) Modifier.basicMarquee() else Modifier,
                        )
                    }
                }
            }

            val indicatorOffset by animateFloatAsState(
                targetValue = if (selectedValue) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "SourceIndicatorOffset"
            )

            val barShape = RoundedCornerShape(SettingsDimensions.RadiusL)
            val outerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(16f)
            val innerRadiusDp = (outerRadiusDp - 4f).coerceAtLeast(tokens.pixelStepDp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                borderColor = colors.glassBorder,
                                cornerRadiusDp = outerRadiusDp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(barShape)
                                .background(colors.glassBackground)
                                .border(1.dp, colors.glassBorder, barShape)
                        },
                    ),
                contentAlignment = Alignment.CenterStart
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SettingsDimensions.SpaceXS)
                ) {
                    val tabWidth = maxWidth / 2

                    if (tokens.pixelCornersEnabled) {
                        Box(
                            modifier = Modifier
                                .size(width = tabWidth, height = 36.dp)
                                .offset(x = tabWidth * indicatorOffset)
                                .yumaPixelSurface(
                                    backgroundColor = MaterialTheme.colorScheme.primary,
                                    borderColor = colors.glassBorder,
                                    cornerRadiusDp = innerRadiusDp,
                                    tokens = tokens,
                                ),
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(SettingsDimensions.RadiusM),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(width = tabWidth, height = 36.dp)
                                .offset(x = tabWidth * indicatorOffset)
                        ) {}
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .then(
                                    if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(RoundedCornerShape(SettingsDimensions.RadiusM)),
                                )
                                .clickable { onValueSelected(false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.home_provider_youtube_music),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!selectedValue) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .then(
                                    if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(RoundedCornerShape(SettingsDimensions.RadiusM)),
                                )
                                .clickable { onValueSelected(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.home_provider_spotify),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedValue) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExpressiveRowIcon(
    icon: Painter,
    title: String,
    tint: Color,
    emphasized: Boolean = false,
) {
    val iconShape = rememberPreferenceIconShape(title)
    val bgColor = if (emphasized) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        tint.copy(alpha = 0.18f).compositeOver(MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    val iconTint = if (emphasized) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        tint
    }

    Surface(
        modifier = Modifier.size(RowIconSize),
        shape = iconShape,
        color = bgColor,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                painter = icon,
                contentDescription = null,
                modifier = Modifier.size(SettingsDimensions.SegmentedIconSize),
                tint = iconTint,
            )
        }
    }
}
