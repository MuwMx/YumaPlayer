/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.component.YumaDropdownMenu
import re.muwmix.yuma.ui.component.YumaDropdownMenuItem
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ArtistFilter
import re.muwmix.yuma.constants.ArtistSortType
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaPixelOnColor
import re.muwmix.yuma.ui.theme.scrollCurveItem
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun SpotlightSection(
    topArtist: Artist?,
    totalArtistsCount: Int,
    onOpenTopArtist: () -> Unit,
    onPlayTopArtist: () -> Unit,
    onMenuTopArtist: () -> Unit,
    onFilterToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val artistShape = rememberYumaArtistShape(tokens)
    val pillShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 24f)

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .padding(vertical = SettingsDimensions.SpaceXS),
        horizontalArrangement = Arrangement.spacedBy(tokens.cardSpacingDp.dp),
    ) {
        // Left Card: Top Artist
        Box(
            modifier =
                Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
                    .containerTransformSource(
                        key = topArtist?.let { "artist-${it.id}" },
                        cornerRadius = cardRadius.dp,
                        coverUrl = topArtist?.artist?.thumbnailUrl,
                    )
                    .yumaClickable(
                        pressedScale = SettingsAnimations.PressScale,
                        onClick = onOpenTopArtist,
                    )
                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                    .yumaGlassCard(
                        shape = cardShape,
                        backgroundColor = yumaColors.glassBackground,
                        borderColor = yumaColors.glassBorder,
                        position = YumaSegmentPosition.Single,
                    )
                    .clip(cardShape)
                    .padding(SettingsDimensions.SpaceL),
        ) {
            Column(
                modifier = Modifier.fillMaxHeight(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val badgeBg = MaterialTheme.colorScheme.primary.copy(alpha = 1f)
                    val badgeFg = if (tokens.pixelCornersEnabled) rememberYumaPixelOnColor(badgeBg) else MaterialTheme.colorScheme.onPrimary
                    Box(
                        modifier =
                            Modifier
                                .size(SettingsDimensions.LibraryChipHeight)
                                .then(
                                    if (tokens.pixelCornersEnabled) {
                                        Modifier.yumaPixelSurface(
                                            backgroundColor = badgeBg,
                                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                                alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                                            ),
                                            borderWidth = tokens.borderWidthDp.dp,
                                            cornerRadiusDp = tokens.artistCornerRadiusDp.coerceAtMost(10f),
                                            tokens = tokens,
                                        )
                                    } else {
                                        Modifier
                                            .clip(artistShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.person),
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.top_artist_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = topArtist?.artist?.name ?: stringResource(R.string.no_artist_yet),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YumaButton(
                        onClick = onPlayTopArtist,
                        variant = YumaButtonVariant.Primary,
                        shape = pillShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.play_all),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }

                    IconButton(
                        onClick = onMenuTopArtist,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.more_vert),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // Right Card: Total Count
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .yumaClickable(
                        pressedScale = SettingsAnimations.PressScale,
                        onClick = onFilterToggle,
                    )
                    .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                    .yumaGlassCard(
                        shape = cardShape,
                        backgroundColor = yumaColors.glassBackground,
                        borderColor = yumaColors.glassBorder,
                        position = YumaSegmentPosition.Single,
                    )
                    .clip(cardShape)
                    .padding(SettingsDimensions.SpaceL),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.artists),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        painter = painterResource(id = R.drawable.arrow_forward),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Column {
                    AnimatedDotMatrixCount(
                        count = totalArtistsCount,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.total_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun SortFilterBar(
    sortType: ArtistSortType,
    sortDescending: Boolean,
    filter: ArtistFilter,
    onSortTypeChange: (ArtistSortType) -> Unit,
    onSortDescendingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val pillShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = 24f)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var showSortMenu by remember { mutableStateOf(false) }
        val currentSortLabel =
            when (sortType) {
                ArtistSortType.CREATE_DATE -> {
                    if (sortDescending) {
                        stringResource(R.string.newest_first)
                    } else {
                        stringResource(R.string.oldest_first)
                    }
                }

                ArtistSortType.NAME -> {
                    if (sortDescending) {
                        stringResource(R.string.sort_z_to_a)
                    } else {
                        stringResource(R.string.sort_a_to_z)
                    }
                }

                ArtistSortType.SONG_COUNT -> {
                    if (sortDescending) {
                        stringResource(R.string.most_tracks)
                    } else {
                        stringResource(R.string.least_tracks)
                    }
                }

                ArtistSortType.PLAY_TIME -> {
                    stringResource(R.string.play_time)
                }
            }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Row(
                    modifier =
                        Modifier
                            .height(SettingsDimensions.LibraryChipHeight)
                            .yumaClickable { showSortMenu = true }
                            .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
                            .yumaGlassCard(
                                shape = pillShape,
                                backgroundColor = yumaColors.glassBackground,
                                borderColor = yumaColors.glassBorder,
                            )
                            .clip(pillShape)
                            .padding(horizontal = SettingsDimensions.RowHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = currentSortLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        painter = painterResource(id = R.drawable.expand_more),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                }

                YumaDropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                ) {
                    ArtistSortType.entries.forEach { type ->
                        val label =
                            when (type) {
                                ArtistSortType.CREATE_DATE -> stringResource(R.string.recently_added)
                                ArtistSortType.NAME -> stringResource(R.string.sort_a_to_z)
                                ArtistSortType.SONG_COUNT -> stringResource(R.string.tracks_count_label)
                                ArtistSortType.PLAY_TIME -> stringResource(R.string.play_time)
                            }
                        YumaDropdownMenuItem(
                            text = label,
                            selected = sortType == type,
                            onClick = {
                                onSortTypeChange(type)
                                if (type == ArtistSortType.NAME) onSortDescendingChange(false)
                                showSortMenu = false
                            },
                        )
                    }
                }
            }

            // Sort direction toggle button
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier =
                    Modifier
                        .size(SettingsDimensions.LibraryChipHeight)
                        .yumaClickable { onSortDescendingChange(!sortDescending) }
                        .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
                        .yumaGlassCard(
                            shape = pillShape,
                            backgroundColor = yumaColors.glassBackground,
                            borderColor = yumaColors.glassBorder,
                        )
                        .clip(pillShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter =
                        painterResource(
                            id = if (sortDescending) R.drawable.arrow_downward else R.drawable.arrow_upward,
                        ),
                    contentDescription =
                        if (sortDescending) {
                            stringResource(R.string.sort_descending)
                        } else {
                            stringResource(R.string.sort_ascending)
                        },
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Row(
            modifier =
                Modifier
                    .height(SettingsDimensions.LibraryChipHeight)
                    .yumaHardShadow(shape = pillShape, enabled = tokens.hardShadowEnabled)
                    .yumaGlassCard(
                        shape = pillShape,
                        backgroundColor = yumaColors.glassBackground,
                        borderColor = yumaColors.glassBorder,
                    )
                    .clip(pillShape)
                    .padding(horizontal = SettingsDimensions.SpaceM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    if (filter == ArtistFilter.LIKED) {
                        stringResource(R.string.subscribed_only)
                    } else {
                        stringResource(R.string.all_artists_filter)
                    },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistGridCard(
    artistWrapper: Artist,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val artistShape = rememberYumaArtistShape(tokens)
    val artist = artistWrapper.artist

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .scrollCurveItem()
                .containerTransformSource(
                    key = "artist-${artist.id}",
                    cornerRadius = cardRadius.dp,
                    coverUrl = artist.thumbnailUrl,
                )
                .yumaCombinedClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                .yumaGlassCard(
                    shape = cardShape,
                    backgroundColor = yumaColors.glassBackground,
                    borderColor = yumaColors.glassBorder,
                )
                .clip(cardShape)
                .padding(horizontal = SettingsDimensions.SpaceS, vertical = SettingsDimensions.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = artist.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(52.dp)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier
                                .yumaPixelClippedCover(
                                    cornerRadiusDp = tokens.artistCornerRadiusDp,
                                    tokens = tokens,
                                )
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        } else {
                            Modifier
                                .clip(artistShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .yumaCoverBorder(artistShape, tokens)
                        },
                    ),
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.artist_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (tokens.pixelCornersEnabled) {
            val playBg = MaterialTheme.colorScheme.primary.copy(alpha = 1f)
            val playFg = rememberYumaPixelOnColor(playBg)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .yumaClickable(onClick = onPlayClick)
                    .yumaPixelSurface(
                        backgroundColor = playBg,
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                        ),
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = (tokens.cornerRadiusDp * 0.7f).coerceAtMost(10f),
                        tokens = tokens,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.play),
                    contentDescription = null,
                    tint = playFg,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            IconButton(
                onClick = onPlayClick,
                modifier = Modifier.size(32.dp),
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.AlphaSubtle),
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.play),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
fun RecentArtistsRow(
    artists: List<Artist>,
    onArtistClick: (Artist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)
    val artistShape = rememberYumaArtistShape(tokens)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(tokens.cardSpacingDp.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(artists.take(5), key = { it.id }, contentType = { "recent_artist" }) { artistWrapper ->
            val artist = artistWrapper.artist
            Column(
                modifier =
                    Modifier
                        .width(84.dp)
                        .scrollCurveItem()
                        .containerTransformSource(
                            key = "artist-${artist.id}",
                            coverUrl = artist.thumbnailUrl,
                        )
                        .yumaClickable(
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = { onArtistClick(artistWrapper) },
                        )
                        .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
                        .yumaGlassCard(
                            shape = cardShape,
                            backgroundColor = LocalYumaColors.current.glassBackground,
                            borderColor = LocalYumaColors.current.glassBorder,
                            position = YumaSegmentPosition.Single,
                        )
                        .clip(cardShape)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AsyncImage(
                    model = artist.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(60.dp)
                            .then(
                                if (tokens.pixelCornersEnabled) {
                                    Modifier.yumaPixelClippedCover(
                                        cornerRadiusDp = tokens.artistCornerRadiusDp,
                                        tokens = tokens,
                                    )
                                } else {
                                    Modifier
                                        .clip(artistShape)
                                        .yumaCoverBorder(artistShape, tokens)
                                },
                            ),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
