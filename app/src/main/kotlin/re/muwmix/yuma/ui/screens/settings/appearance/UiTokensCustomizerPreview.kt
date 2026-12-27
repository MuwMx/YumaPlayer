// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.generateDarkColorSchemeFromSeed
import re.muwmix.yuma.ui.theme.generateLightColorSchemeFromSeed
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaGroupedShape
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
internal fun UiTokensCustomizerPreview(
    tokens: YumaDesignTokens,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fallbackSeed = MaterialTheme.colorScheme.primary
    val seedColor = remember(tokens.customAccentHex, fallbackSeed) {
        YumaDesignTokensCodec.hexToColorOrNull(tokens.customAccentHex) ?: fallbackSeed
    }
    val previewScheme = remember(seedColor, isDark) {
        if (isDark) {
            generateDarkColorSchemeFromSeed(seedColor)
        } else {
            generateLightColorSchemeFromSeed(seedColor)
        }
    }

    val cardShape = rememberYumaCardShape(tokens)
    val artistShape = rememberYumaArtistShape(tokens)
    val firstBtnShape = rememberYumaGroupedShape(
        position = YumaSegmentPosition.First,
        tokens = tokens,
        horizontal = true,
    )
    val lastBtnShape = rememberYumaGroupedShape(
        position = YumaSegmentPosition.Last,
        tokens = tokens,
        horizontal = true,
    )

    val borderColor = previewScheme.outline.copy(alpha = tokens.surfaceBorderAlpha)
    val hasBorder = tokens.borderWidthDp > 0.01f && tokens.surfaceBorderAlpha > 0.01f
    val isPixel = tokens.pixelCornersEnabled
    val cardBorderModifier = if (hasBorder) {
        Modifier.border(tokens.borderWidthDp.dp, borderColor, cardShape)
    } else {
        Modifier
    }
    val artistBorderModifier = if (hasBorder) {
        Modifier.border(tokens.borderWidthDp.dp, borderColor, artistShape)
    } else {
        Modifier
    }
    val pixelCardBg = lerp(previewScheme.surfaceContainer, previewScheme.primary, tokens.bgEffectAlpha).copy(alpha = 1f)
    val pixelBorderColor = if (hasBorder) borderColor else previewScheme.outlineVariant.copy(alpha = 0f)
    val innerBtnRadius = if (tokens.cardSpacingDp < 6f) 4f else tokens.cornerRadiusDp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 2.dp, bottom = 2.dp)
            .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
            .then(
                if (isPixel) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = pixelCardBg,
                        borderColor = pixelBorderColor,
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = tokens.cornerRadiusDp,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(cardShape)
                        .background(previewScheme.surfaceContainer)
                        .background(previewScheme.primary.copy(alpha = tokens.bgEffectAlpha))
                        .then(cardBorderModifier)
                },
            )
            .padding(tokens.cardPaddingDp.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = previewScheme.primaryContainer.copy(alpha = 1f),
                                borderColor = pixelBorderColor,
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = tokens.cornerRadiusDp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(cardShape)
                                .background(previewScheme.primaryContainer)
                                .then(cardBorderModifier)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = previewScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.ui_customizer_preview_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = previewScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.ui_customizer_preview_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = previewScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .yumaHardShadow(shape = artistShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = previewScheme.secondaryContainer.copy(alpha = 1f),
                                borderColor = pixelBorderColor,
                                borderWidth = tokens.borderWidthDp.dp,
                                cornerRadiusDp = tokens.artistCornerRadiusDp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(artistShape)
                                .background(previewScheme.secondaryContainer)
                                .then(artistBorderModifier)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.person),
                    contentDescription = null,
                    tint = previewScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(tokens.cardSpacingDp.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .yumaHardShadow(shape = firstBtnShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = previewScheme.primary.copy(alpha = 1f),
                                borderColor = pixelBorderColor,
                                borderWidth = tokens.borderWidthDp.dp,
                                topStartRadiusDp = tokens.cornerRadiusDp,
                                bottomStartRadiusDp = tokens.cornerRadiusDp,
                                topEndRadiusDp = innerBtnRadius,
                                bottomEndRadiusDp = innerBtnRadius,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(firstBtnShape)
                                .background(previewScheme.primary)
                                .then(if (hasBorder) Modifier.border(tokens.borderWidthDp.dp, borderColor, firstBtnShape) else Modifier)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        tint = previewScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.ui_customizer_preview_play),
                        style = MaterialTheme.typography.labelMedium,
                        color = previewScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .yumaHardShadow(shape = lastBtnShape, enabled = tokens.hardShadowEnabled, offsetX = 2.dp, offsetY = 2.dp)
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = previewScheme.secondaryContainer.copy(alpha = 1f),
                                borderColor = pixelBorderColor,
                                borderWidth = tokens.borderWidthDp.dp,
                                topStartRadiusDp = innerBtnRadius,
                                bottomStartRadiusDp = innerBtnRadius,
                                topEndRadiusDp = tokens.cornerRadiusDp,
                                bottomEndRadiusDp = tokens.cornerRadiusDp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(lastBtnShape)
                                .background(previewScheme.secondaryContainer)
                                .then(if (hasBorder) Modifier.border(tokens.borderWidthDp.dp, borderColor, lastBtnShape) else Modifier)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.favorite_border),
                        contentDescription = null,
                        tint = previewScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.ui_customizer_preview_like),
                        style = MaterialTheme.typography.labelMedium,
                        color = previewScheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
