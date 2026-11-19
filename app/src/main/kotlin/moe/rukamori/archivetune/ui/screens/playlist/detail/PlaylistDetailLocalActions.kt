/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.playlist.source.AutoPlaylistSource
import moe.rukamori.archivetune.playlist.source.CachePlaylistSource
import moe.rukamori.archivetune.playlist.source.InnerTubePlaylistSource
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.playlist.source.PlaylistTracksSource
import moe.rukamori.archivetune.playlist.source.RoomPlaylistSource
import moe.rukamori.archivetune.playlist.source.SpotifyPlaylistSource
import moe.rukamori.archivetune.playlist.source.TopPlaylistSource
import moe.rukamori.archivetune.playlist.source.deletePlaylist
import moe.rukamori.archivetune.playlist.source.removeDownloads
import moe.rukamori.archivetune.playlist.source.rename
import moe.rukamori.archivetune.playlist.source.runSuspendCatching
import moe.rukamori.archivetune.playlist.source.toggleLike
import moe.rukamori.archivetune.playlist.source.updateCover
import moe.rukamori.archivetune.utils.LikeSourceResolver
import moe.rukamori.archivetune.utils.reportException

/**
 * Local-playlist, track-like, and view-count helpers on [PlaylistDetailViewModel],
 * keeping both files under the 250-line guideline with zero Android `Context`
 * parameters.
 */
internal fun resolvePlaylistRouteKind(source: PlaylistTracksSource): PlaylistRouteKind =
    when (source) {
        is RoomPlaylistSource -> PlaylistRouteKind.Local
        is InnerTubePlaylistSource -> PlaylistRouteKind.Online
        is SpotifyPlaylistSource -> PlaylistRouteKind.Spotify
        is AutoPlaylistSource -> PlaylistRouteKind.Auto(source.playlistName)
        is CachePlaylistSource -> PlaylistRouteKind.Cache
        is TopPlaylistSource -> PlaylistRouteKind.Top(source.maxSize)
        else -> PlaylistRouteKind.Local
    }

internal fun PlaylistDetailViewModel.roomSource(): RoomPlaylistSource? =
    source as? RoomPlaylistSource

internal fun PlaylistDetailViewModel.renamePlaylist(name: String) {
    val room = roomSource() ?: return
    viewModelScope.launch(Dispatchers.IO) {
        room.rename(name).onFailure { reportException(it) }
    }
}

internal fun PlaylistDetailViewModel.deletePlaylist() {
    val room = roomSource() ?: return
    viewModelScope.launch(Dispatchers.IO) {
        room
            .deletePlaylist()
            .onSuccess { _effects.trySend(PlaylistDetailUiEffect.PlaylistDeleted) }
            .onFailure { reportException(it) }
    }
}

internal fun PlaylistDetailViewModel.updateCover(uriString: String?) {
    val room = roomSource() ?: return
    viewModelScope.launch(Dispatchers.IO) {
        room.updateCover(uriString).onFailure { reportException(it) }
    }
}

internal fun PlaylistDetailViewModel.togglePlaylistLike() {
    val room = roomSource() ?: return
    viewModelScope.launch(Dispatchers.IO) {
        room.toggleLike().onFailure { reportException(it) }
    }
}

internal fun PlaylistDetailViewModel.removeDownloads(editable: Boolean) {
    val room = roomSource() ?: return
    viewModelScope.launch(Dispatchers.IO) {
        room.removeDownloads(editable).onFailure { reportException(it) }
    }
}

internal fun PlaylistDetailViewModel.toggleTrackLike(track: PlaylistTrack) {
    val playlistBrowseId = uiState.value.browseId
    viewModelScope.launch(Dispatchers.IO) {
        runSuspendCatching {
            when (val origin = track.origin) {
                is PlaylistTrackOrigin.Local -> {
                    val songEntity = origin.playlistSong.song.song
                    val likeSource =
                        if (playlistBrowseId?.startsWith("spotify:") == true) {
                            LikeSource.SPOTIFY
                        } else {
                            LikeSourceResolver.resolve(mediaId = songEntity.id, isLocal = songEntity.isLocal)
                        }
                    trackActionsRepository.toggleSongLike(songEntity, likeSource)
                }

                is PlaylistTrackOrigin.Online -> {
                    val songEntity = origin.songItem.toMediaMetadata().toSongEntity()
                    val likeSource = LikeSourceResolver.resolve(mediaId = origin.songItem.id)
                    trackActionsRepository.toggleSongLike(songEntity, likeSource)
                }

                is PlaylistTrackOrigin.Spotify -> {
                    trackActionsRepository.toggleSpotifyTrackLike(origin.track)
                }

                is PlaylistTrackOrigin.Auto -> {
                    val songEntity = origin.song.song
                    val likeSource = LikeSourceResolver.resolve(mediaId = songEntity.id, isLocal = songEntity.isLocal)
                    trackActionsRepository.toggleSongLike(songEntity, likeSource)
                }

                is PlaylistTrackOrigin.Top -> {
                    val songEntity = origin.song.song
                    val likeSource = LikeSourceResolver.resolve(mediaId = songEntity.id, isLocal = songEntity.isLocal)
                    trackActionsRepository.toggleSongLike(songEntity, likeSource)
                }

                is PlaylistTrackOrigin.Cache -> {
                    val songEntity = origin.cachedSong.song.song
                    val likeSource = LikeSourceResolver.resolve(mediaId = songEntity.id, isLocal = songEntity.isLocal)
                    trackActionsRepository.toggleSongLike(songEntity, likeSource)
                }
            }
        }.onFailure { reportException(it) }
    }
}

internal fun viewCountEligibleVideoIds(tracks: List<PlaylistTrack>): List<String> =
    tracks.mapNotNull { track ->
        when (val origin = track.origin) {
            is PlaylistTrackOrigin.Online -> origin.songItem.id.takeIf(String::isNotBlank)
            is PlaylistTrackOrigin.Local ->
                origin.playlistSong.song.song
                    .takeIf { !it.isLocal && it.id.isNotBlank() && !it.id.startsWith("spotify:") }
                    ?.id
            is PlaylistTrackOrigin.Spotify,
            is PlaylistTrackOrigin.Auto,
            is PlaylistTrackOrigin.Cache,
            is PlaylistTrackOrigin.Top,
            -> null
        }
    }

internal fun PlaylistDetailViewModel.prefetchViewCounts(videoIds: List<String>) {
    val uniqueIds = videoIds.distinct()
    if (uniqueIds.isEmpty()) return

    viewModelScope.launch(Dispatchers.IO) {
        coroutineScope {
            uniqueIds
                .map { videoId ->
                    async {
                        val shouldFetch =
                            viewCountsMutex.withLock {
                                val alreadyKnown = _uiState.value.viewCounts.containsKey(videoId)
                                if (alreadyKnown || viewCountsInFlight.contains(videoId)) {
                                    false
                                } else {
                                    viewCountsInFlight.add(videoId)
                                    true
                                }
                            }
                        if (!shouldFetch) return@async
                        try {
                            viewCountsSemaphore.withPermit {
                                val count = trackActionsRepository.fetchViewCount(videoId)
                                if (count != null) {
                                    _uiState.update { state ->
                                        state.copy(viewCounts = state.viewCounts + (videoId to count))
                                    }
                                }
                            }
                        } finally {
                            viewCountsMutex.withLock { viewCountsInFlight.remove(videoId) }
                        }
                    }
                }.awaitAll()
        }
    }
}
