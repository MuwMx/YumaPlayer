/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import moe.rukamori.archivetune.constants.MyTopFilter
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.playlist.source.CachePlaylistSource
import moe.rukamori.archivetune.playlist.source.InnerTubePlaylistSource
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeRepository
import moe.rukamori.archivetune.playlist.source.PlaylistSourceFactory
import moe.rukamori.archivetune.playlist.source.PlaylistTrack
import moe.rukamori.archivetune.playlist.source.PlaylistTrackActionsRepository
import moe.rukamori.archivetune.playlist.source.PlaylistTrackOrigin
import moe.rukamori.archivetune.playlist.source.RoomPlaylistSource
import moe.rukamori.archivetune.playlist.source.TopPlaylistSource
import moe.rukamori.archivetune.playlist.source.togglePlaylistBookmark
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.toPlaceholderMetadata
import moe.rukamori.archivetune.ui.screens.playlist.shared.PlaylistBadgesState
import moe.rukamori.archivetune.utils.reportException
import javax.inject.Inject

internal const val PLAYLIST_DETAIL_ROUTE_KEY = "playlist_detail_route"

/**
 * Single ViewModel backing all six playlist routes via [PlaylistSourceFactory].
 * Encapsulates the concrete [source] so Composables only observe [uiState] /
 * [effects] and dispatch [PlaylistDetailUiIntent].
 */
@HiltViewModel
class PlaylistDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        sourceFactory: PlaylistSourceFactory,
        badgeRepository: PlaylistBadgeRepository,
        internal val trackActionsRepository: PlaylistTrackActionsRepository,
    ) : ViewModel() {
    private val route: String =
        savedStateHandle.get<String>(PLAYLIST_DETAIL_ROUTE_KEY)
            ?: throw IllegalStateException("PlaylistDetailViewModel requires '$PLAYLIST_DETAIL_ROUTE_KEY' in SavedStateHandle")

    internal val playlistId: String =
        savedStateHandle
            .keys()
            .firstNotNullOfOrNull { key ->
                when (key) {
                    "playlistId", "playlist", "top" -> savedStateHandle.get<String>(key)
                    else -> null
                }
            } ?: throw IllegalStateException("PlaylistDetailViewModel requires a playlist id argument")

    internal val source = sourceFactory.sourceFor(route, playlistId)

    internal val _uiState =
        MutableStateFlow(
            PlaylistDetailUiState(
                routeKind = resolvePlaylistRouteKind(source),
                capabilities = source.capabilities,
                isOnlineLikedPlaylist = (source as? InnerTubePlaylistSource)?.isLikedPlaylist == true,
            ),
        )
    val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

    internal val _effects = Channel<PlaylistDetailUiEffect>(Channel.BUFFERED)
    val effects: Flow<PlaylistDetailUiEffect> = _effects.receiveAsFlow()

    internal val viewCountsMutex = Mutex()
    internal val viewCountsInFlight = mutableSetOf<String>()
    internal val viewCountsSemaphore = Semaphore(permits = VIEW_COUNTS_PERMITS)

    init {
        observeSourceTracks()
        observeBadges(badgeRepository)
        observeRouteSpecificState()

        viewModelScope.launch(Dispatchers.IO) {
            source.ensureLoaded().onFailure { reportException(it) }
        }
    }

    private fun observeSourceTracks() {
        viewModelScope.launch {
            source.observe().collect { result ->
                registerSpotifyPlaceholders(result.tracks)
                _uiState.update { state ->
                    state.copy(
                        header = result.header,
                        tracks = result.tracks,
                        sortInfo = result.sortInfo,
                        isLoading = result.isLoading,
                        isRefreshing = result.isRefreshing,
                        isLoadingMore = result.isLoadingMore,
                        error = result.error,
                        hasContinuation = result.hasContinuation,
                        isOnlineLikedPlaylist =
                            (source as? InnerTubePlaylistSource)?.isLikedPlaylist
                                ?: state.isOnlineLikedPlaylist,
                    )
                }
                prefetchViewCounts(viewCountEligibleVideoIds(result.tracks))
            }
        }
    }

    private fun observeBadges(badgeRepository: PlaylistBadgeRepository) {
        val visibleSpotifyIds =
            _uiState
                .map { state ->
                    state.tracks
                        .mapNotNull { track ->
                            (track.origin as? PlaylistTrackOrigin.Spotify)?.track?.id
                        }.toSet()
                }.distinctUntilChanged()

        viewModelScope.launch {
            badgeRepository.observeBadges(visibleSpotifyIds).collect { snapshot ->
                _uiState.update { it.copy(badges = PlaylistBadgesState.fromSnapshot(snapshot)) }
            }
        }
    }

    private fun observeRouteSpecificState() {
        when (val s = source) {
            is RoomPlaylistSource -> {
                viewModelScope.launch { s.editable.collect { v -> _uiState.update { it.copy(editable = v) } } }
                viewModelScope.launch { s.browseId.collect { v -> _uiState.update { it.copy(browseId = v) } } }
                viewModelScope.launch { s.liked.collect { v -> _uiState.update { it.copy(localLiked = v) } } }
                viewModelScope.launch { s.playlistName.collect { v -> _uiState.update { it.copy(localPlaylistName = v) } } }
            }

            is InnerTubePlaylistSource -> {
                viewModelScope.launch { s.isBookmarked.collect { v -> _uiState.update { it.copy(isOnlineBookmarked = v) } } }
                viewModelScope.launch {
                    s.endpoints.collect { v ->
                        _uiState.update { it.copy(onlineEndpoints = v, isOnlineLikedPlaylist = s.isLikedPlaylist) }
                    }
                }
                viewModelScope.launch {
                    s.playlistItemFlow.collect { item ->
                        _uiState.update { it.copy(onlinePlaylistMenuItem = item) }
                    }
                }
            }

            is TopPlaylistSource -> {
                viewModelScope.launch { s.topPeriod.collect { p -> _uiState.update { it.copy(topPeriod = p) } } }
            }

            else -> Unit
        }
    }

    fun onIntent(intent: PlaylistDetailUiIntent) {
        when (intent) {
            PlaylistDetailUiIntent.Refresh -> refresh()
            PlaylistDetailUiIntent.LoadMore -> loadMore()
            is PlaylistDetailUiIntent.UpdateSort -> updateSortPreference(intent.sortType, intent.descending)
            is PlaylistDetailUiIntent.Reorder -> reorder(intent.from, intent.to)
            is PlaylistDetailUiIntent.RemoveSong -> removeSong(intent.position)
            is PlaylistDetailUiIntent.SetTopPeriod -> setTopPeriod(intent.period)
            is PlaylistDetailUiIntent.RenamePlaylist -> renamePlaylist(intent.name)
            PlaylistDetailUiIntent.DeletePlaylist -> deletePlaylist()
            is PlaylistDetailUiIntent.UpdateCover -> updateCover(intent.uriString)
            PlaylistDetailUiIntent.ToggleLocalLike -> togglePlaylistLike()
            PlaylistDetailUiIntent.ToggleOnlineBookmark -> toggleOnlineBookmark()
            is PlaylistDetailUiIntent.RemoveLocalDownloads -> removeDownloads(intent.editable)
            is PlaylistDetailUiIntent.ToggleTrackLike -> toggleTrackLike(intent.track)
            is PlaylistDetailUiIntent.RemoveSongFromCache -> {
                (source as? CachePlaylistSource)?.removeSongFromCache(intent.songId)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            source.refresh().onFailure { reportException(it) }
        }
    }

    fun loadMore() {
        if (_uiState.value.isLoadingMore) return
        viewModelScope.launch(Dispatchers.IO) {
            source.loadMore().onFailure { reportException(it) }
        }
    }

    fun updateSortPreference(
        newSortType: PlaylistSongSortType,
        newSortDescending: Boolean,
    ) {
        if (!source.capabilities.sortable) return
        viewModelScope.launch(Dispatchers.IO) {
            source.setSort(newSortType, newSortDescending).onFailure { reportException(it) }
        }
    }

    fun reorder(
        from: Int,
        to: Int,
    ) {
        if (!source.capabilities.reorderable) return
        viewModelScope.launch(Dispatchers.IO) {
            source.reorder(from, to).onFailure { reportException(it) }
        }
    }

    fun removeSong(position: Int) {
        if (!source.capabilities.swipeDelete) return
        viewModelScope.launch(Dispatchers.IO) {
            source.removeSong(position).onFailure { reportException(it) }
        }
    }

    fun setTopPeriod(period: MyTopFilter) {
        (source as? TopPlaylistSource)?.setTopPeriod(period)
    }

    private fun toggleOnlineBookmark() {
        val online = source as? InnerTubePlaylistSource ?: return
        viewModelScope.launch(Dispatchers.IO) {
            online.togglePlaylistBookmark().onFailure { reportException(it) }
        }
    }

    private fun registerSpotifyPlaceholders(tracks: List<PlaylistTrack>) {
        val placeholders =
            tracks.mapNotNull { track ->
                (track.origin as? PlaylistTrackOrigin.Spotify)?.track?.toPlaceholderMetadata()
            }
        if (placeholders.isNotEmpty()) {
            SpotifyPlaceholders.register(placeholders)
        }
    }

    private companion object {
        const val VIEW_COUNTS_PERMITS = 4
    }
}
