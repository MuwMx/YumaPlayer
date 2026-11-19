/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playlist.spotify.isResolvedAs
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.ui.component.SpotifyTrackListItem
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistLikeButton
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistRowCapabilities
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistSongRow
import moe.rukamori.archivetune.ui.theme.yumaClickable

/**
 * Pure stateless row for Spotify playlist tracks (`PlaylistTrackOrigin.Spotify`).
 *
 * Provides swipe-to-play-next / add-to-queue (when [swipeToSongEnabled] is true),
 * trailing Spotify-like toggle hoisted via [onToggleLike], and 3-dot / long-press
 * menu via [onShowMenu] (wired to upstream `SpotifyTrackMenu`).
 */
@Composable
internal fun SpotifyPlaylistOriginRow(
    track: SpotifyTrack,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    swipeToSongEnabled: Boolean,
    onToggleLike: () -> Unit,
    onShowMenu: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLikeButton: Boolean = true,
    isLiked: Boolean = false,
) {
    val isActive = remember(track, mediaMetadata) { track.isResolvedAs(mediaMetadata) }
    val placeholder = remember(track) { track.toPlaceholderMetadata() }

    PlaylistSongRow(
        capabilities = PlaylistRowCapabilities.Spotify,
        isScrollInProgress = false,
        modifier = modifier,
    ) {
        SpotifySwipeToSongBox(
            track = track,
            enabled = swipeToSongEnabled,
        ) {
            SpotifyTrackListItem(
                track = track,
                isActive = isActive,
                isPlaying = isPlaying,
                isLiked = isLiked && !showLikeButton,
                onToggleLike = null,
                onMoreClick = onShowMenu,
                trailingContent = {
                    if (showLikeButton && placeholder != null) {
                        PlaylistLikeButton(
                            isLiked = isLiked,
                            onToggle = onToggleLike,
                        )
                    }
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .yumaClickable(
                            onLongClick = onShowMenu,
                            onClick = onClick,
                        ),
            )
        }
    }
}
