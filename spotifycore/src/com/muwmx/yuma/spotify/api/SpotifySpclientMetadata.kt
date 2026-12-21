// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify.api

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import re.muwmix.yuma.spotify.auth.SpotifyProto
import re.muwmix.yuma.spotify.auth.proto
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyImage
import re.muwmix.yuma.spotify.models.SpotifySimpleAlbum
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack
import re.muwmix.yuma.spotify.net.SpotifySpclientTransport
import java.math.BigInteger

internal object SpotifySpclientMetadata {
    private const val METADATA_BATCH_SIZE = 40
    private const val BASE62 = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val SPOTIFY_IMAGE_URI_REGEX = Regex("spotify:image:([a-fA-F0-9]{40})")
    private val SCDN_IMAGE_HASH_REGEX = Regex("^https://i\\.scdn\\.co/image/([0-9a-fA-F]{40})$")
    private val SCDN_SIZE_REGEX = Regex("^https://i\\.scdn\\.co/image/([0-9a-f]{8})([0-9a-f]{8})([0-9a-f]{24})$")
    private val LARGEST_IMAGE =
        mapOf(
            "ab67616d" to ("0000b273" to setOf("00004851", "00001e02")),
            "ab676161" to ("0000e5eb" to setOf("0000f178", "00005174")),
        )

    const val KIND_ARTIST = 8
    const val KIND_ALBUM = 9
    const val KIND_TRACK = 10
    const val KIND_POPULAR_RELEASES = 152
    const val KIND_RELATED_CREATORS = 165
    const val KIND_TOP_PLAYABLES = 169

    fun canonicalMusicUri(value: String): String? {
        val pieces = value.trim().split(':')
        val pair =
            when {
                pieces.size == 3 && pieces[0] == "spotify" -> pieces[1] to pieces[2]
                pieces.size == 5 && pieces[0] == "spotify" && pieces[1] == "user" && pieces[3] == "playlist" ->
                    "playlist" to pieces[4]
                else -> return null
            }
        if (pair.first !in setOf("track", "album", "artist", "playlist") ||
            pair.second.length !in 21..22 ||
            pair.second.any { it !in BASE62 }
        ) {
            return null
        }
        return "spotify:${pair.first}:${pair.second}"
    }

    fun metadataKind(uri: String): Int? =
        when {
            uri.startsWith("spotify:artist:") -> KIND_ARTIST
            uri.startsWith("spotify:album:") -> KIND_ALBUM
            uri.startsWith("spotify:track:") -> KIND_TRACK
            else -> null
        }

    fun gidUri(
        kind: String,
        gid: ByteArray?,
    ): String? {
        if (gid == null || gid.size != 16) return null
        var value = BigInteger(1, gid)
        val base = BigInteger.valueOf(62)
        val text = StringBuilder()
        while (value.signum() != 0) {
            val pair = value.divideAndRemainder(base)
            text.append(BASE62[pair[1].toInt()])
            value = pair[0]
        }
        return "spotify:$kind:${text.reverse().toString().padStart(22, '0')}"
    }

    suspend fun fetchMetadata(uris: List<String>): Map<String, ByteArray> =
        coroutineScope {
            val valid = uris.mapNotNull(::canonicalMusicUri).distinct().filter { metadataKind(it) != null }
            if (valid.isEmpty()) return@coroutineScope emptyMap()
            val results =
                valid
                    .chunked(METADATA_BATCH_SIZE)
                    .map { chunk ->
                        async {
                            val body =
                                proto {
                                    chunk.forEach { uri ->
                                        val kind = metadataKind(uri) ?: return@forEach
                                        writeBytes(
                                            2,
                                            proto {
                                                writeString(1, uri)
                                                writeBytes(2, proto { writeEnum(1, kind) })
                                            },
                                        )
                                    }
                                }
                            val response =
                                SpotifySpclientTransport.postBytes(
                                    pathWithQuery = "extended-metadata/v0/extended-metadata",
                                    body = body,
                                    contentType = "application/x-protobuf",
                                    accept = "application/x-protobuf",
                                )
                            decodeMetadataMap(response)
                        }
                    }.awaitAll()
            buildMap {
                results.forEach { putAll(it) }
            }
        }

    suspend fun fetchExtensions(
        uris: List<String>,
        kinds: List<Int>,
    ): Map<Pair<Int, String>, ByteArray> =
        coroutineScope {
            val valid = uris.mapNotNull(::canonicalMusicUri).distinct()
            if (valid.isEmpty() || kinds.isEmpty()) return@coroutineScope emptyMap()
            val results =
                valid
                    .chunked(METADATA_BATCH_SIZE)
                    .map { chunk ->
                        async {
                            val body =
                                proto {
                                    chunk.forEach { uri ->
                                        writeBytes(
                                            2,
                                            proto {
                                                writeString(1, uri)
                                                kinds.forEach { kind ->
                                                    writeBytes(2, proto { writeEnum(1, kind) })
                                                }
                                            },
                                        )
                                    }
                                }
                            val response =
                                SpotifySpclientTransport.postBytes(
                                    pathWithQuery = "extended-metadata/v0/extended-metadata",
                                    body = body,
                                    contentType = "application/x-protobuf",
                                    accept = "application/x-protobuf",
                                )
                            decodeExtensionPairs(response)
                        }
                    }.awaitAll()
            buildMap {
                results.forEach { putAll(it) }
            }
        }

    suspend fun hydrateTracks(uris: List<String>): Map<String, SpotifyTrack> {
        val raw = fetchMetadata(uris.filter { it.startsWith("spotify:track:") })
        return buildMap {
            raw.forEach { (uri, bytes) ->
                decodeMetadataTrack(SpotifyProto(bytes))?.let { put(uri, it) }
            }
        }
    }

    suspend fun hydrateAlbums(uris: List<String>): Map<String, SpotifyAlbum> {
        val raw = fetchMetadata(uris.filter { it.startsWith("spotify:album:") })
        return buildMap {
            raw.forEach { (uri, bytes) ->
                decodeMetadataAlbum(SpotifyProto(bytes))?.let { put(uri, it) }
            }
        }
    }

    suspend fun hydrateArtists(uris: List<String>): Map<String, SpotifyArtist> {
        val raw = fetchMetadata(uris.filter { it.startsWith("spotify:artist:") })
        return buildMap {
            raw.forEach { (uri, bytes) ->
                decodeMetadataArtist(SpotifyProto(bytes))?.let { put(uri, it) }
            }
        }
    }

    internal fun decodeMetadataMap(response: ByteArray): Map<String, ByteArray> =
        buildMap {
            SpotifyProto(response).messages(2).forEach { array ->
                val providerStatus = array.message(1)?.number(1) ?: 0
                if (providerStatus != 0 && providerStatus != 200) return@forEach
                array.messages(3).forEach extension@{ data ->
                    val status = data.message(1)?.number(1) ?: 0
                    if (status != 0 && status != 200) return@extension
                    val uri = data.text(2)?.let(::canonicalMusicUri) ?: return@extension
                    val value = data.message(3)?.bytes(2) ?: return@extension
                    put(uri, value)
                }
            }
        }

    internal fun decodeExtensionPairs(response: ByteArray): Map<Pair<Int, String>, ByteArray> =
        buildMap {
            SpotifyProto(response).messages(2).forEach { array ->
                val kind = array.number(2) ?: return@forEach
                array.messages(3).forEach { data ->
                    val status = data.message(1)?.number(1) ?: 0
                    if (status != 0 && status != 200) return@forEach
                    val uri = data.text(2)?.let(::canonicalMusicUri) ?: return@forEach
                    data.message(3)?.bytes(2)?.let { put(kind to uri, it) }
                }
            }
        }

    fun decodeMetadataTrack(
        track: SpotifyProto,
        parentAlbum: SpotifySimpleAlbum? = null,
    ): SpotifyTrack? {
        val uri = gidUri("track", track.bytes(1)) ?: return null
        val id = uri.substringAfterLast(':')
        val name = track.text(2)?.takeIf { it.isNotBlank() } ?: return null
        val album = track.message(3)?.let(::decodeMetadataSimpleAlbum) ?: parentAlbum
        val artists = track.messages(4).mapNotNull(::decodeMetadataSimpleArtist)
        val durationMs = track.sint32(7)?.coerceAtLeast(0) ?: 0
        val trackNumber = track.sint32(5)?.takeIf { it > 0 }
        val explicit = (track.number(9) ?: 0) == 1
        return SpotifyTrack(
            id = id,
            name = name,
            artists = artists,
            album = album,
            durationMs = durationMs,
            explicit = explicit,
            trackNumber = trackNumber,
            uri = uri,
        )
    }

    fun decodeMetadataSimpleAlbum(album: SpotifyProto): SpotifySimpleAlbum? {
        val uri = gidUri("album", album.bytes(1)) ?: return null
        val id = uri.substringAfterLast(':')
        val name = album.text(2)?.takeIf { it.isNotBlank() } ?: return null
        val artists = album.messages(3).mapNotNull(::decodeMetadataSimpleArtist)
        val images = decodeMetadataImages(album.message(17)?.messages(1).orEmpty() + album.messages(9))
        return SpotifySimpleAlbum(
            id = id,
            name = name,
            images = images,
            releaseDate = decodeDate(album.message(6)),
            artists = artists,
            uri = uri,
        )
    }

    fun decodeMetadataAlbum(album: SpotifyProto): SpotifyAlbum? {
        val uri = gidUri("album", album.bytes(1)) ?: return null
        val id = uri.substringAfterLast(':')
        val name = album.text(2)?.takeIf { it.isNotBlank() } ?: return null
        val artists = album.messages(3).mapNotNull(::decodeMetadataSimpleArtist)
        val images = decodeMetadataImages(album.message(17)?.messages(1).orEmpty() + album.messages(9))
        val trackCount = album.messages(11).sumOf { it.messages(3).size }
        return SpotifyAlbum(
            id = id,
            name = name,
            artists = artists,
            images = images,
            releaseDate = decodeDate(album.message(6)),
            totalTracks = trackCount,
            uri = uri,
        )
    }

    fun decodeMetadataArtist(artist: SpotifyProto): SpotifyArtist? {
        val uri = gidUri("artist", artist.bytes(1)) ?: return null
        val id = uri.substringAfterLast(':')
        val name = artist.text(2)?.takeIf { it.isNotBlank() } ?: return null
        val images = decodeMetadataImages(artist.messages(17).flatMap { it.messages(1) } + artist.messages(11))
        val genres = artist.messages(12).mapNotNull { it.text(1)?.takeIf(String::isNotBlank) }
        return SpotifyArtist(
            id = id,
            name = name,
            images = images,
            genres = genres,
            uri = uri,
        )
    }

    fun decodeMetadataSimpleArtist(artist: SpotifyProto): SpotifySimpleArtist? {
        val name = artist.text(2)?.takeIf { it.isNotBlank() } ?: return null
        val uri = gidUri("artist", artist.bytes(1))
        val id = uri?.substringAfterLast(':')
        return SpotifySimpleArtist(id = id, name = name, uri = uri)
    }

    fun playlistImage(attrs: SpotifyProto?): String? {
        attrs ?: return null
        val sized = attrs.messages(13).firstNotNullOfOrNull { spotifyArtwork(it.text(2)) }
        if (sized != null) return sized
        val picture = attrs.bytes(3) ?: return null
        return if (picture.size == 20) {
            "https://i.scdn.co/image/${picture.toHex()}"
        } else {
            spotifyArtwork(picture.decodeToString())
        }
    }

    fun playlistMosaicUrl(trackImageUrls: List<String?>): String? {
        val hashes =
            trackImageUrls
                .asSequence()
                .mapNotNull { url ->
                    val trimmed = url?.trim() ?: return@mapNotNull null
                    SCDN_IMAGE_HASH_REGEX.matchEntire(trimmed)?.groupValues?.get(1)?.lowercase()
                }.distinct()
                .take(4)
                .toList()
        return if (hashes.size == 4) {
            "https://mosaic.scdn.co/640/${hashes.joinToString("")}"
        } else {
            null
        }
    }

    fun spotifyArtwork(value: String?): String? = rawSpotifyArtwork(value)

    fun largestSpotifyImage(url: String?): String? {
        if (url == null) return null
        val match = SCDN_SIZE_REGEX.matchEntire(url) ?: return url
        val (family, size, hash) = match.destructured
        val (largest, smaller) = LARGEST_IMAGE[family] ?: return url
        return if (size in smaller) "https://i.scdn.co/image/$family$largest$hash" else url
    }

    private fun rawSpotifyArtwork(value: String?): String? {
        if (value.isNullOrBlank()) return null
        SPOTIFY_IMAGE_URI_REGEX.matchEntire(value.trim())?.let { match ->
            return "https://i.scdn.co/image/${match.groupValues[1].lowercase()}"
        }
        val trimmed = value.trim()
        return trimmed.takeIf { it.startsWith("https://") }
    }

    private fun decodeMetadataImages(images: List<SpotifyProto>): List<SpotifyImage> =
        images
            .sortedByDescending { it.sint32(3) ?: 0 }
            .mapNotNull { image ->
                val hex = image.bytes(1)?.takeIf { it.size == 20 }?.toHex() ?: return@mapNotNull null
                SpotifyImage(
                    url = "https://i.scdn.co/image/$hex",
                    width = image.sint32(3)?.takeIf { it > 0 },
                    height = image.sint32(4)?.takeIf { it > 0 },
                )
            }

    private fun decodeDate(date: SpotifyProto?): String? {
        date ?: return null
        val year = date.sint32(1)?.takeIf { it > 0 } ?: return null
        val month = date.sint32(2)?.takeIf { it in 1..12 }
        val day = date.sint32(3)?.takeIf { it in 1..31 }
        return when {
            month != null && day != null -> "%04d-%02d-%02d".format(year, month, day)
            month != null -> "%04d-%02d".format(year, month)
            else -> "%04d".format(year)
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}
