/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.library

import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.yumaFavoritePainter
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaArtworkSurfaceColor
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface
import re.muwmix.yuma.utils.makeTimeString

@Composable
fun SpotifyLikedHeaderHero(
    total: Int,
    tracksCount: Int,
    loadedDurationMs: Long,
    hasTracks: Boolean,
    gradientColors: List<Color>,
    onRefresh: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val coverRadius = (tokens.cornerRadiusDp * (SettingsDimensions.LibraryCardRadius.value / 16f)).coerceAtMost(32f)
    val coverShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = coverRadius)
    val pillShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 24f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .padding(top = SettingsDimensions.SpaceS, bottom = 20.dp),
        ) {
            val coverMaskColor = LocalYumaArtworkSurfaceColor.current.takeOrElse { MaterialTheme.colorScheme.surface }
            Surface(
                modifier =
                    Modifier
                        .size(240.dp)
                        .yumaHardShadow(shape = coverShape, enabled = tokens.hardShadowEnabled)
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaCoverBorder(
                                    shape = coverShape,
                                    tokens = tokens,
                                    maskColor = coverMaskColor,
                                )
                            } else {
                                Modifier
                                    .shadow(
                                        elevation = if (tokens.hardShadowEnabled) 0.dp else 24.dp,
                                        shape = coverShape,
                                        spotColor =
                                            gradientColors.getOrNull(0)?.copy(alpha = SettingsDimensions.AlphaLow)
                                                ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                    )
                                    .yumaCoverBorder(coverShape, tokens)
                            },
                        ),
                shape = coverShape,
                color = if (tokens.pixelCornersEnabled) Color.Transparent else MaterialTheme.colorScheme.errorContainer,
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier.background(MaterialTheme.colorScheme.errorContainer)
                                } else {
                                    Modifier
                                },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = yumaFavoritePainter(isLiked = true),
                        contentDescription = null,
                        modifier = Modifier.size(80.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.spotify_liked_songs),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 32.dp),
        )

        Text(
            text = stringResource(R.string.spotify_account),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .padding(top = SettingsDimensions.SpaceS)
                    .padding(horizontal = 32.dp),
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val trackCount = if (total > 0) total else tracksCount
            MetadataChip(
                icon = R.drawable.music_note,
                text = pluralStringResource(R.plurals.n_song, trackCount, trackCount),
            )

            if (loadedDurationMs > 0L) {
                val context = LocalContext.current
                MetadataChip(
                    icon = R.drawable.timer,
                    text = makeTimeString(loadedDurationMs, context),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        val refreshLabel = stringResource(R.string.spotify_reload_playlist)
        val shuffleLabel = stringResource(R.string.shuffle)

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = SettingsDimensions.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .yumaClickable(
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = onRefresh,
                        )
                        .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
                        .yumaGlassCard(
                            shape = pillShape,
                            backgroundColor = LocalYumaColors.current.glassBackground,
                        )
                        .clip(pillShape)
                        .semantics(mergeDescendants = true) {
                            contentDescription = refreshLabel
                            role = Role.Button
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.sync),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }

            val playBgColor =
                if (hasTracks) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.AlphaDisabled)
                }
            val pixelPlayBgColor =
                if (hasTracks) {
                    MaterialTheme.colorScheme.primary
                } else {
                    lerp(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.primary,
                        SettingsDimensions.AlphaDisabled,
                    )
                }
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .yumaClickable(
                            enabled = hasTracks,
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = onPlay,
                        )
                        .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
                        .then(
                            if (tokens.pixelCornersEnabled) {
                                Modifier.yumaPixelSurface(
                                    backgroundColor = pixelPlayBgColor,
                                    borderColor =
                                        MaterialTheme.colorScheme.outlineVariant.copy(
                                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                        ),
                                    borderWidth = tokens.borderWidthDp.dp,
                                    cornerRadiusDp = 24f,
                                    tokens = tokens,
                                )
                            } else {
                                Modifier
                                    .background(
                                        color = playBgColor,
                                        shape = pillShape,
                                    )
                                    .clip(pillShape)
                            },
                        )
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                        },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = SettingsDimensions.SpaceS),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        tint =
                            if (hasTracks) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = SettingsDimensions.AlphaDisabled)
                            },
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.play),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color =
                            if (hasTracks) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = SettingsDimensions.AlphaDisabled)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .yumaClickable(
                            enabled = hasTracks,
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = onShuffle,
                        )
                        .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
                        .yumaGlassCard(
                            shape = pillShape,
                            backgroundColor = LocalYumaColors.current.glassBackground,
                        )
                        .clip(pillShape)
                        .semantics(mergeDescendants = true) {
                            contentDescription = shuffleLabel
                            role = Role.Button
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.shuffle),
                    contentDescription = null,
                    tint =
                        if (hasTracks) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = SettingsDimensions.AlphaDisabled)
                        },
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun MetadataChip(
    icon: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val chipRadius = (tokens.cornerRadiusDp * (SettingsDimensions.LibraryCardRadius.value / 16f)).coerceAtMost(32f)
    val chipShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = chipRadius)
    Row(
        modifier =
            modifier
                .yumaHardShadow(shape = chipShape, enabled = tokens.hardShadowEnabled)
                .yumaGlassCard(
                    shape = chipShape,
                    backgroundColor = LocalYumaColors.current.glassBackground,
                )
                .clip(chipShape)
                .padding(horizontal = SettingsDimensions.SpaceS, vertical = 6.dp)
                .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = text,
            fontFamily = LocalAccentFontFamily.current,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
