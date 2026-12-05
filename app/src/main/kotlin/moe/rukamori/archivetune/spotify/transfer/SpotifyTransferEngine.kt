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
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YouTubeLocale
import moe.rukamori.archivetune.innertube.pages.SearchResult
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyAuth
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.spotify.mapping.SpotifyQueryBuilder
import moe.rukamori.archivetune.spotify.matching.SpotifySearchScorer
import moe.rukamori.archivetune.spotify.matching.TrackMatcher
import moe.rukamori.archivetune.spotify.matching.TrackQuery
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.ui.utils.resize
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
            val thumbnailUrl: String? = null,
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
                thumbnailUrl = playlist.images.firstOrNull()?.url,
            )
        }

        suspend fun loadSourceFromUserPlaylist(
            playlistId: String,
            playlistName: String,
            thumbnailUrl: String? = null,
        ): LoadedSource =
            withContext(Dispatchers.IO) {
                val tracks = spotifyLibraryRepository.playlistTracks(playlistId)
                LoadedSource(
                    name = playlistName.ifBlank { playlistId },
                    tracks = tracks,
                    thumbnailUrl = thumbnailUrl,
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
                val primaryArtist = artistsList.firstOrNull().orEmpty()
                val normalizedTitle =
                    track.name
                        .replace(QUERY_PUNCTUATION_REGEX, " ")
                        .replace(MULTI_SPACE_REGEX, " ")
                        .trim()
                val primaryQuery = "$normalizedTitle $primaryArtist".trim()
                val secondaryQuery = "${track.name} ${artistsList.joinToString(" ")}".trim()
                val builderQuery = SpotifyQueryBuilder.buildSearchQuery(track)

                val trackQuery =
                    TrackQuery(
                        artist = queryArtist,
                        title = track.name,
                        album = track.album?.name,
                        isrc = track.externalIds?.isrc,
                        durationMs = track.durationMs.toLong(),
                        explicit = track.explicit,
                    )

                var mergedSongs =
                    if (primaryQuery.isNotBlank()) {
                        searchSongs(primaryQuery)
                    } else {
                        emptyList()
                    }

                pickStrictWinner(trackQuery, mergedSongs)?.let { winner ->
                    return@withContext matchedItem(index, track, winner, mergedSongs)
                }

                for (extraQuery in listOf(secondaryQuery, builderQuery).distinct()) {
                    if (extraQuery.isBlank() || extraQuery == primaryQuery) continue
                    val extraSongs = searchSongs(extraQuery)
                    val updatedSongs = (mergedSongs + extraSongs).distinctBy { it.id }
                    if (updatedSongs.size > mergedSongs.size) {
                        mergedSongs = updatedSongs
                        pickStrictWinner(trackQuery, mergedSongs)?.let { winner ->
                            return@withContext matchedItem(index, track, winner, mergedSongs)
                        }
                    }
                }

                val albumName = track.album?.name?.trim().orEmpty()
                if (albumName.isNotBlank()) {
                    val albumSongs = searchAlbumTracks("$albumName $primaryArtist".trim())
                    if (albumSongs.isNotEmpty()) {
                        mergedSongs = (mergedSongs + albumSongs).distinctBy { it.id }
                        pickStrictWinner(trackQuery, albumSongs)?.let { winner ->
                            return@withContext matchedItem(index, track, winner, mergedSongs)
                        }
                    }
                }

                val videoQuery = primaryQuery.ifBlank { secondaryQuery }
                val videoCandidates =
                    if (videoQuery.isNotBlank()) {
                        searchVideos(videoQuery)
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
            sourceThumbnailUrl: String? = null,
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
                        thumbnailUrl =
                            sourceThumbnailUrl?.takeIf { it.isNotBlank() }
                                ?: uniqueCandidates.firstOrNull()?.thumbnailUrl?.resize(1200, 1200),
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

        private fun pickStrictWinner(
            trackQuery: TrackQuery,
            candidates: List<SongItem>,
        ): SongItem? {
            val validCandidates = candidates.filter { (it.duration ?: 0) > 0 }
            if (validCandidates.isEmpty()) return null
            return scorer
                .pickGeneric(
                    track = trackQuery,
                    candidates = validCandidates,
                    titleOf = { it.title },
                    artistsOf = { it.artists.map { a -> a.name } },
                    durationMsOf = { (it.duration ?: 0) * 1000L },
                    explicitOf = { it.explicit },
                ).accepted
        }

        private fun matchedItem(
            index: Int,
            track: SpotifyTrack,
            winner: SongItem,
            allSongs: List<SongItem>,
        ): TransferTrackItem {
            val winnerCandidate = winner.toCandidate(isVideo = false)
            val alternatives =
                allSongs
                    .filter { it.id != winner.id }
                    .take(MAX_ALTERNATIVES)
                    .map { it.toCandidate(isVideo = false) }
            return TransferTrackItem(
                index = index,
                spotifyTrack = track,
                bestCandidate = winnerCandidate,
                alternatives = alternatives,
                selectedCandidate = winnerCandidate,
                status = TransferMatchStatus.Matched,
            )
        }

        private suspend fun searchSongs(query: String): List<SongItem> =
            runSearch(query, YouTube.SearchFilter.FILTER_SONG)

        private suspend fun searchVideos(query: String): List<SongItem> =
            runSearch(query, YouTube.SearchFilter.FILTER_VIDEO)

        private suspend fun runSearch(
            query: String,
            filter: YouTube.SearchFilter,
        ): List<SongItem> =
            searchWithLocaleFallback(query, filter)?.items?.filterIsInstance<SongItem>().orEmpty()

        private suspend fun searchAlbumTracks(query: String): List<SongItem> {
            val topAlbum =
                searchWithLocaleFallback(query, YouTube.SearchFilter.FILTER_ALBUM)
                    ?.items
                    ?.filterIsInstance<AlbumItem>()
                    ?.firstOrNull()
                    ?: return emptyList()
            return try {
                YouTube.album(topAlbum.browseId).getOrNull()?.songs.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }

        private suspend fun searchWithLocaleFallback(
            query: String,
            filter: YouTube.SearchFilter,
        ): SearchResult? =
            try {
                YouTube.search(
                    query = query,
                    filter = filter,
                    useAccountContext = false,
                    localeOverride = TRANSFER_SEARCH_LOCALE,
                ).getOrElse {
                    YouTube.search(
                        query = query,
                        filter = filter,
                        useAccountContext = true,
                        localeOverride = TRANSFER_SEARCH_LOCALE,
                    ).getOrNull()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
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
            val TRANSFER_SEARCH_LOCALE = YouTubeLocale(gl = "US", hl = "en")
        }
    }
