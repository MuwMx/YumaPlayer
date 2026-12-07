/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.jsonObject
import moe.rukamori.archivetune.spotify.NewReleasesResponse
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifySearchApi
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeed
import moe.rukamori.archivetune.spotify.models.SpotifyPaging
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyRecommendationSeed
import moe.rukamori.archivetune.spotify.models.SpotifyRecommendations
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import moe.rukamori.archivetune.spotify.str
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

object SpotifyFeedApi {
    @Volatile
    var logger: ((level: String, message: String) -> Unit)? = null

    internal fun logSync(
        level: String,
        message: String,
    ) {
        val formatted = "[SpotifySync] $message"
        logger?.invoke(level, formatted) ?: SpotifyGraphqlClient.log(level, formatted)
    }

    suspend fun recommendations(
        seedTrackIds: List<String> = emptyList(),
        seedArtistIds: List<String> = emptyList(),
        seedGenres: List<String> = emptyList(),
        limit: Int = 50,
    ): Result<SpotifyRecommendations> =
        runCatching {
            val seedUri =
                seedTrackIds.firstOrNull()?.let { normalizeSeedUri("track", it) }
                    ?: seedArtistIds.firstOrNull()?.let { normalizeSeedUri("artist", it) }
                    ?: return@runCatching SpotifyRecommendations()

            val playlistUri =
                fetchInspiredMixPlaylistUri(seedUri)
                    ?: return@runCatching SpotifyRecommendations()
            val tracks =
                SpotifyPlaylistQueryApi
                    .playlistTracks(playlistUri.substringAfterLast(':'), limit = limit.coerceIn(1, 100), offset = 0)
                    .getOrThrow()
                    .items
                    .mapNotNull { it.track }
                    .take(limit)

            SpotifyRecommendations(
                tracks = tracks,
                seeds =
                    listOf(
                        SpotifyRecommendationSeed(
                            id = seedUri.substringAfterLast(':'),
                            type = if (seedUri.startsWith("spotify:track:")) "TRACK" else "ARTIST",
                            href = playlistUri,
                        ),
                    ),
            )
        }

    suspend fun newReleases(
        limit: Int = 20,
        offset: Int = 0,
    ): Result<NewReleasesResponse> = SpotifyNewReleasesApi.newReleases(limit, offset)

    suspend fun home(
        sectionItemsLimit: Int = 10,
        timeZone: String =
            java.util.TimeZone
                .getDefault()
                .id,
    ): Result<SpotifyHomeFeed> =
        runCatching {
            val feed = homeViaSpclient(sectionItemsLimit)
            val totalItems = feed.sections.sumOf { it.items.size }
            logSync("I", "home spclient sections=${feed.sections.size} items=$totalItems")
            feed
        }.onFailure { e ->
            if (e is CancellationException) throw e
            logSync(
                "W",
                "home spclient failed: ${e::class.simpleName}: ${SpotifyGqlExecutor.sanitizeLogMessage(e.message.orEmpty())}",
            )
        }

    private suspend fun homeViaSpclient(sectionItemsLimit: Int): SpotifyHomeFeed {
        val username = SpotifySpclientTransport.requireUsername()
        val itemLimit = sectionItemsLimit.coerceIn(1, 30)
        val nowDate = LocalDate.now()
        val nowTime = LocalTime.now()

        val (playlistsPage, artistUris, collectionUris, recentContexts) =
            coroutineScope {
                val playlistsDeferred =
                    async { SpotifyPlaylistQueryApi.myPlaylists(limit = maxOf(itemLimit * 4, 100), offset = 0).getOrThrow() }
                val artistsDeferred =
                    async {
                        runCatching { SpotifyLibraryQueryApi.fetchCollectionUris(username, "artist") }.getOrElse { e ->
                            if ((e as? SpotifyException)?.statusCode == 401) throw e
                            emptyList()
                        }
                    }
                val collectionDeferred =
                    async {
                        runCatching { SpotifyLibraryQueryApi.fetchCollectionUris(username, "collection") }.getOrElse { e ->
                            if ((e as? SpotifyException)?.statusCode == 401) throw e
                            emptyList()
                        }
                    }
                val recentDeferred =
                    async {
                        runCatching { SpotifyLibraryQueryApi.fetchRecentlyPlayedContexts(limit = 20) }.getOrElse { e ->
                            if ((e as? SpotifyException)?.statusCode == 401) throw e
                            emptyList()
                        }
                    }
                HomeBootData(
                    playlistsPage = playlistsDeferred.await(),
                    artistUris = artistsDeferred.await(),
                    collectionUris = collectionDeferred.await(),
                    recentContexts = recentDeferred.await(),
                )
            }

        val uniqueLibPlaylists = playlistsPage.items.distinctBy { it.id }
        val madeForYouFromLib = uniqueLibPlaylists.filter(SpotifyHomeShelfAssembler::isMadeForYouPlaylist)
        val topMixFromLib = uniqueLibPlaylists.filter(SpotifyHomeShelfAssembler::isTopMixPlaylist)
        val bestOfFromLib = uniqueLibPlaylists.filter(SpotifyHomeShelfAssembler::isBestOfArtistPlaylist)
        val userPlaylists =
            uniqueLibPlaylists
                .filterNot {
                    SpotifyHomeShelfAssembler.isMadeForYouPlaylist(it) ||
                        SpotifyHomeShelfAssembler.isTopMixPlaylist(it) ||
                        SpotifyHomeShelfAssembler.isBestOfArtistPlaylist(it)
                }.take(itemLimit)
        val playlistsByUri =
            uniqueLibPlaylists.associateBy { pl ->
                pl.uri?.let(SpotifySpclientMetadata::canonicalMusicUri) ?: "spotify:playlist:${pl.id}"
            }

        val topArtistsUris = artistUris.filter { it.startsWith("spotify:artist:") }.take(itemLimit)
        val savedAlbumUris = collectionUris.filter { it.startsWith("spotify:album:") }.take(itemLimit)
        val recentTrackUris = recentContexts.mapNotNull { it.lastPlayedTrackUri }.distinct()
        val stationSeeds = SpotifyHomeShelfAssembler.selectDiverseStationSeeds(recentTrackUris, topArtistsUris, maxSeeds = 10)

        val recentTargetContexts = recentContexts.distinctBy { it.uri }.take(8)
        val recentAlbumUris = recentTargetContexts.map { it.uri }.filter { it.startsWith("spotify:album:") }
        val recentArtistUris = recentTargetContexts.map { it.uri }.filter { it.startsWith("spotify:artist:") }
        val missingRecentPlaylistUris =
            recentTargetContexts
                .map { it.uri }
                .filter { it.startsWith("spotify:playlist:") && it !in playlistsByUri }
                .distinct()

        val (hydratedArtists, hydratedAlbums, extraRecentPlaylists, stationPlaylists) =
            coroutineScope {
                val artistsDef =
                    async { SpotifySpclientMetadata.hydrateArtists((topArtistsUris + recentArtistUris).distinct()) }
                val albumsDef =
                    async { SpotifySpclientMetadata.hydrateAlbums((savedAlbumUris + recentAlbumUris).distinct()) }
                val extraPlaylistsDef =
                    async {
                        missingRecentPlaylistUris
                            .map { uri ->
                                async {
                                    runCatching {
                                        SpotifyPlaylistQueryApi.playlist(uri.substringAfterLast(':')).getOrNull()
                                    }.getOrNull()
                                }
                            }.awaitAll()
                            .filterNotNull()
                    }
                val stationsDef =
                    async {
                        val stationUris =
                            SpotifyHomeShelfAssembler.deduplicateStationUris(
                                stationSeeds
                                    .map { seed ->
                                        async {
                                            runCatching { fetchInspiredMixPlaylistUri(seed) }.getOrElse { e ->
                                                if ((e as? SpotifyException)?.statusCode == 401) throw e
                                                null
                                            }
                                        }
                                    }.awaitAll(),
                            )
                        val stations =
                            stationUris
                                .map { uri ->
                                    async {
                                        runCatching {
                                            SpotifyPlaylistQueryApi.playlist(uri.substringAfterLast(':')).getOrNull()
                                        }.getOrNull()
                                    }
                                }.awaitAll()
                                .filterNotNull()
                                .distinctBy { it.id }
                        logSync(
                            "D",
                            "home stations stationSeedCount=${stationSeeds.size} inspiredUriResolvedCount=${stationUris.size} stationPlaylists=${stations.size}",
                        )
                        stations
                    }
                HomeHydratedData(
                    artists = artistsDef.await(),
                    albums = albumsDef.await(),
                    extraPlaylists = extraPlaylistsDef.await(),
                    stations = stationsDef.await(),
                )
            }

        val anchorArtists = topArtistsUris.mapNotNull { hydratedArtists[it] }
        val (madeForYouPlaylists, topMixPlaylists, bestOfArtistsPlaylists, moreLikeGroups, contextualPlaylists) =
            coroutineScope {
                val mfyDef =
                    async {
                        val hasDiscover = madeForYouFromLib.any { it.name.contains("discover weekly", ignoreCase = true) }
                        val dailyCount = madeForYouFromLib.count { it.name.contains("daily mix", ignoreCase = true) }
                        if (hasDiscover && dailyCount >= 3) {
                            madeForYouFromLib.take(itemLimit)
                        } else {
                            val fallbackQueries =
                                buildList {
                                    if (!hasDiscover) add("Discover Weekly")
                                    if (dailyCount < 3) add("Daily Mix")
                                }
                            val searched =
                                fallbackQueries
                                    .map { q -> async { searchOfficialPlaylists(q, limit = 6) } }
                                    .awaitAll()
                                    .flatten()
                                    .filter(SpotifyHomeShelfAssembler::isMadeForYouPlaylist)
                            (madeForYouFromLib + searched).distinctBy { it.id }.take(itemLimit)
                        }
                    }
                val topMixDef =
                    async {
                        if (topMixFromLib.size >= 4) {
                            topMixFromLib.take(itemLimit)
                        } else {
                            val searched =
                                listOf("Chill Mix", "Mood Mix", "2010s Mix")
                                    .map { q -> async { searchOfficialPlaylists(q, limit = 4) } }
                                    .awaitAll()
                                    .flatten()
                                    .filter(SpotifyHomeShelfAssembler::isTopMixPlaylist)
                            (topMixFromLib + searched).distinctBy { it.id }.take(itemLimit)
                        }
                    }
                val bestOfDef =
                    async {
                        val targetArtists = anchorArtists.take(6)
                        val missingArtists =
                            targetArtists.filter { artist ->
                                bestOfFromLib.none { pl ->
                                    pl.name.contains(artist.name, ignoreCase = true)
                                }
                            }
                        val searched =
                            missingArtists
                                .map { artist ->
                                    async {
                                        searchOfficialPlaylists("This Is ${artist.name}", limit = 3)
                                            .firstOrNull {
                                                SpotifyHomeShelfAssembler.isBestOfArtistPlaylist(it) &&
                                                    it.name.contains(artist.name, ignoreCase = true)
                                            }
                                    }
                                }.awaitAll()
                                .filterNotNull()
                        (bestOfFromLib + searched).distinctBy { it.id }.take(itemLimit)
                    }
                val moreLikeDef =
                    async {
                        anchorArtists
                            .take(2)
                            .map { artist ->
                                async {
                                    val artistUri = artist.uri ?: "spotify:artist:${artist.id}"
                                    val radioDef =
                                        async {
                                            val inspiredUri =
                                                runCatching { fetchInspiredMixPlaylistUri(artistUri) }.getOrNull()
                                            val inspiredPl =
                                                inspiredUri?.let { uri ->
                                                    runCatching { SpotifyPlaylistQueryApi.playlist(uri.substringAfterLast(':')).getOrNull() }.getOrNull()
                                                }
                                            inspiredPl ?: searchOfficialPlaylists("${artist.name} Radio", limit = 2).firstOrNull()
                                        }
                                    val curatedDef =
                                        async { searchOfficialPlaylists("${artist.name} Mix", limit = 3) }
                                    val relatedDef =
                                        async {
                                            runCatching { SpotifyArtistApi.artistRelatedArtists(artist.id).getOrNull() }
                                                .getOrNull()
                                                .orEmpty()
                                                .take(4)
                                        }
                                    val playlists =
                                        (listOfNotNull(radioDef.await()) + curatedDef.await())
                                            .distinctBy { it.id }
                                            .take(4)
                                    SpotifyHomeShelfAssembler.ArtistMoreLikeGroup(
                                        anchorArtist = artist,
                                        playlists = playlists,
                                        relatedArtists = relatedDef.await(),
                                    )
                                }
                            }.awaitAll()
                            .filter { it.playlists.isNotEmpty() || it.relatedArtists.isNotEmpty() }
                    }
                val contextualDef =
                    async {
                        val keywords = SpotifyHomeShelfAssembler.contextualDayTimeKeywords(nowTime.hour)
                        val fromLib =
                            uniqueLibPlaylists.filter { pl ->
                                val lower = pl.name.lowercase(Locale.ROOT)
                                keywords.any { lower.contains(it) }
                            }
                        if (fromLib.size >= 4) {
                            fromLib.take(itemLimit)
                        } else {
                            val searched =
                                SpotifyHomeShelfAssembler
                                    .contextualDayTimeQueries(nowTime.hour)
                                    .map { q -> async { searchOfficialPlaylists(q, limit = 4) } }
                                    .awaitAll()
                                    .flatten()
                            (fromLib + searched).distinctBy { it.id }.take(itemLimit)
                        }
                    }
                HomeEnrichedShelves(
                    madeForYou = mfyDef.await(),
                    topMixes = topMixDef.await(),
                    bestOfArtists = bestOfDef.await(),
                    moreLikeGroups = moreLikeDef.await(),
                    contextual = contextualDef.await(),
                )
            }

        val allKnownPlaylists =
            buildMap {
                putAll(playlistsByUri)
                extraRecentPlaylists.forEach { pl ->
                    val key = pl.uri ?: "spotify:playlist:${pl.id}"
                    put(key, pl)
                }
            }

        return SpotifyHomeShelfAssembler.assembleSpclientHomeFeed(
            recentTargetContexts = recentTargetContexts,
            allKnownPlaylists = allKnownPlaylists,
            hydratedAlbums = hydratedAlbums,
            hydratedArtists = hydratedArtists,
            madeForYouPlaylists = madeForYouPlaylists,
            userPlaylists = userPlaylists,
            stationPlaylists = stationPlaylists,
            savedAlbumUris = savedAlbumUris,
            topArtistsUris = topArtistsUris,
            topMixPlaylists = topMixPlaylists,
            bestOfArtistsPlaylists = bestOfArtistsPlaylists,
            moreLikeGroups = moreLikeGroups,
            contextualPlaylists = contextualPlaylists,
            dayOfWeek = nowDate.dayOfWeek.value,
            hourOfDay = nowTime.hour,
        )
    }

    private suspend fun searchOfficialPlaylists(
        query: String,
        limit: Int,
    ): List<SpotifyPlaylist> =
        runCatching {
            SpotifySearchApi
                .search(query = query, types = listOf("playlist"), limit = limit)
                .getOrNull()
                ?.playlists
                ?.items
                .orEmpty()
                .filter(SpotifyHomeShelfAssembler::isSpotifyOwnedPlaylist)
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            if ((e as? SpotifyException)?.statusCode == 401) throw e
            emptyList()
        }

    private data class HomeBootData(
        val playlistsPage: SpotifyPaging<SpotifyPlaylist>,
        val artistUris: List<String>,
        val collectionUris: List<String>,
        val recentContexts: List<RecentlyPlayedContext>,
    )

    private data class HomeHydratedData(
        val artists: Map<String, SpotifyArtist>,
        val albums: Map<String, SpotifyAlbum>,
        val extraPlaylists: List<SpotifyPlaylist>,
        val stations: List<SpotifyPlaylist>,
    )

    private data class HomeEnrichedShelves(
        val madeForYou: List<SpotifyPlaylist>,
        val topMixes: List<SpotifyPlaylist>,
        val bestOfArtists: List<SpotifyPlaylist>,
        val moreLikeGroups: List<SpotifyHomeShelfAssembler.ArtistMoreLikeGroup>,
        val contextual: List<SpotifyPlaylist>,
    )

    internal suspend fun fetchInspiredMixPlaylistUri(seedUri: String): String? {
        val encodedSeed = URLEncoder.encode(seedUri, "UTF-8")
        val raw =
            SpotifySpclientTransport.getText(
                pathWithQuery = "inspiredby-mix/v2/seed_to_playlist/$encodedSeed?response-format=json",
                accept = "application/json",
            )
        val json = SpotifyGqlExecutor.json.parseToJsonElement(raw).jsonObject
        val uri =
            json
                .arr("mediaItems")
                ?.firstOrNull()
                ?.jsonObject
                ?.str("uri")
                ?.let(SpotifySpclientMetadata::canonicalMusicUri)
        return uri?.takeIf { it.startsWith("spotify:playlist:") }
    }

    private fun normalizeSeedUri(
        kind: String,
        idOrUri: String,
    ): String {
        val trimmed = idOrUri.trim()
        return if (trimmed.startsWith("spotify:")) trimmed else "spotify:$kind:$trimmed"
    }
}
