// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.component.YumaPixelPlayButton
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaDesignTokensCodec
import re.muwmix.yuma.ui.theme.generateDarkColorSchemeFromSeed
import re.muwmix.yuma.ui.theme.generateLightColorSchemeFromSeed
import re.muwmix.yuma.ui.theme.pureBlack
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import kotlin.math.roundToInt

@Composable
internal fun UiTokensCustomizerPreview(
    tokens: YumaDesignTokens,
    collapseProgress: Float = 0f,
    avatarUrl: String? = null,
    accountName: String? = null,
    trackTitle: String? = null,
    trackSubtitle: String? = null,
    artworkUrl: String? = null,
    modifier: Modifier = Modifier,
) {
    val baseScheme = MaterialTheme.colorScheme
    val isDark = baseScheme.background.luminance() < 0.5f
    val isPureBlack = baseScheme.background == Color.Black
    val fallbackSeed = baseScheme.primary
    val seedColor = remember(tokens.customAccentHex, fallbackSeed) {
        YumaDesignTokensCodec.hexToColorOrNull(tokens.customAccentHex) ?: fallbackSeed
    }
    val previewScheme = remember(seedColor, isDark, isPureBlack) {
        if (isDark) {
            generateDarkColorSchemeFromSeed(seedColor).pureBlack(isPureBlack)
        } else {
            generateLightColorSchemeFromSeed(seedColor)
        }
    }

    var chipSelected by remember { mutableStateOf(true) }
    var switchChecked by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var isLiked by remember { mutableStateOf(false) }

    val cardShape = rememberYumaCardShape(tokens)
    val artistShape = rememberYumaArtistShape(tokens)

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

    val clampedProgress = collapseProgress.coerceIn(0f, 1f)
    val row1Factor = (1f - clampedProgress).coerceIn(0f, 1f)
    val verticalPadding = lerp(
        tokens.cardPaddingDp.dp,
        tokens.cardPaddingDp.dp.coerceAtMost(8.dp),
        clampedProgress,
    )
    val rowGap = tokens.sectionSpacingDp.dp.coerceAtMost(24.dp)
    val controlSpacing = tokens.cardSpacingDp.dp.coerceAtMost(16.dp)

    val profileLabel = accountName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.ui_customizer_preview_title)
    val resolvedTrackTitle = trackTitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.ui_customizer_preview_title)
    val resolvedTrackSubtitle = trackSubtitle?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.ui_customizer_preview_subtitle)

    CompositionLocalProvider(LocalYumaDesignTokens provides tokens) {
        MaterialTheme(
            colorScheme = previewScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
        ) {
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
                    .padding(horizontal = tokens.cardPaddingDp.dp, vertical = verticalPadding),
            ) {
                if (row1Factor > 0.001f) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val collapsedHeight = (placeable.height * row1Factor).roundToInt()
                                layout(placeable.width, collapsedHeight) {
                                    placeable.placeRelative(0, 0)
                                }
                            }
                            .graphicsLayer { alpha = row1Factor },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PreviewAvatarBox(
                                avatarUrl = avatarUrl,
                                tokens = tokens,
                                artistShape = artistShape,
                                artistBorderModifier = artistBorderModifier,
                                isPixel = isPixel,
                                pixelBorderColor = pixelBorderColor,
                                containerColor = previewScheme.secondaryContainer,
                                iconTint = previewScheme.onSecondaryContainer,
                            )

                            Text(
                                text = profileLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = previewScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )

                            YumaChip(
                                label = stringResource(R.string.ui_customizer_preview_label),
                                selected = chipSelected,
                                onClick = { chipSelected = !chipSelected },
                            )

                            YumaGooSwitch(
                                checked = switchChecked,
                                onCheckedChange = { switchChecked = it },
                            )
                        }
                        Spacer(Modifier.height(rowGap))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(controlSpacing),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (clampedProgress > 0.001f) {
                            Row(
                                modifier = Modifier
                                    .clipToBounds()
                                    .layout { measurable, constraints ->
                                        val placeable = measurable.measure(constraints)
                                        val expandedWidth = (placeable.width * clampedProgress).roundToInt()
                                        layout(expandedWidth, placeable.height) {
                                            placeable.placeRelative(0, 0)
                                        }
                                    }
                                    .graphicsLayer { alpha = clampedProgress },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PreviewAvatarBox(
                                    avatarUrl = avatarUrl,
                                    tokens = tokens,
                                    artistShape = artistShape,
                                    artistBorderModifier = artistBorderModifier,
                                    isPixel = isPixel,
                                    pixelBorderColor = pixelBorderColor,
                                    containerColor = previewScheme.secondaryContainer,
                                    iconTint = previewScheme.onSecondaryContainer,
                                )
                                Spacer(Modifier.width(controlSpacing))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .yumaHardShadow(
                                    shape = cardShape,
                                    enabled = tokens.hardShadowEnabled,
                                    offsetX = 2.dp,
                                    offsetY = 2.dp,
                                )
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
                            if (!artworkUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = artworkUrl,
                                    placeholder = painterResource(R.drawable.music_note),
                                    error = painterResource(R.drawable.music_note),
                                    fallback = painterResource(R.drawable.music_note),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (isPixel) {
                                                Modifier.yumaPixelClippedCover(
                                                    cornerRadiusDp = tokens.cornerRadiusDp,
                                                    borderColor = pixelBorderColor,
                                                    borderWidth = tokens.borderWidthDp.dp,
                                                    tokens = tokens,
                                                )
                                            } else {
                                                Modifier.clip(cardShape)
                                            },
                                        ),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.music_note),
                                    contentDescription = null,
                                    tint = previewScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = resolvedTrackTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = previewScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = resolvedTrackSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = previewScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(controlSpacing),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .yumaClickable { isLiked = !isLiked }
                                .yumaHardShadow(
                                    shape = cardShape,
                                    enabled = tokens.hardShadowEnabled,
                                    offsetX = 2.dp,
                                    offsetY = 2.dp,
                                )
                                .then(
                                    if (isPixel) {
                                        Modifier.yumaPixelSurface(
                                            backgroundColor = previewScheme.secondaryContainer.copy(alpha = 1f),
                                            borderColor = pixelBorderColor,
                                            borderWidth = tokens.borderWidthDp.dp,
                                            cornerRadiusDp = tokens.cornerRadiusDp,
                                            tokens = tokens,
                                        )
                                    } else {
                                        Modifier
                                            .clip(cardShape)
                                            .background(previewScheme.secondaryContainer)
                                            .then(cardBorderModifier)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isLiked) R.drawable.favorite else R.drawable.favorite_border,
                                ),
                                contentDescription = stringResource(R.string.ui_customizer_preview_like),
                                tint = if (isLiked) previewScheme.primary else previewScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        YumaPixelPlayButton(
                            iconPainter = painterResource(
                                if (isPlaying) R.drawable.pause else R.drawable.play,
                            ),
                            contentDescription = stringResource(R.string.ui_customizer_preview_play),
                            size = 36.dp,
                            iconSize = 20.dp,
                            containerColor = previewScheme.primary,
                            contentColor = previewScheme.onPrimary,
                            standardShape = cardShape,
                            hardShadowEnabled = tokens.hardShadowEnabled,
                            onClick = { isPlaying = !isPlaying },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewAvatarBox(
    avatarUrl: String?,
    tokens: YumaDesignTokens,
    artistShape: Shape,
    artistBorderModifier: Modifier,
    isPixel: Boolean,
    pixelBorderColor: Color,
    containerColor: Color,
    iconTint: Color,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .yumaHardShadow(
                shape = artistShape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .then(
                if (isPixel) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = containerColor.copy(alpha = 1f),
                        borderColor = pixelBorderColor,
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = tokens.artistCornerRadiusDp,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(artistShape)
                        .background(containerColor)
                        .then(artistBorderModifier)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                placeholder = painterResource(R.drawable.person),
                error = painterResource(R.drawable.person),
                fallback = painterResource(R.drawable.person),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isPixel) {
                            Modifier.yumaPixelClippedCover(
                                cornerRadiusDp = tokens.artistCornerRadiusDp,
                                borderColor = pixelBorderColor,
                                borderWidth = tokens.borderWidthDp.dp,
                                tokens = tokens,
                            )
                        } else {
                            Modifier.clip(artistShape)
                        },
                    ),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.person),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
