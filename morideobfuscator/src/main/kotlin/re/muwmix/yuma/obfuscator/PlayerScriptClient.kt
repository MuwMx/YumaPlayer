/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.obfuscator

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.Proxy
import java.util.concurrent.TimeUnit

internal data class PlayerScript(
    val playerId: String,
    val url: String,
    val source: String,
)

internal enum class PlayerScriptFetchStage {
    DISCOVERING,
    DOWNLOADING,
}

internal class PlayerScriptCache(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Entry(
        val script: PlayerScript,
        val fetchedAtMillis: Long,
    )

    private class ActiveFetch(
        val deferred: CompletableDeferred<PlayerScript>,
        val isForced: Boolean,
        val generation: Long,
    )

    @Volatile
    private var entry: Entry? = null
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeFetch: ActiveFetch? = null
    private var nextGeneration: Long = 0L
    private var latestStoredGeneration: Long = 0L

    suspend fun getOrFetch(
        force: Boolean,
        refreshIntervalMillis: Long,
        loader: suspend () -> PlayerScript,
    ): PlayerScript {
        currentCoroutineContext().ensureActive()
        if (!force) {
            val now = clock()
            entry?.takeIf { now - it.fetchedAtMillis < refreshIntervalMillis }?.let {
                return it.script
            }
        }

        val (fetch, isInitiator) =
            mutex.withLock {
                if (!force) {
                    val currentNow = clock()
                    entry?.takeIf { currentNow - it.fetchedAtMillis < refreshIntervalMillis }?.let {
                        return it.script
                    }
                }
                activeFetch
                    ?.takeIf { !it.deferred.isCompleted && (!force || it.isForced) }
                    ?.let { return@withLock it to false }
                ActiveFetch(
                    deferred = CompletableDeferred(),
                    isForced = force,
                    generation = ++nextGeneration,
                ).also { activeFetch = it } to true
            }

        if (isInitiator) {
            scope.launch {
                try {
                    val script = loader()
                    mutex.withLock {
                        if (fetch.generation > latestStoredGeneration) {
                            entry = Entry(script = script, fetchedAtMillis = clock())
                            latestStoredGeneration = fetch.generation
                        }
                        if (activeFetch === fetch) {
                            activeFetch = null
                        }
                    }
                    fetch.deferred.complete(script)
                } catch (throwable: Throwable) {
                    fetch.deferred.completeExceptionally(throwable)
                } finally {
                    withContext(NonCancellable) {
                        mutex.withLock {
                            if (activeFetch === fetch) {
                                activeFetch = null
                            }
                        }
                    }
                }
            }
        }

        return fetch.deferred.await()
    }
}

internal class PlayerScriptClient(
    private val proxyProvider: () -> Proxy?,
    private val cache: PlayerScriptCache = sharedCache,
    private val baseOkHttpClient: OkHttpClient? = null,
) {
    private class CachedClient(
        val proxy: Proxy,
        val client: OkHttpClient,
    )

    private val clientLock = Any()

    @Volatile
    private var cachedClient: CachedClient? = null

    suspend fun fetch(
        videoId: String?,
        force: Boolean = false,
        refreshIntervalMillis: Long = MORI_CIPHER_REFRESH_INTERVAL_MILLIS,
        onStageChanged: (PlayerScriptFetchStage) -> Unit,
    ): PlayerScript =
        cache.getOrFetch(
            force = force,
            refreshIntervalMillis = refreshIntervalMillis,
        ) {
            fetchFromNetwork(videoId, onStageChanged)
        }

    private suspend fun fetchFromNetwork(
        videoId: String?,
        onStageChanged: (PlayerScriptFetchStage) -> Unit,
    ): PlayerScript =
        withContext(Dispatchers.IO) {
            val client = clientFor(proxyProvider() ?: Proxy.NO_PROXY)
            try {
                println("PlayerScriptClient: 1. DISCOVERING...")
                onStageChanged(PlayerScriptFetchStage.DISCOVERING)

                println("PlayerScriptClient: 2. Fetching IFRAME_API_URL: $IFRAME_API_URL")
                val iframeBody = client.fetchText(IFRAME_API_URL, MAX_DISCOVERY_BYTES)
                println("PlayerScriptClient: 3. IFRAME fetched, len=${iframeBody.length}. Matching patterns...")

                val discoveredPath =
                    playerPathPatterns.firstNotNullOfOrNull { pattern ->
                        pattern.find(iframeBody)?.groupValues?.getOrNull(1)
                    } ?: playerIdPattern
                        .find(iframeBody)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?.let { "/s/player/$it/player_es6.vflset/en_US/base.js" }
                    ?: videoId
                        ?.takeIf(VIDEO_ID_PATTERN::matches)
                        ?.let { id ->
                            println("PlayerScriptClient: 3a. Iframe failed, fetching embed for $id...")
                            val embedBody = client.fetchText("$YOUTUBE_ORIGIN/embed/$id", MAX_DISCOVERY_BYTES)
                            println("PlayerScriptClient: 3b. Embed fetched, matching...")
                            playerPathPatterns.firstNotNullOfOrNull { pattern ->
                                pattern.find(embedBody)?.groupValues?.getOrNull(1)
                            } ?: playerIdPattern
                                .find(embedBody)
                                ?.groupValues
                                ?.getOrNull(1)
                                ?.let { "/s/player/$it/player_es6.vflset/en_US/base.js" }
                        } ?: throw MoriCipherException("YouTube player URL was not found")

                println("PlayerScriptClient: 4. Discovered path: $discoveredPath")
                val unescapedPath = discoveredPath.replace("\\/", "/")
                    .replace("/player_ias.vflset/", "/player_es6.vflset/")
                val playerUrl =
                    when {
                        unescapedPath.startsWith("http") -> unescapedPath
                        unescapedPath.startsWith("//") -> "https:$unescapedPath"
                        else -> "$YOUTUBE_ORIGIN${if (unescapedPath.startsWith("/")) "" else "/"}$unescapedPath"
                    }

                val playerId =
                    PLAYER_ID_PATTERN
                        .find(playerUrl)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?: throw MoriCipherException("YouTube player identifier was invalid")

                println("PlayerScriptClient: 5. DOWNLOADING playerUrl: $playerUrl")
                onStageChanged(PlayerScriptFetchStage.DOWNLOADING)
                val source = client.fetchText(playerUrl, MAX_PLAYER_BYTES)
                println("PlayerScriptClient: 6. SUCCESS, script len=${source.length}")
                PlayerScript(playerId = playerId, url = playerUrl, source = source)
            } catch (e: Exception) {
                println("PlayerScriptClient: ERROR -> ${e.javaClass.simpleName}: ${e.message}")
                throw e
            }
        }

    private fun clientFor(proxy: Proxy): OkHttpClient {
        cachedClient?.takeIf { it.proxy == proxy }?.let { return it.client }
        return synchronized(clientLock) {
            cachedClient?.takeIf { it.proxy == proxy }?.client
                ?: createClient(proxy).also { client ->
                    cachedClient = CachedClient(proxy, client)
                }
        }
    }

    private fun createClient(proxy: Proxy): OkHttpClient =
        (baseOkHttpClient ?: baseClient)
            .newBuilder()
            .proxy(proxy)
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()

    private fun OkHttpClient.fetchText(
        url: String,
        maximumBytes: Int,
    ): String {
        val request =
            Request
                .Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/javascript,text/html;q=0.9,*/*;q=0.1")
                .build()
        return newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw MoriCipherException("YouTube player request failed with HTTP ${response.code}")
            }
            val body = response.body
            val contentLength = body.contentLength()
            if (contentLength > maximumBytes) {
                throw MoriCipherException("YouTube player response exceeded the size limit")
            }
            val initialCapacity =
                contentLength
                    .takeIf { it in 1..maximumBytes.toLong() }
                    ?.toInt()
                    ?: DEFAULT_BUFFER_SIZE
            val output = ByteArrayOutputStream(initialCapacity)
            body.byteStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var totalBytes = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    if (totalBytes > maximumBytes) {
                        throw MoriCipherException("YouTube player response exceeded the size limit")
                    }
                    output.write(buffer, 0, read)
                }
            }
            val bytes = output.toByteArray()
            if (bytes.isEmpty()) throw MoriCipherException("YouTube player response was empty")
            bytes.toString(body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8)
        }
    }

    internal companion object {
        val sharedCache = PlayerScriptCache()

        @Volatile
        private var baseClient: OkHttpClient = OkHttpClient()

        fun configureBaseClient(client: OkHttpClient) {
            baseClient = client
        }

        const val YOUTUBE_ORIGIN = "https://www.youtube.com"
        const val IFRAME_API_URL = "$YOUTUBE_ORIGIN/iframe_api"
        const val MAX_DISCOVERY_BYTES = 1_000_000
        const val MAX_PLAYER_BYTES = 5_000_000
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
        val VIDEO_ID_PATTERN = Regex("^[A-Za-z0-9_-]{11}$")
        val PLAYER_ID_PATTERN = Regex("/s/player/([A-Za-z0-9_-]+)/")

        val playerPathPatterns =
            listOf(
                Regex("""["']([^"']*(?:/|\\/)s(?:/|\\/)player(?:/|\\/)[A-Za-z0-9_-]+(?:/|\\/)[^"']*base\.js)["']"""),
                Regex("""(?:jsUrl|PLAYER_JS_URL|jsPath|script)["']?\s*:\s*["']([^"']+base\.js)["']"""),
                Regex("""src\s*=\s*["']([^"']+/s/player/[^"']+base\.js)["']"""),
            )
        val playerIdPattern = Regex("""\\?/s\\?/player\\?/([A-Za-z0-9_-]+)\\?/""")
    }
}
