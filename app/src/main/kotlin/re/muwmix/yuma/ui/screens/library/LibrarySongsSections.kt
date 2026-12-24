/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.component.YumaDropdownMenu
import re.muwmix.yuma.ui.component.YumaDropdownMenuItem
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.SongFilter
import re.muwmix.yuma.constants.SongSortType
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.ui.component.ItemThumbnail
import re.muwmix.yuma.ui.component.LibraryEmptyState
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaSegmentShape
import re.muwmix.yuma.utils.makeTimeString

@Composable
fun SongsFilterRow(
    filter: SongFilter,
    sortType: SongSortType,
    sortDescending: Boolean,
    onFilterChange: (SongFilter) -> Unit,
    onSortTypeChange: (SongSortType) -> Unit,
    onSortDescendingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = SettingsDimensions.SpaceS),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YumaChip(
            label = stringResource(R.string.filter_liked),
            selected = filter == SongFilter.LIKED,
            onClick = { onFilterChange(SongFilter.LIKED) },
        )
        YumaChip(
            label = stringResource(R.string.filter_downloaded),
            selected = filter == SongFilter.DOWNLOADED,
            onClick = { onFilterChange(SongFilter.DOWNLOADED) },
        )
        YumaChip(
            label = stringResource(R.string.all_songs),
            selected = filter == SongFilter.LIBRARY,
            onClick = { onFilterChange(SongFilter.LIBRARY) },
        )

        Spacer(modifier = Modifier.width(8.dp))

        var showSortMenu by remember { mutableStateOf(false) }
        val currentSortLabel = when (sortType) {
            SongSortType.CREATE_DATE -> {
                if (sortDescending) {
                    stringResource(R.string.newest_first)
                } else {
                    stringResource(R.string.oldest_first)
                }
            }
            SongSortType.NAME -> {
                if (sortDescending) stringResource(R.string.sort_z_to_a) else stringResource(R.string.sort_a_to_z)
            }
            SongSortType.ARTIST -> stringResource(R.string.sort_artist)
            SongSortType.PLAY_TIME -> stringResource(R.string.most_played_sort)
        }

        Box {
            val yumaColors = LocalYumaColors.current
            Row(
                modifier = Modifier
                    .height(SettingsDimensions.LibraryChipHeight)
                    .yumaClickable { showSortMenu = true }
                    .yumaGlassCard(
                        shape = CircleShape,
                        backgroundColor = yumaColors.glassBackground,
                        borderColor = yumaColors.glassBorder,
                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                    )
                    .clip(CircleShape)
                    .padding(horizontal = SettingsDimensions.RowHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = currentSortLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                    ),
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
                SongSortType.entries.forEach { type ->
                    val label = when (type) {
                        SongSortType.CREATE_DATE -> stringResource(R.string.recently_added)
                        SongSortType.NAME -> stringResource(R.string.sort_a_to_z)
                        SongSortType.ARTIST -> stringResource(R.string.sort_artist)
                        SongSortType.PLAY_TIME -> stringResource(R.string.most_played_sort)
                    }
                    YumaDropdownMenuItem(
                        text = label,
                        selected = sortType == type,
                        onClick = {
                            onSortTypeChange(type)
                            if (type == SongSortType.NAME) onSortDescendingChange(false)
                            showSortMenu = false
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(4.dp))
        val yumaColors = LocalYumaColors.current
        Box(
            modifier = Modifier
                .height(SettingsDimensions.LibraryChipHeight)
                .yumaClickable { onSortDescendingChange(!sortDescending) }
                .yumaGlassCard(
                    shape = CircleShape,
                    backgroundColor = yumaColors.glassBackground,
                    borderColor = yumaColors.glassBorder,
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                )
                .clip(CircleShape)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(
                    id = if (sortDescending) R.drawable.arrow_downward else R.drawable.arrow_upward,
                ),
                contentDescription = if (sortDescending) {
                    stringResource(R.string.sort_descending)
                } else {
                    stringResource(R.string.sort_ascending)
                },
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun SongsFilterRow(
    filter: SongFilter,
    sortType: SongSortType,
    sortDescending: Boolean,
    actions: LibrarySongsActions,
    modifier: Modifier = Modifier,
) = SongsFilterRow(
    filter = filter,
    sortType = sortType,
    sortDescending = sortDescending,
    onFilterChange = actions.onFilter,
    onSortTypeChange = actions.onSortType,
    onSortDescendingChange = actions.onSortDescending,
    modifier = modifier,
)

@Composable
fun SongsSpotlightCard(
    songCount: Int,
    totalDurationText: String,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
            .yumaGlassCard(
                shape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge),
                position = YumaSegmentPosition.Single,
            )
            .clip(RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge))
            .padding(20.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.your_collection),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val songsCountText = pluralStringResource(R.plurals.n_song, songCount, songCount)
                    Text(
                        text = if (totalDurationText.isNotEmpty()) {
                            "$songsCountText • $totalDurationText"
                        } else {
                            songsCountText
                        },
                        fontFamily = LocalAccentFontFamily.current,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                YumaButton(
                    onClick = onPlayClick,
                    variant = YumaButtonVariant.Primary,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.play),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.play),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
fun SongsSpotlightCard(
    uiState: LibrarySongsUiState,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) = SongsSpotlightCard(
    songCount = uiState.count,
    totalDurationText = uiState.totalDurationText,
    onPlayClick = onPlayClick,
    modifier = modifier,
)

@Composable
fun SongsEmptySection(
    filter: SongFilter,
    modifier: Modifier = Modifier,
) {
    val filterNameRes = when (filter) {
        SongFilter.LIKED -> R.string.filter_liked
        SongFilter.DOWNLOADED -> R.string.filter_downloaded
        SongFilter.LIBRARY -> R.string.all_songs
    }
    LibraryEmptyState(
        iconRes = when (filter) {
            SongFilter.LIKED -> R.drawable.favorite
            SongFilter.DOWNLOADED -> R.drawable.offline
            SongFilter.LIBRARY -> R.drawable.music_note
        },
        title = stringResource(R.string.no_results_found),
        subtitle = stringResource(filterNameRes),
        modifier = modifier
            .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = SettingsDimensions.SpaceXL),
    )
}

@Composable
fun LazyItemScope.SongRow(
    song: Song,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
) {
    val yumaColors = LocalYumaColors.current
    val position = yumaSegmentPosition(index, count)
    val segmentedShape = yumaSegmentShape(position)
    val backgroundColor =
        if (isActive) {
            MaterialTheme.colorScheme.primary.copy(alpha = SettingsDimensions.AlphaSubtle)
        } else {
            yumaColors.glassBackground
        }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
            .animateItem()
            .yumaCombinedClickable(
                pressedScale = SettingsAnimations.PressScale,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .yumaGlassCard(
                shape = segmentedShape,
                backgroundColor = backgroundColor,
                borderColor = yumaColors.glassBorder,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
                position = position,
            )
            .clip(segmentedShape)
            .padding(horizontal = SettingsDimensions.SpaceM, vertical = SettingsDimensions.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemThumbnail(
            thumbnailUrl = song.song.thumbnailUrl,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = RoundedCornerShape(SettingsDimensions.LibrarySmallRadius),
            placeholderIconRes = R.drawable.music_note,
            modifier = Modifier.size(52.dp),
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.song.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                ),
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artists.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.60f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isActive && isPlaying) {
                Icon(
                    painter = painterResource(id = R.drawable.graphic_eq),
                    contentDescription = stringResource(R.string.playing_desc),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }

            val context = LocalContext.current
            val durationText = makeTimeString(song.song.duration * 1000L, context)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isActive) SettingsDimensions.AlphaLow else 0.8f))
                    .padding(horizontal = SettingsDimensions.SpaceS, vertical = SettingsDimensions.SpaceXS),
            ) {
                Text(
                    text = durationText,
                    fontFamily = LocalAccentFontFamily.current,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.size(SettingsDimensions.RowIconSize),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.more_vert),
                    contentDescription = null,
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }
        }
    }
}
