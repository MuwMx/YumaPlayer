/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.net

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.auth.SpotifyAndroidIdentity
import moe.rukamori.archivetune.spotify.auth.SpotifyWebClientTokenResolver
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import okhttp3.Dispatcher
import java.util.Locale
import java.util.concurrent.TimeUnit

object SpotifyGqlExecutor {
    const val GQL_URL = "https://api-partner.spotify.com/pathfinder/v2/query"

    val json =
        Json {
            isLenient = true
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    fun resolveUserAgent(): String =
        SpotifyGraphqlClient.androidUserAgent ?: SpotifyAndroidIdentity.defaultUserAgent()

    suspend fun resolveClientToken(): String? {
        val provider = SpotifyGraphqlClient.clientTokenProvider
        if (provider != null) {
            return provider.invoke()?.takeIf { it.isNotBlank() }
        }
        return SpotifyGraphqlClient.clientToken?.takeIf { it.isNotBlank() }
    }

    val restClient by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
            defaultRequest {
                url("https://api.spotify.com/v1/")
                header("App-Platform", SpotifyAndroidIdentity.PLATFORM)
                header("Spotify-App-Version", SpotifyAndroidIdentity.CLIENT_VERSION)
                header("X-Client-Id", SpotifyAndroidIdentity.CLIENT_ID)
                header("Accept-Language", Locale.getDefault().toLanguageTag())
            }
            expectSuccess = false
        }
    }

    val gqlClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(30, TimeUnit.SECONDS)
                    writeTimeout(15, TimeUnit.SECONDS)
                    dispatcher(
                        Dispatcher().apply {
                            maxRequests = 64
                            maxRequestsPerHost = 16
                        },
                    )
                }
            }
            defaultRequest {
                header("Accept", "application/json")
                header("Accept-Language", Locale.getDefault().toLanguageTag())
            }
            expectSuccess = false
        }
    }

    suspend fun parseErrorResponseBody(response: HttpResponse): String =
        try { response.bodyAsText() } catch (_: Exception) { "" }

    suspend fun checkResponse(response: HttpResponse, method: String, endpoint: String): HttpResponse {
        if (response.status == HttpStatusCode.Unauthorized) {
            throw Spotify.SpotifyException(401, "Token expired or invalid")
        }
        if (response.status.value !in 200..299) {
            val bodyText = parseErrorResponseBody(response)
            SpotifyGraphqlClient.log("E", "REST $method $endpoint FAILED: ${response.status.value} — ${bodyText.take(200)}")
            throw Spotify.SpotifyException(response.status.value, "Spotify API error ${response.status.value}: $bodyText")
        }
        return response
    }

    fun requireToken(endpoint: String, method: String = "REST"): String =
        SpotifyGraphqlClient.accessToken ?: throw Spotify.SpotifyException(401, "Not authenticated").also {
            SpotifyGraphqlClient.log("E", "$method $endpoint — no token")
        }

    class GqlResult(
        val json: JsonObject?,
        val isPersistedQueryNotFound: Boolean,
    )

    internal const val PATHFINDER_CONTENT_TYPE = "application/json;charset=UTF-8"

    internal fun buildPathfinderHeaders(
        token: String,
        webClientToken: String,
    ): Map<String, String> =
        linkedMapOf(
            HttpHeaders.Accept to "application/json",
            "app-platform" to "WebPlayer",
            "spotify-app-version" to SpotifyWebClientTokenResolver.WEB_CLIENT_VERSION,
            HttpHeaders.Origin to SpotifyWebClientTokenResolver.WEB_ORIGIN,
            HttpHeaders.Referrer to SpotifyWebClientTokenResolver.WEB_REFERER,
            HttpHeaders.UserAgent to SpotifyWebClientTokenResolver.WEB_USER_AGENT,
            HttpHeaders.Authorization to "Bearer $token",
            "client-token" to webClientToken,
        )

    suspend fun executeGqlWithRetries(
        operationName: String,
        token: String,
        body: JsonObject,
    ): GqlResult {
        val maxRetries = 3
        val webClientToken = SpotifyWebClientTokenResolver.resolve()
        val sha256Hash = body.obj("extensions")?.obj("persistedQuery")?.str("sha256Hash")
        for (attempt in 0 until maxRetries) {
            val retrySuffix = if (attempt > 0) " [retry $attempt]" else ""
            SpotifyGraphqlClient.log("D", "GQL POST $operationName$retrySuffix")

            val pathfinderHeaders = buildPathfinderHeaders(token, webClientToken)
            val appPlatform = pathfinderHeaders["app-platform"]
            SpotifyGraphqlClient.log(
                "D",
                "[SpotifyHomeDiag] GQL req: op=$operationName$retrySuffix hash=${sha256Hash ?: "null"} appPlatform=$appPlatform hasClientToken=${webClientToken.isNotBlank()} clientTokenLen=${webClientToken.length} hasAccessToken=${token.isNotBlank()} accessTokenLen=${token.length}",
            )
            val response = gqlClient.post(GQL_URL) {
                headers.remove(HttpHeaders.Accept)
                pathfinderHeaders.forEach { (name, value) ->
                    header(name, value)
                }
                setBody(TextContent(body.toString(), ContentType.parse(PATHFINDER_CONTENT_TYPE)))
            }

            SpotifyGraphqlClient.log("D", "GQL POST $operationName -> ${response.status.value}")
            SpotifyGraphqlClient.log(
                "D",
                "[SpotifyHomeDiag] GQL resp: op=$operationName status=${response.status.value}",
            )

            if (response.status == HttpStatusCode.Unauthorized) {
                val bodyText = parseErrorResponseBody(response)
                SpotifyGraphqlClient.log(
                    "E",
                    "[SpotifyHomeDiag] GQL $operationName non-200: status=401 body=${bodyText.take(400)}",
                )
                SpotifyGraphqlClient.log("E", "GQL $operationName FAILED: 401 — ${bodyText.take(200)}")
                SpotifyWebClientTokenResolver.invalidate()
                throw Spotify.SpotifyException(401, "Token expired or invalid")
            }
            if (response.status == HttpStatusCode.TooManyRequests) {
                val retryAfter = response.headers["Retry-After"]?.toLongOrNull() ?: (2L * (attempt + 1))
                val bodyText = parseErrorResponseBody(response)
                SpotifyGraphqlClient.log(
                    "W",
                    "[SpotifyHomeDiag] GQL $operationName non-200: status=429 body=${bodyText.take(400)}",
                )
                if (attempt < maxRetries - 1) {
                    SpotifyGraphqlClient.log("W", "GQL $operationName -> 429, waiting ${retryAfter}s (attempt ${attempt + 1}/$maxRetries)")
                    delay(retryAfter * 1000)
                    continue
                }
                SpotifyGraphqlClient.log("E", "GQL $operationName FAILED: 429 — ${bodyText.take(200)}")
                throw Spotify.SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
            }
            if (response.status == HttpStatusCode.PreconditionFailed) {
                val bodyText = parseErrorResponseBody(response)
                SpotifyGraphqlClient.log(
                    "W",
                    "[SpotifyHomeDiag] GQL $operationName non-200: status=412 body=${bodyText.take(400)}",
                )
                SpotifyGraphqlClient.log("W", "GQL $operationName -> 412 — ${bodyText.take(200)}")
                return GqlResult(json = null, isPersistedQueryNotFound = true)
            }
            if (response.status.value !in 200..299) {
                if (response.status == HttpStatusCode.Forbidden) {
                    SpotifyWebClientTokenResolver.invalidate()
                }
                val bodyText = parseErrorResponseBody(response)
                SpotifyGraphqlClient.log(
                    "E",
                    "[SpotifyHomeDiag] GQL $operationName non-200: status=${response.status.value} body=${bodyText.take(400)}",
                )
                SpotifyGraphqlClient.log("E", "GQL $operationName FAILED: ${response.status.value} — ${bodyText.take(200)}")
                throw Spotify.SpotifyException(response.status.value, "GraphQL error ${response.status.value}: ${bodyText.take(200)}")
            }

            val rawBody = response.bodyAsText()
            val responseJson = json.parseToJsonElement(rawBody).jsonObject
            val errors = responseJson.arr("errors")
            if (errors != null && errors.isNotEmpty()) {
                SpotifyGraphqlClient.log(
                    "E",
                    "[SpotifyHomeDiag] GQL $operationName 200 errors=${errors.toString().take(400)}",
                )
                val errorMsg = errors[0].jsonObject.str("message") ?: "Unknown GraphQL error"
                if (errorMsg.contains("PersistedQueryNotFound", ignoreCase = true)) {
                    return GqlResult(json = null, isPersistedQueryNotFound = true)
                }
                SpotifyGraphqlClient.log("E", "GQL $operationName returned error: $errorMsg")
                throw Spotify.SpotifyException(400, "GraphQL: $errorMsg")
            }

            if (operationName == "home") {
                val homeData = responseJson.obj("data")?.obj("home")
                val items = homeData?.obj("sectionContainer")?.obj("sections")?.arr("items")
                if (homeData == null || items == null || items.isEmpty()) {
                    SpotifyGraphqlClient.log(
                        "W",
                        "[SpotifyHomeDiag] GQL home 200 empty/null: homeNull=${homeData == null} itemsCount=${items?.size ?: -1} body=${rawBody.take(400)}",
                    )
                }
            }

            return GqlResult(json = responseJson, isPersistedQueryNotFound = false)
        }

        throw Spotify.SpotifyException(429, "Rate limited after $maxRetries retries")
    }

    suspend inline fun <reified T> authenticatedGet(
        endpoint: String,
        failFastOn429: Boolean = false,
        crossinline block: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): T {
        val token = requireToken(endpoint, "REST")
        val clientToken = resolveClientToken()
        val userAgent = resolveUserAgent()
        val maxRetries = if (failFastOn429) 1 else 3
        val maxRetryDelaySec = 3L
        for (attempt in 0 until maxRetries) {
            val retrySuffix = if (attempt > 0) " [retry $attempt]" else ""
            SpotifyGraphqlClient.log("D", "REST GET $endpoint$retrySuffix")
            val response = restClient.get(endpoint) {
                header(HttpHeaders.UserAgent, userAgent)
                header("Authorization", "Bearer $token")
                if (!clientToken.isNullOrBlank()) {
                    header("client-token", clientToken)
                }
                block()
            }
            SpotifyGraphqlClient.log("D", "REST GET $endpoint -> ${response.status.value}")

            if (response.status == HttpStatusCode.Unauthorized) {
                throw Spotify.SpotifyException(401, "Token expired or invalid")
            }
            if (response.status == HttpStatusCode.TooManyRequests) {
                val retryAfter = response.headers["Retry-After"]?.toLongOrNull() ?: (2L * (attempt + 1))
                if (failFastOn429 || retryAfter > maxRetryDelaySec) {
                    SpotifyGraphqlClient.log("W", "REST $endpoint -> 429, failing fast (retryAfter=${retryAfter}s)")
                    throw Spotify.SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
                }
                if (attempt < maxRetries - 1) {
                    SpotifyGraphqlClient.log("W", "REST $endpoint -> 429, waiting ${retryAfter}s (attempt ${attempt + 1}/$maxRetries)")
                    delay(retryAfter * 1000)
                    continue
                }
                throw Spotify.SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
            }
            return checkResponse(response, "GET", endpoint).body()
        }

        throw Spotify.SpotifyException(429, "Rate limited after $maxRetries retries")
    }

    suspend inline fun <reified T> restPost(
        endpoint: String,
        body: Any? = null,
        crossinline block: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): T {
        val token = requireToken(endpoint, "REST POST")
        val clientToken = resolveClientToken()
        val userAgent = resolveUserAgent()
        val response =
            restClient.post(endpoint) {
                header(HttpHeaders.UserAgent, userAgent)
                header("Authorization", "Bearer $token")
                if (!clientToken.isNullOrBlank()) {
                    header("client-token", clientToken)
                }
                if (body != null) setBody(body)
                block()
            }
        return checkResponse(response, "POST", endpoint).body()
    }

    suspend inline fun <reified T> restPut(
        endpoint: String,
        body: Any? = null,
        crossinline block: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): T {
        val token = requireToken(endpoint, "REST PUT")
        val clientToken = resolveClientToken()
        val userAgent = resolveUserAgent()
        val response =
            restClient.put(endpoint) {
                header(HttpHeaders.UserAgent, userAgent)
                header("Authorization", "Bearer $token")
                if (!clientToken.isNullOrBlank()) {
                    header("client-token", clientToken)
                }
                if (body != null) setBody(body)
                block()
            }
        return checkResponse(response, "PUT", endpoint).body()
    }

    suspend inline fun <reified T> restDelete(
        endpoint: String,
        crossinline block: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {},
    ): T {
        val token = requireToken(endpoint, "REST DELETE")
        val clientToken = resolveClientToken()
        val userAgent = resolveUserAgent()
        val response =
            restClient.delete(endpoint) {
                header(HttpHeaders.UserAgent, userAgent)
                header("Authorization", "Bearer $token")
                if (!clientToken.isNullOrBlank()) {
                    header("client-token", clientToken)
                }
                block()
            }
        return checkResponse(response, "DELETE", endpoint).body()
    }
}
