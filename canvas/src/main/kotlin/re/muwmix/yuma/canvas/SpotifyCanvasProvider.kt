/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.canvas

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import kotlinx.coroutines.CancellationException
import re.muwmix.yuma.canvas.models.CanvasArtwork
import re.muwmix.yuma.canvas.models.matchesSongIdentity
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID

object SpotifyCanvasProvider {
    private const val SEARCHVIEW_URL = "https://spclient.wg.spotify.com/searchview/v3/search"
    private const val CANVAZ_URL = "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases"
    private const val ANDROID_CLIENT_ID = "9a8d2f0ce77a4e248bb71fefcb557637"
    private const val ANDROID_CLIENT_VERSION = "9.2.0.26"
    private const val ANDROID_PLATFORM = "Android"
    private const val DEFAULT_ANDROID_USER_AGENT = "Spotify/$ANDROID_CLIENT_VERSION Android/35 (Pixel 8)"
    private const val SEARCH_LIMIT = 20

    private val trackUriPattern = Regex("^spotify:track:[A-Za-z0-9]{21,22}$")
    private val validCanvasTypes = setOf(1, 2, 3)

    @Volatile
    private var tokenProvider: (suspend () -> String?)? = null

    @Volatile
    private var androidClientTokenProvider: (suspend () -> String?)? = null

    @Volatile
    private var androidUserAgent: String? = null

    @Volatile
    private var logger: ((String) -> Unit)? = null

    fun initialize(
        provider: suspend () -> String?,
        logger: ((String) -> Unit)? = null,
    ) {
        tokenProvider = provider
        this.logger = logger
    }

    fun configureAndroidClient(
        clientTokenProvider: (suspend () -> String?)?,
        userAgent: String?,
    ) {
        androidClientTokenProvider = clientTokenProvider
        androidUserAgent = userAgent?.takeIf { it.isNotBlank() }
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            engine {
                preconfigured = CanvasHttpClients.newOkHttpClient()
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 18_000
                socketTimeoutMillis = 18_000
            }
            expectSuccess = false
        }
    }

    suspend fun isHealthy(): Boolean =
        try {
            !tokenProvider?.invoke().isNullOrBlank()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
    ): CanvasArtwork? {
        logger?.invoke("getBySongArtist start song=\"$song\" artist=\"$artist\"")
        val token = tokenProvider?.invoke()?.trim()?.takeIf { it.isNotEmpty() }
        val hasToken = token != null
        logger?.invoke("getBySongArtist token=$hasToken")
        if (token == null) {
            return null
        }

        return try {
            val resolvedTrack = searchTrack(song = song, artist = artist, token = token) ?: return null
            val canvasUrl = fetchCanvas(trackUri = resolvedTrack.uri, token = token) ?: return null

            CanvasArtwork(
                source = CanvasSource.SPOTIFY,
                name = resolvedTrack.name,
                artist = resolvedTrack.artist,
                static = resolvedTrack.coverUrl,
                animated = canvasUrl,
                animatedVertical = canvasUrl,
                videoUrl = canvasUrl,
                videoUrlVertical = canvasUrl,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.invoke("getBySongArtist error=${e::class.simpleName}: ${e.message}")
            null
        }
    }

    private suspend fun searchTrack(
        song: String,
        artist: String,
        token: String,
    ): ResolvedTrack? {
        val query = listOf(artist.trim(), song.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        if (query.isEmpty()) {
            logger?.invoke("searchTrackUri trackUri=null reason=empty_query")
            return null
        }

        val clientToken = androidClientTokenProvider?.invoke()?.trim()?.takeIf { it.isNotEmpty() }
        val hasClientToken = clientToken != null
        val locale = Locale.getDefault().toLanguageTag()

        val response =
            client.get(SEARCHVIEW_URL) {
                applySpclientHeaders(
                    token = token,
                    clientToken = clientToken,
                    accept = "application/protobuf",
                    locale = locale,
                )
                parameter("query", query)
                parameter("locale", locale)
                parameter("entity_types", "album,artist,playlist,track")
                parameter("limit", SEARCH_LIMIT)
                parameter("page_token", "")
                parameter("album_states", "live,prerelease")
                parameter("request_id", UUID.randomUUID().toString())
                parameter("timestamp", System.currentTimeMillis().toString())
            }

        if (response.status != HttpStatusCode.OK) {
            logger?.invoke("searchTrackUri status=${response.status.value} clientToken=$hasClientToken trackUri=null")
            return null
        }

        val rawBytes = response.body<ByteArray>()
        val resolved =
            try {
                decodeSearchTrack(bytes = rawBytes, song = song, artist = artist)
            } catch (e: Exception) {
                logger?.invoke(
                    "searchTrackUri status=${response.status.value} clientToken=$hasClientToken bytes=${rawBytes.size} parseError=${e::class.simpleName}: ${e.message}",
                )
                return null
            }

        if (resolved != null) {
            logger?.invoke("searchTrackUri status=${response.status.value} clientToken=$hasClientToken trackUri=${resolved.uri}")
        } else {
            logger?.invoke("searchTrackUri status=${response.status.value} clientToken=$hasClientToken bytes=${rawBytes.size} trackUri=null")
        }
        return resolved
    }

    private suspend fun fetchCanvas(
        trackUri: String,
        token: String,
    ): String? {
        val requestBytes = encodeCanvazRequest(trackUri)
        val clientToken = androidClientTokenProvider?.invoke()?.trim()?.takeIf { it.isNotEmpty() }
        val hasClientToken = clientToken != null

        val response =
            client.post(CANVAZ_URL) {
                applySpclientHeaders(
                    token = token,
                    clientToken = clientToken,
                    accept = "application/x-protobuf",
                )
                setBody(ByteArrayContent(requestBytes, ContentType.parse("application/x-protobuf")))
            }

        if (response.status != HttpStatusCode.OK) {
            logger?.invoke("fetchCanvas status=${response.status.value} clientToken=$hasClientToken bytes=0 url=null")
            return null
        }

        val rawBytes = response.body<ByteArray>()
        val validUrl =
            try {
                decodeCanvazResponse(rawBytes)
            } catch (e: Exception) {
                logger?.invoke(
                    "fetchCanvas status=${response.status.value} clientToken=$hasClientToken bytes=${rawBytes.size} parseError=${e::class.simpleName}: ${e.message}",
                )
                return null
            }

        logger?.invoke("fetchCanvas status=${response.status.value} clientToken=$hasClientToken bytes=${rawBytes.size} urlPresent=${validUrl != null}")
        return validUrl
    }

    private fun HttpRequestBuilder.applySpclientHeaders(
        token: String,
        clientToken: String?,
        accept: String,
        locale: String = Locale.getDefault().toLanguageTag(),
    ) {
        header(HttpHeaders.Authorization, "Bearer $token")
        if (!clientToken.isNullOrBlank()) {
            header("client-token", clientToken)
        }
        header(HttpHeaders.UserAgent, androidUserAgent ?: DEFAULT_ANDROID_USER_AGENT)
        header("App-Platform", ANDROID_PLATFORM)
        header("Spotify-App-Version", ANDROID_CLIENT_VERSION)
        header("X-Client-Id", ANDROID_CLIENT_ID)
        header(HttpHeaders.Accept, accept)
        header(HttpHeaders.AcceptLanguage, locale)
    }

    internal fun decodeSearchTrack(
        bytes: ByteArray,
        song: String,
        artist: String,
    ): ResolvedTrack? {
        val response = ProtoReader(bytes)
        var firstValid: ResolvedTrack? = null

        for (entity in response.messages(1)) {
            val uri = entity.text(1)?.trim() ?: continue
            if (!trackUriPattern.matches(uri)) continue

            val title = entity.text(2)?.trim()?.takeIf(String::isNotEmpty)
            val trackProto = entity.message(5)
            val artistNames =
                trackProto
                    ?.messages(4)
                    ?.mapNotNull { artistMsg ->
                        artistMsg.text(2)?.trim()?.takeIf(String::isNotEmpty)
                    }
                    ?.joinToString(", ")
                    ?.takeIf(String::isNotEmpty)
            val coverUrl = resolveImageUrl(entity.text(3))

            val resolved =
                ResolvedTrack(
                    uri = uri,
                    name = title,
                    artist = artistNames,
                    coverUrl = coverUrl,
                )
            if (firstValid == null) {
                firstValid = resolved
            }

            val candidate =
                CanvasArtwork(
                    source = CanvasSource.SPOTIFY,
                    name = resolved.name,
                    artist = resolved.artist,
                )
            if (candidate.matchesSongIdentity(song, artist)) {
                return resolved
            }
        }

        return firstValid
    }

    internal fun encodeCanvazRequest(trackUri: String): ByteArray {
        val uriBytes = trackUri.toByteArray(Charsets.UTF_8)
        val inner = ByteArrayOutputStream()
        inner.write(0x0A)
        writeVarint(inner, uriBytes.size)
        inner.write(uriBytes)

        val innerBytes = inner.toByteArray()
        val outer = ByteArrayOutputStream()
        outer.write(0x0A)
        writeVarint(outer, innerBytes.size)
        outer.write(innerBytes)
        return outer.toByteArray()
    }

    internal fun decodeCanvazResponse(bytes: ByteArray): String? {
        val response = ProtoReader(bytes)
        for (canvaz in response.messages(1)) {
            val type = canvaz.number(4)
            if (type !in validCanvasTypes) continue
            val validUrl = validateMp4Url(canvaz.text(2))
            if (validUrl != null) {
                return validUrl
            }
        }
        return null
    }

    private fun resolveImageUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("spotify:image:") -> {
                val hash = trimmed.removePrefix("spotify:image:")
                if (hash.length == 40) "https://i.scdn.co/image/$hash" else null
            }
            else -> null
        }
    }

    private fun writeVarint(
        out: ByteArrayOutputStream,
        value: Int,
    ) {
        var remaining = value
        while (remaining and 0x7F.inv() != 0) {
            out.write((remaining and 0x7F) or 0x80)
            remaining = remaining ushr 7
        }
        out.write(remaining and 0x7F)
    }

    private fun validateMp4Url(url: String?): String? {
        val trimmed = url?.trim()?.takeIf { it.startsWith("https://") } ?: return null
        val pathWithoutQuery = trimmed.substringBefore('?')
        return if (pathWithoutQuery.endsWith(".mp4", ignoreCase = true)) trimmed else null
    }

    internal data class ResolvedTrack(
        val uri: String,
        val name: String?,
        val artist: String?,
        val coverUrl: String?,
    )

    private class ProtoReader(bytes: ByteArray) {
        private val delimited = mutableMapOf<Int, MutableList<ByteArray>>()
        private val varints = mutableMapOf<Int, Long>()

        init {
            var pos = 0
            while (pos < bytes.size) {
                val (tag, nextPos) = readVarint(bytes, pos)
                pos = nextPos
                val field = (tag ushr 3).toInt()
                val wireType = (tag and 0x7L).toInt()
                when (wireType) {
                    0 -> {
                        val (value, afterVarint) = readVarint(bytes, pos)
                        pos = afterVarint
                        varints[field] = value
                    }
                    1 -> {
                        require(pos + 8 <= bytes.size) { "Truncated fixed64 field $field" }
                        pos += 8
                    }
                    2 -> {
                        val (lengthLong, afterLen) = readVarint(bytes, pos)
                        require(lengthLong in 0..Int.MAX_VALUE.toLong()) { "Invalid length for field $field" }
                        val length = lengthLong.toInt()
                        require(afterLen + length <= bytes.size) { "Invalid length-delimited field $field" }
                        delimited.getOrPut(field, ::mutableListOf).add(
                            bytes.copyOfRange(afterLen, afterLen + length),
                        )
                        pos = afterLen + length
                    }
                    5 -> {
                        require(pos + 4 <= bytes.size) { "Truncated fixed32 field $field" }
                        pos += 4
                    }
                    else -> throw IllegalArgumentException("Unsupported protobuf wire type $wireType")
                }
            }
        }

        fun text(field: Int): String? = delimited[field]?.lastOrNull()?.decodeToString()

        fun number(field: Int): Int? = varints[field]?.toInt()

        fun message(field: Int): ProtoReader? = delimited[field]?.lastOrNull()?.let(::ProtoReader)

        fun messages(field: Int): List<ProtoReader> = delimited[field].orEmpty().map(::ProtoReader)

        private fun readVarint(
            bytes: ByteArray,
            start: Int,
        ): Pair<Long, Int> {
            var pos = start
            var shift = 0
            var result = 0L
            while (pos < bytes.size && shift < 64) {
                val b = bytes[pos++].toInt() and 0xFF
                result = result or ((b.toLong() and 0x7FL) shl shift)
                if ((b and 0x80) == 0) {
                    return result to pos
                }
                shift += 7
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }
    }
}
