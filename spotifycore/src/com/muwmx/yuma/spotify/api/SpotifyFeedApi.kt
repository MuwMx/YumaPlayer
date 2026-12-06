/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.jsonObject
import moe.rukamori.archivetune.spotify.NewReleasesResponse
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeed
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedItem
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedSection
import moe.rukamori.archivetune.spotify.models.SpotifyPaging
import moe.rukamori.archivetune.spotify.models.SpotifyRecommendationSeed
import moe.rukamori.archivetune.spotify.models.SpotifyRecommendations
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import moe.rukamori.archivetune.spotify.str
import java.net.URLEncoder

object SpotifyFeedApi {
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
                else releaseUris.drop(offset.coerceAtLeast(0)).take(limit.coerceAtLeast(1) * 2)
            val hydrated = SpotifySpclientMetadata.hydrateAlbums(pageUris)
            val albums =
                pageUris
                    .mapNotNull { hydrated[it] }
                    .sortedByDescending { it.releaseDate.orEmpty() }
                    .take(limit)

            NewReleasesResponse(
                albums =
                    SpotifyPaging(
                        items = albums,
                        total = releaseUris.size,
                        limit = limit,
                        offset = offset,
                    ),
            )
        }

    suspend fun home(
        sectionItemsLimit: Int = 10,
        timeZone: String =
            java.util.TimeZone
                .getDefault()
                .id,
    ): Result<SpotifyHomeFeed> =
        runCatching {
            val username = SpotifySpclientTransport.requireUsername()
            val itemLimit = sectionItemsLimit.coerceIn(1, 30)

            val (playlistsPage, artistUris, collectionUris) =
                coroutineScope {
                    val playlistsDeferred = async { SpotifyPlaylistQueryApi.myPlaylists(limit = itemLimit, offset = 0).getOrThrow() }
                    val artistsDeferred = async {
                        runCatching { SpotifyLibraryQueryApi.fetchCollectionUris(username, "artist") }.getOrElse { e ->
                            if ((e as? SpotifyException)?.statusCode == 401) throw e
                            emptyList()
                        }
                    }
                    val collectionDeferred = async {
                        runCatching { SpotifyLibraryQueryApi.fetchCollectionUris(username, "collection") }.getOrElse { e ->
                            if ((e as? SpotifyException)?.statusCode == 401) throw e
                            emptyList()
                        }
                    }
                    Triple(playlistsDeferred.await(), artistsDeferred.await(), collectionDeferred.await())
                }

            val topArtistsUris = artistUris.filter { it.startsWith("spotify:artist:") }.take(itemLimit)
            val savedAlbumUris = collectionUris.filter { it.startsWith("spotify:album:") }.take(itemLimit)
            val seedUri =
                collectionUris.firstOrNull { it.startsWith("spotify:track:") }
                    ?: topArtistsUris.firstOrNull()

            val (hydratedArtists, hydratedAlbums, mixPlaylist) =
                coroutineScope {
                    val artistsDef = async { SpotifySpclientMetadata.hydrateArtists(topArtistsUris) }
                    val albumsDef = async { SpotifySpclientMetadata.hydrateAlbums(savedAlbumUris) }
                    val mixDef =
                        async {
                            seedUri?.let { seed ->
                                runCatching {
                                    val mixUri = fetchInspiredMixPlaylistUri(seed) ?: return@runCatching null
                                    SpotifyPlaylistQueryApi.playlist(mixUri.substringAfterLast(':')).getOrNull()
                                }.getOrNull()
                            }
                        }
                    Triple(artistsDef.await(), albumsDef.await(), mixDef.await())
                }

            val playlistItems =
                (listOfNotNull(mixPlaylist) + playlistsPage.items)
                    .distinctBy { it.id }
                    .take(itemLimit)
                    .map { pl ->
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
                    }

            val albumItems =
                savedAlbumUris.mapNotNull { uri ->
                    val album = hydratedAlbums[uri] ?: return@mapNotNull null
                    SpotifyHomeFeedItem.Album(
                        uri = album.uri ?: uri,
                        id = album.id,
                        name = album.name,
                        albumType = album.albumType,
                        artists = album.artists,
                        imageUrl = album.images.firstOrNull()?.url,
                        images = album.images,
                    )
                }

            val artistItems =
                topArtistsUris.mapNotNull { uri ->
                    val artist = hydratedArtists[uri] ?: return@mapNotNull null
                    SpotifyHomeFeedItem.Artist(
                        uri = artist.uri ?: uri,
                        id = artist.id,
                        name = artist.name,
                        imageUrl = artist.images.firstOrNull()?.url,
                        images = artist.images,
                    )
                }

            val sections =
                buildList {
                    val recentMix = (playlistItems.take(4) + albumItems.take(4)).take(8)
                    if (recentMix.isNotEmpty()) {
                        add(
                            SpotifyHomeFeedSection(
                                sectionUri = "spotify:section:recent",
                                title = null,
                                typename = "HomeShortsSectionData",
                                totalCount = recentMix.size,
                                items = recentMix,
                            ),
                        )
                    }
                    if (playlistItems.isNotEmpty()) {
                        add(
                            SpotifyHomeFeedSection(
                                sectionUri = "spotify:section:playlists",
                                title = "Your Playlists",
                                typename = "HomeGenericSectionData",
                                totalCount = playlistItems.size,
                                items = playlistItems,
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

            SpotifyHomeFeed(
                greeting = null,
                sections = sections,
            )
        }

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
