/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.spotify

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import moe.rukamori.archivetune.constants.SwipeToSongKey
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.ui.component.SwipeToSongBox
import moe.rukamori.archivetune.ui.component.YumaTrackRow
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.menu.enqueueSpotifyTrack
import moe.rukamori.archivetune.ui.screens.playlist.isResolvedAs
import moe.rukamori.archivetune.utils.isTrackLiked
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
internal fun SpotifyPlaylistTrackRow(
    track: SpotifyTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean = false,
    isSelected: Boolean = false,
    inSelectionMode: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onMenuClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val swipeEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)

    @Composable
    fun rowContent(rowModifier: Modifier) {
        YumaTrackRow(
            title = track.name,
            subtitle = track.artists.joinToString { it.name },
            thumbnailUrl = SpotifyMapper.getTrackThumbnailMedium(track),
            durationMs = track.durationMs.toLong(),
            isExplicit = track.explicit,
            onClick = onClick,
            onLongClick = onLongClick,
            onMenuClick = if (inSelectionMode) null else onMenuClick,
            isSelected = isSelected,
            isLiked = isLiked,
            onToggleLike = onToggleLike,
            isActive = isActive,
            isPlaying = isPlaying,
            showSongIconPlaceholder = true,
            modifier = rowModifier,
        )
    }

    if (swipeEnabled && !inSelectionMode) {
        val playerConnection = LocalPlayerConnection.current
        val database = playerConnection?.service?.database ?: LocalDatabase.current
        val scope = rememberCoroutineScope()
        SwipeToSongBox(
            modifier = modifier,
            onPlayNext = { enqueueSpotifyTrack(scope, track, database, playerConnection, playNext = true) },
            onAddToQueue = { enqueueSpotifyTrack(scope, track, database, playerConnection, playNext = false) },
        ) {
            rowContent(Modifier)
        }
    } else {
        rowContent(modifier)
    }
}

internal fun LazyListScope.spotifyPlaylistTrackRows(
    filteredTracks: List<SpotifyTrack>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    likedKeys: Set<String> = emptySet(),
    selection: Boolean = false,
    selectedTrackKeys: Set<String> = emptySet(),
    trackKeyOf: (index: Int, track: SpotifyTrack) -> String = { index, track -> "spotify_track_${track.id}_$index" },
    onToggleLike: ((SpotifyTrack) -> Unit)? = null,
    onTrackMenuClick: ((SpotifyTrack) -> Unit)? = null,
    onTrackLongClick: ((SpotifyTrack) -> Unit)? = null,
    onTrackClick: (track: SpotifyTrack, index: Int, isActive: Boolean) -> Unit,
) {
    itemsIndexed(
        items = filteredTracks,
        key = { index, track -> trackKeyOf(index, track) },
        contentType = { _, _ -> "spotify_track" },
    ) { index, track ->
        val trackIsActive =
            remember(track, mediaMetadata) {
                track.isResolvedAs(mediaMetadata)
            }
        val isLiked = remember(track, likedKeys) { likedKeys.isTrackLiked(track) }
        val rowKey = trackKeyOf(index, track)
        val isSelected = selection && rowKey in selectedTrackKeys

        SpotifyPlaylistTrackRow(
            track = track,
            isActive = trackIsActive,
            isPlaying = isPlaying,
            isLiked = isLiked,
            isSelected = isSelected,
            inSelectionMode = selection,
            onToggleLike = onToggleLike?.let { toggle -> { toggle(track) } },
            onMenuClick = { onTrackMenuClick?.invoke(track) },
            onLongClick = onTrackLongClick?.let { cb -> { cb(track) } },
            onClick = {
                onTrackClick(track, index, trackIsActive)
            },
        )
    }
}
