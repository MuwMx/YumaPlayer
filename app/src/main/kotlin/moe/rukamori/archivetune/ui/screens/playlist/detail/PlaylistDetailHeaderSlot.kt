/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.lazy.LazyListScope

/**
 * Header slot between the hero and the song list, driven purely by
 * [PlaylistDetailUiState] without touching concrete data sources.
 */
internal fun LazyListScope.renderPlaylistDetailHeaderSlot(
    uiState: PlaylistDetailUiState,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
    locked: Boolean,
    onToggleLock: () -> Unit,
) {
    if (uiState.routeKind is PlaylistRouteKind.Top) {
        item(key = PLAYLIST_DETAIL_KEY_SORT_HEADER, contentType = CONTENT_TYPE_PLAYLIST_DETAIL_SORT_HEADER) {
            PlaylistDetailPeriodHeader(
                period = uiState.topPeriod,
                onPeriodChange = { period -> onIntent(PlaylistDetailUiIntent.SetTopPeriod(period)) },
            )
        }
        return
    }
    if (!uiState.capabilities.sortable) return
    val sortInfo = uiState.sortInfo ?: return
    item(key = PLAYLIST_DETAIL_KEY_SORT_HEADER, contentType = CONTENT_TYPE_PLAYLIST_DETAIL_SORT_HEADER) {
        PlaylistDetailSortHeader(
            sortInfo = sortInfo,
            editable = uiState.capabilities.editable,
            locked = locked,
            onSortTypeChange = { type ->
                onIntent(PlaylistDetailUiIntent.UpdateSort(type, sortInfo.descending))
            },
            onSortDescendingChange = { descending ->
                onIntent(PlaylistDetailUiIntent.UpdateSort(sortInfo.sortType, descending))
            },
            onToggleLock = onToggleLock,
        )
    }
}

internal fun playlistDetailHeaderSlotCount(uiState: PlaylistDetailUiState): Int {
    if (uiState.routeKind is PlaylistRouteKind.Top) return 1
    if (uiState.sortInfo != null && uiState.capabilities.sortable) return 1
    return 0
}
