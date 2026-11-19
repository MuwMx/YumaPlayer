/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.ui.component.SwipeToSongBox

/**
 * Wraps a Spotify playlist row in [SwipeToSongBox] when [enabled] is true
 * (honoring `SwipeToSongKey`). Placeholder registration runs in [LaunchedEffect]
 * (plus eagerly in `PlaylistDetailViewModel` on load) — never mutating shared
 * state directly in composition (`YUMA_RULES.md` §4).
 */
@Composable
internal fun SpotifySwipeToSongBox(
    track: SpotifyTrack,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val placeholderMetadata = remember(track) { track.toPlaceholderMetadata() }
    if (placeholderMetadata == null) {
        content()
        return
    }
    LaunchedEffect(placeholderMetadata) {
        SpotifyPlaceholders.register(listOf(placeholderMetadata))
    }
    SwipeToSongBox(
        mediaItem = placeholderMetadata.toMediaItem(),
        contentBackgroundColor = MaterialTheme.colorScheme.surface,
    ) {
        content()
    }
}
