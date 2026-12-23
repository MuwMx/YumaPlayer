/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.spotify

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SpotifyLikedSongsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val repository: SpotifyLibraryRepository,
    ) : ViewModel() {
        private val _tracks = MutableStateFlow<List<SpotifyTrack>>(emptyList())
        val tracks = _tracks.asStateFlow()

        private val _total = MutableStateFlow(0)
        val total = _total.asStateFlow()

        private val _isLoading = MutableStateFlow(true)
        val isLoading = _isLoading.asStateFlow()

        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing = _isRefreshing.asStateFlow()

        private val _error = MutableStateFlow<String?>(null)
        val error = _error.asStateFlow()

        private val _isLoadingMore = MutableStateFlow(false)
        val isLoadingMore = _isLoadingMore.asStateFlow()

        init {
            viewModelScope.launch {
                repository.likedSongs.collect { tracks ->
                    if (tracks != _tracks.value) {
                        _tracks.value = tracks
                    }
                    if (tracks.isNotEmpty()) _isLoading.value = false
                }
            }
            viewModelScope.launch {
                repository.likedSongsTotal.collect { total ->
                    if (total > 0) {
                        _total.value = total
                    }
                }
            }
            loadLikedSongs()
        }

        fun loadLikedSongs() {
            viewModelScope.launch(Dispatchers.IO) {
                _error.value = null
                try {
                    repository.restoreCachedLikedSongs()
                    val cachedTracks = repository.likedSongs.value
                    val cachedAtMs = repository.likedSongsCachedAtMs()
                    val hasCache = cachedTracks.isNotEmpty()
                    Timber.tag("SpotifySync").d(
                        "liked_songs_cache hit=%b count=%d",
                        hasCache,
                        cachedTracks.size,
                    )
                    if (hasCache) {
                        if (_tracks.value != cachedTracks) {
                            _tracks.value = cachedTracks
                        }
                        _isLoading.value = false
                    } else {
                        _isLoading.value = true
                    }

                    repository.refreshLikedSongsTotal()
                    val serverTotal = repository.likedSongsTotal.value
                    val serverHeadTrackId = repository.likedSongsHeadTrackId.value
                    if (
                        shouldRefreshLikedSongs(
                            cachedTracks = cachedTracks,
                            cachedAtMs = cachedAtMs,
                            nowMs = System.currentTimeMillis(),
                            serverTotal = serverTotal,
                            serverHeadTrackId = serverHeadTrackId,
                        )
                    ) {
                        repository.refreshLikedSongs()
                    }
                    _isLoading.value = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Timber.tag("SpotifySync").w(
                        e,
                        "liked_songs_load_failed error=%s message=%s",
                        e::class.simpleName,
                        e.message,
                    )
                    reportException(e)
                    if (_tracks.value.isEmpty()) {
                        _error.value = e.message
                    }
                    _isLoading.value = false
                }
            }
        }

        fun refresh() {
            viewModelScope.launch(Dispatchers.IO) {
                _isRefreshing.value = true
                try {
                    repository.refreshLikedSongsTotal()
                    repository.refreshLikedSongs()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    reportException(e)
                    _error.value = e.message
                } finally {
                    _isRefreshing.value = false
                }
            }
        }

        fun retry() = loadLikedSongs()

        fun clearError() {
            _error.value = null
        }

        fun loadMoreSongs() {
            if (_isLoadingMore.value) return
            _isLoadingMore.value = true
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val offset = _tracks.value.size
                    val currentTotal = _total.value
                    if (currentTotal != 0 && offset >= currentTotal) return@launch
                    val page = repository.likedSongsPage(limit = 50, offset = offset)
                    if (page.items.isNotEmpty()) {
                        _tracks.value = _tracks.value + page.items
                    }
                    _total.value = page.total
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    reportException(e)
                    _error.value = e.message
                } finally {
                    _isLoadingMore.value = false
                }
            }
        }

    }

internal fun shouldRefreshLikedSongs(
    cachedTracks: List<SpotifyTrack>,
    cachedAtMs: Long,
    nowMs: Long,
    serverTotal: Int?,
    serverHeadTrackId: String?,
    ttlMs: Long = 30L * 60L * 1000L,
): Boolean {
    if (cachedTracks.isEmpty()) return true
    if (cachedAtMs <= 0L) return true
    if (nowMs - cachedAtMs >= ttlMs) return true
    if (serverTotal != null && serverTotal != cachedTracks.size) return true
    if (serverHeadTrackId != null && serverHeadTrackId != cachedTracks.firstOrNull()?.id) return true
    return false
}