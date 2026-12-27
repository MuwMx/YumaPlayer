/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */
package re.muwmix.yuma.betterlyrics

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import re.muwmix.yuma.betterlyrics.models.TTMLResponse
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

class BetterLyricsTransientException(message: String) : IOException(message)

internal object BetterLyricsClient {
    private const val API_BASE_URL = "https://lyrics-api.boidu.dev/"
    const val TTML_LYRICS_PATH = "getLyrics"
    const val KUGOU_LYRICS_PATH = "kugou/getLyrics"
    const val PORTATO_LYRICS_PATH = "qq/getLyrics"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
    private const val RATE_LIMIT_COOLDOWN_MS = 60_000L
    private const val MAX_RESPONSE_UNWRAP_DEPTH = 2
    private const val MAX_TTML_ROOT_SCAN_LENGTH = 4096
    private val ttmlRootRegex = Regex("""<(?:[A-Za-z_][\w.-]*:)?tt(?:\s|>)""", RegexOption.IGNORE_CASE)
    private val rateLimitedUntilMs = AtomicLong(0L)

    private sealed class EndpointResult {
        data class Found(val lyrics: String) : EndpointResult()
        data object Miss : EndpointResult()
        data object TransientError : EndpointResult()
        data object Unauthorized : EndpointResult()
        data object RateLimited : EndpointResult()
    }

    private data class DecodedLyrics(
        val content: String,
        val score: Double?,
    )

    private val jsonFormat by lazy {
        Json {
            isLenient = true
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }

    @Volatile
    private var customClient: HttpClient? = null

    fun setClient(client: HttpClient) {
        synchronized(this) {
            customClient = client
        }
    }

    val client: HttpClient
        get() = customClient ?: error("HttpClient is not initialized. Inject via setClient() before use.")

    var logger: ((String) -> Unit)? = null

    suspend fun fetchLyrics(
        artist: String,
        title: String,
        album: String?,
        durationSeconds: Int,
        endpoints: List<String>,
    ): String? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanAlbum = album?.trim().orEmpty()

        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return null

        val blockedUntil = rateLimitedUntilMs.get()
        if (blockedUntil > System.currentTimeMillis()) {
            throw BetterLyricsTransientException("BetterLyrics rate-limited (cooldown active)")
        }

        var sawTransientError = false
        for (endpoint in endpoints) {
            when (
                val result =
                    fetchLyricsFromEndpoint(
                        endpoint = endpoint,
                        title = cleanTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        durationSeconds = durationSeconds,
                    )
            ) {
                is EndpointResult.Found -> return result.lyrics
                EndpointResult.Unauthorized -> {
                    // Server runs in x-auth-mode: cache — 401 means cache-miss / X-API-Key required.
                    // Short-circuit this track to spare rate-limit quota, but keep trying other tracks.
                    logger?.invoke("$endpoint cache-miss / X-API-Key required (401); skipping remaining endpoints for this track")
                    throw BetterLyricsTransientException("$endpoint returned 401 Unauthorized")
                }
                EndpointResult.RateLimited -> {
                    enterRateLimitCooldown(endpoint)
                    throw BetterLyricsTransientException("$endpoint returned 429 Too Many Requests")
                }
                EndpointResult.TransientError -> {
                    sawTransientError = true
                }
                EndpointResult.Miss -> Unit
            }
        }

        if (sawTransientError) {
            throw BetterLyricsTransientException("BetterLyrics request failed with transient error")
        }

        return null
    }

    private fun enterRateLimitCooldown(endpoint: String) {
        val now = System.currentTimeMillis()
        val previous = rateLimitedUntilMs.get()
        if (previous <= now) {
            val until = now + RATE_LIMIT_COOLDOWN_MS
            if (rateLimitedUntilMs.compareAndSet(previous, until)) {
                logger?.invoke("Rate limited (429) from $endpoint; pausing BetterLyrics requests for ${RATE_LIMIT_COOLDOWN_MS / 1000}s")
            }
        }
    }

    private fun resolveUrl(endpoint: String): String =
        if (endpoint.startsWith("http://") || endpoint.startsWith("https://")) endpoint else "$API_BASE_URL${endpoint.removePrefix("/")}"

    private suspend fun fetchLyricsFromEndpoint(
        endpoint: String,
        title: String,
        artist: String,
        album: String,
        durationSeconds: Int,
    ): EndpointResult {
        logger?.invoke(buildRequestLog(endpoint, title, artist, album, durationSeconds))

        return try {
            val response: HttpResponse =
                client.get(resolveUrl(endpoint)) {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    header(HttpHeaders.Accept, "application/json")
                    parameter("s", title)
                    parameter("a", artist)
                    if (album.isNotBlank()) parameter("al", album)
                    if (durationSeconds > 0) parameter("d", durationSeconds)
                }

            logger?.invoke("$endpoint response status: ${response.status}")

            if (response.status == HttpStatusCode.Unauthorized) {
                return EndpointResult.Unauthorized
            }
            if (response.status == HttpStatusCode.TooManyRequests) {
                return EndpointResult.RateLimited
            }

            val responseText = response.bodyAsText()
            if (!response.status.isSuccess()) {
                logger?.invoke("$endpoint request failed with status: ${response.status}")
                return if (response.status.value >= 500) {
                    EndpointResult.TransientError
                } else {
                    EndpointResult.Miss
                }
            }

            val decoded =
                try {
                    decodeLyrics(responseText)
                } catch (e: Exception) {
                    logger?.invoke("$endpoint parse error: ${e.message}")
                    null
                }

            decoded?.score?.let { score ->
                logger?.invoke("$endpoint match score: $score")
            }
            logger?.invoke("$endpoint lyrics length: ${decoded?.content?.length ?: 0}")
            val content = decoded?.content?.takeIf { it.isNotBlank() }
            if (content != null) EndpointResult.Found(content) else EndpointResult.Miss
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.invoke("$endpoint error fetching lyrics: ${e.stackTraceToString()}")
            EndpointResult.TransientError
        }
    }

    private fun decodeLyrics(responseText: String): DecodedLyrics? {
        val raw = responseText.removePrefix("\uFEFF")
        if (isTtmlPayload(raw)) return DecodedLyrics(content = raw, score = null)

        val root = jsonFormat.parseToJsonElement(responseText)
        val response =
            runCatching {
                jsonFormat.decodeFromJsonElement(TTMLResponse.serializer(), root)
            }.getOrNull()
        if (response != null && isTtmlPayload(response.ttml)) {
            return DecodedLyrics(content = response.ttml, score = response.score)
        }

        val nested = decodeLyricsElement(root, depth = 0) ?: return null
        return nested.copy(score = response?.score ?: nested.score)
    }

    private fun decodeLyricsElement(
        element: JsonElement,
        depth: Int,
    ): DecodedLyrics? {
        if (depth > MAX_RESPONSE_UNWRAP_DEPTH) return null

        return when (element) {
            is JsonObject -> {
                val score = (element["score"] as? JsonPrimitive)?.doubleOrNull
                val payload =
                    element["ttml"]
                        ?: element["lyrics"]
                        ?: element["data"]
                        ?: element["result"]
                        ?: element["response"]
                        ?: return null
                val decoded = decodeLyricsElement(payload, depth + 1) ?: return null
                decoded.copy(score = score ?: decoded.score)
            }

            is JsonPrimitive -> {
                val content = element.contentOrNull ?: return null
                when {
                    isTtmlPayload(content) -> DecodedLyrics(content = content, score = null)
                    depth < MAX_RESPONSE_UNWRAP_DEPTH -> {
                        val nested = runCatching { jsonFormat.parseToJsonElement(content) }.getOrNull() ?: return null
                        decodeLyricsElement(nested, depth + 1)
                    }

                    else -> null
                }
            }

            else -> null
        }
    }

    private fun isTtmlPayload(value: String): Boolean =
        ttmlRootRegex.containsMatchIn(value.take(MAX_TTML_ROOT_SCAN_LENGTH))

    private fun buildRequestLog(
        endpoint: String,
        title: String,
        artist: String,
        album: String,
        durationSeconds: Int,
    ): String =
        buildString {
            append("Sending request to ")
            append(API_BASE_URL)
            append(endpoint)
            append(" (s=")
            append(title)
            append(", a=")
            append(artist)
            if (album.isNotBlank()) {
                append(", al=")
                append(album)
            }
            if (durationSeconds > 0) {
                append(", d=")
                append(durationSeconds)
            }
            append(")")
        }

    suspend fun <T> runSuspendCatching(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
}
