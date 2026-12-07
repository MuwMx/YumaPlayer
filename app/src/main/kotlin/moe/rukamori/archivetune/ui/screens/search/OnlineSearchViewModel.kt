/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.search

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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import moe.rukamori.archivetune.aicontentfilter.FilterAiContentUseCase
import moe.rukamori.archivetune.aicontentfilter.LoadAiContentFilterPolicyUseCase
import moe.rukamori.archivetune.constants.HideExplicitKey
import moe.rukamori.archivetune.constants.HideVideoKey
import moe.rukamori.archivetune.constants.OnlineSearchEngine
import moe.rukamori.archivetune.constants.OnlineSearchEngineKey
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_ALBUM
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_ARTIST
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_SONG
import moe.rukamori.archivetune.innertube.SearchFilter.Companion.FILTER_VIDEO
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.innertube.models.filterExplicit
import moe.rukamori.archivetune.innertube.models.filterVideo
import moe.rukamori.archivetune.innertube.pages.SearchSummaryPage
import moe.rukamori.archivetune.models.ItemsPage
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyPageTargets
import moe.rukamori.archivetune.spotify.models.SpotifySearchResult
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResultArgument
import moe.rukamori.archivetune.ui.screens.search.decodeOnlineSearchQuery
import moe.rukamori.archivetune.utils.PreferenceStore
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import moe.rukamori.archivetune.utils.reportException
import timber.log.Timber
import javax.inject.Inject

enum class OnlineSearchSort {
    DEFAULT,
    VIEWS,
}

@HiltViewModel
class OnlineSearchViewModel
    @Inject
    constructor(
        @ApplicationContext val context: Context,
        savedStateHandle: SavedStateHandle,
        private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase,
        private val filterAiContent: FilterAiContentUseCase,
    ) : ViewModel() {
        val query =
            decodeOnlineSearchQuery(
                savedStateHandle.get<String>(OnlineSearchResultArgument).orEmpty(),
            )
        val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
        val sort = MutableStateFlow(OnlineSearchSort.DEFAULT)
        var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
        val viewStateMap = mutableStateMapOf<String, ItemsPage?>()

        private val _spotifyResult = MutableStateFlow<SpotifySearchResult?>(null)
        val spotifyResult: StateFlow<SpotifySearchResult?> = _spotifyResult.asStateFlow()

        private val _isSpotifyLoading = MutableStateFlow(false)
        val isSpotifyLoading: StateFlow<Boolean> = _isSpotifyLoading.asStateFlow()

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

        private val allModeFilters =
            listOf(
                FILTER_SONG,
                FILTER_VIDEO,
                FILTER_ALBUM,
                FILTER_ARTIST,
                FILTER_COMMUNITY_PLAYLIST,
                FILTER_FEATURED_PLAYLIST,
            )
        private var isSummaryLoading = false
        private val loadingFilters = mutableSetOf<String>()

        init {
            viewModelScope.launch {
                searchEngine.collect { engine ->
                    if (engine == OnlineSearchEngine.SPOTIFY) {
                        if (filter.value == FILTER_VIDEO || filter.value == FILTER_FEATURED_PLAYLIST) {
                            filter.value = null
                        }
                        launch(Dispatchers.IO) {
                            loadSpotifySearchIfNeeded()
                        }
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
                        allModeFilters.forEach { allModeFilter ->
                            launch {
                                loadFilterIfNeeded(allModeFilter)
                            }
                        }
                    } else {
                        launch {
                            loadFilterIfNeeded(selectedFilter)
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

            _isSpotifyLoading.value = true
            try {
                Spotify.search(
                    query = query,
                    types = listOf("track", "album", "artist", "playlist"),
                    limit = 20,
                ).onSuccess { result ->
                    _spotifyResult.value = result
                    Timber.tag("SpotifySync").d(
                        "search_ok tracks=%d albums=%d artists=%d playlists=%d",
                        result.tracks?.items?.size ?: 0,
                        result.albums?.items?.size ?: 0,
                        result.artists?.items?.size ?: 0,
                        result.playlists?.items?.size ?: 0,
                    )
                }.onFailure { error ->
                    Timber.tag("SpotifySync").w(
                        error,
                        "search_failed error=%s message=%s",
                        error::class.simpleName,
                        error.message,
                    )
                    reportException(error)
                }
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
                    Timber.tag("SpotifySync").w(
                        error,
                        "artist_resolve_failed error=%s",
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
                    Timber.tag("SpotifySync").d("artist_resolve_no_match")
                }
            }
        }

        private suspend fun loadSummaryIfNeeded() {
            if (summaryPage != null || isSummaryLoading) return

            isSummaryLoading = true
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
                    }.onFailure {
                        reportException(it)
                    }
            } finally {
                isSummaryLoading = false
            }
        }

        private suspend fun loadFilterIfNeeded(filter: YouTube.SearchFilter) {
            val filterKey = filter.value
            if (viewStateMap.containsKey(filterKey) || !loadingFilters.add(filterKey)) return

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
                    }.onFailure {
                        reportException(it)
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
                        YouTube.searchContinuation(continuation).getOrNull() ?: return@launch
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
