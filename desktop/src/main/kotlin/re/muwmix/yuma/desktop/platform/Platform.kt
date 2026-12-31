/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.platform

import androidx.compose.ui.text.font.FontFamily
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import re.muwmix.yuma.betterlyrics.BetterLyrics
import re.muwmix.yuma.cipher.CipherBridge
import re.muwmix.yuma.cipher.CipherEngineType
import re.muwmix.yuma.desktop.data.DesktopPaths
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.data.DesktopStore
import re.muwmix.yuma.desktop.util.ImageLoader
import re.muwmix.yuma.flaccore.FlacConfig
import re.muwmix.yuma.flaccore.FlacKvStore
import re.muwmix.yuma.flaccore.monochrome.MonoHttpClient
import re.muwmix.yuma.flaccore.monochrome.MonoHttpResponse
import re.muwmix.yuma.flaccore.monochrome.MonochromeConfig
import re.muwmix.yuma.flaccore.monochrome.MonochromeSource
import re.muwmix.yuma.flaccore.monochrome.MonochromeServers
import re.muwmix.yuma.flaccore.monochrome.MonochromeSessionManager
import re.muwmix.yuma.flaccore.qbdlx.QbdlxApiClient
import re.muwmix.yuma.flaccore.qbdlx.QbdlxCredentialStore
import re.muwmix.yuma.flaccore.qbdlx.QbdlxPoolProvider
import re.muwmix.yuma.flaccore.qbdlx.QbdlxSigner
import re.muwmix.yuma.flaccore.qbdlx.QobuzWebCredentialsClient
import re.muwmix.yuma.flaccore.qbdlx.QbdlxQobuzSource
import re.muwmix.yuma.flaccore.ratelimit.AggregatorRateLimiter
import re.muwmix.yuma.flaccore.streaming.FlacStreamRegistry
import re.muwmix.yuma.flaccore.streaming.MonochromeStreamResolver
import re.muwmix.yuma.flaccore.streaming.QbdlxStreamResolver
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.network.PlaybackAuthState
import re.muwmix.yuma.obfuscator.MoriCipherConfig
import re.muwmix.yuma.obfuscator.MoriCipherRuntime
import re.muwmix.yuma.obfuscator.MoriRhinoCipherAdapter
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pure-JVM replacement for the Android Hilt modules:
 *  - cipher runtime bootstrap (Rhino)
 *  - lossless FLAC providers (qbdlx + monochrome)
 *  - proxy / locale / image loader configuration
 */
object DesktopPlatform {
    @Volatile
    private var settingsRef: DesktopSettings = DesktopSettings()
    private lateinit var store: DesktopStore

    @Volatile
    private var initialized = false

    private val losslessHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val kvStore = object : FlacKvStore {
        override suspend fun get(key: String): String? = withContext(Dispatchers.IO) { store.getFlacKv(key) }

        override suspend fun put(key: String, value: String?) = withContext(Dispatchers.IO) { store.putFlacKv(key, value) }
    }

    private val flacConfig = object : FlacConfig {
        override suspend fun qbdlxEnabled(): Boolean {
            val s = settingsRef
            return s.useLossless && s.qobuzEnabled
        }

        override suspend fun qobuzEnabled(): Boolean = settingsRef.qobuzEnabled

        override suspend fun qbdlxAppId(): String = settingsRef.qobuzAppId

        override suspend fun qbdlxAppSecret(): String = settingsRef.qobuzAppSecret

        override suspend fun qbdlxTokenPool(): String = settingsRef.qobuzTokenPool
    }

    private val monochromeConfig = object : MonochromeConfig {
        override suspend fun monochromeEnabled(): Boolean {
            val s = settingsRef
            return s.useLossless && s.monochromeEnabled
        }

        override suspend fun customServers(): List<String> =
            settingsRef.monochromeServers.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }

        override suspend fun providerOrder(): List<String> {
            val raw = settingsRef.providerOrder.ifBlank { "monochrome,qbdlx" }
            return raw.split(",").map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }
        }
    }

    private val monoHttpClient = MonoHttpClient { url, headers ->
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(url)
            headers.forEach { (k, v) -> builder.header(k, v) }
            losslessHttp.newCall(builder.build()).execute().use { response ->
                val bytes = response.body?.bytes()
                MonoHttpResponse(
                    code = response.code,
                    body = bytes?.decodeToString().orEmpty(),
                    headers = buildMap {
                        for (i in 0 until response.headers.size) {
                            put(response.headers.name(i), response.headers.value(i))
                        }
                    },
                    bytes = bytes,
                )
            }
        }
    }

    private data class MonoPostClient(private val delegate: OkHttpClient) : MonoHttpClient {
        override suspend fun get(url: String, headers: Map<String, String>): MonoHttpResponse = withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
            headers.forEach { (k, v) -> b.header(k, v) }
            delegate.newCall(b.build()).execute().use { r ->
                val bytes = r.body?.bytes()
                MonoHttpResponse(
                    r.code,
                    bytes?.decodeToString().orEmpty(),
                    buildMap { for (i in 0 until r.headers.size) put(r.headers.name(i), r.headers.value(i)) },
                    bytes,
                )
            }
        }

        override suspend fun post(
            url: String,
            headers: Map<String, String>,
            body: ByteArray,
            contentType: String,
        ): MonoHttpResponse = withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
                .post(body.toRequestBody(contentType.toMediaType()))
            headers.forEach { (k, v) -> b.header(k, v) }
            delegate.newCall(b.build()).execute().use { r ->
                val bytes = r.body?.bytes()
                MonoHttpResponse(
                    r.code,
                    bytes?.decodeToString().orEmpty(),
                    buildMap { for (i in 0 until r.headers.size) put(r.headers.name(i), r.headers.value(i)) },
                    bytes,
                )
            }
        }
    }

    private val monoHttp: MonoHttpClient = MonoPostClient(losslessHttp)

    val flacRegistry: FlacStreamRegistry by lazy {
        val webCredsClient = QobuzWebCredentialsClient(sharedClient = losslessHttp)
        val credentialStore = QbdlxCredentialStore(
            config = flacConfig,
            kvStore = kvStore,
            poolProvider = QbdlxPoolProvider { flacConfig.qbdlxTokenPool() },
            webCreds = webCredsClient,
        )
        val signer = QbdlxSigner()
        val apiClient = QbdlxApiClient(
            config = flacConfig,
            sharedClient = losslessHttp,
            signer = signer,
            signingResolver = credentialStore,
        )
        val qbdlxSource = QbdlxQobuzSource(
            apiClient = apiClient,
            credentialStore = credentialStore,
            rateLimiter = AggregatorRateLimiter(),
            config = flacConfig,
        )
        val qbdlxResolver = QbdlxStreamResolver(qbdlxSource)

        val servers = MonochromeServers(kvStore = kvStore, config = monochromeConfig)
        val session = MonochromeSessionManager(
            kvStore = kvStore,
            httpClient = monoHttp,
            webCheck = { _, _ -> null },
        )
        val source = MonochromeSource(servers = servers, httpClient = monoHttp, session = session)
        val monoResolver = MonochromeStreamResolver(source = source, config = monochromeConfig)

        FlacStreamRegistry(
            qbdlx = { q, ql -> qbdlxResolver.resolve(q, ql) },
            monochrome = { q, ql -> monoResolver.resolve(q, ql) },
            providerOrder = { monochromeConfig.providerOrder() },
        )
    }

    fun init(store: DesktopStore, settings: DesktopSettings) {
        if (initialized) {
            applySettings(settings)
            return
        }
        this.store = store
        initialized = true
        applySettings(settings)
        warmFlac()
        runCatching {
            CipherBridge.registerFactory(CipherEngineType.RHINO) {
                MoriCipherRuntime.initialize(
                    MoriCipherConfig(
                        cacheDirectory = File(DesktopPaths.moriCacheDir, "mori_cipher").also { it.mkdirs() },
                        proxyProvider = { YouTube.streamProxy },
                    ),
                )
                MoriRhinoCipherAdapter()
            }
            CipherBridge.selectEngine(CipherEngineType.RHINO)
        }.onFailure { System.err.println("Cipher runtime init failed: ${it.message}") }
        runCatching {
            BetterLyrics.setClient(
                HttpClient(OkHttp) {
                    expectSuccess = false
                    install(ContentNegotiation) {
                        json(Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true })
                    }
                },
            )
        }
        ImageLoader.configure(
            headers = { emptyMap() },
            proxy = { parseProxy(settingsRef) },
        )
    }

    fun applySettings(settings: DesktopSettings) {
        settingsRef = settings
        val proxy = parseProxy(settings)
        runCatching {
            YouTube.proxy = proxy
            YouTube.proxyUsername = proxyCredentials(settings)?.first
            YouTube.proxyPassword = proxyCredentials(settings)?.second
            YouTube.locale = YouTubeLocale(gl = Locale.getDefault().country.ifBlank { "US" }, hl = Locale.getDefault().toLanguageTag())
        }
    }

    /** Deep link / startup warmup for the FLAC providers. */
    private fun warmFlac() {
        runCatching { flacRegistry.timeoutMs = 12_000L }
    }

    fun parseProxy(settings: DesktopSettings): Proxy? {
        if (!settings.useProxy) return null
        val raw = settings.customProxy.trim()
        if (raw.isBlank()) return null
        return runCatching {
            var value = raw
            var type = Proxy.Type.HTTP
            if (value.contains("://")) {
                val scheme = value.substringBefore("://").lowercase(Locale.ROOT)
                value = value.substringAfter("://")
                if (scheme.startsWith("socks")) type = Proxy.Type.SOCKS
            }
            value = value.substringBefore("/")
            val userInfo = value.substringBefore("@", "")
            if (value.contains("@")) value = value.substringAfter("@")
            val host = value.substringBefore(":")
            val port = if (value.contains(":")) value.substringAfter(":").toIntOrNull() ?: 8080 else 8080
            Proxy(type, InetSocketAddress.createUnresolved(host, port))
        }.getOrNull()
    }

    private fun proxyCredentials(settings: DesktopSettings): Pair<String, String>? {
        val raw = settings.customProxy.trim().substringAfter("://", "")
        if (!raw.contains("@")) return null
        val userInfo = raw.substringBefore("@")
        if (!userInfo.contains(":")) return null
        return userInfo.substringBefore(":") to userInfo.substringAfter(":")
    }

    fun authStateFromSession(
        cookie: String,
        visitorData: String?,
        dataSyncId: String?,
    ): PlaybackAuthState = PlaybackAuthState(
        cookie = cookie,
        visitorData = visitorData,
        dataSyncId = dataSyncId,
    ).normalized()
}
