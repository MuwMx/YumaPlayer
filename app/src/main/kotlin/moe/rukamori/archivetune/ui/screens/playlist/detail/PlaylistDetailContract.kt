/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.constants.MyTopFilter
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.playlist.source.OnlinePlaylistEndpoints
import moe.rukamori.archivetune.playlist.source.PlaylistCapabilities
import moe.rukamori.archivetune.playlist.source.PlaylistHeaderInfo
import moe.rukamori.archivetune.playlist.source.PlaylistSortInfo
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistBadgesState

internal const val PLAYLIST_DETAIL_KEY_HEADER = "header"
internal const val PLAYLIST_DETAIL_KEY_SORT_HEADER = "sort_header"
internal const val PLAYLIST_DETAIL_KEY_EMPTY = "empty"
internal const val PLAYLIST_DETAIL_KEY_SUGGESTIONS = "suggestions"
internal const val PLAYLIST_DETAIL_KEY_LOADING_MORE = "loading_more"
internal const val PLAYLIST_DETAIL_KEY_ERROR = "error"
internal const val PLAYLIST_DETAIL_KEY_SHIMMER = "shimmer"

internal const val CONTENT_TYPE_PLAYLIST_DETAIL_HEADER = "header"
internal const val CONTENT_TYPE_PLAYLIST_DETAIL_SORT_HEADER = "sort_header"
internal const val CONTENT_TYPE_PLAYLIST_DETAIL_SONG = "playlist_detail_song"
internal const val CONTENT_TYPE_PLAYLIST_DETAIL_EMPTY = "empty"
internal const val CONTENT_TYPE_PLAYLIST_DETAIL_SUGGESTIONS = "suggestions"
internal const val CONTENT_TYPE_PLAYLIST_DETAIL_LOADING_MORE = "loading_more"
internal const val CONTENT_TYPE_PLAYLIST_DETAIL_ERROR = "error"

/**
 * Presentation-safe route discriminant so Composables never inspect or cast
 * concrete [moe.rukamori.archivetune.playlist.source.PlaylistTracksSource]
 * data-source implementations (`ARCHITECTURE.md` §1).
 */
@Immutable
sealed interface PlaylistRouteKind {
    data object Local : PlaylistRouteKind

    data object Online : PlaylistRouteKind

    data object Spotify : PlaylistRouteKind

    data class Auto(val playlistName: String) : PlaylistRouteKind

    data object Cache : PlaylistRouteKind

    data class Top(val maxSize: Int) : PlaylistRouteKind
}

/**
 * Single immutable UDF UiState for every playlist route.
 */
@Immutable
data class PlaylistDetailUiState(
    val routeKind: PlaylistRouteKind = PlaylistRouteKind.Local,
    val capabilities: PlaylistCapabilities = PlaylistCapabilities.ReadOnly,
    val header: PlaylistHeaderInfo? = null,
    val tracks: List<PlaylistTrack> = emptyList(),
    val sortInfo: PlaylistSortInfo? = null,
    val topPeriod: MyTopFilter = MyTopFilter.ALL_TIME,
    val viewCounts: Map<String, Int> = emptyMap(),
    val badges: PlaylistBadgesState = PlaylistBadgesState.Empty,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val hasContinuation: Boolean = false,
    /** Local playlist live Room metadata (null on non-local routes). */
    val editable: Boolean? = null,
    val browseId: String? = null,
    val localLiked: Boolean = false,
    val localPlaylistName: String? = null,
    /** Online playlist live bookmark, menu item, and endpoint state. */
    val isOnlineBookmarked: Boolean = false,
    val isOnlineLikedPlaylist: Boolean = false,
    val onlineEndpoints: OnlinePlaylistEndpoints = OnlinePlaylistEndpoints(),
    val onlinePlaylistMenuItem: PlaylistItem? = null,
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && !isLoading && error == null
}

/** Sealed MVI intents handled by [PlaylistDetailViewModel.onIntent]. */
sealed interface PlaylistDetailUiIntent {
    data object Refresh : PlaylistDetailUiIntent

    data object LoadMore : PlaylistDetailUiIntent

    data class UpdateSort(
        val sortType: PlaylistSongSortType,
        val descending: Boolean,
    ) : PlaylistDetailUiIntent

    data class Reorder(val from: Int, val to: Int) : PlaylistDetailUiIntent

    data class RemoveSong(val position: Int) : PlaylistDetailUiIntent

    data class SetTopPeriod(val period: MyTopFilter) : PlaylistDetailUiIntent

    data class RenamePlaylist(val name: String) : PlaylistDetailUiIntent

    data object DeletePlaylist : PlaylistDetailUiIntent

    data class UpdateCover(val uriString: String?) : PlaylistDetailUiIntent

    data object ToggleLocalLike : PlaylistDetailUiIntent

    data object ToggleOnlineBookmark : PlaylistDetailUiIntent

    data class RemoveLocalDownloads(val editable: Boolean) : PlaylistDetailUiIntent

    data class ToggleTrackLike(val track: PlaylistTrack) : PlaylistDetailUiIntent

    data class RemoveSongFromCache(val songId: String) : PlaylistDetailUiIntent
}

/** One-off UI effects emitted through [PlaylistDetailViewModel.effects]. */
sealed interface PlaylistDetailUiEffect {
    data object PlaylistDeleted : PlaylistDetailUiEffect
}
