/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.search

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.plugins.ClientRequestException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase
import re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.constants.OnlineSearchEngine
import re.muwmix.yuma.constants.OnlineSearchEngineKey
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_ARTIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import re.muwmix.yuma.innertube.SearchFilter.Companion.FILTER_VIDEO
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.innertube.models.filterExplicit
import re.muwmix.yuma.innertube.models.filterVideo
import re.muwmix.yuma.innertube.pages.SearchSummaryPage
import re.muwmix.yuma.models.ItemsPage
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyPageTargets
import re.muwmix.yuma.spotify.models.SpotifySearchResult
import re.muwmix.yuma.ui.screens.search.OnlineSearchResultArgument
import re.muwmix.yuma.ui.screens.search.decodeOnlineSearchQuery
import re.muwmix.yuma.utils.NetworkConnectivityObserver
import re.muwmix.yuma.utils.PreferenceStore
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import javax.inject.Inject

enum class OnlineSearchSort {
    DEFAULT,
    VIEWS,
}

enum class SearchLoadError {
    OFFLINE,
    AUTH_REQUIRED,
    FAILED,
}

internal fun Throwable.toSearchLoadError(isConnected: Boolean): SearchLoadError {
    if (!isConnected) return SearchLoadError.OFFLINE
    if (hasNetworkFailureCause()) return SearchLoadError.OFFLINE
    if (hasAuthFailureCause()) return SearchLoadError.AUTH_REQUIRED
    return SearchLoadError.FAILED
}

private fun Throwable.hasNetworkFailureCause(): Boolean {
    var cause: Throwable? = this
    var depth = 0
    while (cause != null && depth < 16) {
        if (
            cause is UnknownHostException ||
            cause is ConnectException ||
            cause is NoRouteToHostException
        ) {
            return true
        }
        cause = cause.cause
        depth++
    }
    return false
}

private fun Throwable.hasAuthFailureCause(): Boolean {
    var cause: Throwable? = this
    var depth = 0
    while (cause != null && depth < 16) {
        if (cause is ClientRequestException) {
            val status = cause.response.status.value
            if (status == 401 || status == 403) return true
        }
        val message = cause.message.orEmpty()
        if (
            message.contains("UNAUTHENTICATED", ignoreCase = true) ||
            message.contains("LOGIN_REQUIRED", ignoreCase = true)
        ) {
            return true
        }
        cause = cause.cause
        depth++
    }
    return false
}

@HiltViewModel
class OnlineSearchViewModel
    @Inject
    constructor(
        @ApplicationContext val context: Context,
        savedStateHandle: SavedStateHandle,
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
        private val networkConnectivityObserver: NetworkConnectivityObserver,
    ) : ViewModel() {
        val query =
            decodeOnlineSearchQuery(
                savedStateHandle.get<String>(OnlineSearchResultArgument).orEmpty(),
            )
        val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
        val sort = MutableStateFlow(OnlineSearchSort.DEFAULT)
        var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
        var summaryError by mutableStateOf<SearchLoadError?>(null)
            private set
        var isSummaryLoading by mutableStateOf(false)
            private set
        val viewStateMap = mutableStateMapOf<String, ItemsPage?>()
        val filterErrorMap = mutableStateMapOf<String, SearchLoadError>()

        private val _spotifyResult = MutableStateFlow<SpotifySearchResult?>(null)
        val spotifyResult: StateFlow<SpotifySearchResult?> = _spotifyResult.asStateFlow()

        private val _isSpotifyLoading = MutableStateFlow(false)
        val isSpotifyLoading: StateFlow<Boolean> = _isSpotifyLoading.asStateFlow()

        private val _spotifyError = MutableStateFlow<SearchLoadError?>(null)
        val spotifyError: StateFlow<SearchLoadError?> = _spotifyError.asStateFlow()

        private var spotifySearchJob: Job? = null

        private val _openArtistEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val openArtistEvents: SharedFlow<String> = _openArtistEvents.asSharedFlow()

        val searchEngine: StateFlow<OnlineSearchEngine> =
            context.dataStore.data
                .map { prefs ->
                    resolveSearchEngine(prefs[OnlineSearchEngineKey].toEnum(OnlineSearchEngine.YOUTUBE_MUSIC))
                }.distinctUntilChanged()
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue =
                        resolveSearchEngine(
                            PreferenceStore.get(OnlineSearchEngineKey).toEnum(OnlineSearchEngine.YOUTUBE_MUSIC),
                        ),
                )

        private val loadingFilters = mutableSetOf<String>()

        init {
            viewModelScope.launch {
                searchEngine.collect { engine ->
                    if (engine == OnlineSearchEngine.SPOTIFY) {
                        if (filter.value == FILTER_VIDEO || filter.value == FILTER_FEATURED_PLAYLIST) {
                            filter.value = null
                        }
                        spotifySearchJob?.cancel()
                        spotifySearchJob =
                            viewModelScope.launch(Dispatchers.IO) {
                                loadSpotifySearchIfNeeded()
                            }
                    } else {
                        spotifySearchJob?.cancel()
                        spotifySearchJob = null
                    }
                }
            }
            viewModelScope.launch {
                combine(searchEngine, filter) { engine, selectedFilter ->
                    engine to selectedFilter
                }.collect { (engine, selectedFilter) ->
                    if (engine != OnlineSearchEngine.YOUTUBE_MUSIC) return@collect
                    if (selectedFilter == null) {
                        launch {
                            loadSummaryIfNeeded()
                        }
                    } else {
                        launch {
                            loadFilterIfNeeded(selectedFilter)
                        }
                    }
                }
            }
        }

        private fun Throwable.toSearchLoadError(): SearchLoadError =
            this.toSearchLoadError(networkConnectivityObserver.isCurrentlyConnected())

        fun retry() {
            when (searchEngine.value) {
                OnlineSearchEngine.SPOTIFY -> {
                    spotifySearchJob?.cancel()
                    _spotifyError.value = null
                    spotifySearchJob =
                        viewModelScope.launch(Dispatchers.IO) {
                            loadSpotifySearchIfNeeded()
                        }
                }
                OnlineSearchEngine.YOUTUBE_MUSIC -> {
                    val activeFilter = filter.value
                    if (activeFilter == null) {
                        summaryError = null
                        viewModelScope.launch {
                            loadSummaryIfNeeded()
                        }
                    } else {
                        filterErrorMap.remove(activeFilter.value)
                        viewModelScope.launch {
                            loadFilterIfNeeded(activeFilter)
                        }
                    }
                }
            }
        }

        private fun resolveSearchEngine(engine: OnlineSearchEngine): OnlineSearchEngine =
            if (engine == OnlineSearchEngine.SPOTIFY && Spotify.isAuthenticated()) {
                OnlineSearchEngine.SPOTIFY
            } else {
                OnlineSearchEngine.YOUTUBE_MUSIC
            }

        fun setSearchEngine(engine: OnlineSearchEngine) {
            val target = resolveSearchEngine(engine)
            PreferenceStore.launchEdit(context.dataStore) {
                this[OnlineSearchEngineKey] = target.name
            }
        }

        private suspend fun loadSpotifySearchIfNeeded() {
            if (!Spotify.isAuthenticated() || query.isBlank()) return
            if (_spotifyResult.value != null || _isSpotifyLoading.value) return
            if (!networkConnectivityObserver.isCurrentlyConnected()) {
                Timber.w("[OnlineSearch] spotify_search_skipped reason=offline queryLen=%d", query.length)
                _spotifyError.value = SearchLoadError.OFFLINE
                return
            }

            _isSpotifyLoading.value = true
            _spotifyError.value = null
            try {
                withTimeout(20_000L) {
                    Spotify.search(
                        query = query,
                        types = listOf("track", "album", "artist", "playlist"),
                        limit = 20,
                    )
                }.onSuccess { result ->
                    _spotifyResult.value = result
                    _spotifyError.value = null
                    Timber.d(
                        "[OnlineSearch] spotify_search_ok tracks=%d albums=%d artists=%d playlists=%d",
                        result.tracks?.items?.size ?: 0,
                        result.albums?.items?.size ?: 0,
                        result.artists?.items?.size ?: 0,
                        result.playlists?.items?.size ?: 0,
                    )
                }.onFailure { error ->
                    Timber.w(
                        error,
                        "[OnlineSearch] spotify_search_failed error=%s message=%s",
                        error::class.simpleName,
                        error.message,
                    )
                    reportException(error)
                    _spotifyError.value = error.toSearchLoadError()
                }
            } catch (e: TimeoutCancellationException) {
                Timber.w(e, "[OnlineSearch] spotify_search_timeout")
                _spotifyError.value = SearchLoadError.FAILED
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isSpotifyLoading.value = false
            }
        }

        fun resolveSpotifyArtist(artistName: String) {
            viewModelScope.launch(Dispatchers.IO) {
                val searchResult = YouTube.search(artistName, FILTER_ARTIST)
                searchResult.onFailure { error ->
                    Timber.w(
                        error,
                        "[OnlineSearch] spotify_artist_resolve_failed error=%s",
                        error::class.simpleName,
                    )
                }
                val artistItems =
                    searchResult
                        .getOrNull()
                        ?.items
                        ?.filterIsInstance<ArtistItem>()
                        .orEmpty()
                val match =
                    artistItems.firstOrNull { SpotifyPageTargets.sameArtist(it.title, artistName) }
                        ?: artistItems.firstOrNull()
                if (match != null) {
                    _openArtistEvents.emit(match.id)
                } else {
                    Timber.d("[OnlineSearch] spotify_artist_resolve_no_match")
                }
            }
        }

        private suspend fun loadSummaryIfNeeded() {
            if (summaryPage != null || isSummaryLoading) return
            if (!networkConnectivityObserver.isCurrentlyConnected()) {
                Timber.w("[OnlineSearch] yt_summary_skipped reason=offline queryLen=%d", query.length)
                summaryError = SearchLoadError.OFFLINE
                return
            }

            isSummaryLoading = true
            summaryError = null
            try {
                YouTube
                    .searchSummary(query)
                    .onSuccess {
                        val aiContentFilterPolicy = loadAiContentFilterPolicy()
                        val contentFilteredPage =
                            it
                                .filterExplicit(context.dataStore.get(HideExplicitKey, false))
                                .filterVideo(context.dataStore.get(HideVideoKey, false))
                        summaryPage =
                            contentFilteredPage.copy(
                                summaries =
                                    contentFilteredPage.summaries.mapNotNull { summary ->
                                        summary
                                            .copy(items = filterAiContent(summary.items, aiContentFilterPolicy))
                                            .takeIf { filteredSummary -> filteredSummary.items.isNotEmpty() }
                                    },
                            )
                        summaryError = null
                    }.onFailure {
                        val loadError = it.toSearchLoadError()
                        Timber.w(
                            it,
                            "[OnlineSearch] yt_summary_failed errorType=%s queryLen=%d",
                            loadError.name,
                            query.length,
                        )
                        reportException(it)
                        summaryError = loadError
                    }
            } finally {
                isSummaryLoading = false
            }
        }

        private suspend fun loadFilterIfNeeded(filter: YouTube.SearchFilter) {
            val filterKey = filter.value
            if (viewStateMap.containsKey(filterKey) || filterKey in loadingFilters) return
            if (!networkConnectivityObserver.isCurrentlyConnected()) {
                Timber.w(
                    "[OnlineSearch] yt_filter_skipped filter=%s reason=offline queryLen=%d",
                    filterKey,
                    query.length,
                )
                filterErrorMap[filterKey] = SearchLoadError.OFFLINE
                return
            }
            loadingFilters.add(filterKey)
            filterErrorMap.remove(filterKey)

            try {
                YouTube
                    .search(query, filter)
                    .onSuccess { result ->
                        val aiContentFilterPolicy = loadAiContentFilterPolicy()
                        viewStateMap[filterKey] =
                            ItemsPage(
                                filterAiContent(
                                    result.items
                                        .distinctBy { it.id }
                                        .filterExplicit(
                                            context.dataStore.get(
                                                HideExplicitKey,
                                                false,
                                            ),
                                        ).filterVideo(context.dataStore.get(HideVideoKey, false)),
                                    aiContentFilterPolicy,
                                ),
                                result.continuation,
                            )
                        filterErrorMap.remove(filterKey)
                    }.onFailure {
                        val loadError = it.toSearchLoadError()
                        Timber.w(
                            it,
                            "[OnlineSearch] yt_filter_failed filter=%s errorType=%s queryLen=%d",
                            filterKey,
                            loadError.name,
                            query.length,
                        )
                        reportException(it)
                        filterErrorMap[filterKey] = loadError
                    }
            } finally {
                loadingFilters.remove(filterKey)
            }
        }

        fun loadMore() {
            if (searchEngine.value != OnlineSearchEngine.YOUTUBE_MUSIC) return
            val filter = filter.value?.value
            viewModelScope.launch {
                if (filter == null) return@launch
                val viewState = viewStateMap[filter] ?: return@launch
                val continuation = viewState.continuation
                if (continuation != null) {
                    val searchResult =
                        YouTube
                            .searchContinuation(continuation)
                            .onFailure {
                                Timber.w(
                                    it,
                                    "[OnlineSearch] yt_continuation_failed filter=%s",
                                    filter,
                                )
                            }.getOrNull() ?: return@launch
                    val aiContentFilterPolicy = loadAiContentFilterPolicy()
                    val continuedItems =
                        filterAiContent(
                            searchResult.items
                                .filterExplicit(context.dataStore.get(HideExplicitKey, false))
                                .filterVideo(context.dataStore.get(HideVideoKey, false)),
                            aiContentFilterPolicy,
                        )
                    viewStateMap[filter] =
                        ItemsPage(
                            (viewState.items + continuedItems).distinctBy { it.id },
                            searchResult.continuation,
                        )
                }
            }
        }

        fun updateSort(sort: OnlineSearchSort) {
            this.sort.value = sort
        }

        fun sortedItems(
            items: List<YTItem>,
            sort: OnlineSearchSort = this.sort.value,
        ): List<YTItem> =
            when (sort) {
                OnlineSearchSort.DEFAULT -> {
                    items
                }

                OnlineSearchSort.VIEWS -> {
                    items
                        .withIndex()
                        .sortedWith(
                            compareByDescending<IndexedValue<YTItem>> {
                                (it.value as? SongItem)?.viewCount ?: Long.MIN_VALUE
                            }.thenBy { it.index },
                        ).map { it.value }
                }
            }
    }
