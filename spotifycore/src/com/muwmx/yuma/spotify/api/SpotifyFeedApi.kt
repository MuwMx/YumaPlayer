/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import moe.rukamori.archivetune.spotify.NewReleasesResponse
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifyParsers
import moe.rukamori.archivetune.spotify.SpotifySearchApi
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.int
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeed
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedItem
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedSection
import moe.rukamori.archivetune.spotify.models.SpotifyPaging
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyRecommendationSeed
import moe.rukamori.archivetune.spotify.models.SpotifyRecommendations
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Year
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

object SpotifyFeedApi {
    @Volatile
    var logger: ((level: String, message: String) -> Unit)? = null

    private fun logSync(
        level: String,
        message: String,
    ) {
        val formatted = "[SpotifySync] $message"
        logger?.invoke(level, formatted) ?: SpotifyGraphqlClient.log(level, formatted)
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val MADE_FOR_YOU_PATTERNS =
        listOf(
            "daily mix",
            "discover weekly",
            "release radar",
            "daylist",
            "on repeat",
            "repeat rewind",
            "time capsule",
            "your top songs",
            "blend",
        )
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
    ): Result<NewReleasesResponse> =
        runCatching {
            val result = newReleasesViaSpclient(limit, offset)
            logSync(
                "I",
                "newReleases spclient albums=${result.albums?.items?.size ?: 0} total=${result.albums?.total ?: 0}",
            )
            result
        }.onFailure { e ->
            if (e is CancellationException) throw e
            logSync(
                "W",
                "newReleases spclient failed: ${e::class.simpleName}: ${SpotifyGqlExecutor.sanitizeLogMessage(e.message.orEmpty())}",
            )
        }

    internal fun parseWhatsNewFeedResponse(
        response: JsonObject,
        limit: Int,
        offset: Int,
    ): NewReleasesResponse {
        val feedData =
            response.obj("data")?.obj("whatsNewFeedItems")
                ?: throw SpotifyException(500, "Invalid queryWhatsNewFeed response")

        val pagingInfo = feedData.obj("pagingInfo")
        val albums =
            feedData.arr("items")?.mapNotNull { elem ->
                val content = elem.jsonObject.obj("content") ?: return@mapNotNull null
                if (content.str("__typename") != "AlbumResponseWrapper") return@mapNotNull null
                val data = content.obj("data") ?: return@mapNotNull null
                if (data.str("__typename") != "Album") return@mapNotNull null

                val uri = data.str("uri") ?: return@mapNotNull null
                SpotifyAlbum(
                    id = uri.substringAfterLast(":"),
                    name = data.str("name") ?: "",
                    albumType = data.str("albumType")?.lowercase(),
                    artists =
                        data.obj("artists")?.arr("items")?.mapNotNull {
                            SpotifyParsers.parseGqlSimpleArtist(it.jsonObject)
                        } ?: emptyList(),
                    images = SpotifyParsers.parseGqlImages(data.obj("coverArt")?.arr("sources")),
                    releaseDate = data.obj("date")?.str("isoString"),
                    uri = uri,
                )
            } ?: emptyList()

        return NewReleasesResponse(
            albums =
                SpotifyPaging(
                    items = albums,
                    total = feedData.int("totalCount") ?: 0,
                    limit = pagingInfo?.int("limit") ?: limit,
                    offset = pagingInfo?.int("offset") ?: offset,
                ),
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

    internal fun buildHomeVariables(
        sectionItemsLimit: Int = 10,
        timeZone: String =
            java.util.TimeZone
                .getDefault()
                .id,
        spT: String = UUID.randomUUID().toString(),
    ): JsonObject =
        buildJsonObject {
            put("facet", "")
            put("homeEndUserIntegration", "INTEGRATION_WEB_PLAYER")
            put("includeEpisodeContentRatingsV2", true)
            put("includeHomeChapterVideoCards", false)
            put("sectionItemsLimit", sectionItemsLimit)
            put("sp_t", spT)
            put("timeZone", timeZone)
        }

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

    internal fun parseGqlHomeResponse(response: JsonObject): SpotifyHomeFeed {
        val homeData =
            response.obj("data")?.obj("home")
                ?: throw SpotifyException(500, "Invalid home response")

        val greeting = homeData.obj("greeting")?.str("transformedLabel")
        val sectionElements =
            homeData
                .obj("sectionContainer")
                ?.obj("sections")
                ?.arr("items")
                ?: return SpotifyHomeFeed(greeting = greeting, sections = emptyList())

        val sections =
            sectionElements.mapNotNull { elem ->
                SpotifyParsers.parseHomeSection(elem.jsonObject)
            }
        return SpotifyHomeFeed(greeting = greeting, sections = sections)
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
        val madeForYouFromLib = uniqueLibPlaylists.filter(::isMadeForYouPlaylist)
        val topMixFromLib = uniqueLibPlaylists.filter(::isTopMixPlaylist)
        val bestOfFromLib = uniqueLibPlaylists.filter(::isBestOfArtistPlaylist)
        val userPlaylists =
            uniqueLibPlaylists
                .filterNot { isMadeForYouPlaylist(it) || isTopMixPlaylist(it) || isBestOfArtistPlaylist(it) }
                .take(itemLimit)
        logSync(
            "D",
            "home libPartition libTotal=${uniqueLibPlaylists.size} madeForYouFromLib=${madeForYouFromLib.size} topMixFromLib=${topMixFromLib.size} bestOfFromLib=${bestOfFromLib.size} userPlaylists=${userPlaylists.size}",
        )
        val playlistsByUri =
            uniqueLibPlaylists.associateBy { pl ->
                pl.uri?.let(SpotifySpclientMetadata::canonicalMusicUri) ?: "spotify:playlist:${pl.id}"
            }

        val topArtistsUris = artistUris.filter { it.startsWith("spotify:artist:") }.take(itemLimit)
        val savedAlbumUris = collectionUris.filter { it.startsWith("spotify:album:") }.take(itemLimit)
        val recentTrackUris = recentContexts.mapNotNull { it.lastPlayedTrackUri }.distinct()
        val stationSeeds = selectDiverseStationSeeds(recentTrackUris, topArtistsUris, maxSeeds = 6)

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
                            deduplicateStationUris(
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
                                    .filter(::isMadeForYouPlaylist)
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
                                    .filter(::isTopMixPlaylist)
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
                                            .firstOrNull { isBestOfArtistPlaylist(it) && it.name.contains(artist.name, ignoreCase = true) }
                                    }
                                }.awaitAll()
                                .filterNotNull()
                        (bestOfFromLib + searched).distinctBy { it.id }.take(itemLimit)
                    }
                val moreLikeDef =
                    async {
                        anchorArtists
                            .take(3)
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
                                    ArtistMoreLikeGroup(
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
                        val keywords = contextualDayTimeKeywords(nowTime.hour)
                        val fromLib =
                            uniqueLibPlaylists.filter { pl ->
                                val lower = pl.name.lowercase(Locale.ROOT)
                                keywords.any { lower.contains(it) }
                            }
                        if (fromLib.size >= 4) {
                            fromLib.take(itemLimit)
                        } else {
                            val searched =
                                contextualDayTimeQueries(nowTime.hour)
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
        val moreLikeSummary =
            moreLikeGroups.joinToString("; ") { g ->
                "(artistName=${g.anchorArtist.name}, playlistsCount=${g.playlists.size}, relatedArtistsCount=${g.relatedArtists.size})"
            }
        logSync(
            "D",
            "home enrichedShelves madeForYou=${madeForYouPlaylists.size} topMix=${topMixPlaylists.size} bestOf=${bestOfArtistsPlaylists.size} contextual=${contextualPlaylists.size} moreLike=[$moreLikeSummary]",
        )

        val allKnownPlaylists =
            buildMap {
                putAll(playlistsByUri)
                extraRecentPlaylists.forEach { pl ->
                    val key = pl.uri ?: "spotify:playlist:${pl.id}"
                    put(key, pl)
                }
            }

        return assembleSpclientHomeFeed(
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
            val raw =
                SpotifySearchApi
                    .search(query = query, types = listOf("playlist"), limit = limit)
                    .getOrNull()
                    ?.playlists
                    ?.items
                    .orEmpty()
            val filtered = raw.filter(::isSpotifyOwnedPlaylist)
            val sample =
                raw.take(3).joinToString("; ") { pl ->
                    "(idPrefix=${pl.id.take(10)}, ownerId=${pl.owner?.id}, ownerName=${pl.owner?.displayName}, name=${pl.name.take(30)})"
                }
            logSync(
                "D",
                "searchOfficialPlaylists query=$query rawCount=${raw.size} afterOwnerFilterCount=${filtered.size} sample=[$sample]",
            )
            filtered
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            if ((e as? SpotifyException)?.statusCode == 401) throw e
            emptyList()
        }

    internal fun assembleSpclientHomeFeed(
        recentTargetContexts: List<RecentlyPlayedContext>,
        allKnownPlaylists: Map<String, SpotifyPlaylist>,
        hydratedAlbums: Map<String, SpotifyAlbum>,
        hydratedArtists: Map<String, SpotifyArtist>,
        madeForYouPlaylists: List<SpotifyPlaylist>,
        userPlaylists: List<SpotifyPlaylist>,
        stationPlaylists: List<SpotifyPlaylist>,
        savedAlbumUris: List<String>,
        topArtistsUris: List<String>,
        topMixPlaylists: List<SpotifyPlaylist> = emptyList(),
        bestOfArtistsPlaylists: List<SpotifyPlaylist> = emptyList(),
        moreLikeGroups: List<ArtistMoreLikeGroup> = emptyList(),
        contextualPlaylists: List<SpotifyPlaylist> = emptyList(),
        dayOfWeek: Int = LocalDate.now().dayOfWeek.value,
        hourOfDay: Int = LocalTime.now().hour,
    ): SpotifyHomeFeed {
        val seenUris = HashSet<String>()
        val seenTitleKeys = HashSet<String>()

        fun dedupeItems(items: List<SpotifyHomeFeedItem>): List<SpotifyHomeFeedItem> =
            items.filter { item ->
                val canonicalUri = SpotifySpclientMetadata.canonicalMusicUri(item.uri) ?: item.uri
                val titleKey = itemTitleKey(item)
                val uriAdded = seenUris.add(canonicalUri)
                val titleAdded = titleKey == null || seenTitleKeys.add(titleKey)
                if (uriAdded && titleAdded) {
                    true
                } else {
                    if (uriAdded) seenUris.remove(canonicalUri)
                    if (titleAdded && titleKey != null) seenTitleKeys.remove(titleKey)
                    false
                }
            }

        val madeForYouItems = madeForYouPlaylists.map(::toHomePlaylistItem)
        val topMixItems = topMixPlaylists.map(::toHomePlaylistItem)
        val contextualItems = contextualPlaylists.map(::toHomePlaylistItem)
        val bestOfItems = bestOfArtistsPlaylists.map(::toHomePlaylistItem)
        val userPlaylistItems = userPlaylists.map(::toHomePlaylistItem)
        val stationItems = stationPlaylists.map(::toHomePlaylistItem)
        val albumItems = savedAlbumUris.mapNotNull { uri -> hydratedAlbums[uri]?.toHomeAlbumItem(uri) }
        val artistItems = topArtistsUris.mapNotNull { uri -> hydratedArtists[uri]?.toHomeArtistItem(uri) }

        val hydratedRecentItems =
            recentTargetContexts
                .mapNotNull { ctx ->
                    when {
                        ctx.uri.startsWith("spotify:playlist:") -> allKnownPlaylists[ctx.uri]?.let(::toHomePlaylistItem)
                        ctx.uri.startsWith("spotify:album:") -> hydratedAlbums[ctx.uri]?.toHomeAlbumItem(ctx.uri)
                        ctx.uri.startsWith("spotify:artist:") -> hydratedArtists[ctx.uri]?.toHomeArtistItem(ctx.uri)
                        else -> null
                    }
                }.take(8)
        val rawRecentItems =
            if (hydratedRecentItems.isNotEmpty()) {
                hydratedRecentItems
            } else {
                ((madeForYouItems + userPlaylistItems).take(4) + albumItems.take(4)).take(8)
            }

        val sections =
            buildList {
                fun addSection(
                    sectionUri: String,
                    title: String?,
                    typename: String,
                    candidates: List<SpotifyHomeFeedItem>,
                    cap: Int? = null,
                ) {
                    val deduped = dedupeItems(candidates).let { if (cap != null) it.take(cap) else it }
                    logSync(
                        "D",
                        "assembleSection sectionUri=$sectionUri candidatesCount=${candidates.size} dedupedCount=${deduped.size}",
                    )
                    if (deduped.isEmpty()) return
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = sectionUri,
                            title = title,
                            typename = typename,
                            totalCount = deduped.size,
                            items = deduped,
                        ),
                    )
                }

                addSection(
                    sectionUri = "spotify:section:recent",
                    title = null,
                    typename = "HomeShortsSectionData",
                    candidates = rawRecentItems,
                    cap = 8,
                )
                addSection(
                    sectionUri = "spotify:section:made_for_you",
                    title = "Made For You",
                    typename = "HomeGenericSectionData",
                    candidates = madeForYouItems,
                )
                addSection(
                    sectionUri = "spotify:section:top_mixes",
                    title = "Your Top Mixes",
                    typename = "HomeGenericSectionData",
                    candidates = topMixItems,
                )
                addSection(
                    sectionUri = "spotify:section:contextual_day_time",
                    title = contextualDayTimeTitle(dayOfWeek, hourOfDay),
                    typename = "HomeGenericSectionData",
                    candidates = contextualItems,
                )
                addSection(
                    sectionUri = "spotify:section:best_of_artists",
                    title = "Best of Artists",
                    typename = "HomeGenericSectionData",
                    candidates = bestOfItems,
                )
                moreLikeGroups.take(3).forEach { group ->
                    val mixed =
                        group.playlists.map(::toHomePlaylistItem) +
                            group.relatedArtists.map { artist ->
                                artist.toHomeArtistItem(artist.uri ?: "spotify:artist:${artist.id}")
                            }
                    addSection(
                        sectionUri = "spotify:section:more_like_${group.anchorArtist.id}",
                        title = "More Like ${group.anchorArtist.name}",
                        typename = "HomeGenericSectionData",
                        candidates = mixed,
                    )
                }
                addSection(
                    sectionUri = "spotify:section:stations",
                    title = "Recommended Stations",
                    typename = "HomeGenericSectionData",
                    candidates = stationItems,
                )
                addSection(
                    sectionUri = "spotify:section:playlists",
                    title = "Your Playlists",
                    typename = "HomeGenericSectionData",
                    candidates = userPlaylistItems,
                )
                addSection(
                    sectionUri = "spotify:section:artists",
                    title = "Your Favorite Artists",
                    typename = "HomeGenericSectionData",
                    candidates = artistItems,
                )
                addSection(
                    sectionUri = "spotify:section:albums",
                    title = "Saved Albums",
                    typename = "HomeGenericSectionData",
                    candidates = albumItems,
                )
            }

        return SpotifyHomeFeed(
            greeting = null,
            sections = sections,
        )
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
            val normName = normalizeDedupeKey(album.name)
            val normArtist = normalizeDedupeKey(album.artists.firstOrNull()?.name.orEmpty())
            if (normName.isNotEmpty() && !seenNameArtists.add("$normName\u0000$normArtist")) {
                return@filter false
            }
            true
        }
    }

    private fun isSpotifyOwnedPlaylist(playlist: SpotifyPlaylist): Boolean =
        playlist.owner?.id.equals("spotify", ignoreCase = true) ||
            playlist.owner?.displayName.equals("Spotify", ignoreCase = true)

    internal fun isMadeForYouPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!isSpotifyOwnedPlaylist(playlist)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return MADE_FOR_YOU_PATTERNS.any { normalized.contains(it) }
    }

    internal fun isTopMixPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!isSpotifyOwnedPlaylist(playlist)) return false
        if (isMadeForYouPlaylist(playlist) || isBestOfArtistPlaylist(playlist)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return normalized.endsWith(" mix") || normalized.contains(" mix ")
    }

    internal fun isBestOfArtistPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!isSpotifyOwnedPlaylist(playlist)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return normalized.startsWith("this is ")
    }

    internal fun contextualDayTimeTitle(
        dayOfWeek: Int,
        hourOfDay: Int,
    ): String {
        val safeDay = ((dayOfWeek - 1).mod(7)) + 1
        val weekday = DayOfWeek.of(safeDay).getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val period =
            when (hourOfDay.mod(24)) {
                in 5..11 -> "morning"
                in 12..17 -> "afternoon"
                else -> "evening"
            }
        return "Soundtrack your $weekday $period"
    }

    private fun contextualDayTimeKeywords(hourOfDay: Int): List<String> =
        when (hourOfDay.mod(24)) {
            in 5..11 -> listOf("morning", "coffee", "wake up", "acoustic", "happy", "sunrise")
            in 12..17 -> listOf("afternoon", "focus", "energy", "work", "upbeat", "pop")
            else -> listOf("evening", "late night", "night", "lofi", "lo-fi", "relax", "chill", "sleep")
        }

    private fun contextualDayTimeQueries(hourOfDay: Int): List<String> =
        when (hourOfDay.mod(24)) {
            in 5..11 -> listOf("morning mix", "coffee chill", "wake up happy")
            in 12..17 -> listOf("afternoon mix", "focus mix", "upbeat energy")
            else -> listOf("evening chill", "late night vibes", "lofi relax")
        }

    internal fun partitionHomePlaylists(
        playlists: List<SpotifyPlaylist>,
        limit: Int,
    ): Pair<List<SpotifyPlaylist>, List<SpotifyPlaylist>> {
        val unique = playlists.distinctBy { it.id }
        val (madeForYou, userOwned) = unique.partition(::isMadeForYouPlaylist)
        return madeForYou.take(limit) to userOwned.take(limit)
    }

    private fun itemTitleKey(item: SpotifyHomeFeedItem): String? {
        val rawTitle =
            when (item) {
                is SpotifyHomeFeedItem.Playlist -> item.name
                is SpotifyHomeFeedItem.Album -> item.name
                is SpotifyHomeFeedItem.Artist -> item.name
            }
        val norm = normalizeDedupeKey(rawTitle)
        if (norm.isEmpty()) return null
        val kind =
            when (item) {
                is SpotifyHomeFeedItem.Playlist -> "playlist"
                is SpotifyHomeFeedItem.Album -> "album"
                is SpotifyHomeFeedItem.Artist -> "artist"
            }
        return "$kind:$norm"
    }

    internal fun deduplicateStationUris(uris: List<String?>): List<String> =
        uris
            .mapNotNull { raw ->
                val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                SpotifySpclientMetadata.canonicalMusicUri(trimmed) ?: trimmed
            }.filter { it.startsWith("spotify:playlist:") }
            .distinct()

    internal fun selectDiverseStationSeeds(
        trackUris: List<String>,
        artistUris: List<String>,
        maxSeeds: Int = 6,
    ): List<String> {
        val result = LinkedHashSet<String>()
        val maxLen = maxOf(trackUris.size, artistUris.size)
        for (i in 0 until maxLen) {
            if (result.size >= maxSeeds) break
            trackUris.getOrNull(i)?.let { result.add(it) }
            if (result.size >= maxSeeds) break
            artistUris.getOrNull(i)?.let { result.add(it) }
        }
        return result.toList()
    }

    private fun normalizeDedupeKey(value: String): String =
        value.trim().replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)

    private fun toHomePlaylistItem(pl: SpotifyPlaylist): SpotifyHomeFeedItem.Playlist =
        SpotifyHomeFeedItem.Playlist(
            uri = pl.uri ?: "spotify:playlist:${pl.id}",
            id = pl.id,
            name = pl.name,
            description = pl.description,
            format = null,
            totalCount = pl.tracks?.total ?: 0,
            imageUrl = pl.images.firstOrNull()?.url,
            extractedColorHex = null,
            ownerName = pl.owner?.displayName ?: pl.owner?.id,
            madeForUsername = null,
            images = pl.images,
        )

    private fun SpotifyAlbum.toHomeAlbumItem(fallbackUri: String): SpotifyHomeFeedItem.Album =
        SpotifyHomeFeedItem.Album(
            uri = uri ?: fallbackUri,
            id = id,
            name = name,
            albumType = albumType,
            artists = artists,
            imageUrl = images.firstOrNull()?.url,
            images = images,
        )

    private fun SpotifyArtist.toHomeArtistItem(fallbackUri: String): SpotifyHomeFeedItem.Artist =
        SpotifyHomeFeedItem.Artist(
            uri = uri ?: fallbackUri,
            id = id,
            name = name,
            imageUrl = images.firstOrNull()?.url,
            images = images,
        )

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

    internal data class ArtistMoreLikeGroup(
        val anchorArtist: SpotifyArtist,
        val playlists: List<SpotifyPlaylist> = emptyList(),
        val relatedArtists: List<SpotifyArtist> = emptyList(),
    )

    private data class HomeEnrichedShelves(
        val madeForYou: List<SpotifyPlaylist>,
        val topMixes: List<SpotifyPlaylist>,
        val bestOfArtists: List<SpotifyPlaylist>,
        val moreLikeGroups: List<ArtistMoreLikeGroup>,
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
