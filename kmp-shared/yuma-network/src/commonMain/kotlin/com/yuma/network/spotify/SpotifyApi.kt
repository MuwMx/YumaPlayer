package com.yuma.network.spotify

import com.yuma.domain.model.*
import com.yuma.domain.repository.SpotifyAuthToken
import com.yuma.network.ApiClients
import io.ktor.client.call.get
import io.ktor.client.call.post
import io.ktor.client.plugins.auth.providers.bearer.BearerTokenCredentials
import io.ktor.client.request.forms.formUrlEncode
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Spotify API Client - Ported from Yuma's spotifycore and Zero Music
 * Supports both anonymous (embed) and authenticated (sp_dc) access
 */
class SpotifyApi(
    private val dispatcher: CoroutineDispatcher,
    private val tokenProvider: () -> SpotifyAuthToken?,
) {

    private val client = ApiClients.spotifyClient(tokenProvider, dispatcher)
    private val genericClient = ApiClients.genericClient(dispatcher)

    // Pathfinder GraphQL persisted query hashes (from Zero Music)
    private object PathfinderHashes {
        const val FETCH_PLAYLIST = "21ea11a6ac75a5f3e01fd365d29c18e0a4a8b7dc09f89bbb5d73910190c6acaf"
        const val GET_ALBUM = "0b6ce3511e1b02e4a40fa95440f992acbe85080eb308af9194322d708fc1914f"
    }

    // Anonymous session via embed page
    suspend fun getAnonymousSession(type: String, id: String): Result<AnonymousSession> = withContext(dispatcher) {
        try {
            val response = genericClient.get("https://open.spotify.com/embed/$type/$id") {
                header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                header("Accept", "text/html")
            }

            if (response.status == HttpStatusCode.OK) {
                val html = response.bodyAsText()
                val accessToken = extractAccessToken(html)
                val entity = extractEntity(html)
                Result.success(AnonymousSession(accessToken, entity))
            } else {
                Result.failure(Exception("Embed page failed: ${response.status}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Resolve Spotify URL (playlist, album, track)
    suspend fun resolveSpotifyUrl(url: String): Result<ResolvedSpotifyContent> = withContext(dispatcher) {
        val parsed = parseSpotifyUrl(url) ?: return Result.failure(Exception("Invalid Spotify URL"))
        val (type, id) = parsed

        val session = getAnonymousSession(type, id)
        if (session.isFailure) return Result.failure(session.exceptionOrNull()!!)

        val accessToken = session.getOrNull()?.accessToken

        return when (type) {
            "playlist" -> resolvePlaylist(id, accessToken)
            "album" -> resolveAlbum(id, accessToken)
            "track" -> resolveTrack(id, accessToken)
            else -> Result.failure(Exception("Unsupported Spotify type: $type"))
        }
    }

    // Playlist resolution with Pathfinder fallback for >313 tracks
    private suspend fun resolvePlaylist(playlistId: String, accessToken: String?): Result<ResolvedSpotifyContent> = withContext(dispatcher) {
        var tracks = mutableListOf<SpotifyTrack>()
        var resolvedTitle = "Spotify Playlist"
        var totalTracks = 0
        var isrcMatchRate = 0

        // Try Web API first
        if (accessToken != null) {
            try {
                val metaResponse = client.get("https://api.spotify.com/v1/playlists/$playlistId") {
                    parameter("fields", "name,tracks(total)")
                }
                if (metaResponse.status == HttpStatusCode.OK) {
                    val meta = Json { ignoreUnknownKeys = true }.decodeFromString<PlaylistMeta>(metaResponse.bodyAsText())
                    resolvedTitle = meta.name
                    totalTracks = meta.tracks?.total ?: 0
                }
            } catch (e: Exception) {
                // Fall through to Pathfinder
            }

            if (totalTracks > 0) {
                val limit = 100
                val maxTracks = minOf(totalTracks, 2000)
                val offsets = (0 until maxTracks step limit).toList()

                // Fetch in chunks of 3 concurrent requests
                val chunkedOffsets = offsets.chunked(3)
                val allItems = mutableListOf<PlaylistTrackItem>()

                for (chunk in chunkedOffsets) {
                    val pages = chunk.map { offset ->
                        client.get("https://api.spotify.com/v1/playlists/$playlistId/tracks") {
                            parameter("offset", offset)
                            parameter("limit", limit)
                        }.execute()
                    }.awaitAll()

                    for (page in pages) {
                        if (page.status == HttpStatusCode.OK) {
                            val json = Json { ignoreUnknownKeys = true }.decodeFromString<PlaylistTracksResponse>(page.bodyAsText())
                            allItems.addAll(json.items)
                        }
                    }
                }

                tracks = allItems.mapNotNull { it.track?.let { formatSpotifyTrack(it, sanitizeFilename(resolvedTitle)) } }

                // If Web API missed tracks, try Pathfinder
                if (tracks.size < minOf(totalTracks, 2000) - 5) {
                    val pathfinderTracks = resolveSpotifyPathfinder("playlist", playlistId, accessToken)
                    if (pathfinderTracks.isSuccess && pathfinderTracks.getOrNull()!!.size > tracks.size) {
                        tracks = pathfinderTracks.getOrNull()!!
                        resolvedTitle = pathfinderTracks.getOrNull()!!.firstOrNull()?.album ?: resolvedTitle
                    }
                }
            }
        }

        // Fallback to embed data if no access token
        if (tracks.isEmpty()) {
            val embedSession = getAnonymousSession("playlist", playlistId)
            if (embedSession.isSuccess) {
                val entity = embedSession.getOrNull()?.entity
                if (entity?.trackList != null) {
                    resolvedTitle = entity.name ?: resolvedTitle
                    tracks = entity.trackList!!.mapIndexed { idx, item ->
                        formatSpotifyTrack(
                            SpotifyTrack(
                                id = item.uri?.split(":").last() ?: "emb-$idx",
                                name = item.title,
                                artists = listOf(SpotifyArtist(name = item.subtitle ?: "Unknown Artist")),
                                album = SpotifyAlbum(name = resolvedTitle, images = entity.visualIdentity?.image?.firstOrNull()?.url?.let { listOf(SpotifyImage(url = it)) } ?: emptyList()),
                                duration_ms = item.duration ?: 180000,
                            ),
                            sanitizeFilename(resolvedTitle)
                        )
                    }
                }
            }
        }

        val withIsrc = tracks.count { it.isrc != null }
        isrcMatchRate = if (tracks.isNotEmpty()) (withIsrc * 100 / tracks.size) else 0

        Result.success(ResolvedSpotifyContent(
            url = url,
            service = SourceService.SPOTIFY,
            title = resolvedTitle,
            isPlaylist = true,
            tracks = tracks,
            isrcMatchRate = isrcMatchRate,
        ))
    }

    // Album resolution
    private suspend fun resolveAlbum(albumId: String, accessToken: String?): Result<ResolvedSpotifyContent> = withContext(dispatcher) {
        val token = accessToken ?: return Result.failure(Exception("Album requires authentication"))

        // Try Pathfinder first (handles all cases)
        val pathfinderResult = resolveSpotifyPathfinder("album", albumId, token)
        if (pathfinderResult.isSuccess) {
            val pfTracks = pathfinderResult.getOrNull()!!
            return Result.success(ResolvedSpotifyContent(
                url = "https://open.spotify.com/album/$albumId",
                service = SourceService.SPOTIFY,
                title = pfTracks.firstOrNull()?.album ?: "Spotify Album",
                isPlaylist = true,
                tracks = pfTracks,
                isrcMatchRate = 95,
            ))
        }

        // Fallback to Web API
        try {
            val response = client.get("https://api.spotify.com/v1/albums/$albumId")
            if (response.status == HttpStatusCode.OK) {
                val album = Json { ignoreUnknownKeys = true }.decodeFromString<SpotifyAlbumFull>(response.bodyAsText())
                val batchFolder = sanitizeFilename(album.name)
                val tracks = album.tracks?.items?.mapNotNull { formatSpotifyTrack(it.copy(album = album), batchFolder) } ?: emptyList()

                return Result.success(ResolvedSpotifyContent(
                    url = "https://open.spotify.com/album/$albumId",
                    service = SourceService.SPOTIFY,
                    title = album.name,
                    isPlaylist = true,
                    tracks = tracks,
                    isrcMatchRate = 95,
                ))
            }
        } catch (e: Exception) {
            // Ignore
        }
        Result.failure(Exception("Failed to resolve album"))
    }

    // Track resolution
    private suspend fun resolveTrack(trackId: String, accessToken: String?): Result<ResolvedSpotifyContent> = withContext(dispatcher) {
        val token = accessToken ?: return Result.failure(Exception("Track requires authentication"))

        try {
            val response = client.get("https://api.spotify.com/v1/tracks/$trackId")
            if (response.status == HttpStatusCode.OK) {
                val track = Json { ignoreUnknownKeys = true }.decodeFromString<SpotifyTrack>(response.bodyAsText())
                val formatted = formatSpotifyTrack(track, "Spotify Singles")
                return Result.success(ResolvedSpotifyContent(
                    url = "https://open.spotify.com/track/$trackId",
                    service = SourceService.SPOTIFY,
                    title = "${formatted.artist} - ${formatted.title}",
                    isPlaylist = false,
                    tracks = listOf(formatted),
                    isrcMatchRate = if (formatted.isrc != null) 100 else 85,
                ))
            }
        } catch (e: Exception) {
            // Ignore
        }
        Result.failure(Exception("Failed to resolve track"))
    }

    // Pathfinder GraphQL
    private suspend fun resolveSpotifyPathfinder(kind: String, id: String, accessToken: String): Result<List<SpotifyFormattedTrack>> = withContext(dispatcher) {
        val opName = if (kind == "playlist") "fetchPlaylist" else "getAlbum"
        val sha = if (kind == "playlist") PathfinderHashes.FETCH_PLAYLIST else PathfinderHashes.GET_ALBUM

        val tracks = mutableListOf<SpotifyFormattedTrack>()
        var title = "Spotify $kind"
        var offset = 0

        while (offset < 2000) {
            val variables = if (kind == "playlist") {
                mapOf("uri" to "spotify:playlist:$id", "offset" to offset, "limit" to 100, "enableWatchFeedEntrypoint" to false)
            } else {
                mapOf("uri" to "spotify:album:$id", "locale" to "", "offset" to offset, "limit" to 100)
            }

            val response = client.post("https://api-partner.spotify.com/pathfinder/v2/query") {
                contentType(io.ktor.http.ContentType.Application.Json)
                header("Authorization", "Bearer $accessToken")
                header("App-Platform", "WebPlayer")
                setBody(Json { ignoreUnknownKeys = true }.encodeToString(
                    mapOf(
                        "variables" to variables,
                        "operationName" to opName,
                        "extensions" to mapOf("persistedQuery" to mapOf("version" to 1, "sha256Hash" to sha))
                    )
                ))
            }

            if (response.status != HttpStatusCode.OK) break

            val payload = Json { ignoreUnknownKeys = true }.decodeFromString<PathfinderResponse>(response.bodyAsText())
            val dataRoot = payload.data ?: emptyMap()
            val root = if (kind == "playlist") dataRoot["playlistV2"] as? Map<*, *> ?: emptyMap() else dataRoot["albumUnion"] as? Map<*, *> ?: emptyMap()

            if (offset == 0) {
                root["name"]?.let { title = it.toString() }
            }

            val block = if (kind == "playlist") root["content"] as? Map<*, *> ?: emptyMap() else (root["tracksV2"] as? Map<*, *> ?: root["tracks"] as? Map<*, *> ?: emptyMap())
            val total = (block["totalCount"] as? Number)?.toInt() ?: 0
            val items = (block["items"] as? List<*>) ?: emptyList()

            val safeBatchFolder = sanitizeFilename(title)

            for (it in items) {
                val td = if (kind == "playlist") (it as? Map<*, *>)?.get("itemV2")?.get("data") as? Map<*, *> ?: emptyMap() else (it as? Map<*, *>)?.get("track") as? Map<*, *> ?: (it as? Map<*, *>) ?: emptyMap()
                if (kind == "playlist" && td["__typename"] != "Track") continue

                val uri = (td["uri"] as? String) ?: ""
                val tid = if (uri.startsWith("spotify:track:")) uri.split(":").last() else null
                val artistList = ((td["artists"] as? Map<*, *>)?.get("items") as? List<*>)?.mapNotNull { (it as? Map<*, *>)?.get("profile")?.get("name") as? String }?.map { SpotifyArtist(name = it) } ?: emptyList()
                val cov = ((td["albumOfTrack"] as? Map<*, *>)?.get("coverArt") as? Map<*, *>)?.get("sources") as? List<*>?.firstOrNull()?.get("url") as? String ?: ""
                val duration = ((td["trackDuration"] as? Map<*, *>)?.get("totalMilliseconds") as? Number)?.toLong() ?: 180000L

                tracks.add(
                    formatSpotifyTrack(
                        SpotifyTrack(
                            id = tid,
                            name = (td["name"] as? String) ?: "",
                            artists = artistList,
                            album = SpotifyAlbum(name = (td["albumOfTrack"] as? Map<*, *>)?.get("name") as? String ?: title, images = if (cov.isNotEmpty()) listOf(SpotifyImage(url = cov)) else emptyList()),
                            duration_ms = duration.toInt(),
                        ),
                        safeBatchFolder
                    )
                )
            }

            offset += items.size
            if (items.isEmpty() || (total > 0 && offset >= total)) break
        }

        Result.success(tracks)
    }

    // Spotify Catalog Search (authenticated)
    suspend fun search(query: String, market: String = "BR", limit: Int = 20): Result<SpotifySearchResult> = withContext(dispatcher) {
        val token = tokenProvider()?.accessToken ?: return Result.failure(Exception("Not authenticated"))

        try {
            val response = client.get("https://api.spotify.com/v1/search") {
                parameter("q", query)
                parameter("type", "track,album,playlist")
                parameter("market", market)
                parameter("limit", limit)
            }
            if (response.status == HttpStatusCode.OK) {
                val result = Json { ignoreUnknownKeys = true }.decodeFromString<SpotifySearchResponse>(response.bodyAsText())
                Result.success(result)
            } else {
                Result.failure(Exception("Search failed: ${response.status}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Data Classes
    @Serializable
    data class AnonymousSession(val accessToken: String?, val entity: EmbedEntity?)

    @Serializable
    data class EmbedEntity(
        val name: String? = null,
        val trackList: List<EmbedTrack>? = null,
        val visualIdentity: VisualIdentity? = null,
    )

    @Serializable
    data class EmbedTrack(
        val uri: String? = null,
        val title: String? = null,
        val subtitle: String? = null,
        val duration: Int? = null,
    )

    @Serializable
    data class VisualIdentity(
        val image: List<SpotifyImage>? = null,
    )

    @Serializable
    data class ResolvedSpotifyContent(
        val url: String,
        val service: SourceService,
        val title: String,
        val isPlaylist: Boolean,
        val tracks: List<SpotifyFormattedTrack>,
        val isrcMatchRate: Int = 0,
    )

    @Serializable
    data class SpotifyTrack(
        val id: String? = null,
        val name: String,
        val artists: List<SpotifyArtist> = emptyList(),
        val album: SpotifyAlbum = SpotifyAlbum(),
        val duration_ms: Int = 0,
        val external_ids: SpotifyExternalIds? = null,
        val is_local: Boolean = false,
    )

    @Serializable
    data class SpotifyArtist(val name: String)

    @Serializable
    data class SpotifyAlbum(
        val name: String = "",
        val images: List<SpotifyImage> = emptyList(),
        val release_date: String? = null,
        val label: String? = null,
    )

    @Serializable
    data class SpotifyImage(val url: String, val height: Int? = null, val width: Int? = null)

    @Serializable
    data class SpotifyExternalIds(val isrc: String? = null)

    @Serializable
    data class PlaylistMeta(val name: String, val tracks: PlaylistTracksMeta? = null)
    @Serializable
    data class PlaylistTracksMeta(val total: Int = 0)
    @Serializable
    data class PlaylistTrackItem(val track: SpotifyTrack? = null)
    @Serializable
    data class PlaylistTracksResponse(val items: List<PlaylistTrackItem> = emptyList())

    @Serializable
    data class SpotifyAlbumFull(
        val name: String,
        val images: List<SpotifyImage> = emptyList(),
        val release_date: String? = null,
        val label: String? = null,
        val tracks: SpotifyAlbumTracks? = null,
    )
    @Serializable
    data class SpotifyAlbumTracks(val items: List<SpotifyTrack> = emptyList())

    @Serializable
    data class SpotifyFormattedTrack(
        val id: String,
        val spotifyId: String? = null,
        val title: String,
        val artist: String,
        val album: String,
        val durationSec: Int,
        val quality: AudioQuality = AudioQuality.HI_RES_LOSSLESS,
        val formatLabel: String = "Spotify → TIDAL FLAC",
        val bitrateKbps: Int = 1411,
        val sampleRateHz: Int = 44100,
        val bitDepth: Int = 16,
        val sizeMb: Double = 0.0,
        val coverUrl: String? = null,
        val accentColor: String = "#00e5ff",
        val genre: String = "Spotify",
        val isrc: String? = null,
        val batchFolder: String = "",
        val sourceService: SourceService = SourceService.SPOTIFY,
        val addedAt: String = java.time.LocalDate.now().toString(),
        val spectralStatus: String = "unchecked",
        val lyricsSource: String = "lrc",
        val lrcText: String = "",
        val fileName: String = "",
        val credits: SpotifyCredits = SpotifyCredits(),
    )

    @Serializable
    data class SpotifyCredits(
        val producer: String = "",
        val composer: String = "",
        val label: String = "Spotify Catalog",
        val mastering: String = "Match ISRC → TIDAL FLAC",
        val year: Int = java.time.Year.now().value,
        val bpm: Int = 120,
        val replayGainDb: Double = -6.5,
    )

    @Serializable
    data class PathfinderResponse(val data: Map<String, Any?> = emptyMap())

    @Serializable
    data class SpotifySearchResponse(
        val tracks: SpotifySearchTracks? = null,
        val albums: SpotifySearchAlbums? = null,
        val playlists: SpotifySearchPlaylists? = null,
    )
    @Serializable
    data class SpotifySearchTracks(val items: List<SpotifyTrack> = emptyList())
    @Serializable
    data class SpotifySearchAlbums(val items: List<SpotifyAlbum> = emptyList())
    @Serializable
    data class SpotifySearchPlaylists(val items: List<SpotifyPlaylist> = emptyList())
    @Serializable
    data class SpotifyPlaylist(
        val id: String,
        val name: String,
        val owner: SpotifyPlaylistOwner? = null,
        val images: List<SpotifyImage> = emptyList(),
        val tracks: SpotifyPlaylistTracks? = null,
        val external_urls: SpotifyExternalUrls? = null,
    )
    @Serializable
    data class SpotifyPlaylistOwner(val display_name: String? = null)
    @Serializable
    data class SpotifyPlaylistTracks(val total: Int = 0)
    @Serializable
    data class SpotifyExternalUrls(val spotify: String? = null)

    @Serializable
    data class SpotifySearchResult(
        val tracks: List<SpotifyFormattedTrack> = emptyList(),
        val albums: List<SpotifyAlbum> = emptyList(),
        val playlists: List<SpotifyPlaylist> = emptyList(),
        val authenticated: Boolean = false,
    )

    // Helper functions
    private fun parseSpotifyUrl(url: String): Pair<String, String>? {
        val pattern = "open\\.spotify\\.com/(?:intl-[a-z-]+/)?(playlist|album|track)/([A-Za-z0-9]+)".toRegex()
        return pattern.find(url)?.let { (it.groupValues[1] to it.groupValues[2]) }
    }

    private fun extractAccessToken(html: String): String? {
        // Try __NEXT_DATA__
        val nextDataMatch = "<script id=\"__NEXT_DATA__\"[^>]*>([\\s\\S]*?)</script>".toRegex().find(html)
        if (nextDataMatch != null) {
            try {
                val json = Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, Any>>(nextDataMatch.groupValues[1])
                val accessToken = (json["props"] as? Map<*, *>)?.get("pageProps")?.let { (it as Map<*, *>)["state"] }?.let { (it as Map<*, *>)["settings"] }?.let { (it as Map<*, *>)["session"] }?.let { (it as Map<*, *>)["accessToken"] } as? String
                if (accessToken != null) return accessToken
            } catch (e: Exception) {
                // Ignore
            }
        }
        // Fallback regex
        return "\"accessToken\":\"([^\"]+)\"".toRegex().find(html)?.groupValues?.get(1)
    }

    private fun extractEntity(html: String): EmbedEntity? {
        val nextDataMatch = "<script id=\"__NEXT_DATA__\"[^>]*>([\\s\\S]*?)</script>".toRegex().find(html)
        if (nextDataMatch != null) {
            try {
                val json = Json { ignoreUnknownKeys = true }.decodeFromString<Map<String, Any>>(nextDataMatch.groupValues[1])
                return (json["props"] as? Map<*, *>)?.get("pageProps")?.let { (it as Map<*, *>)["state"] }?.let { (it as Map<*, *>)["data"] }?.let { (it as Map<*, *>)["entity"] }?.let { Json { ignoreUnknownKeys = true }.decodeFromString<EmbedEntity>(Json { ignoreUnknownKeys = true }.encodeToString(it)) }
            } catch (e: Exception) {
                // Ignore
            }
        }
        return null
    }

    private fun formatSpotifyTrack(track: SpotifyTrack, batchFolder: String): SpotifyFormattedTrack {
        val artists = track.artists.map { it.name }.joinToString(", ")
        val title = track.name
        val album = track.album.name
        val coverUrl = track.album.images.firstOrNull()?.url
        val durationSec = maxOf(1, track.duration_ms / 1000)
        val isrc = track.external_ids?.isrc
        val year = track.album.release_date?.take(4)?.toIntOrNull() ?: java.time.Year.now().value

        return SpotifyFormattedTrack(
            id = "sp-${track.id ?: java.util.UUID.randomUUID().toString().substring(0, 8)}",
            spotifyId = track.id,
            title = title,
            artist = artists,
            album = album,
            durationSec = durationSec,
            quality = AudioQuality.HI_RES_LOSSLESS,
            formatLabel = "Spotify → TIDAL FLAC",
            bitrateKbps = 1411,
            sampleRateHz = 44100,
            bitDepth = 16,
            sizeMb = (durationSec * 1100.0 / 8192.0),
            coverUrl = coverUrl,
            accentColor = pickAccentFromString("${artists}-$album"),
            genre = "Spotify",
            isrc = isrc,
            batchFolder = batchFolder,
            sourceService = SourceService.SPOTIFY,
            fileName = "${sanitizeFilename(artists)} - ${sanitizeFilename(title)}.flac",
            credits = SpotifyCredits(
                producer = artists,
                composer = artists,
                label = track.album.label ?: "Spotify Catalog",
                mastering = "Match ISRC → TIDAL FLAC",
                year = year,
            ),
        )
    }

    private fun sanitizeFilename(input: String): String {
        return input
            .replace("[<>:\"/\\\\|?*\\x00-\\x1F]".toRegex(), "_")
            .replace("\\s+".toRegex(), " ")
            .trim()
            .substring(0, minOf(input.length, 140))
    }

    private fun pickAccentFromString(seed: String): String {
        val palette = listOf("#00e5ff", "#38bdf8", "#22d3ee", "#f59e0b", "#10b981", "#818cf8", "#fb7185")
        var hash = 0
        for (c in seed) {
            hash = (hash * 31 + c.code) and 0xFFFFFFFF
        }
        return palette[hash % palette.size]
    }
}