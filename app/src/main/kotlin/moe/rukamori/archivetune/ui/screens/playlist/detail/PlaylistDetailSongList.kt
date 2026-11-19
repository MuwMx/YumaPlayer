/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.media3.exoplayer.offline.Download
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playlist.source.PlaylistHeaderInfo
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.ui.haptics.YumaHaptics
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistBadgesState
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSearchStateHolder
import sh.calvin.reorderable.ReorderableLazyListState

internal fun LazyListScope.playlistDetailListBody(
    playlistId: String,
    uiState: PlaylistDetailUiState,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    header: PlaylistHeaderInfo?,
    emptyTexts: PlaylistDetailEmptyTexts?,
    visibleTracks: List<PlaylistTrack>,
    selectedTracks: Set<PlaylistTrack>,
    lazyListState: LazyListState,
    reorderableState: ReorderableLazyListState,
    playerConnection: PlayerConnection,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    locked: Boolean,
    swipeToSongEnabled: Boolean,
    hideExplicit: Boolean,
    downloads: Map<String, Download>,
    badges: PlaylistBadgesState,
    onShowMenu: (PlaylistTrack) -> Unit,
    haptics: YumaHaptics,
    showLocalSuggestions: Boolean,
) {
    val routeKind = uiState.routeKind
    val showLikeButton = routeKind !is PlaylistRouteKind.Auto || routeKind.playlistName != "liked"

    if (visibleTracks.isEmpty() && uiState.error == null) {
        playlistDetailEmptyItem(
            searchState.isSearching,
            emptyTexts?.empty,
            emptyTexts?.searchEmpty,
        )
    } else {
        playlistDetailSongs(
            tracks = visibleTracks,
            selectedTracks = selectedTracks,
            capabilities = uiState.capabilities,
            reorderableState = reorderableState,
            isScrollInProgress = lazyListState.isScrollInProgress,
            mediaMetadataId = mediaMetadata?.id,
            mediaMetadata = mediaMetadata,
            isPlaying = isPlaying,
            viewCounts = uiState.viewCounts,
            sortType = uiState.sortInfo?.sortType ?: PlaylistSongSortType.CUSTOM,
            selection = searchState.selection,
            isSearching = searchState.isSearching,
            locked = locked,
            swipeToSongEnabled = swipeToSongEnabled,
            showTrackNumbers = uiState.capabilities.showsTrackNumbers,
            downloads = downloads,
            badges = badges,
            showLikeButton = showLikeButton,
            hideExplicit = hideExplicit,
            onToggleLike = { track -> onIntent(PlaylistDetailUiIntent.ToggleTrackLike(track)) },
            onSongClick = { index, track ->
                onPlaylistDetailRowClick(
                    playlistId = playlistId,
                    uiState = uiState,
                    searchState = searchState,
                    playerConnection = playerConnection,
                    mediaMetadata = mediaMetadata,
                    visibleTracks = visibleTracks,
                    playlistTitle = header?.title.orEmpty(),
                    track = track,
                    index = index,
                )
            },
            onSongLongClick = { _, track ->
                onPlaylistDetailRowLongClick(searchState, track, haptics::longPress)
            },
            onSwipeDelete = { position -> onIntent(PlaylistDetailUiIntent.RemoveSong(position)) },
            onShowMenu = onShowMenu,
        )
    }

    if (uiState.capabilities.paginated && uiState.hasContinuation && uiState.isLoadingMore) {
        playlistDetailLoadingMoreItem()
    }

    localPlaylistSuggestionsItem(
        showLocalSuggestions && !searchState.selection && !searchState.isSearching,
    )
}

internal fun onPlaylistDetailRemoveSongFromCache(
    routeKind: PlaylistRouteKind,
    onIntent: (PlaylistDetailUiIntent) -> Unit,
): ((songId: String) -> Unit)? =
    if (routeKind is PlaylistRouteKind.Cache) {
        { songId -> onIntent(PlaylistDetailUiIntent.RemoveSongFromCache(songId)) }
    } else {
        null
    }

internal fun onPlaylistDetailRowLongClick(
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    track: PlaylistTrack,
    onHaptic: () -> Unit,
) {
    onHaptic()
    searchState.wrappedItems.forEach { it.isSelected = false }
    searchState.filteredItems
        .firstOrNull { it.item === track }
        ?.let { it.isSelected = true }
    searchState.selection = true
}
