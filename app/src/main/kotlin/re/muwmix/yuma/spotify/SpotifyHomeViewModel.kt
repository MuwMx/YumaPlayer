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
import kotlinx.coroutines.coroutineScope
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
import re.muwmix.yuma.db.entities.EventWithSong
import re.muwmix.yuma.db.entities.SpotifyMatchEntity
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.models.SpotifyRecentItem
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyHomeFeedItem
import re.muwmix.yuma.spotify.models.SpotifyImage
import re.muwmix.yuma.spotify.models.SpotifySimpleAlbum
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import timber.log.Timber
import java.time.Instant
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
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
    private var cachedDynamicSections: List<SpotifyHomeSection> = emptyList()
    private var dynamicMixCachedAtMs: Long = 0L
    private var lastCompletedCount: Int = 0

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
                            section.title == TITLE_QUICK_PICKS ||
                            section.title in DYNAMIC_SECTION_TITLES
                    }
                val previousQuickPicks = previousSections.firstOrNull { it.title == TITLE_QUICK_PICKS }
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

                val topTrackSections = mutableListOf<SpotifyHomeSection>()
                if (topTracks.isNotEmpty()) {
                    topTrackSections.add(
                        SpotifyHomeSection(
                            title = TITLE_TOP_TRACKS,
                            type = SectionType.TRACKS,
                            tracks = topTracks,
                        ),
                    )
                }

                val newReleaseSections = mutableListOf<SpotifyHomeSection>()
                newReleasesResult
                    .onSuccess { newReleases ->
                        val albums = newReleases.albums?.items.orEmpty()
                        if (albums.isNotEmpty()) {
                            newReleaseSections.add(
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
                        previousNewReleases?.let { newReleaseSections.add(it) }
                    }

                var recentItems = emptyList<SpotifyRecentItem>()
                var homeSucceeded = false
                var convertedHomeSections = 0
                val homeSections = mutableListOf<SpotifyHomeSection>()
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
                                    homeSections.add(converted)
                                    convertedHomeSections++
                                }
                            }
                        }
                        Timber.tag(SYNC_TAG).d(
                            "home_feed_ok feedSections=%d recentItems=%d converted=%d totalSections=%d",
                            feed.sections.size,
                            recentItems.size,
                            convertedHomeSections,
                            homeSections.size,
                        )
                    }
                    .onFailure { err ->
                        Timber.tag(SYNC_TAG).e(err, "home_feed_failed error=%s message=%s", err::class.simpleName, err.message)
                        homeSections.addAll(previousHomeSections)
                    }

                val finalRecentItems = if (homeSucceeded) recentItems else fallbackRecentItems

                var localMatches: List<SpotifyMatchEntity> = emptyList()
                var localListenRecords: List<LocalListenRecord> = emptyList()
                val localRecentTracks =
                    try {
                        val events = database.events().first()
                        localMatches = database.getSpotifyMatchesByYouTubeIds(events.map { it.event.songId }.distinct())
                        val matchesByYouTubeId = localMatches.associateBy { it.youtubeId }
                        localListenRecords = buildLocalListenRecords(events, matchesByYouTubeId)
                        mapLocalRecentEvents(events) { localMatches }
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

                val recentSections = mutableListOf<SpotifyHomeSection>()
                val mergedRecentTracks =
                    if (recentlyPlayedSucceeded) {
                        mergeRecentTracks(localRecentTracks, remoteRecentTracks, RECENT_TRACKS_LIMIT)
                    } else {
                        mergeRecentTracks(localRecentTracks, emptyList(), RECENT_TRACKS_LIMIT)
                    }
                val quickPickTracks =
                    enrichQuickPicksWithYouTube(
                        baseTracks = mergedRecentTracks,
                        limit = RECENT_TRACKS_LIMIT,
                    )
                if (quickPickTracks.isNotEmpty()) {
                    recentSections.add(
                        SpotifyHomeSection(
                            title = TITLE_QUICK_PICKS,
                            type = SectionType.TRACKS,
                            tracks = quickPickTracks,
                        ),
                    )
                } else if (!recentlyPlayedSucceeded) {
                    previousQuickPicks?.let { recentSections.add(it) }
                }

                val dynamicSections =
                    loadDynamicSections(
                        force = force,
                        nowMs = nowMs,
                        sections = recentSections + topTrackSections,
                        records = localListenRecords,
                        matches = localMatches,
                    )
                val sections = mutableListOf<SpotifyHomeSection>()
                sections.addAll(recentSections)
                sections.addAll(newReleaseSections)
                sections.addAll(dynamicSections)
                sections.addAll(topTrackSections)
                sections.addAll(homeSections)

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

    private suspend fun loadDynamicSections(
        force: Boolean,
        nowMs: Long,
        sections: List<SpotifyHomeSection>,
        records: List<LocalListenRecord>,
        matches: List<SpotifyMatchEntity>,
    ): List<SpotifyHomeSection> {
        val completedCount = records.count { isCompletedListen(it.playTimeMs, it.durationSec) }
        val completedCountSinceCache = (completedCount - lastCompletedCount).coerceAtLeast(0)
        if (!force && !shouldRefreshInspiredMix(dynamicMixCachedAtMs, nowMs, completedCountSinceCache)) {
            return cachedDynamicSections
        }

        val seeds =
            try {
                val matchIds = matches.map { it.spotifyId.trim() }.toSet()
                val likedIds =
                    database.likedSpotifyTrackKeys().first()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && (it.length == SPOTIFY_TRACK_ID_LENGTH || it in matchIds) }
                        .distinct()
                selectRecommendationSeeds(
                    records = records,
                    likedSpotifyIds = likedIds,
                    nowMs = nowMs,
                    currentHour = LocalTime.now().hour,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(SYNC_TAG).w(e, "inspired_mix_seed_failed error=%s message=%s", e::class.simpleName, e.message)
                return cachedDynamicSections
            }

        val primarySeedIds =
            seeds.freshSeedIds
                .ifEmpty { listOfNotNull(seeds.weeklyTopSeedId ?: seeds.forgottenSeedId) }
                .distinct()
        val primarySeedId = primarySeedIds.firstOrNull()
        if (primarySeedId == null) {
            return cachedDynamicSections
        }
        val timeSeedId = seeds.timeOfDaySeedId?.takeIf { it !in primarySeedIds }

        val (primaryResult, timeResult) =
            coroutineScope {
                val primaryDeferred = async { Spotify.recommendations(seedTrackIds = primarySeedIds) }
                val timeDeferred = timeSeedId?.let { seedId -> async { Spotify.recommendations(seedTrackIds = listOf(seedId)) } }
                primaryDeferred.await() to timeDeferred?.await()
            }

        val primaryTracksRaw = primaryResult.getOrNull()?.tracks
        val timeTracksRaw = timeResult?.getOrNull()?.tracks
        val dynamicLoadSucceeded =
            primaryTracksRaw != null && (timeSeedId == null || timeTracksRaw != null)
        if (!dynamicLoadSucceeded) {
            primaryResult.exceptionOrNull()?.let { err ->
                Timber.tag(SYNC_TAG).w(err, "inspired_mix_failed error=%s message=%s", err::class.simpleName, err.message)
            }
            timeResult?.exceptionOrNull()?.let { err ->
                Timber.tag(SYNC_TAG).w(err, "time_mix_failed error=%s message=%s", err::class.simpleName, err.message)
            }
            return cachedDynamicSections
        }

        val upperTrackSections = sections.filter { it.type == SectionType.TRACKS }.flatMap { it.tracks }
        val excludedIds = upperTrackSections.map { it.id.trim() }.filter { it.isNotEmpty() }.toSet()
        val excludedKeys = upperTrackSections.mapNotNull { normalizedTrackKey(it) }.toSet()

        val primaryTracks =
            deduplicateRecommendationTracks(
                candidates = primaryTracksRaw.orEmpty(),
                excludedIds = excludedIds,
                excludedNormalizedKeys = excludedKeys,
                limit = RECOMMENDATION_LIMIT,
            )
        val primaryIds = primaryTracks.map { it.id.trim() }.filter { it.isNotEmpty() }.toSet()
        val primaryKeys = primaryTracks.mapNotNull { normalizedTrackKey(it) }.toSet()
        val timeTracks =
            deduplicateRecommendationTracks(
                candidates = timeTracksRaw.orEmpty(),
                excludedIds = excludedIds + primaryIds,
                excludedNormalizedKeys = excludedKeys + primaryKeys,
                limit = RECOMMENDATION_LIMIT,
            )

        val newSections = buildList {
            if (primaryTracks.isNotEmpty()) {
                add(
                    SpotifyHomeSection(
                        title = TITLE_DYNAMIC_MIX,
                        type = SectionType.TRACK_CARDS,
                        tracks = primaryTracks,
                    ),
                )
            }
            if (timeTracks.isNotEmpty()) {
                add(
                    SpotifyHomeSection(
                        title = timeOfDaySectionTitle(seeds.timeOfDayBucket),
                        type = SectionType.TRACK_CARDS,
                        tracks = timeTracks,
                    ),
                )
            }
        }

        cachedDynamicSections = newSections
        dynamicMixCachedAtMs = nowMs
        lastCompletedCount = completedCount
        return newSections
    }

    private suspend fun enrichQuickPicksWithYouTube(
        baseTracks: List<SpotifyTrack>,
        limit: Int,
    ): List<SpotifyTrack> {
        if (limit <= 0) return emptyList()
        val ytQuickPicks =
            try {
                val songs =
                    database
                        .quickPicks()
                        .first()
                        .filter { song -> song.artists.none { it.blockedAt != null } }
                        .distinctBy { it.id }
                if (songs.isEmpty()) {
                    emptyList()
                } else {
                    val matchesByYouTubeId =
                        database
                            .getSpotifyMatchesByYouTubeIds(songs.map { it.id })
                            .associateBy { it.youtubeId }
                    songs
                        .mapNotNull { song ->
                            val match = matchesByYouTubeId[song.id] ?: return@mapNotNull null
                            if (match.spotifyId.isBlank()) return@mapNotNull null
                            val artistNames =
                                song.artists
                                    .map { it.name }
                                    .filter { it.isNotBlank() }
                                    .ifEmpty { listOfNotNull(match.artist.takeIf { it.isNotBlank() }) }
                            val thumbUrl =
                                song.thumbnailUrl?.takeIf { it.isNotBlank() }
                                    ?: song.album?.thumbnailUrl?.takeIf { it.isNotBlank() }
                            val images = thumbUrl?.let { listOf(SpotifyImage(url = it)) }.orEmpty()
                            val album =
                                if (song.album != null || images.isNotEmpty()) {
                                    SpotifySimpleAlbum(
                                        id = song.album?.id.orEmpty(),
                                        name = song.album?.title.orEmpty(),
                                        images = images,
                                    )
                                } else {
                                    null
                                }
                            SpotifyTrack(
                                id = match.spotifyId,
                                name = song.title.ifBlank { match.title },
                                artists = artistNames.map { SpotifySimpleArtist(name = it) },
                                album = album,
                                durationMs = (song.song.duration * 1000).coerceAtLeast(0),
                                explicit = song.song.explicit,
                            )
                        }
                        .shuffled()
                        .take(limit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(SYNC_TAG).w(e, "yt_quick_picks_fallback_failed error=%s message=%s", e::class.simpleName, e.message)
                emptyList()
            }

        if (ytQuickPicks.isEmpty()) return baseTracks.take(limit)
        if (baseTracks.isEmpty()) return ytQuickPicks.take(limit)

        val seenIds = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()
        val blended = mutableListOf<SpotifyTrack>()

        fun tryAdd(candidate: SpotifyTrack): Boolean {
            val id = candidate.id.trim()
            val key = normalizedTrackKey(candidate)
            if (id.isNotEmpty() && id in seenIds) return false
            if (key != null && key in seenKeys) return false
            if (id.isNotEmpty()) seenIds.add(id)
            if (key != null) seenKeys.add(key)
            blended.add(candidate)
            return true
        }

        var baseIndex = 0
        var ytIndex = 0
        while (blended.size < limit && (baseIndex < baseTracks.size || ytIndex < ytQuickPicks.size)) {
            while (baseIndex < baseTracks.size && blended.size < limit) {
                if (tryAdd(baseTracks[baseIndex++])) break
            }
            while (ytIndex < ytQuickPicks.size && blended.size < limit) {
                if (tryAdd(ytQuickPicks[ytIndex++])) break
            }
        }
        return blended
    }

    private fun buildLocalListenRecords(
        events: List<EventWithSong>,
        matchesByYouTubeId: Map<String, SpotifyMatchEntity>,
    ): List<LocalListenRecord> =
        events.mapNotNull { entry ->
            val spotifyId = matchesByYouTubeId[entry.event.songId]?.spotifyId?.trim().orEmpty()
            if (spotifyId.isEmpty()) return@mapNotNull null
            LocalListenRecord(
                songId = entry.event.songId,
                spotifyTrackId = spotifyId,
                timestampMs = entry.event.timestamp.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                playTimeMs = entry.event.playTime,
                durationSec = entry.song.song.duration,
                hourOfDay = entry.event.timestamp.hour,
            )
        }

    private fun normalizedTrackKey(track: SpotifyTrack): String? {
        val title = normalizeKeyPart(track.name)
        val artist = normalizeKeyPart(track.artists.firstOrNull()?.name.orEmpty())
        if (title.isBlank() || artist.isBlank()) return null
        return "$title|$artist"
    }

    private fun timeOfDaySectionTitle(bucket: TimeOfDayBucket): String =
        when (bucket) {
            TimeOfDayBucket.MORNING -> TITLE_TIME_MORNING
            TimeOfDayBucket.DAY -> TITLE_TIME_DAY
            TimeOfDayBucket.EVENING -> TITLE_TIME_EVENING
            TimeOfDayBucket.NIGHT -> TITLE_TIME_NIGHT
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
        const val TITLE_QUICK_PICKS = "spotify_quick_picks"
        const val TITLE_DYNAMIC_MIX = "spotify_dynamic_mix"
        const val TITLE_TIME_MORNING = "spotify_time_morning"
        const val TITLE_TIME_DAY = "spotify_time_day"
        const val TITLE_TIME_EVENING = "spotify_time_evening"
        const val TITLE_TIME_NIGHT = "spotify_time_night"
        val DYNAMIC_SECTION_TITLES =
            setOf(
                TITLE_DYNAMIC_MIX,
                TITLE_TIME_MORNING,
                TITLE_TIME_DAY,
                TITLE_TIME_EVENING,
                TITLE_TIME_NIGHT,
            )
        const val SPOTIFY_TRACK_ID_LENGTH = 22
        const val RECOMMENDATION_LIMIT = 20
    }
}
