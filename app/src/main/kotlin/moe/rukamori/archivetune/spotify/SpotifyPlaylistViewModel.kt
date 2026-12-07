/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.utils.reportException
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SpotifyPlaylistViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: SpotifyLibraryRepository,
    ) : ViewModel() {
        private val playlistId: String = savedStateHandle.get<String>("playlistId").orEmpty()

        private val _uiState = MutableStateFlow(SpotifyPlaylistUiState(isLoading = true))
        val uiState: StateFlow<SpotifyPlaylistUiState> = _uiState.asStateFlow()

        init {
            reload()
        }

        fun reload() {
            if (playlistId.isBlank()) {
                _uiState.value = SpotifyPlaylistUiState(errorMessage = "Missing Spotify playlist")
                return
            }
            viewModelScope.launch(Dispatchers.IO) {
                val cached = repository.loadCachedPlaylistTracks(playlistId)
                val cachedTracks = cached?.tracks.orEmpty()
                val cachedPlaylist = repository.cachedPlaylistMetadata(playlistId)
                Timber.tag("SpotifySync").d(
                    "playlist_cache playlistId=%s hit=%b count=%d",
                    playlistId,
                    cachedTracks.isNotEmpty(),
                    cachedTracks.size,
                )

                if (cachedTracks.isNotEmpty()) {
                    _uiState.update { state ->
                        val resolvedPlaylist = state.playlist ?: cached?.playlist ?: cachedPlaylist
                        state.copy(
                            playlist = resolvedPlaylist,
                            tracks = cachedTracks,
                            canModifyTracks = canModifyPlaylistTracks(resolvedPlaylist),
                            isLoading = false,
                            isRefreshing = true,
                            errorMessage = null,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = true, isRefreshing = true, errorMessage = null) }
                }

                try {
                    val playlist = repository.playlist(playlistId)
                    val canModifyTracks = canModifyPlaylistTracks(playlist)
                    val revisionMatches =
                        cached != null &&
                            !playlist.snapshotId.isNullOrBlank() &&
                            playlist.snapshotId == cached.revisionId &&
                            cachedTracks.isNotEmpty()
                    if (revisionMatches) {
                        if (cached.playlist != playlist) {
                            repository.saveCachedPlaylistTracks(
                                playlistId,
                                playlist.snapshotId,
                                cachedTracks,
                                playlist,
                            )
                        }
                        Timber.tag("SpotifySync").d(
                            "playlist_revalidate playlistId=%s outcome=revision_unchanged count=%d",
                            playlistId,
                            cachedTracks.size,
                        )
                        _uiState.update { state ->
                            if (state.playlist == playlist && state.canModifyTracks == canModifyTracks) {
                                state
                            } else {
                                state.copy(
                                    playlist = playlist,
                                    canModifyTracks = canModifyTracks,
                                    isLoading = false,
                                )
                            }
                        }
                        return@launch
                    }

                    val tracks = repository.playlistTracks(playlistId)
                    val changed = cached == null || playlist.snapshotId != cached.revisionId || tracks != cachedTracks
                    if (changed) {
                        _uiState.value =
                            SpotifyPlaylistUiState(
                                playlist = playlist,
                                tracks = tracks,
                                canModifyTracks = canModifyTracks,
                                isLoading = false,
                            )
                        repository.saveCachedPlaylistTracks(playlistId, playlist.snapshotId, tracks, playlist)
                    } else {
                        if (cached.playlist != playlist) {
                            repository.saveCachedPlaylistTracks(
                                playlistId,
                                playlist.snapshotId,
                                cachedTracks,
                                playlist,
                            )
                        }
                        _uiState.update { state ->
                            state.copy(
                                playlist = playlist,
                                canModifyTracks = canModifyTracks,
                                isLoading = false,
                            )
                        }
                    }
                    Timber.tag("SpotifySync").d(
                        "playlist_revalidate playlistId=%s outcome=updated changed=%b count=%d",
                        playlistId,
                        changed,
                        tracks.size,
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    Timber.tag("SpotifySync").w(
                        error,
                        "playlist_revalidate_failed playlistId=%s error=%s message=%s",
                        playlistId,
                        error::class.simpleName,
                        error.message,
                    )
                    reportException(error)
                    _uiState.update { state ->
                        if (state.tracks.isNotEmpty()) {
                            state.copy(isLoading = false)
                        } else {
                            state.copy(
                                isLoading = false,
                                errorMessage = error.message,
                            )
                        }
                    }
                } finally {
                    _uiState.update { it.copy(isRefreshing = false) }
                }
            }
        }
        private fun canModifyPlaylistTracks(playlist: SpotifyPlaylist?): Boolean {
            if (playlist == null) return false
            val currentUsername = Spotify.username
            return !playlist.id.startsWith("37i9dQZF1") &&
                !playlist.id.startsWith("37i9dQZEVX") &&
                ((!currentUsername.isNullOrBlank() && playlist.owner?.id.equals(currentUsername, ignoreCase = true)) ||
                    playlist.collaborative)
        }
    }

@Immutable
data class SpotifyPlaylistUiState(
    val playlist: SpotifyPlaylist? = null,
    val tracks: List<SpotifyTrack> = emptyList(),
    val canModifyTracks: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)
