/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeRepository
import moe.rukamori.archivetune.playlist.source.PlaylistBadgeSnapshot
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PlaylistBadgeRepositoryImpl
    @Inject
    constructor(
        private val database: MusicDatabase,
    ) : PlaylistBadgeRepository {
        override fun observeBadges(visibleSpotifyIds: Flow<Set<String>>): Flow<PlaylistBadgeSnapshot> {
            val matchesFlow =
                visibleSpotifyIds
                    .map { ids -> expandSpotifyQueryIds(ids) }
                    .distinctUntilChanged()
                    .flatMapLatest { queryIds -> observeScopedSpotifyMatches(queryIds) }

            return combine(
                database.likedSongIds().map { it.toSet() }.distinctUntilChanged(),
                database.librarySongIds().map { it.toSet() }.distinctUntilChanged(),
                database.spotifyLikedSongIds().map { it.toSet() }.distinctUntilChanged(),
                matchesFlow,
            ) { liked, inLibrary, spotifyLiked, matches ->
                PlaylistBadgeSnapshot(
                    likedIds = liked,
                    inLibraryIds = inLibrary,
                    spotifyLikedIds = spotifyLiked,
                    matchBySpotifyId = matches,
                )
            }.distinctUntilChanged()
                .flowOn(Dispatchers.IO)
        }

        private fun observeScopedSpotifyMatches(queryIds: List<String>): Flow<Map<String, String>> {
            if (queryIds.isEmpty()) return flowOf(emptyMap())
            val chunks = queryIds.chunked(SQLITE_IN_CHUNK_SIZE)
            if (chunks.size == 1) {
                return database
                    .spotifyMatchesByIdsFlow(chunks.first())
                    .map { rows -> rows.associate { it.spotifyId to it.youtubeId } }
                    .distinctUntilChanged()
            }
            val chunkFlows =
                chunks.map { chunk ->
                    database
                        .spotifyMatchesByIdsFlow(chunk)
                        .map { rows -> rows.associate { it.spotifyId to it.youtubeId } }
                }
            return combine(chunkFlows) { maps ->
                buildMap {
                    maps.forEach(::putAll)
                }
            }.distinctUntilChanged()
        }

        private companion object {
            const val SQLITE_IN_CHUNK_SIZE = 400

            fun expandSpotifyQueryIds(rawIds: Set<String>): List<String> {
                if (rawIds.isEmpty()) return emptyList()
                val expanded = LinkedHashSet<String>(rawIds.size * 2)
                rawIds.forEach { raw ->
                    if (raw.isNotBlank()) {
                        expanded.add(raw)
                        expanded.add("spotify:track:$raw")
                    }
                }
                return expanded.sorted()
            }
        }
    }
