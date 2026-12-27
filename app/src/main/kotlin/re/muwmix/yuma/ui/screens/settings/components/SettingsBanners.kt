/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun SettingsPermissionBanner(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val cardShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.BannerCardCornerRadius.value / 16f)).coerceAtMost(32f),
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
            .yumaCoverBorder(shape = cardShape, tokens = tokens),
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = SettingsDimensions.CardElevation),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SettingsDimensions.BannerContentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(SettingsDimensions.BannerIconSize)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                    alpha = SettingsDimensions.BannerIconBgAlpha,
                                ),
                                cornerRadiusDp = (tokens.cornerRadiusDp * 0.6f).coerceAtMost(8f),
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                        alpha = SettingsDimensions.BannerIconBgAlpha,
                                    ),
                                )
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.security),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(SettingsDimensions.BannerIconInnerSize),
                )
            }

            Spacer(modifier = Modifier.width(SettingsDimensions.BannerIconSpacing))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BannerColumnSpacing),
            ) {
                Text(
                    text = stringResource(R.string.permissions_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.permissions_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                        alpha = SettingsDimensions.BannerSubtitleAlpha,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(SettingsDimensions.BannerTextSpacing))

            YumaButton(
                onClick = onRequestPermission,
                variant = YumaButtonVariant.Primary,
                containerColor = MaterialTheme.colorScheme.onSecondaryContainer,
                contentColor = MaterialTheme.colorScheme.secondaryContainer,
                contentPadding = PaddingValues(
                    horizontal = SettingsDimensions.BannerButtonPaddingH,
                    vertical = SettingsDimensions.BannerButtonPaddingV,
                ),
            ) {
                Text(
                    text = stringResource(R.string.allow),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
fun SettingsUpdateBanner(
    latestVersion: String,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.BannerCardCornerRadius.value / 16f)).coerceAtMost(32f),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .yumaClickable(onClick = onClick)
            .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled)
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
            )
            .clip(shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SettingsDimensions.BannerContentPadding,
                    vertical = SettingsDimensions.BannerIconSpacing,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(SettingsDimensions.BannerIconSize)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                    alpha = SettingsDimensions.BannerIconBgAlphaSoft,
                                ),
                                cornerRadiusDp = (tokens.cornerRadiusDp * 0.6f).coerceAtMost(8f),
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                        alpha = SettingsDimensions.BannerIconBgAlphaSoft,
                                    ),
                                )
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.update),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(SettingsDimensions.BannerIconInnerSize),
                )
            }

            Spacer(modifier = Modifier.width(SettingsDimensions.BannerIconSpacing))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BannerColumnSpacing),
            ) {
                Text(
                    text = stringResource(R.string.new_version_available),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = if (latestVersion.startsWith("v", ignoreCase = true)) latestVersion else "v$latestVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                        alpha = SettingsDimensions.BannerVersionAlpha,
                    ),
                    fontWeight = FontWeight.Medium,
                )
            }

            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                        alpha = SettingsDimensions.BannerCloseAlpha,
                    ),
                    modifier = Modifier.size(SettingsDimensions.BannerCloseIconSize),
                )
            }
        }
    }
}
