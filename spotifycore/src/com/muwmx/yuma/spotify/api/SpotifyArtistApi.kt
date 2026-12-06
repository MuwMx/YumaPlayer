/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import kotlinx.serialization.json.jsonObject
import moe.rukamori.archivetune.spotify.ArtistTopTracksResponse
import moe.rukamori.archivetune.spotify.RelatedArtistsResponse
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyImage
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import java.util.Locale

object SpotifyArtistApi {
    suspend fun artist(artistId: String): Result<SpotifyArtist> =
        runCatching {
            val cleanId = artistId.substringAfterLast(':').trim()
            val uri = "spotify:artist:$cleanId"
            val raw =
                SpotifySpclientMetadata.fetchMetadata(listOf(uri))[uri]
                    ?: throw SpotifyException(404, "Artist metadata unavailable for $cleanId")
            val base =
                SpotifySpclientMetadata.decodeMetadataArtist(SpotifyProto(raw))
                    ?: throw SpotifyException(500, "Failed to decode artist metadata for $cleanId")
            if (base.images.isNotEmpty()) return@runCatching base

            val headerImage = fetchAboutHeaderImage(cleanId)
            if (headerImage != null) {
                base.copy(images = listOf(SpotifyImage(url = headerImage)))
            } else {
                base
            }
        }

    suspend fun artistTopTracks(
        artistId: String,
        market: String = "US",
    ): Result<ArtistTopTracksResponse> =
        runCatching {
            val cleanId = artistId.substringAfterLast(':').trim()
            val uri = "spotify:artist:$cleanId"
            val raw =
                SpotifySpclientMetadata.fetchMetadata(listOf(uri))[uri]
                    ?: throw SpotifyException(404, "Artist metadata unavailable for $cleanId")
            val artistProto = SpotifyProto(raw)
            val country = Locale.getDefault().country.ifBlank { market }
            val topGroups = artistProto.messages(4)
            val matchedGroup =
                topGroups.firstOrNull { it.text(1).equals(country, ignoreCase = true) }
                    ?: topGroups.firstOrNull { it.text(1).equals(market, ignoreCase = true) }
                    ?: topGroups.firstOrNull()
            var topUris =
                matchedGroup
                    ?.messages(2)
                    .orEmpty()
                    .mapNotNull { SpotifySpclientMetadata.gidUri("track", it.bytes(1)) }
            if (topUris.isEmpty()) {
                val ext =
                    SpotifySpclientMetadata.fetchExtensions(
                        listOf(uri),
                        listOf(SpotifySpclientMetadata.KIND_TOP_PLAYABLES),
                    )
                val payload = ext[SpotifySpclientMetadata.KIND_TOP_PLAYABLES to uri]?.let(::SpotifyProto)
                topUris =
                    payload
                        ?.messages(1)
                        .orEmpty()
                        .flatMap { it.messages(1) }
                        .mapNotNull { it.text(1)?.let(SpotifySpclientMetadata::canonicalMusicUri) }
                        .filter { it.startsWith("spotify:track:") }
            }
            val hydrated = SpotifySpclientMetadata.hydrateTracks(topUris)
            ArtistTopTracksResponse(tracks = topUris.mapNotNull { hydrated[it] })
        }

    suspend fun artistRelatedArtists(artistId: String): Result<List<SpotifyArtist>> =
        runCatching {
            val cleanId = artistId.substringAfterLast(':').trim()
            val uri = "spotify:artist:$cleanId"
            val raw = SpotifySpclientMetadata.fetchMetadata(listOf(uri))[uri]
            val inline =
                raw
                    ?.let(::SpotifyProto)
                    ?.messages(15)
                    .orEmpty()
                    .mapNotNull(SpotifySpclientMetadata::decodeMetadataArtist)
            if (inline.isNotEmpty()) return@runCatching inline

            val ext =
                SpotifySpclientMetadata.fetchExtensions(
                    listOf(uri),
                    listOf(SpotifySpclientMetadata.KIND_RELATED_CREATORS),
                )
            val payload = ext[SpotifySpclientMetadata.KIND_RELATED_CREATORS to uri]?.let(::SpotifyProto)
            val relatedUris =
                payload
                    ?.messages(1)
                    .orEmpty()
                    .flatMap { it.messages(1) }
                    .mapNotNull { it.text(1)?.let(SpotifySpclientMetadata::canonicalMusicUri) }
                    .filter { it.startsWith("spotify:artist:") }
            val hydrated = SpotifySpclientMetadata.hydrateArtists(relatedUris)
            relatedUris.mapNotNull { hydrated[it] }
        }

    suspend fun relatedArtists(artistId: String): Result<RelatedArtistsResponse> =
        artistRelatedArtists(artistId).map { RelatedArtistsResponse(artists = it) }

    private suspend fun fetchAboutHeaderImage(artistId: String): String? =
        runCatching {
            val raw =
                SpotifySpclientTransport.getText(
                    pathWithQuery = "creatorabout/v0/artist/$artistId/about?fields=artist,listenerCount,monthlyListenerRank,isVerified",
                    accept = "application/json",
                )
            val json = SpotifyGqlExecutor.json.parseToJsonElement(raw).jsonObject
            SpotifySpclientMetadata.spotifyArtwork(json.obj("headerImage")?.str("uri"))
        }.getOrNull()
}
