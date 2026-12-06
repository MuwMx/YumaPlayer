/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.canvas

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import moe.rukamori.archivetune.canvas.models.CanvasArtwork
import moe.rukamori.archivetune.canvas.models.matchesSongIdentity
import java.io.ByteArrayOutputStream
import java.util.UUID

object SpotifyCanvasProvider {
    private const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val CANVAZ_URL = "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases"
    private const val CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
    private const val SEARCH_PERSISTED_QUERY_HASH =
        "4801118d4a100f756e833d33984436a3899cff359c532f8fd3aaf174b60b3b49"
    private const val CANVAS_PERSISTED_QUERY_HASH =
        "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f"
    private const val WEB_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
    private const val WEB_CLIENT_VERSION = "1.2.52.442"
    private const val WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    private const val IOS_USER_AGENT = "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)"

    private val trackUriPattern = Regex("^spotify:track:[A-Za-z0-9]{22}$")
    private val mp4UrlPattern = Regex("""https://[^\s\u0000-\u001F"'<>]+\.mp4(?:\?[^\s\u0000-\u001F"'<>]*)?""")

    @Volatile
    private var tokenProvider: (suspend () -> String?)? = null

    @Volatile
    private var androidClientTokenProvider: (suspend () -> String?)? = null

    @Volatile
    private var androidUserAgent: String? = null

    @Volatile
    private var logger: ((String) -> Unit)? = null

    @Volatile
    private var cachedClientToken: String? = null

    @Volatile
    private var clientTokenExpiresAtMs: Long = 0L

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

    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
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
        if (token == null) {
            logger?.invoke("getBySongArtist token=missing")
            return null
        }
        logger?.invoke("getBySongArtist token=present")
        return try {
            val resolvedTrack = searchTrack(song = song, artist = artist, token = token) ?: return null
            val canvasUrl =
                fetchCanvasViaPathfinder(trackUri = resolvedTrack.uri, token = token)
                    ?: fetchCanvasViaProtobuf(trackUri = resolvedTrack.uri, token = token)
                    ?: return null

            CanvasArtwork(
                source = CanvasSource.SPOTIFY,
                name = resolvedTrack.name,
                artist = resolvedTrack.artist,
                albumName = resolvedTrack.albumName,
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
        val query = listOf(song.trim(), artist.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        if (query.isEmpty()) {
            logger?.invoke("searchTrackUri trackUri=null reason=empty_query")
            return null
        }

        val payload =
            buildJsonObject {
                put("operationName", "searchDesktop")
                putJsonObject("variables") {
                    put("searchTerm", query)
                    put("offset", 0)
                    put("limit", 5)
                    put("numberOfTopResults", 5)
                    put("includeAudiobooks", false)
                    put("includeArtistHasConcertsField", false)
                    put("includePreReleases", false)
                    put("includeLocalConcertsField", false)
                    put("includeAuthors", false)
                }
                putJsonObject("extensions") {
                    putJsonObject("persistedQuery") {
                        put("version", 1)
                        put("sha256Hash", SEARCH_PERSISTED_QUERY_HASH)
                    }
                }
            }

        val clientToken = androidClientTokenProvider?.invoke()?.takeIf { it.isNotBlank() }
        val userAgent = androidUserAgent

        val response =
            client.post(PATHFINDER_URL) {
                header(HttpHeaders.Authorization, "Bearer $token")
                if (!clientToken.isNullOrBlank()) {
                    header("client-token", clientToken)
                }
                if (userAgent != null) {
                    header(HttpHeaders.UserAgent, userAgent)
                    header("App-Platform", "Android")
                    header("Spotify-App-Version", "9.2.0.26")
                    header("X-Client-Id", "9a8d2f0ce77a4e248bb71fefcb557637")
                } else {
                    header(HttpHeaders.UserAgent, WEB_USER_AGENT)
                    header("app-platform", "WebPlayer")
                    header(HttpHeaders.Origin, "https://open.spotify.com")
                    header(HttpHeaders.Referrer, "https://open.spotify.com/")
                }
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.AcceptLanguage, "en")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        if (response.status != HttpStatusCode.OK) {
            logger?.invoke("searchTrackUri status=${response.status.value} trackUri=null")
            return null
        }

        val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject
        val items =
            root
                ?.obj("data")
                ?.obj("searchV2")
                ?.obj("tracksV2")
                ?.arr("items")
                ?: emptyList()
        var firstValid: ResolvedTrack? = null

        for (elem in items) {
            val itemWrapper = (elem as? JsonObject)?.obj("item") ?: continue
            val data = itemWrapper.obj("data") ?: continue
            val uri =
                (
                    data.str("uri")
                        ?: itemWrapper.str("uri")
                        ?: itemWrapper.str("_uri")
                        ?: data.str("id")?.takeIf { it.isNotBlank() }?.let { "spotify:track:$it" }
                )?.trim() ?: continue
            if (!trackUriPattern.matches(uri)) continue

            val artistNames =
                data.obj("artists")
                    ?.arr("items")
                    ?.mapNotNull { artistElem ->
                        (artistElem as? JsonObject)
                            ?.obj("profile")
                            ?.str("name")
                            ?.trim()
                            ?.takeIf(String::isNotEmpty)
                    }
                    ?.joinToString(", ")
                    .orEmpty()
            val albumData = data.obj("albumOfTrack")
            val coverUrl =
                (
                    albumData
                        ?.obj("coverArt")
                        ?.arr("sources")
                        ?.firstOrNull() as? JsonObject
                )?.str("url")
            val resolved =
                ResolvedTrack(
                    uri = uri,
                    name = data.str("name"),
                    artist = artistNames.ifEmpty { null },
                    albumName = albumData?.str("name"),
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
                logger?.invoke("searchTrackUri status=${response.status.value} trackUri=${resolved.uri}")
                return resolved
            }
        }

        if (firstValid != null) {
            logger?.invoke("searchTrackUri status=${response.status.value} trackUri=${firstValid.uri} (fallback)")
        } else {
            logger?.invoke("searchTrackUri status=${response.status.value} trackUri=null reason=no_matching_items(items=${items.size})")
        }
        return firstValid
    }

    private suspend fun fetchCanvasViaPathfinder(
        trackUri: String,
        token: String,
    ): String? {
        val payload =
            buildJsonObject {
                putJsonObject("variables") {
                    put("trackUri", trackUri)
                }
                put("operationName", "canvas")
                putJsonObject("extensions") {
                    putJsonObject("persistedQuery") {
                        put("version", 1)
                        put("sha256Hash", CANVAS_PERSISTED_QUERY_HASH)
                    }
                }
            }

        val clientToken = androidClientTokenProvider?.invoke()?.takeIf { it.isNotBlank() }
        val userAgent = androidUserAgent

        val response =
            client.post(PATHFINDER_URL) {
                header(HttpHeaders.Authorization, "Bearer $token")
                if (!clientToken.isNullOrBlank()) {
                    header("client-token", clientToken)
                }
                if (userAgent != null) {
                    header(HttpHeaders.UserAgent, userAgent)
                    header("App-Platform", "Android")
                    header("Spotify-App-Version", "9.2.0.26")
                    header("X-Client-Id", "9a8d2f0ce77a4e248bb71fefcb557637")
                } else {
                    header(HttpHeaders.UserAgent, WEB_USER_AGENT)
                    header("app-platform", "WebPlayer")
                    header(HttpHeaders.Origin, "https://open.spotify.com")
                    header(HttpHeaders.Referrer, "https://open.spotify.com/")
                }
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.AcceptLanguage, "en")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        val bodyText = response.bodyAsText()
        if (response.status != HttpStatusCode.OK) {
            logger?.invoke("fetchViaPathfinder status=${response.status.value} url=null snippet=${bodyText.take(160)}")
            return null
        }

        val root = json.parseToJsonElement(bodyText).jsonObject
        val url =
            root["data"]
                ?.jsonObject
                ?.get("trackUnion")
                ?.jsonObject
                ?.get("canvas")
                ?.jsonObject
                ?.get("url")
                ?.jsonPrimitive
                ?.contentOrNull

        val validUrl = validateMp4Url(url)
        if (validUrl != null) {
            logger?.invoke("fetchViaPathfinder status=${response.status.value} url=$validUrl")
        } else {
            logger?.invoke("fetchViaPathfinder status=${response.status.value} url=null snippet=${bodyText.take(160)}")
        }
        return validUrl
    }

    private suspend fun fetchCanvasViaProtobuf(
        trackUri: String,
        token: String,
    ): String? {
        val requestBytes = encodeCanvazRequest(trackUri)
        val clientToken =
            androidClientTokenProvider?.invoke()?.takeIf { it.isNotBlank() }
                ?: getOrFetchClientToken()
        val hasClientToken = !clientToken.isNullOrBlank()
        val userAgent = androidUserAgent ?: IOS_USER_AGENT

        val response =
            client.post(CANVAZ_URL) {
                header(HttpHeaders.Authorization, "Bearer $token")
                header(HttpHeaders.Accept, "application/protobuf")
                header(HttpHeaders.UserAgent, userAgent)
                if (hasClientToken) {
                    header("client-token", clientToken)
                }
                contentType(ContentType.parse("application/protobuf"))
                setBody(requestBytes)
            }
        if (response.status != HttpStatusCode.OK) {
            logger?.invoke("fetchViaCanvaz clientToken=$hasClientToken status=${response.status.value} bytes=0 url=null")
            return null
        }

        val rawBytes = response.body<ByteArray>()
        val text = rawBytes.toString(Charsets.ISO_8859_1)
        val validUrl = mp4UrlPattern.find(text)?.value?.let(::validateMp4Url)
        logger?.invoke("fetchViaCanvaz clientToken=$hasClientToken status=${response.status.value} bytes=${rawBytes.size} url=$validUrl")
        return validUrl
    }

    private suspend fun getOrFetchClientToken(): String? {
        val now = System.currentTimeMillis()
        cachedClientToken?.let { existing ->
            if (now < clientTokenExpiresAtMs) return existing
        }

        return try {
            val payload =
                buildJsonObject {
                    putJsonObject("client_data") {
                        put("client_version", WEB_CLIENT_VERSION)
                        put("client_id", WEB_CLIENT_ID)
                        putJsonObject("js_sdk_data") {
                            put("device_brand", "unknown")
                            put("device_model", "unknown")
                            put("os", "linux")
                            put("os_version", "unknown")
                            put("device_id", UUID.randomUUID().toString())
                        }
                    }
                }
            val response =
                client.post(CLIENT_TOKEN_URL) {
                    header(HttpHeaders.Accept, "application/json")
                    contentType(ContentType.Application.Json)
                    setBody(payload)
                }
            if (response.status != HttpStatusCode.OK) return null

            val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
            val granted = root["granted_token"]?.jsonObject
            val token = granted?.get("token")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
            val refreshAfterSeconds = granted["refresh_after_seconds"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600L
            cachedClientToken = token
            clientTokenExpiresAtMs = now + (refreshAfterSeconds.coerceAtLeast(60L) * 1000L)
            token
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeCanvazRequest(trackUri: String): ByteArray {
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

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private data class ResolvedTrack(
        val uri: String,
        val name: String?,
        val artist: String?,
        val albumName: String?,
        val coverUrl: String?,
    )
}
