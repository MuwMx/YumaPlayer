/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify

import io.ktor.client.request.parameter
import kotlinx.coroutines.CancellationException
import moe.rukamori.archivetune.spotify.api.SpotifySpclientMetadata
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyImage
import moe.rukamori.archivetune.spotify.models.SpotifyPaging
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylistOwner
import moe.rukamori.archivetune.spotify.models.SpotifySearchResult
import moe.rukamori.archivetune.spotify.models.SpotifySimpleAlbum
import moe.rukamori.archivetune.spotify.models.SpotifySimpleArtist
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import java.util.Locale
import java.util.UUID

object SpotifySearchApi {
    private const val SEARCH_LIMIT = 20

    private val VALID_ENTITY_TYPES = setOf("album", "artist", "playlist", "track")

    suspend fun search(
        query: String,
        types: List<String> = listOf("track"),
        limit: Int = 20,
        offset: Int = 0,
    ): Result<SpotifySearchResult> =
        runCatching {
            val entityTypes =
                types
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it in VALID_ENTITY_TYPES }
                    .distinct()
                    .ifEmpty { listOf("album", "artist", "playlist", "track") }
                    .joinToString(",")
            val response =
                SpotifySpclientTransport.getBytes(
                    pathWithQuery = "searchview/v3/search",
                    accept = "application/protobuf",
                ) {
                    parameter("query", query)
                    parameter("locale", Locale.getDefault().toLanguageTag())
                    parameter("entity_types", entityTypes)
                    parameter("limit", limit.coerceIn(1, SEARCH_LIMIT))
                    parameter("page_token", "")
                    parameter("album_states", "live,prerelease")
                    parameter("request_id", UUID.randomUUID().toString())
                    parameter("timestamp", System.currentTimeMillis().toString())
                }

            val decoded = decodeSearch(response, types, limit, offset)
            SpotifyGraphqlClient.log(
                "D",
                "[SpotifySync] searchview/v3/search status=200 tracks=${decoded.tracks?.items?.size ?: 0} albums=${decoded.albums?.items?.size ?: 0} artists=${decoded.artists?.items?.size ?: 0} playlists=${decoded.playlists?.items?.size ?: 0}",
            )
            decoded
        }.onFailure { e ->
            if (e is CancellationException) throw e
            SpotifyGraphqlClient.log(
                "W",
                "[SpotifySync] searchview/v3/search failed: ${e::class.simpleName}: ${SpotifyGqlExecutor.sanitizeLogMessage(e.message.orEmpty())}",
            )
        }

    internal fun decodeSearch(
        response: ByteArray,
        types: List<String>,
        limit: Int,
        offset: Int,
    ): SpotifySearchResult {
        val message = SpotifyProto(response)
        val tracks = mutableListOf<SpotifyTrack>()
        val albums = mutableListOf<SpotifyAlbum>()
        val artists = mutableListOf<SpotifyArtist>()
        val playlists = mutableListOf<SpotifyPlaylist>()
        val seenUris = mutableSetOf<String>()

        message.messages(1).forEach { entity ->
            val uri = entity.text(1) ?: return@forEach
            if (!seenUris.add(uri)) return@forEach
            val title = entity.text(2)?.takeIf(String::isNotBlank) ?: return@forEach
            val id = uri.substringAfterLast(':')

            when {
                uri.startsWith("spotify:track:") -> {
                    val trackProto = entity.message(5)
                    if (trackProto?.number(14) in 3..4) return@forEach
                    val images = searchImages(entity, trackProto, trackProto?.message(5))
                    val trackArtists =
                        trackProto
                            ?.messages(4)
                            ?.mapNotNull { artist ->
                                artist.text(2)?.takeIf(String::isNotBlank)?.let { SpotifySimpleArtist(name = it) }
                            }.orEmpty()
                    val durationMs = (trackProto?.message(18)?.number(1) ?: 0).coerceIn(0, 2_000_000) * 1000
                    tracks +=
                        SpotifyTrack(
                            id = id,
                            name = title,
                            artists = trackArtists,
                            album = SpotifySimpleAlbum(images = images),
                            durationMs = durationMs,
                            uri = uri,
                        )
                }

                uri.startsWith("spotify:album:") -> {
                    val albumProto = entity.message(6)
                    val images = searchImages(entity, albumProto)
                    val albumArtists =
                        albumProto
                            ?.texts(1)
                            ?.filter(String::isNotBlank)
                            ?.map { SpotifySimpleArtist(name = it) }
                            .orEmpty()
                    albums +=
                        SpotifyAlbum(
                            id = id,
                            name = title,
                            artists = albumArtists,
                            images = images,
                            uri = uri,
                        )
                }

                uri.startsWith("spotify:artist:") -> {
                    val artistProto = entity.message(8) ?: entity.message(4)
                    val images = searchImages(entity, artistProto)
                    artists +=
                        SpotifyArtist(
                            id = id,
                            name = title,
                            images = images,
                            uri = uri,
                        )
                }

                uri.startsWith("spotify:playlist:") -> {
                    val playlistProto = entity.message(7)
                    val images = searchImages(entity, playlistProto)
                    val ownerName = playlistProto?.text(5)?.takeIf(String::isNotBlank)
                    playlists +=
                        SpotifyPlaylist(
                            id = id,
                            name = title,
                            images = images,
                            owner = ownerName?.let { SpotifyPlaylistOwner(id = "", displayName = it) },
                            uri = uri,
                        )
                }
            }
        }

        val requested = types.map { it.lowercase() }.toSet()
        return SpotifySearchResult(
            tracks =
                if ("track" in requested || (requested.isEmpty() && tracks.isNotEmpty())) {
                    SpotifyPaging(items = tracks.take(limit), total = tracks.size, limit = limit, offset = offset)
                } else {
                    null
                },
            albums =
                if (albums.isNotEmpty() && ("album" in requested || requested.isEmpty())) {
                    SpotifyPaging(items = albums.take(limit), total = albums.size, limit = limit, offset = offset)
                } else {
                    null
                },
            artists =
                if (artists.isNotEmpty() && ("artist" in requested || requested.isEmpty())) {
                    SpotifyPaging(items = artists.take(limit), total = artists.size, limit = limit, offset = offset)
                } else {
                    null
                },
            playlists =
                if (playlists.isNotEmpty() && ("playlist" in requested || requested.isEmpty())) {
                    SpotifyPaging(items = playlists.take(limit), total = playlists.size, limit = limit, offset = offset)
                } else {
                    null
                },
        )
    }

    private fun searchImages(
        entity: SpotifyProto,
        vararg fallbackMessages: SpotifyProto?,
    ): List<SpotifyImage> =
        listOfNotNull(resolveSearchArtworkUrl(entity, *fallbackMessages)?.let { SpotifyImage(url = it) })

    internal fun resolveSearchArtworkUrl(
        entity: SpotifyProto,
        vararg fallbackMessages: SpotifyProto?,
    ): String? {
        SpotifySpclientMetadata.spotifyArtwork(entity.text(3))?.let { return it }
        entity.texts(3).firstNotNullOfOrNull(SpotifySpclientMetadata::spotifyArtwork)?.let { return it }

        val candidates = buildList {
            add(entity)
            fallbackMessages.filterNotNull().forEach(::add)
        }
        for (candidate in candidates) {
            extractArtworkFromProto(candidate, depth = 0)?.let { return it }
        }
        return null
    }

    private fun extractArtworkFromProto(
        proto: SpotifyProto,
        depth: Int,
    ): String? {
        val textFields = intArrayOf(3, 2, 1, 4, 5, 8, 9, 10, 11, 13)
        for (field in textFields) {
            for (raw in proto.texts(field)) {
                SpotifySpclientMetadata.spotifyArtwork(raw)?.let { return it }
            }
        }

        for (field in intArrayOf(1, 3)) {
            val rawBytes = proto.bytes(field)
            if (rawBytes != null && rawBytes.size == 20) {
                val hex = rawBytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                SpotifySpclientMetadata.spotifyArtwork("https://i.scdn.co/image/$hex")?.let { return it }
            }
        }

        if (depth >= 2) return null

        val nestedFields = intArrayOf(17, 13, 9, 11, 3, 4, 5, 6, 7, 8, 2, 1)
        for (field in nestedFields) {
            val nested =
                runCatching { proto.messages(field) }
                    .getOrNull()
                    .orEmpty()
                    .sortedByDescending { it.sint32(3) ?: it.number(3) ?: 0 }
            for (child in nested) {
                extractArtworkFromProto(child, depth + 1)?.let { return it }
            }
        }
        return null
    }
}
