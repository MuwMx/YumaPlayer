/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.spotify

import androidx.media3.common.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SpotifyMatchEntity
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import re.muwmix.yuma.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.spotify.mapping.SpotifyEntityMapper
import re.muwmix.yuma.spotify.mapping.SpotifyQueryBuilder
import re.muwmix.yuma.spotify.matching.SpotifySearchScorer
import re.muwmix.yuma.spotify.matching.TrackMatcher
import re.muwmix.yuma.spotify.matching.TrackQuery
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.utils.LikeSourceResolver
import timber.log.Timber
import java.io.IOException
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

object SpotifyPlaybackResolver {
    private const val CACHE_MAX_SIZE = 512

    private const val EXPLICIT_PREFERENCE_SINCE_MS = 1_793_232_000_000L
    private const val SONG_LOOKUP_CHUNK = 500
    private const val YIELD_MS = 100L
    private const val BACKGROUND_YIELD_MS = 250L

    private const val BACKGROUND_SPACING_MS = 2_500L

    private val matcher = TrackMatcher()
    private val scorer = SpotifySearchScorer(matcher)

    private val searchSemaphore = Semaphore(4)
    private val upcomingSemaphore = Semaphore(2)
    private val backgroundSemaphore = Semaphore(1)
    private val playingSearches = AtomicInteger(0)
    private val upcomingSearches = AtomicInteger(0)

    private val mutex = Mutex()
    private val cache =
        object : LinkedHashMap<String, MediaMetadata>(CACHE_MAX_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaMetadata>?): Boolean = size > CACHE_MAX_SIZE
        }

    @Volatile
    private var databaseRef: MusicDatabase? = null

    fun attachDatabase(database: MusicDatabase) {
        databaseRef = database
    }

    fun database(): MusicDatabase? = databaseRef

    suspend fun resolveStoredPlaceholders(items: List<MediaMetadata>): Map<String, MediaMetadata> =
        withContext(Dispatchers.IO) {
            val db = databaseRef ?: return@withContext emptyMap()
            val bySpotifyId =
                items
                    .filter { SpotifyPlaceholders.isPlaceholder(it.id) }
                    .associateBy { LikeSourceResolver.extractCleanSpotifyId(it.id).orEmpty() }
            if (bySpotifyId.isEmpty()) return@withContext emptyMap()

            val matches = db.getSpotifyMatches(bySpotifyId.keys.toList())
            val songs =
                matches
                    .map { it.youtubeId }
                    .distinct()
                    .chunked(SONG_LOOKUP_CHUNK)
                    .flatMap { ids -> db.getSongsByIds(ids) }
                    .associateBy { it.id }

            buildMap {
                matches.forEach { match ->
                    val source = bySpotifyId[match.spotifyId] ?: return@forEach
                    val song = songs[match.youtubeId]
                    if (!match.isManualOverride &&
                        !isStoredMatchPlausible(
                            title = source.title,
                            artists = source.artists.map { it.name },
                            durationSec = source.duration.toLong(),
                            explicit = source.explicit,
                            match = match,
                            song = song,
                        )
                    ) {
                        Timber.tag("SpotifyMatching").w("Ignoring stored match '%s' -> '%s'", source.title, song?.song?.title ?: match.title)
                        return@forEach
                    }
                    if (needsExplicitRecheck(match, source.explicit)) return@forEach
                    val matched = song?.toMediaMetadata()
                    val resolvedArtists =
                        matched?.artists?.takeIf { it.any { a -> SpotifyPageTargets.isYouTubeArtistId(a.id) } }
                            ?: matched?.artists?.takeIf { it.isNotEmpty() }
                            ?: source.artists
                    val resolvedAlbum =
                        matched?.album?.takeIf { SpotifyPageTargets.isYouTubeAlbumId(it.id) }
                            ?: source.album
                            ?: matched?.album
                    put(
                        source.id,
                        (matched ?: source.copy(id = match.youtubeId)).copy(
                            title = song?.song?.title ?: source.title,
                            artists = resolvedArtists,
                            thumbnailUrl = source.thumbnailUrl ?: song?.song?.thumbnailUrl,
                            duration = if (source.duration > 0) source.duration else song?.song?.duration ?: -1,
                            album = resolvedAlbum,
                            spotifyTrackId = match.spotifyId,
                        ),
                    )
                }
            }
        }

    private fun needsExplicitRecheck(
        match: SpotifyMatchEntity,
        explicit: Boolean,
    ): Boolean = explicit && !match.isManualOverride && match.cachedAt < EXPLICIT_PREFERENCE_SINCE_MS

    private fun isStoredMatchPlausible(
        title: String,
        artists: List<String>,
        durationSec: Long?,
        explicit: Boolean,
        match: SpotifyMatchEntity,
        song: Song?,
    ): Boolean =
        scorer.isPlausibleMatch(
            trackTitle = title,
            trackArtists = artists,
            trackDurationSec = durationSec,
            candidateTitle = song?.song?.title ?: match.title,
            candidateArtists = song?.artists?.map { it.name } ?: listOf(match.artist).filter { it.isNotBlank() },
            candidateDurationSec = song?.song?.duration?.toLong(),
            trackExplicit = explicit,
            candidateExplicit = song?.song?.explicit,
        )

    suspend fun resolveToMediaItem(
        track: SpotifyTrack,
        database: MusicDatabase? = null,
    ): MediaItem? = resolveToMetadata(track, database)?.toMediaItem()

    suspend fun resolveToMetadata(
        track: SpotifyTrack,
        database: MusicDatabase? = null,
        priority: MatchPriority = MatchPriority.PLAYING,
        throwOnSearchFailure: Boolean = false,
    ): MediaMetadata? =
        withContext(Dispatchers.IO) {
            val db = database ?: databaseRef
            if (database != null && databaseRef == null) {
                databaseRef = database
            }

            val rawSpotifyId = LikeSourceResolver.extractCleanSpotifyId(track.id).orEmpty()

            mutex.withLock {
                (cache[rawSpotifyId] ?: cache[track.id])?.let { cached ->
                    Timber.tag("SpotifyMatching").d("CACHE HIT: '${track.name}' -> YT ${cached.id}")
                    return@withContext cached
                }
            }

            var storedFallback: MediaMetadata? = null
            var storedMatch: SpotifyMatchEntity? = null
            if (db != null) {
                val match =
                    if (rawSpotifyId.isNotBlank()) {
                        db.getSpotifyMatch(rawSpotifyId) ?: db.getSpotifyMatch(track.id)
                    } else {
                        db.getSpotifyMatch(track.id)
                    }
                val dbSong = match?.let { db.getSongByIdBlocking(it.youtubeId) }
                val implausible =
                    match != null &&
                        !match.isManualOverride &&
                        !isStoredMatchPlausible(
                            title = track.name,
                            artists = track.artists.map { it.name },
                            durationSec = track.durationMs / 1000L,
                            explicit = track.explicit,
                            match = match,
                            song = dbSong,
                        )
                if (implausible) {
                    Timber.tag("SpotifyMatching").w(
                        "Ignoring stored match '${track.name}' -> '${dbSong?.song?.title ?: match?.title}': does not look like the same song",
                    )
                }
                if (match != null && !implausible) {
                    val metadata =
                        if (dbSong != null) {
                            val dbMetadata = dbSong.toMediaMetadata()
                            val dbAlbum = dbMetadata.album?.takeIf { SpotifyPageTargets.isYouTubeAlbumId(it.id) }
                            val dbArtists =
                                dbMetadata.artists.takeIf { it.any { a -> SpotifyPageTargets.isYouTubeArtistId(a.id) } }
                                    ?: dbMetadata.artists.takeIf { it.isNotEmpty() }
                            dbMetadata.copy(
                                thumbnailUrl = SpotifyEntityMapper.getTrackThumbnail(track) ?: dbSong.song.thumbnailUrl,
                                duration = if (track.durationMs > 0) track.durationMs / 1000 else dbSong.song.duration,
                                artists = dbArtists ?: track.artists.map { MediaMetadata.Artist(id = it.id, name = it.name) },
                                album =
                                    dbAlbum
                                        ?: track.album?.let { MediaMetadata.Album(id = it.id, title = it.name) }
                                        ?: dbMetadata.album,
                                explicit = track.explicit || dbSong.song.explicit,
                                spotifyTrackId = track.id.takeIf(String::isNotBlank),
                                isrc = track.externalIds?.isrc?.takeIf { it.isNotBlank() } ?: match.isrc ?: dbSong.song.isrc,
                            )
                        } else {
                            MediaMetadata(
                                id = match.youtubeId,
                                title = track.name,
                                artists = track.artists.map { MediaMetadata.Artist(id = it.id, name = it.name) },
                                duration = if (track.durationMs > 0) track.durationMs / 1000 else -1,
                                thumbnailUrl = SpotifyEntityMapper.getTrackThumbnail(track),
                                album = track.album?.let { MediaMetadata.Album(id = it.id, title = it.name) },
                                explicit = track.explicit,
                                spotifyTrackId = track.id.takeIf(String::isNotBlank),
                                isrc = track.externalIds?.isrc?.takeIf { it.isNotBlank() } ?: match.isrc,
                            )
                        }

                    if (needsExplicitRecheck(match, track.explicit)) {
                        Timber.tag("SpotifyMatching").d("RECHECK '${track.name}': stored before explicit releases were preferred")
                        storedFallback = metadata
                        storedMatch = match
                    } else {
                        mutex.withLock {
                            cache[track.id] = metadata
                            if (rawSpotifyId.isNotBlank()) {
                                cache[rawSpotifyId] = metadata
                            }
                        }
                        Timber.tag("SpotifyMatching").d("DB MATCH HIT: '${track.name}' -> YT ${metadata.id}")
                        return@withContext metadata
                    }
                }
            }

            val artistsList = track.artists.map { collapseSpacedLetters(it.name) }.filter { it.isNotBlank() }
            val queryArtist = artistsList.joinToString(", ")
            Timber.tag("SpotifyMatching").d(
                "INPUT: title='${track.name}', artists=[$queryArtist], dur=${track.durationMs}ms, " +
                "isrc=${track.externalIds?.isrc}, explicit=${track.explicit}",
            )

            val query =
                SpotifyQueryBuilder.buildSearchQuery(
                    track.copy(artists = track.artists.map { it.copy(name = collapseSpacedLetters(it.name)) }),
                )
            Timber.tag("SpotifyMatching").d("QUERY: '$query'")

            val trackQuery =
                TrackQuery(
                    artist = queryArtist,
                    title = track.name,
                    album = track.album?.name,
                    isrc = track.externalIds?.isrc,
                    durationMs = track.durationMs.toLong(),
                    explicit = track.explicit,
                )

            val rawTitle = track.name.trim()
            val artistAndTitle = "${artistsList.joinToString(" ")} $rawTitle".trim()
            val attempts =
                buildList {
                    add(query to SearchMode.SONGS)
                    if (rawTitle.isNotBlank()) {
                        add(artistAndTitle to SearchMode.SUMMARY)
                        add(rawTitle to SearchMode.SONGS)
                    }
                }.distinct()

            val failedSearches = AtomicInteger()
            val lastFailure = AtomicReference<Throwable?>()
            val totalCandidates = AtomicInteger()
            val lastDecision = AtomicReference<SpotifySearchScorer.CandidateDecision<SongItem>?>()
            val rejectedDiagnostics = Collections.synchronizedList(mutableListOf<SpotifySearchScorer.CandidateRejectInfo>())
            val albumCandidates = Collections.synchronizedList(mutableListOf<AlbumItem>())

            fun decide(candidates: List<SongItem>): SpotifySearchScorer.CandidateDecision<SongItem>? {
                if (candidates.isEmpty()) return null
                val strict =
                    scorer.pickGeneric(
                        track = trackQuery,
                        candidates = candidates.filter { (it.duration ?: 0) > 0 },
                        titleOf = { it.title },
                        artistsOf = { it.artists.map { a -> a.name } },
                        durationMsOf = { (it.duration ?: 0) * 1000L },
                        explicitOf = { it.explicit },
                        idOf = { it.id },
                        onCandidateRejected = { rejectedDiagnostics.add(it) },
                    )
                if (strict.accepted != null) return strict

                return scorer.pickByTokenOverlap(
                    track = trackQuery,
                    candidates = candidates,
                    explicitOf = { it.explicit },
                    titleOf = { it.title },
                    artistsOf = { it.artists.map { a -> a.name } },
                    durationMsOf = { (it.duration ?: 0) * 1000L },
                    idOf = { it.id },
                    onCandidateRejected = { rejectedDiagnostics.add(it) },
                ) ?: strict
            }

            suspend fun executeSearch(
                searchText: String,
                mode: SearchMode,
                useAccountContext: Boolean,
            ) = when (mode) {
                SearchMode.SONGS ->
                    YouTube
                        .search(
                            query = searchText,
                            filter = YouTube.SearchFilter.FILTER_SONG,
                            useAccountContext = useAccountContext,
                        )
                        .map { it.items }
                SearchMode.SUMMARY ->
                    YouTube
                        .searchSummary(query = searchText, useAccountContext = useAccountContext)
                        .map { page -> page.summaries.flatMap { it.items } }
            }

            suspend fun search(
                searchText: String,
                mode: SearchMode,
                attemptIndex: Int = 0,
            ): SpotifySearchScorer.CandidateDecision<SongItem>? {
                Timber.tag("SpotifyMatching").d(
                    "ATTEMPT %d/%d [%s]: query='%s'",
                    attemptIndex,
                    attempts.size,
                    mode,
                    searchText,
                )
                var results = executeSearch(searchText, mode, useAccountContext = true)
                if (results.isFailure) {
                    Timber.tag("SpotifyMatching").d(
                        "RETRY [%s] useAccountContext=false: query='%s', err=%s",
                        mode,
                        searchText,
                        results.exceptionOrNull()?.message,
                    )
                    val fallbackResults = executeSearch(searchText, mode, useAccountContext = false)
                    if (fallbackResults.isSuccess) {
                        results = fallbackResults
                    } else {
                        val error = fallbackResults.exceptionOrNull() ?: results.exceptionOrNull()
                        lastFailure.set(error)
                        failedSearches.incrementAndGet()
                    }
                }
                val rawItems = results.getOrNull().orEmpty()
                if (mode == SearchMode.SUMMARY) {
                    val summaryAlbums = rawItems.filterIsInstance<AlbumItem>().distinctBy { it.browseId }
                    if (summaryAlbums.isNotEmpty()) {
                        synchronized(albumCandidates) {
                            val existingIds = albumCandidates.mapTo(mutableSetOf()) { it.browseId }
                            summaryAlbums.filterTo(albumCandidates) { it.browseId !in existingIds }
                        }
                    }
                }
                val songItemsRaw = rawItems.filterIsInstance<SongItem>()
                val nonSongItemsDropped = rawItems.size - songItemsRaw.size
                val albumsDropped = rawItems.count { it is AlbumItem }
                val playlistsDropped = rawItems.count { it is PlaylistItem }
                val artistsDropped = rawItems.count { it is ArtistItem }
                val videoSongItems = songItemsRaw.count { song ->
                    val musicVideoType =
                        song.endpoint
                            ?.watchEndpointMusicSupportedConfigs
                            ?.watchEndpointMusicConfig
                            ?.musicVideoType
                    musicVideoType == MUSIC_VIDEO_TYPE_OMV || musicVideoType == MUSIC_VIDEO_TYPE_UGC
                }
                val candidates = songItemsRaw.distinctBy { it.id }
                Timber.tag("SpotifyMatching").d(
                    "RESULTS [%s]: raw=%d, nonSongItemsDropped=%d (albums=%d playlists=%d artists=%d), videoSongItems=%d, songItems=%d, distinctSongItems=%d",
                    mode,
                    rawItems.size,
                    nonSongItemsDropped,
                    albumsDropped,
                    playlistsDropped,
                    artistsDropped,
                    videoSongItems,
                    songItemsRaw.size,
                    candidates.size,
                )
                totalCandidates.addAndGet(candidates.size)
                return decide(candidates)?.also { lastDecision.set(it) }
            }

            suspend fun searchOneByOne() =
                attempts.withIndex().firstNotNullOfOrNull { (idx, attempt) ->
                    search(attempt.first, attempt.second, idx + 1)?.takeIf { it.accepted != null }
                }

            suspend fun searchAllAtOnce() =
                coroutineScope {
                    val searches =
                        attempts.mapIndexed { idx, (searchText, mode) ->
                            async { search(searchText, mode, idx + 1) }
                        }
                    try {
                        searches.firstNotNullOfOrNull { it.await()?.takeIf { decision -> decision.accepted != null } }
                    } finally {
                        searches.forEach { it.cancel() }
                    }
                }

            val searchDecision =
                when (priority) {
                    MatchPriority.PLAYING -> {
                        playingSearches.incrementAndGet()
                        try {
                            searchSemaphore.withPermit { searchOneByOne() }
                        } finally {
                            playingSearches.decrementAndGet()
                        }
                    }
                    MatchPriority.UPCOMING ->
                        upcomingSemaphore.withPermit {
                            while (playingSearches.get() > 0) delay(YIELD_MS)
                            upcomingSearches.incrementAndGet()
                            try {
                                searchOneByOne()
                            } finally {
                                upcomingSearches.decrementAndGet()
                            }
                        }
                    MatchPriority.BACKGROUND ->
                        backgroundSemaphore.withPermit {
                            while (playingSearches.get() > 0 || upcomingSearches.get() > 0) delay(BACKGROUND_YIELD_MS)
                            searchOneByOne().also { delay(BACKGROUND_SPACING_MS) }
                        }
                }

            val decision =
                searchDecision?.takeIf { it.accepted != null }
                    ?: run {
                        val fallbackAlbums = synchronized(albumCandidates) { albumCandidates.toList() }
                        if (fallbackAlbums.isEmpty()) {
                            searchDecision
                        } else {
                            resolveFromAlbumCandidates(
                                albumCandidates = fallbackAlbums,
                                trackTitle = track.name,
                                trackArtists = artistsList,
                                trackAlbum = track.album?.name,
                                decide = ::decide,
                                fetchAlbumSongs = { browseId ->
                                    YouTube.album(browseId).map { it.songs }
                                },
                            ) ?: searchDecision
                        }
                    }

            val (best, score) =
                decision?.accepted?.let { it to decision.score } ?: run {
                    storedFallback?.let { fallback ->
                        storedMatch?.let { db?.insert(it.copy(cachedAt = System.currentTimeMillis())) }
                        mutex.withLock {
                            cache[track.id] = fallback
                            if (rawSpotifyId.isNotBlank()) cache[rawSpotifyId] = fallback
                        }
                        return@withContext fallback
                    }
                    if (throwOnSearchFailure && failedSearches.get() > 0) {
                        throw IOException(
                            "YouTube search failed for '${track.name}' (${failedSearches.get()} requests)",
                            lastFailure.get(),
                        )
                    }
                    val candidateCount = totalCandidates.get()
                    val reason = lastDecision.get()?.reason ?: if (candidateCount == 0) "empty search results" else "no candidate was accepted"
                    val topRejected =
                        synchronized(rejectedDiagnostics) {
                            rejectedDiagnostics
                                .sortedWith(
                                    compareByDescending<SpotifySearchScorer.CandidateRejectInfo> { it.score ?: it.titleSim }
                                        .thenByDescending { it.titleSim },
                                )
                                .distinctBy { it.id }
                                .take(3)
                        }
                    val topRejectedText =
                        if (topRejected.isEmpty()) {
                            ""
                        } else {
                            topRejected.withIndex().joinToString(separator = "\n", prefix = "\n") { (idx, c) ->
                                val artists = c.artists.joinToString(", ")
                                val sim = "%.3f".format(Locale.US, c.titleSim)
                                val durDelta = c.durDeltaSec?.let { "${it}s" } ?: "n/a"
                                val scoreText = c.score?.let { "%.3f".format(Locale.US, it) } ?: "n/a"
                                "  #${idx + 1} [${c.pass}] id=${c.id} title='${c.title}' artists=[$artists] " +
                                    "dur=${c.durationSec}s reason=${c.reason} titleSim=$sim durDelta=$durDelta score=$scoreText"
                            }
                        }
                    Timber.tag("SpotifyMatching").w(
                        "REJECTED '${track.name}': reason='$reason', candidates=$candidateCount, " +
                            "failedSearches=${failedSearches.get()}, lastFailure=${lastFailure.get()?.message}$topRejectedText",
                    )
                    return@withContext null
                }
            Timber.tag("SpotifyMatching").i(
                "ACCEPTED '${track.name}' -> YT id=${best.id}, title='${best.title}', score=$score",
            )

            val bestMetadata = best.toMediaMetadata()
            val bestAlbum = bestMetadata.album?.takeIf { SpotifyPageTargets.isYouTubeAlbumId(it.id) }
            val bestArtists =
                bestMetadata.artists.takeIf { it.any { a -> SpotifyPageTargets.isYouTubeArtistId(a.id) } }
                    ?: bestMetadata.artists.takeIf { it.isNotEmpty() }
            val metadata =
                bestMetadata.copy(
                    artists = bestArtists ?: track.artists.map { MediaMetadata.Artist(id = it.id, name = it.name) },
                    thumbnailUrl = SpotifyEntityMapper.getTrackThumbnail(track) ?: best.thumbnail,
                    duration = if (track.durationMs > 0) track.durationMs / 1000 else best.duration ?: -1,
                    explicit = track.explicit || best.explicit,
                    album =
                        bestAlbum
                            ?: track.album?.let { MediaMetadata.Album(id = it.id, title = it.name) }
                            ?: bestMetadata.album,
                    spotifyTrackId = track.id.takeIf(String::isNotBlank),
                    isrc = track.externalIds?.isrc?.takeIf(String::isNotBlank) ?: bestMetadata.isrc,
                )

            Timber.tag("SpotifyMatching").d(
                "PLAYER OUTPUT: id=${metadata.id}, title='${metadata.title}', artists='${metadata.artists.joinToString { it.name }}', " +
                "dur=${metadata.duration}s, isrc=${metadata.isrc}, explicit=${metadata.explicit}",
            )

            mutex.withLock {
                cache[track.id] = metadata
                if (rawSpotifyId.isNotBlank()) {
                    cache[rawSpotifyId] = metadata
                }
            }

            val matchKey = if (rawSpotifyId.isNotBlank()) rawSpotifyId else track.id
            val existingMatch = db?.getSpotifyMatch(matchKey)
            if (existingMatch == null || !existingMatch.isManualOverride) {
                db?.insert(
                    SpotifyMatchEntity(
                        spotifyId = matchKey,
                        youtubeId = metadata.id,
                        title = track.name,
                        artist = track.artists.joinToString(" ") { it.name },
                        matchScore = score,
                        isrc = metadata.isrc,
                    ),
                )
            }

            metadata
        }
}

enum class MatchPriority {
    PLAYING,

    UPCOMING,

    BACKGROUND,
}

private enum class SearchMode { SONGS, SUMMARY }

private const val MAX_ALBUM_FALLBACK_CANDIDATES = 2
private val ALBUM_ARTIST_SEPARATOR = Regex("""[,;&/／・|]|\s+(?:feat\.?|ft\.?|and)\s+""", RegexOption.IGNORE_CASE)
private val ALBUM_VARIANT_CONFLICT_TOKENS = setOf("instrumental", "karaoke", "acoustic", "remix", "cover")
private val ALBUM_VARIANT_REGEXES =
    ALBUM_VARIANT_CONFLICT_TOKENS.associateWith { token ->
        Regex("""\b${Regex.escape(token)}\b""", RegexOption.IGNORE_CASE)
    }

internal data class AlbumFallbackEvaluation(
    val album: AlbumItem,
    val reason: String,
    val selected: Boolean,
    val rank: Int = 0,
)

private fun findConflictingAlbumVariant(
    albumTitle: String,
    expectedTexts: List<String>,
): String? =
    ALBUM_VARIANT_CONFLICT_TOKENS.firstOrNull { token ->
        val regex = ALBUM_VARIANT_REGEXES.getValue(token)
        regex.containsMatchIn(albumTitle) && expectedTexts.none { regex.containsMatchIn(it) }
    }

internal fun evaluateAlbumCandidates(
    albumCandidates: List<AlbumItem>,
    trackTitle: String,
    trackArtists: List<String>,
    trackAlbum: String?,
): List<AlbumFallbackEvaluation> {
    val distinctAlbums = albumCandidates.distinctBy { it.browseId }
    val expectedArtists =
        trackArtists
            .flatMap { it.split(ALBUM_ARTIST_SEPARATOR) }
            .map(SpotifyPageTargets::normalizeArtistName)
            .filter { it.length >= 2 }
            .distinct()
    val titleTargets =
        listOfNotNull(trackTitle, trackAlbum)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    val provisional =
        distinctAlbums.map { album ->
            val conflictingToken = findConflictingAlbumVariant(album.title, titleTargets)
            if (conflictingToken != null) {
                return@map AlbumFallbackEvaluation(album = album, reason = "variantConflict:$conflictingToken", selected = false)
            }
            if (expectedArtists.isEmpty()) {
                return@map AlbumFallbackEvaluation(album = album, reason = "artistMismatch", selected = false)
            }
            if (titleTargets.isEmpty()) {
                return@map AlbumFallbackEvaluation(album = album, reason = "titleMismatch", selected = false)
            }

            val albumArtists =
                album.artists
                    .orEmpty()
                    .flatMap { it.name.split(ALBUM_ARTIST_SEPARATOR) }
                    .map(SpotifyPageTargets::normalizeArtistName)
                    .filter { it.length >= 2 }
            val exactArtistMatch = albumArtists.any { it in expectedArtists }
            val partialArtistMatch =
                exactArtistMatch ||
                    albumArtists.any { cand ->
                        expectedArtists.any { exp ->
                            cand.contains(exp) || (cand.length >= 3 && exp.contains(cand))
                        }
                    }
            if (!partialArtistMatch) {
                return@map AlbumFallbackEvaluation(album = album, reason = "artistMismatch", selected = false)
            }

            val normAlbumTitle = SpotifyPageTargets.normalizeAlbumName(album.title)
            val cleanTitleMatch = titleTargets.any { SpotifyPageTargets.isCleanTitleMatch(album.title, it) }
            val substringTitleMatch =
                cleanTitleMatch ||
                    titleTargets.any { target ->
                        val normTarget = SpotifyPageTargets.normalizeAlbumName(target)
                        minOf(normAlbumTitle.length, normTarget.length) >= 3 &&
                            (normAlbumTitle.contains(normTarget) || normTarget.contains(normAlbumTitle))
                    }
            if (!substringTitleMatch) {
                return@map AlbumFallbackEvaluation(album = album, reason = "titleMismatch", selected = false)
            }

            val rank = (if (cleanTitleMatch) 2 else 0) + (if (exactArtistMatch) 1 else 0)
            AlbumFallbackEvaluation(album = album, reason = "pending", selected = false, rank = rank)
        }

    val selectedIds =
        provisional
            .filter { it.reason == "pending" }
            .sortedByDescending { it.rank }
            .take(MAX_ALBUM_FALLBACK_CANDIDATES)
            .mapTo(mutableSetOf()) { it.album.browseId }

    return provisional.map { eval ->
        if (eval.reason != "pending") {
            eval
        } else if (eval.album.browseId in selectedIds) {
            eval.copy(reason = "selected", selected = true)
        } else {
            eval.copy(reason = "overLimit", selected = false)
        }
    }
}

internal fun filterMatchingAlbumCandidates(
    albumCandidates: List<AlbumItem>,
    trackTitle: String,
    trackArtists: List<String>,
    trackAlbum: String?,
): List<AlbumItem> =
    evaluateAlbumCandidates(albumCandidates, trackTitle, trackArtists, trackAlbum)
        .filter { it.selected }
        .sortedByDescending { it.rank }
        .map { it.album }

internal suspend fun resolveFromAlbumCandidates(
    albumCandidates: List<AlbumItem>,
    trackTitle: String,
    trackArtists: List<String>,
    trackAlbum: String?,
    decide: (List<SongItem>) -> SpotifySearchScorer.CandidateDecision<SongItem>?,
    fetchAlbumSongs: suspend (String) -> Result<List<SongItem>>,
): SpotifySearchScorer.CandidateDecision<SongItem>? {
    val distinctAlbums = albumCandidates.distinctBy { it.browseId }
    val evaluations = evaluateAlbumCandidates(distinctAlbums, trackTitle, trackArtists, trackAlbum)
    evaluations.forEach { eval ->
        val artists = eval.album.artists.orEmpty().joinToString(", ") { it.name }
        Timber.tag("SpotifyMatching").d(
            "ALBUM FALLBACK CANDIDATE: browseId=%s title='%s' artists=[%s] decision=%s",
            eval.album.browseId,
            eval.album.title,
            artists,
            eval.reason,
        )
    }
    val matchingAlbums =
        evaluations
            .filter { it.selected }
            .sortedByDescending { it.rank }
            .map { it.album }
    if (matchingAlbums.isEmpty()) return null

    Timber.tag("SpotifyMatching").d(
        "ALBUM FALLBACK: checking %d/%d album candidate(s) for '%s'",
        matchingAlbums.size,
        distinctAlbums.size,
        trackTitle,
    )

    for (album in matchingAlbums) {
        val songs =
            try {
                val result = fetchAlbumSongs(album.browseId)
                if (result.isFailure) {
                    Timber.tag("SpotifyMatching").w(
                        result.exceptionOrNull(),
                        "ALBUM FALLBACK: failed to open browseId=%s title='%s'",
                        album.browseId,
                        album.title,
                    )
                    continue
                }
                result.getOrNull().orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("SpotifyMatching").w(
                    e,
                    "ALBUM FALLBACK: failed to open browseId=%s title='%s'",
                    album.browseId,
                    album.title,
                )
                continue
            }

        Timber.tag("SpotifyMatching").d(
            "ALBUM FALLBACK: opening browseId=%s title='%s' -> songs=%d",
            album.browseId,
            album.title,
            songs.size,
        )
        if (songs.isEmpty()) continue

        val candidateDecision = decide(songs)?.takeIf { it.accepted != null }
        if (candidateDecision != null) {
            val accepted = candidateDecision.accepted!!
            Timber.tag("SpotifyMatching").i(
                "ALBUM FALLBACK ACCEPTED: browseId=%s songId=%s title='%s'",
                album.browseId,
                accepted.id,
                accepted.title,
            )
            return candidateDecision
        } else {
            Timber.tag("SpotifyMatching").d("ALBUM FALLBACK: no match in %s", album.browseId)
        }
    }

    return null
}

private val SPACED_LETTERS = Regex("(?<![\\p{L}\\p{N}])(?:[\\p{L}\\p{N}] ){2,}[\\p{L}\\p{N}](?![\\p{L}\\p{N}])")

internal fun collapseSpacedLetters(name: String): String =
    SPACED_LETTERS.replace(name) { match -> match.value.replace(" ", "") }.trim()
