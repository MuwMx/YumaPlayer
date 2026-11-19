/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AutoPlaylistSongSortType
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.playlist.source.PlaylistSortInfo
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.SortHeader

/**
 * Unified sort header. Editable (Room) playlists expose [PlaylistSongSortType]
 * (including `CUSTOM` + reorder lock); non-editable sortable playlists (Auto,
 * Cache) expose [AutoPlaylistSongSortType] so no dummy `CUSTOM` entry appears.
 */
@Composable
internal fun PlaylistDetailSortHeader(
    sortInfo: PlaylistSortInfo,
    editable: Boolean,
    locked: Boolean,
    onSortTypeChange: (PlaylistSongSortType) -> Unit,
    onSortDescendingChange: (Boolean) -> Unit,
    onToggleLock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(start = 16.dp),
    ) {
        if (editable) {
            SortHeader(
                sortType = sortInfo.sortType,
                sortDescending = sortInfo.descending,
                onSortTypeChange = onSortTypeChange,
                onSortDescendingChange = onSortDescendingChange,
                sortTypeText = { type ->
                    when (type) {
                        PlaylistSongSortType.CUSTOM -> R.string.sort_by_custom
                        PlaylistSongSortType.CREATE_DATE -> R.string.sort_by_create_date
                        PlaylistSongSortType.NAME -> R.string.sort_by_name
                        PlaylistSongSortType.ARTIST -> R.string.sort_by_artist
                        PlaylistSongSortType.PLAY_TIME -> R.string.sort_by_play_time
                    }
                },
                modifier = Modifier.weight(1f),
            )
            if (sortInfo.sortType == PlaylistSongSortType.CUSTOM) {
                IconButton(
                    onClick = onToggleLock,
                    onLongClick = {},
                    modifier = Modifier.padding(horizontal = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(if (locked) R.drawable.lock else R.drawable.lock_open),
                        contentDescription = null,
                    )
                }
            }
        } else {
            SortHeader(
                sortType = sortInfo.sortType.toAutoSortType(),
                sortDescending = sortInfo.descending,
                onSortTypeChange = { type -> onSortTypeChange(type.toPlaylistSortType()) },
                onSortDescendingChange = onSortDescendingChange,
                sortTypeText = { type ->
                    when (type) {
                        AutoPlaylistSongSortType.CREATE_DATE -> R.string.sort_by_create_date
                        AutoPlaylistSongSortType.NAME -> R.string.sort_by_name
                        AutoPlaylistSongSortType.ARTIST -> R.string.sort_by_artist
                        AutoPlaylistSongSortType.PLAY_TIME -> R.string.sort_by_play_time
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun PlaylistSongSortType.toAutoSortType(): AutoPlaylistSongSortType =
    when (this) {
        PlaylistSongSortType.CUSTOM,
        PlaylistSongSortType.CREATE_DATE,
        -> AutoPlaylistSongSortType.CREATE_DATE
        PlaylistSongSortType.NAME -> AutoPlaylistSongSortType.NAME
        PlaylistSongSortType.ARTIST -> AutoPlaylistSongSortType.ARTIST
        PlaylistSongSortType.PLAY_TIME -> AutoPlaylistSongSortType.PLAY_TIME
    }

private fun AutoPlaylistSongSortType.toPlaylistSortType(): PlaylistSongSortType =
    when (this) {
        AutoPlaylistSongSortType.CREATE_DATE -> PlaylistSongSortType.CREATE_DATE
        AutoPlaylistSongSortType.NAME -> PlaylistSongSortType.NAME
        AutoPlaylistSongSortType.ARTIST -> PlaylistSongSortType.ARTIST
        AutoPlaylistSongSortType.PLAY_TIME -> PlaylistSongSortType.PLAY_TIME
    }
