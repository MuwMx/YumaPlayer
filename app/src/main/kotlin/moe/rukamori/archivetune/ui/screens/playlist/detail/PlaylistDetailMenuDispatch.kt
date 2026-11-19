/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.ui.menu.SongMenu
import moe.rukamori.archivetune.ui.menu.SpotifyTrackMenu
import moe.rukamori.archivetune.ui.menu.YouTubeSongMenu
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSearchStateHolder

/**
 * Origin-typed menu content rendered inside a `MenuState.show { }` block.
 */
@Composable
internal fun PlaylistDetailMenuContent(
    track: PlaylistTrack,
    searchState: PlaylistSearchStateHolder<PlaylistTrack>,
    uiState: PlaylistDetailUiState,
    navController: NavController,
    onPlaySpotifyTrack: (PlaylistTrack) -> Unit,
    onDismiss: () -> Unit,
) {
    when (val origin = track.origin) {
        is PlaylistTrackOrigin.Local ->
            SongMenu(
                originalSong = origin.playlistSong.song,
                playlistSong = if (!searchState.selection) origin.playlistSong else null,
                playlistBrowseId = uiState.browseId,
                navController = navController,
                onDismiss = onDismiss,
            )

        is PlaylistTrackOrigin.Online ->
            YouTubeSongMenu(
                song = origin.songItem,
                navController = navController,
                onDismiss = onDismiss,
            )

        is PlaylistTrackOrigin.Auto ->
            SongMenu(
                originalSong = origin.song,
                navController = navController,
                onDismiss = onDismiss,
            )

        is PlaylistTrackOrigin.Top ->
            SongMenu(
                originalSong = origin.song,
                navController = navController,
                onDismiss = onDismiss,
            )

        is PlaylistTrackOrigin.Cache ->
            SongMenu(
                originalSong = origin.cachedSong.song,
                navController = navController,
                onDismiss = onDismiss,
                isFromCache = true,
            )

        is PlaylistTrackOrigin.Spotify ->
            SpotifyTrackMenu(
                track = origin.track,
                navController = navController,
                onPlay = { onPlaySpotifyTrack(track) },
                onDismiss = onDismiss,
            )
    }
}
