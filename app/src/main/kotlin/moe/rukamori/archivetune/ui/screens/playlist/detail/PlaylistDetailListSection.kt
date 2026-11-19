/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.media3.exoplayer.offline.Download
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playlist.source.PlaylistCapabilities
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistBadgesState
import sh.calvin.reorderable.ReorderableLazyListState

/**
 * Unified track list. Uses exhaustive [PlaylistTrackOrigin] dispatch and
 * index-independent keys computed by [playlistDetailTrackKeys].
 */
internal fun LazyListScope.playlistDetailSongs(
    tracks: List<PlaylistTrack>,
    selectedTracks: Set<PlaylistTrack>,
    capabilities: PlaylistCapabilities,
    reorderableState: ReorderableLazyListState,
    isScrollInProgress: Boolean,
    mediaMetadataId: String?,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    viewCounts: Map<String, Int>,
    sortType: PlaylistSongSortType,
    selection: Boolean,
    isSearching: Boolean,
    locked: Boolean,
    swipeToSongEnabled: Boolean,
    showTrackNumbers: Boolean,
    downloads: Map<String, Download> = emptyMap(),
    badges: PlaylistBadgesState = PlaylistBadgesState.Empty,
    showLikeButton: Boolean = true,
    hideExplicit: Boolean = false,
    onToggleLike: (PlaylistTrack) -> Unit,
    onSongClick: (index: Int, track: PlaylistTrack) -> Unit,
    onSongLongClick: (index: Int, track: PlaylistTrack) -> Unit,
    onSwipeDelete: (index: Int) -> Unit,
    onShowMenu: (track: PlaylistTrack) -> Unit,
) {
    val canReorderNow =
        capabilities.reorderable &&
            sortType == PlaylistSongSortType.CUSTOM &&
            !selection &&
            !isSearching &&
            !locked
    val canSwipeDeleteNow =
        capabilities.swipeDelete && !selection && !isSearching && !locked && !swipeToSongEnabled
    val trackKeys = playlistDetailTrackKeys(tracks)

    itemsIndexed(
        items = tracks,
        key = { index, _ -> trackKeys[index] },
        contentType = { _, _ -> CONTENT_TYPE_PLAYLIST_DETAIL_SONG },
    ) { index, track ->
        when (val origin = track.origin) {
            is PlaylistTrackOrigin.Local ->
                LocalPlaylistOriginRow(
                    itemKey = trackKeys[index],
                    origin = origin.playlistSong,
                    reorderableState = reorderableState,
                    showDragHandle = canReorderNow,
                    canSwipeDelete = canSwipeDeleteNow,
                    isScrollInProgress = isScrollInProgress,
                    mediaMetadataId = mediaMetadataId,
                    isPlaying = isPlaying,
                    viewCount = viewCounts[track.id],
                    selected = selection && track in selectedTracks,
                    showLikeButton = showLikeButton,
                    onToggleLike = { onToggleLike(track) },
                    onSwipeDelete = { onSwipeDelete(index) },
                    onShowMenu = { onShowMenu(track) },
                    onClick = { onSongClick(index, track) },
                    onLongClick = { onSongLongClick(index, track) },
                )

            is PlaylistTrackOrigin.Online ->
                OnlinePlaylistOriginRow(
                    item = origin.songItem,
                    mediaMetadataId = mediaMetadataId,
                    isPlaying = isPlaying,
                    viewCount = viewCounts[track.id],
                    selected = selection && track in selectedTracks,
                    showLikeButton = showLikeButton,
                    isLiked = badges.isLiked(track.id),
                    inLibrary = badges.isInLibrary(track.id),
                    downloadState = downloads[track.id]?.state,
                    downloadProgress = downloads[track.id]?.percentDownloaded ?: -1f,
                    tapEnabled = !hideExplicit || !origin.songItem.explicit,
                    onToggleLike = { onToggleLike(track) },
                    onShowMenu = { onShowMenu(track) },
                    onClick = { onSongClick(index, track) },
                    onLongClick = { onSongLongClick(index, track) },
                )

            is PlaylistTrackOrigin.Spotify ->
                SpotifyPlaylistOriginRow(
                    track = origin.track,
                    mediaMetadata = mediaMetadata,
                    isPlaying = isPlaying,
                    swipeToSongEnabled = swipeToSongEnabled,
                    showLikeButton = showLikeButton,
                    isLiked = badges.isSpotifyLiked(origin.track.id),
                    onToggleLike = { onToggleLike(track) },
                    onShowMenu = { onShowMenu(track) },
                    onClick = { onSongClick(index, track) },
                )

            is PlaylistTrackOrigin.Auto ->
                SongPlaylistOriginRow(
                    song = origin.song,
                    mediaMetadataId = mediaMetadataId,
                    isPlaying = isPlaying,
                    selected = selection && track in selectedTracks,
                    showTrackNumber = showTrackNumbers,
                    trackNumber = index + 1,
                    downloadState = downloads[track.id]?.state,
                    downloadProgress = downloads[track.id]?.percentDownloaded ?: -1f,
                    showLikeButton = showLikeButton,
                    onToggleLike = { onToggleLike(track) },
                    onShowMenu = { onShowMenu(track) },
                    onClick = { onSongClick(index, track) },
                    onLongClick = { onSongLongClick(index, track) },
                )

            is PlaylistTrackOrigin.Top ->
                SongPlaylistOriginRow(
                    song = origin.song,
                    mediaMetadataId = mediaMetadataId,
                    isPlaying = isPlaying,
                    selected = selection && track in selectedTracks,
                    showTrackNumber = showTrackNumbers,
                    trackNumber = index + 1,
                    downloadState = downloads[track.id]?.state,
                    downloadProgress = downloads[track.id]?.percentDownloaded ?: -1f,
                    showLikeButton = showLikeButton,
                    onToggleLike = { onToggleLike(track) },
                    onShowMenu = { onShowMenu(track) },
                    onClick = { onSongClick(index, track) },
                    onLongClick = { onSongLongClick(index, track) },
                )

            is PlaylistTrackOrigin.Cache ->
                CachePlaylistOriginRow(
                    cachedSong = origin.cachedSong,
                    mediaMetadataId = mediaMetadataId,
                    isPlaying = isPlaying,
                    selected = selection && track in selectedTracks,
                    showLikeButton = showLikeButton,
                    onToggleLike = { onToggleLike(track) },
                    onShowMenu = { onShowMenu(track) },
                    onClick = { onSongClick(index, track) },
                    onLongClick = { onSongLongClick(index, track) },
                )
        }
    }
}
