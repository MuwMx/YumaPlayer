/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.media3.common.MediaItem
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.playlist.spotify.isResolvedAs
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSearchStateHolder

internal fun onPlaylistDetailRowClick(
    playlistId: String,
    uiState: PlaylistDetailUiState,
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    playerConnection: PlayerConnection,
    mediaMetadata: MediaMetadata?,
    visibleTracks: List<PlaylistTrack>,
    playlistTitle: String,
    track: PlaylistTrack,
    index: Int,
) {
    onPlaylistDetailSongClick(
        searchState = searchState,
        playerConnection = playerConnection,
        mediaMetadata = mediaMetadata,
        tracks = uiState.tracks,
        visibleTracks = visibleTracks,
        playlistTitle = playlistTitle,
        track = track,
        index = index,
        playlistId = playlistId,
        playlistPlayParams = uiState.onlineEndpoints.playEndpoint?.params,
    )
}

internal fun onPlaylistDetailSongClick(
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    playerConnection: PlayerConnection,
    mediaMetadata: MediaMetadata?,
    tracks: List<PlaylistTrack>,
    visibleTracks: List<PlaylistTrack>,
    playlistTitle: String,
    track: PlaylistTrack,
    index: Int,
    playlistId: String,
    playlistPlayParams: String?,
) {
    if (searchState.selection) {
        val wrapper =
            searchState.filteredItems.firstOrNull { it.item === track }
                ?: searchState.wrappedItems.firstOrNull { it.item === track }
                ?: return
        wrapper.isSelected = !wrapper.isSelected
        return
    }
    val resolvedTrack = visibleTracks.getOrNull(index) ?: track
    if (resolvedTrack.origin is PlaylistTrackOrigin.Spotify &&
        resolvedTrack.origin.track.isResolvedAs(mediaMetadata)
    ) {
        playerConnection.player.togglePlayPause()
        return
    }
    if (resolvedTrack.id == mediaMetadata?.id) {
        playerConnection.player.togglePlayPause()
        return
    }
    val startIndex =
        tracks.indexOfFirst { it === resolvedTrack }.takeIf { it >= 0 }
            ?: tracks.indexOfFirst { it.id == resolvedTrack.id }.takeIf { it >= 0 }
            ?: index
    when (val origin = resolvedTrack.origin) {
        is PlaylistTrackOrigin.Online -> {
            val endpoint =
                origin.songItem.toPlaylistPlaybackEndpoint(
                    playlistId = playlistId,
                    playlistPlayParams = playlistPlayParams,
                )
            playerConnection.playQueue(
                YouTubeQueue.playlist(
                    endpoint = endpoint,
                    preloadItem = origin.songItem.toMediaMetadata(),
                ),
            )
        }

        is PlaylistTrackOrigin.Spotify -> {
            playPlaylistDetailQueue(
                playerConnection = playerConnection,
                title = playlistTitle,
                tracks = tracks,
                shuffled = false,
                startIndex = startIndex,
            )
        }

        is PlaylistTrackOrigin.Local,
        is PlaylistTrackOrigin.Auto,
        is PlaylistTrackOrigin.Cache,
        is PlaylistTrackOrigin.Top,
        -> {
            playerConnection.playQueue(
                ListQueue(
                    title = playlistTitle,
                    items = tracks.mapNotNull { it.toPlaylistMediaItem() },
                    startIndex = startIndex,
                ),
            )
        }
    }
}

internal fun SongItem.toPlaylistPlaybackEndpoint(
    playlistId: String,
    playlistPlayParams: String?,
): WatchEndpoint {
    val baseEndpoint = endpoint ?: WatchEndpoint(videoId = id)
    return baseEndpoint.copy(
        videoId = baseEndpoint.videoId ?: id,
        playlistId = baseEndpoint.playlistId ?: playlistId,
        playlistSetVideoId = baseEndpoint.playlistSetVideoId ?: setVideoId,
        params = baseEndpoint.params ?: playlistPlayParams,
    )
}

internal fun PlaylistTrack.toPlaylistMediaItem(): MediaItem? =
    when (val origin = origin) {
        is PlaylistTrackOrigin.Auto -> origin.song.toMediaItem()
        is PlaylistTrackOrigin.Top -> origin.song.toMediaItem()
        is PlaylistTrackOrigin.Local -> origin.playlistSong.song.toMediaItem()
        is PlaylistTrackOrigin.Cache -> origin.cachedSong.song.toMediaItem()
        is PlaylistTrackOrigin.Online,
        is PlaylistTrackOrigin.Spotify,
        -> null
    }
