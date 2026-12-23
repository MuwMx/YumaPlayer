/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.spotify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import re.muwmix.yuma.R
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.models.SpotifyRecentItem
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyHomeFeedItem
import timber.log.Timber
import java.time.Instant
import java.time.OffsetDateTime
import javax.inject.Inject

@HiltViewModel
class SpotifyHomeViewModel @Inject constructor(
    private val repository: SpotifyLibraryRepository,
    private val profileCache: SpotifyProfileCache,
    private val database: MusicDatabase,
) : ViewModel() {

    private val _screenState = MutableStateFlow<SpotifyHomeScreenState>(SpotifyHomeScreenState.Loading)
    val screenState: StateFlow<SpotifyHomeScreenState> = _screenState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var loadJob: Job? = null

    private val _navigationEvents = MutableSharedFlow<SpotifyHomeNavigationEvent>(extraBufferCapacity = 1)
    val navigationEvents: SharedFlow<SpotifyHomeNavigationEvent> = _navigationEvents.asSharedFlow()

    init {
        load()
    }

    fun onAction(action: SpotifyHomeAction) {
        when (action) {
            SpotifyHomeAction.Refresh -> load(force = true)
            is SpotifyHomeAction.ArtistClick -> resolveArtist(action.artist)
        }
    }

    private fun resolveArtist(artist: SpotifyArtist) {
        viewModelScope.launch(Dispatchers.IO) {
            val searchResult = YouTube.search(artist.name, YouTube.SearchFilter.FILTER_ARTIST)
            searchResult.onFailure { error ->
                Timber.tag("SpotifyHomeViewModel").w(error, "Failed to search artist '%s' on YouTube", artist.name)
            }
            val artistItems = searchResult.getOrNull()?.items?.filterIsInstance<ArtistItem>().orEmpty()
            val artistItem = artistItems.firstOrNull { SpotifyPageTargets.sameArtist(it.title, artist.name) }
                ?: artistItems.firstOrNull()
            if (artistItem != null) {
                _navigationEvents.emit(SpotifyHomeNavigationEvent.OpenArtist(artistItem.id))
            } else {
                Timber.tag("SpotifyHomeViewModel").w("No matching YouTube artist found for '%s'", artist.name)
            }
        }
    }

    private fun load(force: Boolean = false) {
        if (!force && loadJob?.isActive == true) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            if (force) {
                _isRefreshing.value = true
            }
            try {
                val cachedData = profileCache.restoreFromDataStore()
                val hasCachedData =
                    cachedData.recentItems.isNotEmpty() ||
                        cachedData.topTracks.isNotEmpty() ||
                        cachedData.frequentArtists.isNotEmpty()
                Timber.tag(SYNC_TAG).d(
                    "home_load force=%b cache=%s recentItems=%d topTracks=%d artists=%d",
                    force,
                    if (hasCachedData) "hit" else "miss",
                    cachedData.recentItems.size,
                    cachedData.topTracks.size,
                    cachedData.frequentArtists.size,
                )

                if (hasCachedData && _screenState.value !is SpotifyHomeScreenState.Success) {
                    val cachedSections = mutableListOf<SpotifyHomeSection>()
                    if (cachedData.topTracks.isNotEmpty()) {
                        cachedSections.add(
                            SpotifyHomeSection(
                                title = TITLE_TOP_TRACKS,
                                type = SectionType.TRACKS,
                                tracks = cachedData.topTracks,
                            ),
                        )
                    }
                    _screenState.update {
                        SpotifyHomeScreenState.Success(
                            sections = cachedSections,
                            recentItems = cachedData.recentItems.take(MAX_RECENT_ITEMS),
                            frequentArtists = cachedData.frequentArtists,
                        )
                    }
                } else if (!hasCachedData && _screenState.value !is SpotifyHomeScreenState.Success) {
                    _screenState.update { SpotifyHomeScreenState.Loading }
                }

                val hasLoadedHomeSections =
                    (_screenState.value as? SpotifyHomeScreenState.Success)
                        ?.sections
                        ?.any { it.title != TITLE_TOP_TRACKS } == true
                val nowMs = System.currentTimeMillis()
                if (!force && hasLoadedHomeSections && !SpotifyProfileCache.isStale(cachedData.timestamp, nowMs, HOME_CACHE_TTL_MS)) {
                    Timber.tag(SYNC_TAG).d("home_load skipped fresh cache=true")
                    return@launch
                }

                val session = repository.restoreSession()
                Timber.tag(SYNC_TAG).d(
                    "home_session authenticated=%b requiresRelogin=%b",
                    session.isAuthenticated,
                    session.requiresRelogin,
                )
                if (!session.isAuthenticated) {
                    _screenState.update { SpotifyHomeScreenState.Error(R.string.spotify_not_connected, notAuthenticated = true) }
                    return@launch
                }

                val previousState = _screenState.value as? SpotifyHomeScreenState.Success
                val previousSections = previousState?.sections.orEmpty()
                val previousRecentItems = previousState?.recentItems.orEmpty()
                val previousArtists = previousState?.frequentArtists.orEmpty()

                val previousNewReleases = previousSections.firstOrNull { it.title == TITLE_NEW_RELEASES }
                val previousHomeSections =
                    previousSections.filterNot { section ->
                        section.title == TITLE_TOP_TRACKS ||
                            section.title == TITLE_NEW_RELEASES ||
                            section.title == TITLE_RECENTLY_PLAYED
                    }
                val previousRecentlyPlayed = previousSections.firstOrNull { it.title == TITLE_RECENTLY_PLAYED }
                val previousTopTracks = previousSections.firstOrNull { it.title == TITLE_TOP_TRACKS }

                val topTracks = cachedData.topTracks.ifEmpty { previousTopTracks?.tracks.orEmpty() }
                val frequentArtists = previousArtists.ifEmpty { cachedData.frequentArtists }
                val fallbackRecentItems =
                    previousRecentItems.ifEmpty { cachedData.recentItems.take(MAX_RECENT_ITEMS) }

                val newReleasesDeferred = async { Spotify.newReleases(limit = 20) }
                val homeDeferred = async { Spotify.home(sectionItemsLimit = 10) }
                val recentlyPlayedDeferred = async { Spotify.recentlyPlayed(limit = 20) }

                val newReleasesResult = newReleasesDeferred.await()
                val homeResult = homeDeferred.await()
                val recentlyPlayedResult = recentlyPlayedDeferred.await()

                val sections = mutableListOf<SpotifyHomeSection>()
                if (topTracks.isNotEmpty()) {
                    sections.add(
                        SpotifyHomeSection(
                            title = TITLE_TOP_TRACKS,
                            type = SectionType.TRACKS,
                            tracks = topTracks,
                        ),
                    )
                }

                newReleasesResult
                    .onSuccess { newReleases ->
                        val albums = newReleases.albums?.items.orEmpty()
                        if (albums.isNotEmpty()) {
                            sections.add(
                                SpotifyHomeSection(
                                    title = TITLE_NEW_RELEASES,
                                    type = SectionType.ALBUMS,
                                    albums = albums,
                                ),
                            )
                        }
                    }
                    .onFailure { err ->
                        Timber.tag(SYNC_TAG).e(err, "new_releases_failed error=%s message=%s", err::class.simpleName, err.message)
                        previousNewReleases?.let { sections.add(it) }
                    }

                var recentItems = emptyList<SpotifyRecentItem>()
                var homeSucceeded = false
                var convertedHomeSections = 0
                homeResult
                    .onSuccess { feed ->
                        homeSucceeded = true
                        feed.sections.forEach { raw ->
                            val isRecent = raw.isShortsOrRecent

                            if (isRecent && recentItems.isEmpty()) {
                                recentItems = raw.items.mapNotNull { item ->
                                    when (item) {
                                        is SpotifyHomeFeedItem.Album -> SpotifyRecentItem.Album(
                                            id = item.id,
                                            title = item.name,
                                            subtitle = item.artists.joinToString { it.name },
                                            thumbnailUrl = item.imageUrl,
                                            artists = item.artists,
                                        )
                                        is SpotifyHomeFeedItem.Playlist -> SpotifyRecentItem.Playlist(
                                            id = item.id,
                                            title = item.name,
                                            subtitle = item.ownerName.orEmpty(),
                                            thumbnailUrl = item.imageUrl,
                                            trackCount = item.totalCount,
                                        )
                                        is SpotifyHomeFeedItem.Artist -> null
                                    }
                                }.take(MAX_RECENT_ITEMS)
                            } else if (!isRecent) {
                                val converted = convertHomeSection(raw)
                                if (converted != null) {
                                    sections.add(converted)
                                    convertedHomeSections++
                                }
                            }
                        }
                        Timber.tag(SYNC_TAG).d(
                            "home_feed_ok feedSections=%d recentItems=%d converted=%d totalSections=%d",
                            feed.sections.size,
                            recentItems.size,
                            convertedHomeSections,
                            sections.size,
                        )
                    }
                    .onFailure { err ->
                        Timber.tag(SYNC_TAG).e(err, "home_feed_failed error=%s message=%s", err::class.simpleName, err.message)
                        sections.addAll(previousHomeSections)
                    }

                val finalRecentItems = if (homeSucceeded) recentItems else fallbackRecentItems

                val localRecentTracks =
                    try {
                        val events = database.events().first()
                        mapLocalRecentEvents(events) { ids -> database.getSpotifyMatchesByYouTubeIds(ids) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(SYNC_TAG).w(e, "recent_local_failed error=%s message=%s", e::class.simpleName, e.message)
                        emptyList()
                    }

                var recentlyPlayedSucceeded = false
                val remoteRecentTracks =
                    recentlyPlayedResult
                        .onFailure { err ->
                            Timber.tag(SYNC_TAG).e(err, "recently_played_failed error=%s message=%s", err::class.simpleName, err.message)
                        }
                        .getOrNull()
                        ?.let { response ->
                            recentlyPlayedSucceeded = true
                            response.items.map { item ->
                                TimedSpotifyTrack(
                                    track = item.track,
                                    timestampMs = parsePlayedAtMillis(item.playedAt),
                                )
                            }
                        }.orEmpty()

                if (recentlyPlayedSucceeded) {
                    val mergedRecentTracks = mergeRecentTracks(localRecentTracks, remoteRecentTracks, RECENT_TRACKS_LIMIT)
                    if (mergedRecentTracks.isNotEmpty()) {
                        sections.add(
                            SpotifyHomeSection(
                                title = TITLE_RECENTLY_PLAYED,
                                type = SectionType.TRACKS,
                                tracks = mergedRecentTracks,
                            ),
                        )
                    }
                } else {
                    val fallbackMerged = mergeRecentTracks(localRecentTracks, emptyList(), RECENT_TRACKS_LIMIT)
                    if (fallbackMerged.isNotEmpty()) {
                        sections.add(
                            SpotifyHomeSection(
                                title = TITLE_RECENTLY_PLAYED,
                                type = SectionType.TRACKS,
                                tracks = fallbackMerged,
                            ),
                        )
                    } else {
                        previousRecentlyPlayed?.let { sections.add(it) }
                    }
                }

                if (homeSucceeded) {
                    profileCache.persistToDataStore(
                        recentItems = finalRecentItems,
                        topTracks = topTracks,
                        frequentArtists = frequentArtists,
                        overwriteEmpty = true,
                    )
                }

                if (sections.isEmpty() && finalRecentItems.isEmpty() && frequentArtists.isEmpty()) {
                    _screenState.update { SpotifyHomeScreenState.Empty }
                } else {
                    _screenState.update {
                        SpotifyHomeScreenState.Success(
                            sections = sections,
                            recentItems = finalRecentItems,
                            frequentArtists = frequentArtists,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(SYNC_TAG).w(e, "home_load_failed error=%s message=%s", e::class.simpleName, e.message)
                if (e is Spotify.SpotifyException && e.statusCode == 401) {
                    _screenState.update { SpotifyHomeScreenState.Error(R.string.spotify_not_connected, notAuthenticated = true) }
                } else if (_screenState.value !is SpotifyHomeScreenState.Success) {
                    _screenState.update { SpotifyHomeScreenState.Error(R.string.error_unknown) }
                }
            } finally {
                if (loadJob === currentJob) {
                    _isRefreshing.value = false
                }
            }
        }
    }

    private fun parsePlayedAtMillis(playedAt: String?): Long {
        val raw = playedAt?.trim()?.takeIf { it.isNotEmpty() } ?: return 0L
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            .getOrElse { 0L }
    }

    private companion object {
        const val SYNC_TAG = "SpotifySync"
        const val MAX_RECENT_ITEMS = 8
        const val RECENT_TRACKS_LIMIT = 20
        const val HOME_CACHE_TTL_MS = 15L * 60L * 1000L
        const val TITLE_TOP_TRACKS = "spotify_top_tracks"
        const val TITLE_NEW_RELEASES = "spotify_new_releases"
        const val TITLE_RECENTLY_PLAYED = "spotify_recently_played"
    }
}
