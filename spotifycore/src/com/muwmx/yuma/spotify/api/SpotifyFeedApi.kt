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
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import moe.rukamori.archivetune.spotify.NewReleasesResponse
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifyParsers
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
import java.util.Locale
import java.util.UUID

object SpotifyFeedApi {
    @Volatile
    var logger: ((level: String, message: String) -> Unit)? = null

    private fun logFeed(
        level: String,
        message: String,
    ) {
        logger?.invoke(level, message) ?: SpotifyGraphqlClient.log(level, "SpotifyFeed: $message")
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
            try {
                logFeed("D", "newReleases: GQL queryWhatsNewFeed limit=$limit offset=$offset")
                val vars =
                    buildJsonObject {
                        put("offset", offset)
                        put("limit", limit)
                        put("onlyUnPlayedItems", false)
                        putJsonArray("includedContentTypes") { add("ALBUM") }
                    }
                val response =
                    SpotifyGraphqlClient.graphqlPost(
                        operationName = "queryWhatsNewFeed",
                        variables = vars,
                    )
                val decoded = parseWhatsNewFeedResponse(response, limit, offset)
                logFeed(
                    "I",
                    "newReleases: GQL ok albums=${decoded.albums?.items?.size ?: 0} total=${decoded.albums?.total ?: 0}",
                )
                decoded
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val status = (e as? SpotifyException)?.statusCode?.toString() ?: "error"
                val detail = e.message?.take(200).orEmpty()
                logFeed("W", "newReleases: GQL failed status=$status msg=$detail, falling back to spclient")
                val fallback = newReleasesViaSpclient(limit, offset)
                logFeed("I", "newReleases: spclient fallback albums=${fallback.albums?.items?.size ?: 0}")
                fallback
            }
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
        val (artistUris, collectionUris) =
            coroutineScope {
                val artists = async { SpotifyLibraryQueryApi.fetchCollectionUris(username, "artist") }
                val collection = async { SpotifyLibraryQueryApi.fetchCollectionUris(username, "collection") }
                artists.await().filter { it.startsWith("spotify:artist:") } to
                    collection.await().filter { it.startsWith("spotify:album:") }
            }

        val sampledArtists = artistUris.take(8)
        val artistMeta = SpotifySpclientMetadata.fetchMetadata(sampledArtists)
        val releaseUris =
            buildList {
                sampledArtists.forEach { artistUri ->
                    val raw = artistMeta[artistUri] ?: return@forEach
                    val proto = SpotifyProto(raw)
                    listOf(5, 6).forEach { field ->
                        proto.messages(field).flatMap { it.messages(1) }.forEach { album ->
                            SpotifySpclientMetadata.gidUri("album", album.bytes(1))?.let(::add)
                        }
                    }
                }
                addAll(collectionUris)
            }.distinct()

        val pageUris =
            if (offset >= releaseUris.size) emptyList()
            else releaseUris.drop(offset.coerceAtLeast(0)).take(limit.coerceAtLeast(1) * 3)
        val hydrated = SpotifySpclientMetadata.hydrateAlbums(pageUris)
        val albums =
            deduplicateAlbums(
                pageUris
                    .mapNotNull { hydrated[it] }
                    .sortedByDescending { it.releaseDate.orEmpty() },
            ).take(limit)

        return NewReleasesResponse(
            albums =
                SpotifyPaging(
                    items = albums,
                    total = releaseUris.size,
                    limit = limit,
                    offset = offset,
                ),
        )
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
            val accessToken = SpotifyGraphqlClient.accessToken
            logFeed(
                "D",
                "[SpotifyHomeDiag] home() entry: sectionItemsLimit=$sectionItemsLimit timeZone=$timeZone hasAccessToken=${!accessToken.isNullOrBlank()} accessTokenLen=${accessToken?.length ?: 0}",
            )
            try {
                logFeed("D", "home: GQL request timeZone=$timeZone limit=$sectionItemsLimit")
                val vars = buildHomeVariables(sectionItemsLimit = sectionItemsLimit, timeZone = timeZone)
                val response =
                    SpotifyGraphqlClient.graphqlPost(
                        operationName = "home",
                        variables = vars,
                    )
                val feed = parseGqlHomeResponse(response)
                val titles = feed.sections.mapNotNull { it.title }.joinToString(", ")
                logFeed("I", "home: GQL ok greeting=${feed.greeting != null} sections=${feed.sections.size} titles=[$titles]")
                feed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logFeed(
                    "E",
                    "[SpotifyHomeDiag] home() GQL exception -> spclient fallback: class=${e::class.qualifiedName} msg=${e.message} stack=${e.stackTraceToString().take(800)}",
                )
                val status = (e as? SpotifyException)?.statusCode?.toString() ?: "error"
                val detail = e.message?.take(200).orEmpty()
                logFeed("W", "home: GQL failed status=$status msg=$detail, falling back to spclient")
                val fallback = homeViaSpclient(sectionItemsLimit)
                val titles = fallback.sections.mapNotNull { it.title }.joinToString(", ")
                logFeed("I", "home: spclient fallback sections=${fallback.sections.size} titles=[$titles]")
                fallback
            }
        }

    internal fun parseGqlHomeResponse(response: JsonObject): SpotifyHomeFeed {
        val homeData =
            response.obj("data")?.obj("home")
                ?: throw SpotifyException(500, "Invalid home response")

        val greeting = homeData.obj("greeting")?.str("transformedLabel")
        val homeChipsCount = homeData.obj("homeChips")?.arr("items")?.size ?: homeData.arr("homeChips")?.size ?: 0
        val sectionElements =
            homeData
                .obj("sectionContainer")
                ?.obj("sections")
                ?.arr("items")
                ?: run {
                    logFeed(
                        "W",
                        "[SpotifyHomeDiag] parseGqlHomeResponse: greeting=$greeting homeChips=$homeChipsCount rawSections=0 parsedSections=0 skippedSections=0 totalItems=0 (no sectionContainer.sections.items)",
                    )
                    return SpotifyHomeFeed(greeting = greeting, sections = emptyList())
                }

        val sections =
            sectionElements.mapNotNull { elem ->
                SpotifyParsers.parseHomeSection(elem.jsonObject)
            }
        val parsedCount = sections.size
        val skippedCount = sectionElements.size - parsedCount
        val totalItems = sections.sumOf { it.items.size }
        logFeed(
            "D",
            "[SpotifyHomeDiag] parseGqlHomeResponse: greeting=$greeting homeChips=$homeChipsCount rawSections=${sectionElements.size} parsedSections=$parsedCount skippedSections=$skippedCount totalItems=$totalItems",
        )
        return SpotifyHomeFeed(greeting = greeting, sections = sections)
    }

    private suspend fun homeViaSpclient(sectionItemsLimit: Int): SpotifyHomeFeed {
        val username = SpotifySpclientTransport.requireUsername()
        val itemLimit = sectionItemsLimit.coerceIn(1, 30)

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

        val (madeForYouPlaylists, userPlaylists) = partitionHomePlaylists(playlistsPage.items, itemLimit)
        val playlistsByUri =
            playlistsPage.items.associateBy { pl ->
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
                    }
                HomeHydratedData(
                    artists = artistsDef.await(),
                    albums = albumsDef.await(),
                    extraPlaylists = extraPlaylistsDef.await(),
                    stations = stationsDef.await(),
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

        val madeForYouItems = madeForYouPlaylists.map(::toHomePlaylistItem)
        val userPlaylistItems = userPlaylists.map(::toHomePlaylistItem)
        val stationItems = stationPlaylists.map(::toHomePlaylistItem)
        val albumItems = savedAlbumUris.mapNotNull { uri -> hydratedAlbums[uri]?.toHomeAlbumItem(uri) }
        val artistItems = topArtistsUris.mapNotNull { uri -> hydratedArtists[uri]?.toHomeArtistItem(uri) }

        val hydratedRecentItems =
            recentTargetContexts.mapNotNull { ctx ->
                when {
                    ctx.uri.startsWith("spotify:playlist:") -> allKnownPlaylists[ctx.uri]?.let(::toHomePlaylistItem)
                    ctx.uri.startsWith("spotify:album:") -> hydratedAlbums[ctx.uri]?.toHomeAlbumItem(ctx.uri)
                    ctx.uri.startsWith("spotify:artist:") -> hydratedArtists[ctx.uri]?.toHomeArtistItem(ctx.uri)
                    else -> null
                }
            }
        val recentItems =
            if (hydratedRecentItems.isNotEmpty()) {
                hydratedRecentItems
            } else {
                ((madeForYouItems + userPlaylistItems).take(4) + albumItems.take(4)).take(8)
            }

        val sections =
            buildList {
                if (recentItems.isNotEmpty()) {
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = "spotify:section:recent",
                            title = null,
                            typename = "HomeShortsSectionData",
                            totalCount = recentItems.size,
                            items = recentItems,
                        ),
                    )
                }
                if (madeForYouItems.isNotEmpty()) {
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = "spotify:section:made_for_you",
                            title = "Made For You",
                            typename = "HomeGenericSectionData",
                            totalCount = madeForYouItems.size,
                            items = madeForYouItems,
                        ),
                    )
                }
                if (stationItems.isNotEmpty()) {
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = "spotify:section:stations",
                            title = "Recommended Stations",
                            typename = "HomeGenericSectionData",
                            totalCount = stationItems.size,
                            items = stationItems,
                        ),
                    )
                }
                if (userPlaylistItems.isNotEmpty()) {
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = "spotify:section:playlists",
                            title = "Your Playlists",
                            typename = "HomeGenericSectionData",
                            totalCount = userPlaylistItems.size,
                            items = userPlaylistItems,
                        ),
                    )
                }
                if (artistItems.isNotEmpty()) {
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = "spotify:section:artists",
                            title = "Your Artists",
                            typename = "HomeGenericSectionData",
                            totalCount = artistItems.size,
                            items = artistItems,
                        ),
                    )
                }
                if (albumItems.isNotEmpty()) {
                    add(
                        SpotifyHomeFeedSection(
                            sectionUri = "spotify:section:albums",
                            title = "Saved Albums",
                            typename = "HomeGenericSectionData",
                            totalCount = albumItems.size,
                            items = albumItems,
                        ),
                    )
                }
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

    internal fun isMadeForYouPlaylist(playlist: SpotifyPlaylist): Boolean {
        if (!playlist.owner?.id.equals("spotify", ignoreCase = true)) return false
        val normalized = playlist.name.trim().lowercase(Locale.ROOT)
        return MADE_FOR_YOU_PATTERNS.any { normalized.contains(it) } || normalized.endsWith(" mix")
    }

    internal fun partitionHomePlaylists(
        playlists: List<SpotifyPlaylist>,
        limit: Int,
    ): Pair<List<SpotifyPlaylist>, List<SpotifyPlaylist>> {
        val unique = playlists.distinctBy { it.id }
        val (madeForYou, userOwned) = unique.partition(::isMadeForYouPlaylist)
        return madeForYou.take(limit) to userOwned.take(limit)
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
