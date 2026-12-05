package com.yuma.network

import com.yuma.domain.model.SourceService
import com.yuma.domain.repository.SpotifyAuthToken
import com.yuma.domain.repository.TidalAuthTokens
import io.ktor.client.HttpClient
import io.ktor.client.engine.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.auth.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json

/**
 * Network module providing configured HTTP clients for each service.
 * Platform-specific engines: Android -> OkHttp, Desktop -> CIO/OkHttp
 */
object ApiClients {

    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
    private const val CONNECT_TIMEOUT = 30_000
    private const val READ_TIMEOUT = 30_000

    @Volatile
    private var _spotifyClient: HttpClient? = null
    @Volatile
    private var _tidalClient: HttpClient? = null
    @Volatile
    private var _qobuzClient: HttpClient? = null
    @Volatile
    private var _genericClient: HttpClient? = null

    fun spotifyClient(
        tokenProvider: () -> SpotifyAuthToken?,
        dispatcher: CoroutineDispatcher
    ): HttpClient = _spotifyClient ?: createSpotifyClient(tokenProvider, dispatcher).also { _spotifyClient = it }

    fun tidalClient(
        tokenProvider: () -> TidalAuthTokens?,
        dispatcher: CoroutineDispatcher
    ): HttpClient = _tidalClient ?: createTidalClient(tokenProvider, dispatcher).also { _tidalClient = it }

    fun qobuzClient(dispatcher: CoroutineDispatcher): HttpClient = _qobuzClient ?: createQobuzClient(dispatcher).also { _qobuzClient = it }

    fun genericClient(dispatcher: CoroutineDispatcher): HttpClient = _genericClient ?: createGenericClient(dispatcher).also { _genericClient = it }

    private fun createSpotifyClient(
        tokenProvider: () -> SpotifyAuthToken?,
        dispatcher: CoroutineDispatcher
    ): HttpClient = createClient(dispatcher) {
        defaultRequest {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
            header("App-Platform", "WebPlayer")
        }
        install(Auth) {
            bearer {
                loadTokens {
                    val token = tokenProvider()?.accessToken
                    if (token != null && token.isNotBlank()) {
                        BearerTokens(accessToken = token, refreshToken = null)
                    } else {
                        BearerTokens(accessToken = "", refreshToken = null)
                    }
                }
                refreshTokens = { _, _, _ ->
                    // Token refresh handled externally via SpotifyAuthRepository
                    BearerTokens(accessToken = tokenProvider()?.accessToken ?: "", refreshToken = null)
                }
            }
        }
        install(Logging) {
            level = LogLevel.HEADERS
        }
    }

    private fun createTidalClient(
        tokenProvider: () -> TidalAuthTokens?,
        dispatcher: CoroutineDispatcher
    ): HttpClient = createClient(dispatcher) {
        defaultRequest {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
        }
        install(Auth) {
            bearer {
                loadTokens {
                    val token = tokenProvider()?.accessToken
                    if (token != null && token.isNotBlank()) {
                        BearerTokens(accessToken = token, refreshToken = null)
                    } else {
                        BearerTokens(accessToken = "", refreshToken = null)
                    }
                }
            }
        }
    }

    private fun createQobuzClient(dispatcher: CoroutineDispatcher): HttpClient = createClient(dispatcher) {
        defaultRequest {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
            header("X-App-Id", "com.qobuz.android")
        }
    }

    private fun createGenericClient(dispatcher: CoroutineDispatcher): HttpClient = createClient(dispatcher) {
        defaultRequest {
            header("User-Agent", USER_AGENT)
            header("Accept", "application/json")
        }
    }

    @Suppress("UNUSED_PARAMETER")
    private fun createClient(
        dispatcher: CoroutineDispatcher,
        configure: HttpClientConfig<*>.() -> Unit = {}
    ): HttpClient {
        val engine = when {
            isAndroid() -> io.ktor.client.engine.android.Android
            isJvm() -> io.ktor.client.engine.cio.CIO
            else -> io.ktor.client.engine.cio.CIO
        }
        return HttpClient(engine) {
            install(JsonFeature) {
                serializer = KotlinxSerializer(Json {
                    isLenient = true
                    ignoreUnknownKeys = true
                })
            }
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT
                requestTimeoutMillis = READ_TIMEOUT
                socketTimeoutMillis = READ_TIMEOUT
            }
            install(ExpectSuccess) {
                // Handle non-2xx responses manually
            }
            configure()
        }
    }

    private fun isAndroid(): Boolean = System.getProperty("java.vendor")?.contains("Android") == true

    private fun isJvm(): Boolean = !isAndroid()

    fun closeAll() {
        _spotifyClient?.close()
        _tidalClient?.close()
        _qobuzClient?.close()
        _genericClient?.close()
        _spotifyClient = null
        _tidalClient = null
        _qobuzClient = null
        _genericClient = null
    }
}

@Suppress("UNUSED_PARAMETER")
private fun <T> HttpClientConfig<T>.configure() = Unit