// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.net

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.auth.SpotifyAndroidIdentity
import okhttp3.Dispatcher
import java.util.Locale
import java.util.concurrent.TimeUnit

internal object SpotifySpclientTransport {
    const val BASE_URL = "https://spclient.wg.spotify.com/"

    private val client by lazy {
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
            expectSuccess = false
        }
    }

    fun requireUsername(): String =
        SpotifyGraphqlClient.username?.takeIf { it.isNotBlank() }
            ?: throw Spotify.SpotifyException(401, "Spotify username unavailable")

    suspend fun getBytes(
        pathWithQuery: String,
        accept: String = "application/x-protobuf",
        failFastOn429: Boolean = false,
        block: HttpRequestBuilder.() -> Unit = {},
    ): ByteArray =
        executeWithRetry(method = "GET", path = pathWithQuery, failFastOn429 = failFastOn429) { token, clientToken, userAgent ->
            client.get(resolveUrl(pathWithQuery)) {
                applyCommonHeaders(token, clientToken, userAgent, accept)
                header("x-accept-list-items", "audio-track")
                block()
            }
        }.body()

    suspend fun getText(
        pathWithQuery: String,
        accept: String = "application/json",
        failFastOn429: Boolean = false,
        block: HttpRequestBuilder.() -> Unit = {},
    ): String =
        executeWithRetry(method = "GET", path = pathWithQuery, failFastOn429 = failFastOn429) { token, clientToken, userAgent ->
            client.get(resolveUrl(pathWithQuery)) {
                applyCommonHeaders(token, clientToken, userAgent, accept)
                header("x-accept-list-items", "audio-track")
                block()
            }
        }.bodyAsText()

    suspend fun postBytes(
        pathWithQuery: String,
        body: ByteArray,
        contentType: String = "application/x-protobuf",
        accept: String = contentType,
        failFastOn429: Boolean = false,
        block: HttpRequestBuilder.() -> Unit = {},
    ): ByteArray =
        executeWithRetry(method = "POST", path = pathWithQuery, failFastOn429 = failFastOn429) { token, clientToken, userAgent ->
            client.post(resolveUrl(pathWithQuery)) {
                applyCommonHeaders(token, clientToken, userAgent, accept)
                setBody(ByteArrayContent(body, ContentType.parse(contentType)))
                block()
            }
        }.body()

    private suspend fun executeWithRetry(
        method: String,
        path: String,
        failFastOn429: Boolean,
        send: suspend (token: String, clientToken: String?, userAgent: String) -> HttpResponse,
    ): HttpResponse =
        withContext(Dispatchers.IO) {
            val token = SpotifyGqlExecutor.requireToken(path, "SPCLIENT_$method")
            val clientToken = SpotifyGqlExecutor.resolveClientToken()
            val userAgent = SpotifyGqlExecutor.resolveUserAgent()
            val maxRetries = if (failFastOn429) 1 else 3
            val maxRetryDelaySec = 3L
            for (attempt in 0 until maxRetries) {
                val response = send(token, clientToken, userAgent)
                if (response.status == HttpStatusCode.Unauthorized) {
                    throw Spotify.SpotifyException(401, "Token expired or invalid")
                }
                if (response.status == HttpStatusCode.TooManyRequests) {
                    val retryAfter = response.headers["Retry-After"]?.toLongOrNull() ?: (2L * (attempt + 1))
                    if (failFastOn429 || retryAfter > maxRetryDelaySec || attempt >= maxRetries - 1) {
                        throw Spotify.SpotifyException(429, "Rate limited", retryAfterSec = retryAfter)
                    }
                    delay(retryAfter * 1000)
                    continue
                }
                if (response.status.value !in 200..299) {
                    val bodyText = SpotifyGqlExecutor.parseErrorResponseBody(response)
                    SpotifyGraphqlClient.log(
                        "E",
                        "SPCLIENT $method $path FAILED: ${response.status.value} — ${bodyText.take(200)}",
                    )
                    throw Spotify.SpotifyException(
                        response.status.value,
                        "Spotify spclient error ${response.status.value}: $bodyText",
                    )
                }
                return@withContext response
            }
            throw Spotify.SpotifyException(429, "Rate limited after $maxRetries retries")
        }

    private fun HttpRequestBuilder.applyCommonHeaders(
        token: String,
        clientToken: String?,
        userAgent: String,
        accept: String,
    ) {
        header(HttpHeaders.Authorization, "Bearer $token")
        if (!clientToken.isNullOrBlank()) {
            header("client-token", clientToken)
        }
        header(HttpHeaders.UserAgent, userAgent)
        header("App-Platform", SpotifyAndroidIdentity.PLATFORM)
        header("Spotify-App-Version", SpotifyAndroidIdentity.CLIENT_VERSION)
        header("X-Client-Id", SpotifyAndroidIdentity.CLIENT_ID)
        header(HttpHeaders.Accept, accept)
        header(HttpHeaders.AcceptLanguage, Locale.getDefault().toLanguageTag())
    }

    private fun resolveUrl(pathWithQuery: String): String =
        if (pathWithQuery.startsWith("https://")) pathWithQuery else "$BASE_URL${pathWithQuery.removePrefix("/")}"
}
