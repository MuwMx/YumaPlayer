/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import moe.rukamori.archivetune.spotify.NewReleasesResponse
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.SpotifySearchApi
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyPaging
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import java.time.Year

internal object SpotifyNewReleasesApi {
    suspend fun newReleases(
        limit: Int = 20,
        offset: Int = 0,
    ): Result<NewReleasesResponse> =
        runCatching {
            val result = newReleasesViaSpclient(limit, offset)
            SpotifyFeedApi.logSync(
                "I",
                "newReleases spclient albums=${result.albums?.items?.size ?: 0} total=${result.albums?.total ?: 0}",
            )
            result
        }.onFailure { e ->
            if (e is CancellationException) throw e
            SpotifyFeedApi.logSync(
                "W",
                "newReleases spclient failed: ${e::class.simpleName}: ${SpotifyGqlExecutor.sanitizeLogMessage(e.message.orEmpty())}",
            )
        }

    private suspend fun newReleasesViaSpclient(
        limit: Int,
        offset: Int,
    ): NewReleasesResponse {
        val username = SpotifySpclientTransport.requireUsername()
        val currentYear = Year.now().value
        val safeLimit = limit.coerceAtLeast(1)
        val safeOffset = offset.coerceAtLeast(0)

        val (artistUris, searchAlbumUris) =
            coroutineScope {
                val artistsDef =
                    async {
                        runCatching { SpotifyLibraryQueryApi.fetchCollectionUris(username, "artist") }
                            .getOrElse { e ->
                                if (e is CancellationException) throw e
                                if ((e as? SpotifyException)?.statusCode == 401) throw e
                                emptyList()
                            }.filter { it.startsWith("spotify:artist:") }
                    }
                val searchDef =
                    async {
                        runCatching {
                            SpotifySearchApi
                                .search(
                                    query = "year:$currentYear",
                                    types = listOf("album"),
                                    limit = 20,
                                ).getOrNull()
                                ?.albums
                                ?.items
                                ?.map { it.uri ?: "spotify:album:${it.id}" }
                                .orEmpty()
                        }.getOrElse { e ->
                            if (e is CancellationException) throw e
                            emptyList()
                        }
                    }
                artistsDef.await() to searchDef.await()
            }

        val sampledArtists = artistUris.take(12)
        val artistMeta =
            if (sampledArtists.isNotEmpty()) {
                SpotifySpclientMetadata.fetchMetadata(sampledArtists)
            } else {
                emptyMap()
            }
        val artistReleaseUris =
            buildList {
                sampledArtists.forEach { artistUri ->
                    val raw = artistMeta[artistUri] ?: return@forEach
                    val proto = SpotifyProto(raw)
                    listOf(5, 6).forEach { field ->
                        val groupAlbums = proto.messages(field).flatMap { it.messages(1) }
                        val candidates =
                            if (groupAlbums.size <= 8) groupAlbums else groupAlbums.take(4) + groupAlbums.takeLast(4)
                        candidates.forEach { album ->
                            SpotifySpclientMetadata.gidUri("album", album.bytes(1))?.let(::add)
                        }
                    }
                }
            }

        val candidateUris = (artistReleaseUris + searchAlbumUris).distinct().take(80)
        val hydrated =
            if (candidateUris.isNotEmpty()) {
                SpotifySpclientMetadata.hydrateAlbums(candidateUris)
            } else {
                emptyMap()
            }
        val filtered = filterAndSortNewReleases(hydrated.values.toList(), currentYear = currentYear)
        val pageItems =
            if (safeOffset >= filtered.size) {
                emptyList()
            } else {
                filtered.drop(safeOffset).take(safeLimit)
            }

        return NewReleasesResponse(
            albums =
                SpotifyPaging(
                    items = pageItems,
                    total = filtered.size,
                    limit = limit,
                    offset = offset,
                ),
        )
    }

    internal fun filterAndSortNewReleases(
        albums: List<SpotifyAlbum>,
        currentYear: Int = Year.now().value,
    ): List<SpotifyAlbum> {
        val dated = albums.filter { !it.releaseDate.isNullOrBlank() }
        val minFreshYear = currentYear - 1
        val fresh =
            dated.filter { album ->
                val year = album.releaseDate?.take(4)?.toIntOrNull() ?: return@filter false
                year >= minFreshYear
            }
        val pool = if (fresh.isNotEmpty()) fresh else dated
        val sorted = pool.sortedByDescending { it.releaseDate.orEmpty() }
        return deduplicateAlbums(sorted)
    }

    internal fun deduplicateAlbums(albums: List<SpotifyAlbum>): List<SpotifyAlbum> {
        val seenIds = HashSet<String>()
        val seenNameArtists = HashSet<String>()
        return albums.filter { album ->
            val canonicalId =
                (album.uri?.let(SpotifySpclientMetadata::canonicalMusicUri)?.substringAfterLast(':')
                    ?: album.id)
                    .trim()
            if (canonicalId.isNotEmpty() && !seenIds.add(canonicalId)) {
                return@filter false
            }
            val normName = SpotifyHomeShelfAssembler.normalizeDedupeKey(album.name)
            val normArtist = SpotifyHomeShelfAssembler.normalizeDedupeKey(album.artists.firstOrNull()?.name.orEmpty())
            if (normName.isNotEmpty() && !seenNameArtists.add("$normName\u0000$normArtist")) {
                return@filter false
            }
            true
        }
    }
}
