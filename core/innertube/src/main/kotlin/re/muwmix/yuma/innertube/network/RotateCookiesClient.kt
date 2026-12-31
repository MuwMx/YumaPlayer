/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.innertube.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import okhttp3.Credentials
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.OkHttpClient
import re.muwmix.yuma.innertube.models.YouTubeClient
import java.net.Proxy
import java.net.ProxySelector

internal fun resolveProxyMode(proxy: Proxy?, proxySelector: ProxySelector?): String =
    when {
        proxySelector != null -> "selector"
        proxy != null -> "fixed"
        else -> "none"
    }

internal fun configureRotateCookiesOkHttp(
    builder: OkHttpClient.Builder,
    proxy: Proxy?,
    proxySelector: ProxySelector?,
    proxyUsername: String?,
    proxyPassword: String?,
    dns: Dns,
    dispatcher: Dispatcher,
) {
    builder.dns(dns)
    builder.dispatcher(dispatcher)
    when {
        proxySelector != null -> builder.proxySelector(proxySelector)
        proxy != null -> builder.proxy(proxy)
        else -> Unit
    }
    if (!proxyUsername.isNullOrBlank() && !proxyPassword.isNullOrBlank()) {
        val authUsername = proxyUsername.orEmpty()
        val authPassword = proxyPassword.orEmpty()
        builder.proxyAuthenticator { _, response ->
            if (response.request.header("Proxy-Authorization") != null) {
                return@proxyAuthenticator null
            }
            val credential = Credentials.basic(authUsername, authPassword)
            response.request
                .newBuilder()
                .header("Proxy-Authorization", credential)
                .build()
        }
    }
}

class RotateCookiesClient(
    private val proxy: () -> Proxy? = { null },
    private val proxySelector: () -> ProxySelector? = { null },
    private val proxyUsername: () -> String? = { null },
    private val proxyPassword: () -> String? = { null },
    private val dns: () -> Dns = { Dns.SYSTEM },
) {
    private data class ClientKey(
        val proxy: Proxy?,
        val proxySelector: ProxySelector?,
        val proxyUsername: String?,
        val proxyPassword: String?,
        val dns: Dns,
    )

    private var clientKey: ClientKey? = null
    private var httpClient: HttpClient? = null

    fun proxyMode(): String = resolveProxyMode(proxy(), proxySelector())

    @Synchronized
    private fun resolveClient(): HttpClient {
        val currentKey =
            ClientKey(
                proxy = proxy(),
                proxySelector = proxySelector(),
                proxyUsername = proxyUsername(),
                proxyPassword = proxyPassword(),
                dns = dns(),
            )
        val existing = httpClient
        if (existing != null && clientKey == currentKey) return existing
        existing?.close()
        val created = buildClient(currentKey)
        clientKey = currentKey
        httpClient = created
        return created
    }

    @Synchronized
    fun close() {
        httpClient?.close()
        httpClient = null
        clientKey = null
    }

    private fun buildClient(key: ClientKey): HttpClient =
        HttpClient(OkHttp) {
            expectSuccess = false
            followRedirects = false

            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 10_000
                socketTimeoutMillis = 10_000
            }

            engine {
                config {
                    configureRotateCookiesOkHttp(
                        builder = this,
                        proxy = key.proxy,
                        proxySelector = key.proxySelector,
                        proxyUsername = key.proxyUsername,
                        proxyPassword = key.proxyPassword,
                        dns = key.dns,
                        dispatcher =
                            Dispatcher().apply {
                                maxRequests = 4
                                maxRequestsPerHost = 4
                            },
                    )
                }
            }
        }

    suspend fun rotate(cookie: String): RotateCookiesResponse {
        val response =
            resolveClient().post(ROTATE_COOKIES_URL) {
                header(HttpHeaders.Origin, ROTATE_COOKIES_ORIGIN)
                header(HttpHeaders.UserAgent, YouTubeClient.USER_AGENT_WEB)
                header(HttpHeaders.Cookie, cookie)
                setBody(TextContent(ROTATE_COOKIES_BODY, ContentType.Application.Json))
            }
        return RotateCookiesResponse(
            httpStatus = response.status.value,
            contentType = response.headers[HttpHeaders.ContentType],
            body = response.bodyAsText().take(2048),
            setCookieHeaders = response.headers.getAll(HttpHeaders.SetCookie).orEmpty(),
        )
    }

    private companion object {
        const val ROTATE_COOKIES_URL = "https://accounts.google.com/RotateCookies"
        const val ROTATE_COOKIES_ORIGIN = "https://accounts.google.com"
        const val ROTATE_COOKIES_BODY = "[000,\"-0000000000000000000\"]"
    }
}
