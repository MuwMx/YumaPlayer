/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify

import io.ktor.client.request.parameter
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
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import java.util.Locale
import java.util.UUID

object SpotifySearchApi {
    private const val SEARCH_LIMIT = 20

    suspend fun search(
        query: String,
        types: List<String> = listOf("track"),
        limit: Int = 20,
        offset: Int = 0,
    ): Result<SpotifySearchResult> =
        runCatching {
            val response =
                SpotifySpclientTransport.getBytes(
                    pathWithQuery = "searchview/v3/search",
                    accept = "application/protobuf",
                ) {
                    parameter("query", query)
                    parameter("locale", Locale.getDefault().toLanguageTag())
                    parameter("entity_types", "album,artist,playlist,track")
                    parameter("limit", limit.coerceIn(1, SEARCH_LIMIT))
                    parameter("page_token", "")
                    parameter("album_states", "live,prerelease")
                    parameter("request_id", UUID.randomUUID().toString())
                    parameter("timestamp", System.currentTimeMillis().toString())
                }

            decodeSearch(response, types, limit, offset)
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
            val imageUrl = SpotifySpclientMetadata.spotifyArtwork(entity.text(3))
            val images = listOfNotNull(imageUrl?.let { SpotifyImage(url = it) })
            val id = uri.substringAfterLast(':')

            when {
                uri.startsWith("spotify:track:") -> {
                    val trackProto = entity.message(5)
                    if (trackProto?.number(14) in 3..4) return@forEach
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
                    val albumArtists =
                        entity
                            .message(6)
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
                    artists +=
                        SpotifyArtist(
                            id = id,
                            name = title,
                            images = images,
                            uri = uri,
                        )
                }

                uri.startsWith("spotify:playlist:") -> {
                    val ownerName = entity.message(7)?.text(5)?.takeIf(String::isNotBlank)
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
                if ("track" in requested || tracks.isNotEmpty()) {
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
}
