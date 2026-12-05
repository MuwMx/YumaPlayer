/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.spotify.transfer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.db.entities.PlaylistSongMap
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyAuth
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.spotify.mapping.SpotifyQueryBuilder
import moe.rukamori.archivetune.spotify.matching.SpotifySearchScorer
import moe.rukamori.archivetune.spotify.matching.TrackMatcher
import moe.rukamori.archivetune.spotify.matching.TrackQuery
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyTransferEngine
    @Inject
    constructor(
        private val spotifyLibraryRepository: SpotifyLibraryRepository,
        private val database: MusicDatabase,
    ) {
        private val matcher = TrackMatcher()
        private val scorer = SpotifySearchScorer(matcher)
        private val anonTokenMutex = Mutex()

        data class LoadedSource(
            val name: String,
            val tracks: List<SpotifyTrack>,
        )

        fun parsePlaylistId(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null

            PLAYLIST_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            PLAYLIST_URI_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
            if (RAW_PLAYLIST_ID_REGEX.matches(trimmed)) return trimmed
            return null
        }

        suspend fun loadSourceFromUrl(urlOrId: String): LoadedSource =
            withContext(Dispatchers.IO) {
                val playlistId =
                    parsePlaylistId(urlOrId)
                        ?: throw IllegalArgumentException("Invalid Spotify playlist link or ID")

                val hasExistingToken = !Spotify.accessToken.isNullOrBlank()
                if (hasExistingToken) {
                    return@withContext fetchPlaylistById(playlistId)
                }

                anonTokenMutex.withLock {
                    val stillMissing = Spotify.accessToken.isNullOrBlank()
                    if (stillMissing) {
                        val anonToken = SpotifyAuth.fetchAnonymousAccessToken().getOrThrow()
                        Spotify.accessToken = anonToken.accessToken
                    }
                    try {
                        fetchPlaylistById(playlistId)
                    } finally {
                        if (stillMissing) {
                            Spotify.accessToken = null
                        }
                    }
                }
            }

        private suspend fun fetchPlaylistById(playlistId: String): LoadedSource {
            val playlist = Spotify.playlist(playlistId).getOrThrow()
            val tracks = mutableListOf<SpotifyTrack>()
            var offset = 0
            while (currentCoroutineContext().isActive) {
                val page = Spotify.playlistTracks(playlistId, limit = PLAYLIST_PAGE_SIZE, offset = offset).getOrThrow()
                if (page.items.isEmpty()) break
                page.items.forEach { item ->
                    val track = item.track
                    if (track != null && !track.isLocal) {
                        tracks += track
                    }
                }
                offset += page.items.size
                if (offset >= page.total || page.items.size < PLAYLIST_PAGE_SIZE) break
            }
            return LoadedSource(
                name = playlist.name.ifBlank { playlistId },
                tracks = tracks,
            )
        }

        suspend fun loadSourceFromUserPlaylist(
            playlistId: String,
            playlistName: String,
        ): LoadedSource =
            withContext(Dispatchers.IO) {
                val tracks = spotifyLibraryRepository.playlistTracks(playlistId)
                LoadedSource(
                    name = playlistName.ifBlank { playlistId },
                    tracks = tracks,
                )
            }

        suspend fun loadSourceFromLikedSongs(likedSongsTitle: String): LoadedSource =
            withContext(Dispatchers.IO) {
                val tracks = mutableListOf<SpotifyTrack>()
                var offset = 0
                while (currentCoroutineContext().isActive) {
                    val page = spotifyLibraryRepository.likedSongsPage(limit = LIKED_PAGE_SIZE, offset = offset)
                    if (page.items.isEmpty()) break
                    tracks += page.items
                    offset += page.items.size
                    if (offset >= page.total || page.items.size < LIKED_PAGE_SIZE) break
                }
                LoadedSource(
                    name = likedSongsTitle,
                    tracks = tracks,
                )
            }

        suspend fun matchTrack(
            index: Int,
            track: SpotifyTrack,
        ): TransferTrackItem =
            withContext(Dispatchers.IO) {
                val artistsList = track.artists.map { it.name.trim() }.filter { it.isNotBlank() }
                val queryArtist = artistsList.joinToString(", ")
                val primaryQuery = SpotifyQueryBuilder.buildSearchQuery(track)
                val fallbackQuery = "${artistsList.firstOrNull().orEmpty()} ${track.name}".trim()

                val songCandidates = searchSongs(primaryQuery)

                val trackQuery =
                    TrackQuery(
                        artist = queryArtist,
                        title = track.name,
                        album = track.album?.name,
                        isrc = track.externalIds?.isrc,
                        durationMs = track.durationMs.toLong(),
                        explicit = track.explicit,
                    )

                val strictDecision =
                    if (songCandidates.isNotEmpty()) {
                        scorer.pickGeneric(
                            track = trackQuery,
                            candidates = songCandidates.filter { (it.duration ?: 0) > 0 },
                            titleOf = { it.title },
                            artistsOf = { it.artists.map { a -> a.name } },
                            durationMsOf = { (it.duration ?: 0) * 1000L },
                            explicitOf = { it.explicit },
                        )
                    } else {
                        null
                    }

                val strictWinner = strictDecision?.accepted
                if (strictWinner != null) {
                    val winnerCandidate = strictWinner.toCandidate(isVideo = false)
                    val alternatives =
                        songCandidates
                            .filter { it.id != strictWinner.id }
                            .take(MAX_ALTERNATIVES)
                            .map { it.toCandidate(isVideo = false) }
                    return@withContext TransferTrackItem(
                        index = index,
                        spotifyTrack = track,
                        bestCandidate = winnerCandidate,
                        alternatives = alternatives,
                        selectedCandidate = winnerCandidate,
                        status = TransferMatchStatus.Matched,
                    )
                }

                val wordOnlyQuery =
                    fallbackQuery
                        .replace(QUERY_PUNCTUATION_REGEX, " ")
                        .replace(MULTI_SPACE_REGEX, " ")
                        .trim()
                val mergedSongs =
                    if (wordOnlyQuery.isNotBlank() && wordOnlyQuery != primaryQuery) {
                        val extraSongs = searchSongs(wordOnlyQuery)
                        (songCandidates + extraSongs).distinctBy { it.id }
                    } else {
                        songCandidates
                    }

                if (mergedSongs.size > songCandidates.size) {
                    val fallbackDecision =
                        scorer.pickGeneric(
                            track = trackQuery,
                            candidates = mergedSongs.filter { (it.duration ?: 0) > 0 },
                            titleOf = { it.title },
                            artistsOf = { it.artists.map { a -> a.name } },
                            durationMsOf = { (it.duration ?: 0) * 1000L },
                            explicitOf = { it.explicit },
                        )
                    val fallbackWinner = fallbackDecision.accepted
                    if (fallbackWinner != null) {
                        val winnerCandidate = fallbackWinner.toCandidate(isVideo = false)
                        val alternatives =
                            mergedSongs
                                .filter { it.id != fallbackWinner.id }
                                .take(MAX_ALTERNATIVES)
                                .map { it.toCandidate(isVideo = false) }
                        return@withContext TransferTrackItem(
                            index = index,
                            spotifyTrack = track,
                            bestCandidate = winnerCandidate,
                            alternatives = alternatives,
                            selectedCandidate = winnerCandidate,
                            status = TransferMatchStatus.Matched,
                        )
                    }
                }

                val videoCandidates =
                    if (fallbackQuery.isNotBlank()) {
                        searchVideos(fallbackQuery)
                    } else {
                        emptyList()
                    }

                val combinedCandidates =
                    buildList {
                        mergedSongs.forEach { add(it.toCandidate(isVideo = false)) }
                        videoCandidates.forEach { add(it.toCandidate(isVideo = true)) }
                    }.distinctBy { it.id }
                        .take(MAX_ALTERNATIVES)

                if (combinedCandidates.isEmpty()) {
                    return@withContext TransferTrackItem(
                        index = index,
                        spotifyTrack = track,
                        bestCandidate = null,
                        alternatives = emptyList(),
                        selectedCandidate = null,
                        status = TransferMatchStatus.NotFound,
                    )
                }

                val overlapDecision =
                    scorer.pickByTokenOverlap(
                        track = trackQuery,
                        candidates = combinedCandidates,
                        titleOf = { it.title },
                        artistsOf = { it.artists },
                        durationMsOf = { (it.durationSec ?: 0) * 1000L },
                        explicitOf = { it.explicit },
                    )

                val best = overlapDecision?.accepted ?: combinedCandidates.firstOrNull()
                TransferTrackItem(
                    index = index,
                    spotifyTrack = track,
                    bestCandidate = best,
                    alternatives = combinedCandidates,
                    selectedCandidate = null,
                    status = TransferMatchStatus.NeedsLook,
                )
            }

        suspend fun searchManual(query: String): List<TransferCandidate> =
            withContext(Dispatchers.IO) {
                val trimmed = query.trim()
                if (trimmed.isEmpty()) return@withContext emptyList()
                coroutineScope {
                    val songsDeferred = async { searchSongs(trimmed) }
                    val videosDeferred = async { searchVideos(trimmed) }
                    val songs = songsDeferred.await().map { it.toCandidate(isVideo = false) }
                    val videos = videosDeferred.await().map { it.toCandidate(isVideo = true) }
                    (songs + videos)
                        .distinctBy { it.id }
                        .take(MAX_MANUAL_RESULTS)
                }
            }

        suspend fun savePlaylist(
            sourceName: String,
            items: List<TransferTrackItem>,
        ): TransferSummary =
            withContext(Dispatchers.IO) {
                val seenIds = HashSet<String>()
                val uniqueCandidates = mutableListOf<TransferCandidate>()
                var duplicateCount = 0
                var skippedCount = 0
                var notFoundCount = 0

                items.forEach { item ->
                    when (item.status) {
                        TransferMatchStatus.Matched -> {
                            val picked = item.selectedCandidate
                            if (picked != null) {
                                if (seenIds.add(picked.id)) {
                                    uniqueCandidates += picked
                                } else {
                                    duplicateCount++
                                }
                            } else {
                                skippedCount++
                            }
                        }

                        TransferMatchStatus.NeedsLook -> {
                            val picked = item.selectedCandidate
                            if (picked != null) {
                                if (seenIds.add(picked.id)) {
                                    uniqueCandidates += picked
                                } else {
                                    duplicateCount++
                                }
                            } else {
                                skippedCount++
                            }
                        }

                        TransferMatchStatus.Skipped -> skippedCount++
                        TransferMatchStatus.NotFound -> notFoundCount++
                    }
                }

                val playlistName = "$sourceName from Spotify"
                val now = LocalDateTime.now()
                val entity =
                    PlaylistEntity(
                        name = playlistName,
                        isEditable = true,
                        createdAt = now,
                        lastUpdateTime = now,
                        bookmarkedAt = now,
                        remoteSongCount = uniqueCandidates.size,
                        thumbnailUrl = uniqueCandidates.firstOrNull()?.thumbnailUrl,
                    )

                database.withTransaction {
                    insert(entity)
                    uniqueCandidates.forEach { candidate ->
                        insert(candidate.songItem.toMediaMetadata())
                    }
                    if (uniqueCandidates.isNotEmpty()) {
                        insertPlaylistSongMaps(
                            uniqueCandidates.mapIndexed { pos, candidate ->
                                PlaylistSongMap(
                                    songId = candidate.id,
                                    playlistId = entity.id,
                                    position = pos,
                                )
                            },
                        )
                    }
                }

                TransferSummary(
                    playlistName = playlistName,
                    added = uniqueCandidates.size,
                    duplicates = duplicateCount,
                    skipped = skippedCount,
                    notFound = notFoundCount,
                    createdPlaylistId = entity.id,
                )
            }

        private suspend fun searchSongs(query: String): List<SongItem> =
            runSearch(query, YouTube.SearchFilter.FILTER_SONG)

        private suspend fun searchVideos(query: String): List<SongItem> =
            runSearch(query, YouTube.SearchFilter.FILTER_VIDEO)

        private suspend fun runSearch(
            query: String,
            filter: YouTube.SearchFilter,
        ): List<SongItem> {
            val result =
                try {
                    YouTube.search(query = query, filter = filter, useAccountContext = true)
                        .getOrElse {
                            YouTube.search(query = query, filter = filter, useAccountContext = false)
                                .getOrElse { return emptyList() }
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return emptyList()
                }
            return result.items.filterIsInstance<SongItem>()
        }

        private fun SongItem.toCandidate(isVideo: Boolean): TransferCandidate =
            TransferCandidate(
                id = id,
                title = title,
                artistText = artists.joinToString(", ") { it.name },
                artists = artists.map { it.name },
                durationSec = duration,
                thumbnailUrl = thumbnail,
                explicit = explicit,
                isVideo = isVideo,
                songItem = this,
            )

        private companion object {
            const val PLAYLIST_PAGE_SIZE = 100
            const val LIKED_PAGE_SIZE = 50
            const val MAX_ALTERNATIVES = 10
            const val MAX_MANUAL_RESULTS = 15

            val PLAYLIST_URL_REGEX = Regex("""open\.spotify\.com/playlist/([A-Za-z0-9]+)""")
            val PLAYLIST_URI_REGEX = Regex("""spotify:playlist:([A-Za-z0-9]+)""")
            val RAW_PLAYLIST_ID_REGEX = Regex("""^[A-Za-z0-9]{10,40}$""")
            val QUERY_PUNCTUATION_REGEX = Regex("""[\-–—\(\)\[\]]""")
            val MULTI_SPACE_REGEX = Regex("""\s+""")
        }
    }
