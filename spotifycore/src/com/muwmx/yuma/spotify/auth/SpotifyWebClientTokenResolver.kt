// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.int
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import java.util.UUID
import java.util.concurrent.TimeUnit

object SpotifyWebClientTokenResolver {
    const val CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
    const val WEB_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
    const val WEB_CLIENT_VERSION = "1.2.52.442.g3a7c8b9e"
    const val WEB_ORIGIN = "https://open.spotify.com"
    const val WEB_REFERER = "https://open.spotify.com/"
    const val WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val mutex = Mutex()
    private val deviceId: String by lazy { UUID.randomUUID().toString() }

    @Volatile
    private var cachedGrant: SpotifyClientTokenGrant? = null

    private val httpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                    connectTimeout(10, TimeUnit.SECONDS)
                    readTimeout(15, TimeUnit.SECONDS)
                    writeTimeout(10, TimeUnit.SECONDS)
                }
            }
            expectSuccess = false
        }
    }

    suspend fun resolve(): String {
        val current = cachedGrant
        if (current != null && current.isValid()) {
            return current.token
        }
        return mutex.withLock {
            val rechecked = cachedGrant
            if (rechecked != null && rechecked.isValid()) {
                return@withLock rechecked.token
            }
            val fresh = fetchClientToken()
            cachedGrant = fresh
            fresh.token
        }
    }

    fun invalidate() {
        cachedGrant = null
    }

    internal fun buildRequestPayload(deviceId: String = this.deviceId): String =
        buildJsonObject {
            putJsonObject("client_data") {
                put("client_version", WEB_CLIENT_VERSION)
                put("client_id", WEB_CLIENT_ID)
                putJsonObject("js_sdk_data") {
                    put("device_brand", "unknown")
                    put("device_model", "unknown")
                    put("os", "windows")
                    put("os_version", "NT 10.0")
                    put("device_id", deviceId)
                    put("device_type", "computer")
                }
            }
        }.toString()

    internal fun parseClientTokenResponse(
        responseBody: String,
        nowMs: Long = System.currentTimeMillis(),
    ): SpotifyClientTokenGrant {
        val root = SpotifyGqlExecutor.json.parseToJsonElement(responseBody).jsonObject
        val granted =
            root.obj("granted_token")
                ?: throw Spotify.SpotifyException(502, "Web client-token response missing granted_token")
        val token =
            granted.str("token")?.takeIf { it.isNotBlank() && it.all { ch -> ch in '!'..'~' } }
                ?: throw Spotify.SpotifyException(502, "Web client-token response contained an invalid token")
        val expiresSec = granted.int("expires_after_seconds") ?: 0
        val refreshSec = granted.int("refresh_after_seconds")?.takeIf { it > 0 } ?: expiresSec
        val effectiveSec = minOf(expiresSec, refreshSec)
        if (effectiveSec <= 0) {
            throw Spotify.SpotifyException(502, "Web client-token response contained an invalid lifetime")
        }
        val domains =
            granted
                .arr("domains")
                ?.mapNotNull { elem ->
                    runCatching { elem.jsonObject.str("domain")?.trimStart('.')?.lowercase() }.getOrNull()
                }?.filter(String::isNotBlank)
                ?.toSet()
                ?: emptySet()
        val validUntilMs = nowMs + effectiveSec * 1000L - minOf(30_000L, effectiveSec * 100L)
        return SpotifyClientTokenGrant(
            token = token,
            validUntilMs = validUntilMs,
            domains = domains,
        )
    }

    private suspend fun fetchClientToken(): SpotifyClientTokenGrant {
        val payload = buildRequestPayload()
        val response =
            httpClient.post(CLIENT_TOKEN_URL) {
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.UserAgent, WEB_USER_AGENT)
                header(HttpHeaders.Origin, WEB_ORIGIN)
                header(HttpHeaders.Referrer, WEB_REFERER)
                setBody(TextContent(payload, ContentType.Application.Json))
            }
        val bodyText =
            try {
                response.bodyAsText()
            } catch (_: Exception) {
                ""
            }
        if (!response.status.isSuccess()) {
            SpotifyGraphqlClient.log(
                "W",
                "Web client-token failed: status=${response.status.value} body=${bodyText.take(200)}",
            )
            throw Spotify.SpotifyException(
                response.status.value,
                "Web client-token failed with ${response.status.value}: ${bodyText.take(200)}",
            )
        }
        val grant = parseClientTokenResponse(bodyText)
        SpotifyGraphqlClient.log("D", "Web client-token acquired domains=${grant.domains.size}")
        return grant
    }
}
