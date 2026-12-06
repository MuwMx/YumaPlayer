/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.api

import io.ktor.client.request.parameter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import moe.rukamori.archivetune.spotify.Spotify.SpotifyException
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.auth.proto
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyImage
import moe.rukamori.archivetune.spotify.models.SpotifyPaging
import moe.rukamori.archivetune.spotify.models.SpotifyRecentlyPlayed
import moe.rukamori.archivetune.spotify.models.SpotifySavedTrack
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.models.SpotifyUser
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifySpclientTransport
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import java.net.URLEncoder
import java.util.UUID

object SpotifyLibraryQueryApi {
    private const val COLLECTION_CONTENT_TYPE = "application/vnd.collection-v2.spotify.proto"
    private const val COLLECTION_PAGE_SIZE = 300

    suspend fun me(): Result<SpotifyUser> =
        runCatching {
            val username = SpotifySpclientTransport.requireUsername()
            val encodedUser = URLEncoder.encode(username, "UTF-8")
            val raw =
                SpotifySpclientTransport.getText(
                    pathWithQuery = "user-profile-view/v3/profile/$encodedUser?playlist_limit=0&artist_limit=0",
                    accept = "application/json",
                )
            val root = SpotifyGqlExecutor.json.parseToJsonElement(raw).jsonObject
            val profile = root.obj("profile") ?: root
            val displayName =
                sequenceOf("display_name", "displayName", "name")
                    .mapNotNull { profile.str(it)?.takeIf(String::isNotBlank) }
                    .firstOrNull()
            val imageUrl =
                sequenceOf("image_url", "imageUrl", "avatar_url", "picture")
                    .mapNotNull { extractProfileImageUrl(profile[it]) }
                    .firstOrNull()
                    ?: extractProfileImages(profile.arr("images"))
            SpotifyUser(
                id = username,
                displayName = displayName,
                email = null,
                images = listOfNotNull(imageUrl?.let { SpotifyImage(url = it) }),
            )
        }

    suspend fun myArtists(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyArtist>> =
        runCatching {
            val username = SpotifySpclientTransport.requireUsername()
            val artistUris =
                fetchCollectionUris(username, "artist")
                    .filter { it.startsWith("spotify:artist:") }
            val pageUris =
                if (offset >= artistUris.size) emptyList()
                else artistUris.drop(offset.coerceAtLeast(0)).take(limit.coerceAtLeast(0))
            val hydrated = SpotifySpclientMetadata.hydrateArtists(pageUris)
            val artists = pageUris.mapNotNull { hydrated[it] }
            SpotifyPaging(
                items = artists,
                total = artistUris.size,
                limit = limit,
                offset = offset,
            )
        }

    suspend fun likedSongs(
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifySavedTrack>> =
        runCatching {
            val username = SpotifySpclientTransport.requireUsername()
            val trackUris =
                fetchCollectionUris(username, "collection")
                    .filter { it.startsWith("spotify:track:") }
            val pageUris =
                if (offset >= trackUris.size) emptyList()
                else trackUris.drop(offset.coerceAtLeast(0)).take(limit.coerceAtLeast(0))
            val hydrated = SpotifySpclientMetadata.hydrateTracks(pageUris)
            val savedTracks =
                pageUris.mapNotNull { uri ->
                    hydrated[uri]?.let { SpotifySavedTrack(track = it) }
                }
            SpotifyPaging(
                items = savedTracks,
                total = trackUris.size,
                limit = limit,
                offset = offset,
            )
        }

    suspend fun addToLibrary(uris: List<String>): Result<Unit> =
        writeCollection(uris, removed = false)

    suspend fun removeFromLibrary(uris: List<String>): Result<Unit> =
        writeCollection(uris, removed = true)

    suspend fun recentlyPlayed(limit: Int = 20): Result<SpotifyRecentlyPlayed> =
        runCatching {
            SpotifyGraphqlClient.authenticatedGet("me/player/recently-played", failFastOn429 = true) {
                parameter("limit", limit)
            }
        }

    suspend fun topTracks(
        timeRange: String = "medium_term",
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyTrack>> =
        runCatching {
            SpotifyGraphqlClient.authenticatedGet("me/top/tracks", failFastOn429 = true) {
                parameter("time_range", timeRange)
                parameter("limit", limit)
                parameter("offset", offset)
            }
        }

    suspend fun topArtists(
        timeRange: String = "medium_term",
        limit: Int = 50,
        offset: Int = 0,
    ): Result<SpotifyPaging<SpotifyArtist>> =
        runCatching {
            SpotifyGraphqlClient.authenticatedGet("me/top/artists", failFastOn429 = true) {
                parameter("time_range", timeRange)
                parameter("limit", limit)
                parameter("offset", offset)
            }
        }

    internal suspend fun fetchCollectionUris(
        username: String,
        set: String,
    ): List<String> {
        val found = linkedMapOf<String, Int>()
        var token = ""
        val seenTokens = mutableSetOf<String>()
        while (true) {
            if (!seenTokens.add(token)) {
                throw SpotifyException(500, "Collection pagination loop detected")
            }
            val body =
                proto {
                    writeString(1, username)
                    writeString(2, set)
                    writeString(3, token)
                    writeInt32(4, COLLECTION_PAGE_SIZE)
                }
            val response =
                SpotifySpclientTransport.postBytes(
                    pathWithQuery = "collection/v2/paging",
                    body = body,
                    contentType = COLLECTION_CONTENT_TYPE,
                    accept = COLLECTION_CONTENT_TYPE,
                )
            val proto = SpotifyProto(response)
            proto.messages(1).forEach { item ->
                val uri = item.text(1)?.let(SpotifySpclientMetadata::canonicalMusicUri) ?: return@forEach
                if (item.number(3) == 1) {
                    found.remove(uri)
                } else {
                    found[uri] = item.number(2) ?: 0
                }
            }
            val nextToken = proto.text(2)?.takeIf { it.isNotEmpty() } ?: break
            token = nextToken
        }
        return found.entries.sortedByDescending { it.value }.map { it.key }
    }

    private suspend fun writeCollection(
        uris: List<String>,
        removed: Boolean,
    ): Result<Unit> =
        runCatching {
            val username = SpotifySpclientTransport.requireUsername()
            val canonical = uris.mapNotNull(SpotifySpclientMetadata::canonicalMusicUri)
            if (canonical.isEmpty()) return@runCatching
            val artistUris = canonical.filter { it.startsWith("spotify:artist:") }
            val otherUris = canonical.filterNot { it.startsWith("spotify:artist:") }
            val addedAt = if (removed) 0L else System.currentTimeMillis() / 1000L

            suspend fun postSet(
                set: String,
                items: List<String>,
            ) {
                if (items.isEmpty()) return
                val body =
                    proto {
                        writeString(1, username)
                        writeString(2, set)
                        items.forEach { uri ->
                            writeBytes(
                                3,
                                proto {
                                    writeString(1, uri)
                                    writeInt64(2, addedAt)
                                    writeBool(3, removed)
                                },
                            )
                        }
                        writeString(4, UUID.randomUUID().toString())
                    }
                SpotifySpclientTransport.postBytes(
                    pathWithQuery = "collection/v2/write",
                    body = body,
                    contentType = COLLECTION_CONTENT_TYPE,
                    accept = COLLECTION_CONTENT_TYPE,
                )
            }

            postSet("collection", otherUris)
            postSet("artist", artistUris)
        }

    private fun extractProfileImageUrl(element: JsonElement?): String? =
        when (element) {
            is JsonPrimitive -> SpotifySpclientMetadata.spotifyArtwork(element.contentOrNull)
            is JsonObject ->
                sequenceOf("url", "uri", "image_url")
                    .mapNotNull { SpotifySpclientMetadata.spotifyArtwork(element.str(it)) }
                    .firstOrNull()
            else -> null
        }

    private fun extractProfileImages(array: JsonArray?): String? =
        array?.firstNotNullOfOrNull { extractProfileImageUrl(it) }
}
