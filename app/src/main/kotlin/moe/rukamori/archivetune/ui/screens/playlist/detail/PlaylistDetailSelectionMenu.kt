/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.db.entities.PlaylistSong
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.playlist.cache.CachedSong
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.menu.SelectionMediaMetadataMenu
import moe.rukamori.archivetune.ui.menu.SelectionSongMenu

/**
 * Opens the origin-accurate multi-select menu without unchecked `as?` casts.
 */
internal fun showPlaylistDetailSelectionMenu(
    menuState: MenuState,
    selectedTracks: List<PlaylistTrack>,
    likeSourceHint: LikeSource?,
    onClearSelection: () -> Unit,
    onRemoveFromCache: ((List<Song>) -> Unit)? = null,
) {
    val localSongs = mutableListOf<PlaylistSong>()
    val onlineItems = mutableListOf<SongItem>()
    val roomSongs = mutableListOf<Song>()
    val cachedSongs = mutableListOf<CachedSong>()

    selectedTracks.forEach { track ->
        when (val origin = track.origin) {
            is PlaylistTrackOrigin.Local -> localSongs.add(origin.playlistSong)
            is PlaylistTrackOrigin.Online -> onlineItems.add(origin.songItem)
            is PlaylistTrackOrigin.Auto -> roomSongs.add(origin.song)
            is PlaylistTrackOrigin.Top -> roomSongs.add(origin.song)
            is PlaylistTrackOrigin.Cache -> cachedSongs.add(origin.cachedSong)
            is PlaylistTrackOrigin.Spotify -> Unit
        }
    }

    val bucketSizes = listOf(localSongs.size, onlineItems.size, roomSongs.size, cachedSongs.size)

    menuState.show {
        when {
            onlineItems.isNotEmpty() && bucketSizes.max() == onlineItems.size ->
                SelectionMediaMetadataMenu(
                    songSelection =
                        onlineItems.mapNotNull { item ->
                            item.toMediaItem().metadata
                        },
                    currentItems = emptyList(),
                    onDismiss = menuState::dismiss,
                    clearAction = onClearSelection,
                    likeSourceHint = likeSourceHint,
                )

            cachedSongs.isNotEmpty() && bucketSizes.max() == cachedSongs.size && onRemoveFromCache != null ->
                SelectionSongMenu(
                    songSelection = cachedSongs.map { it.song },
                    onDismiss = menuState::dismiss,
                    clearAction = onClearSelection,
                    isFromCache = true,
                    onRemoveFromCache = onRemoveFromCache,
                )

            else -> {
                val selection: List<Song> = localSongs.map { it.song }
                if (selection.isNotEmpty() || roomSongs.isNotEmpty()) {
                    SelectionSongMenu(
                        songSelection = if (selection.isNotEmpty()) selection else roomSongs,
                        onDismiss = menuState::dismiss,
                        clearAction = onClearSelection,
                        songPosition = localSongs.map { it.map },
                        likeSourceHint = likeSourceHint,
                    )
                }
            }
        }
    }
}
