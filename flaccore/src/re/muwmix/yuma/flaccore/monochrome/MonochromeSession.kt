// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.monochrome

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import re.muwmix.yuma.flaccore.FlacKvStore
import re.muwmix.yuma.flaccore.FlacLogger
import java.net.URI
import java.net.URLEncoder

fun interface MonochromeWebCheck {
    suspend fun run(url: String, tokenField: String): String?
}

class MonochromeSessionManager(
    private val kvStore: FlacKvStore,
    private val httpClient: MonoHttpClient,
    private val webCheck: MonochromeWebCheck?,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class Session(val value: String, val expiresAtS: Long)

    private val logger = FlacLogger(TAG)
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var session: Session? = null

    @Volatile
    private var loaded = false
    private var checking: Deferred<Session?>? = null
    private var failedChecks = 0
    private var lastFailedAtMs = 0L

    suspend fun sessionFor(): String? {
        ensureLoaded()
        val held = liveSession()
        if (held != null && held.expiresAtS - RenewAheadS > nowSeconds()) return held.value
        val running = startCheck()
        // a held session near its end plays now; renewal continues in the background
        if (held != null) return held.value
        if (running == null) return null
        logger.i("web check running, waiting up to ${CheckWaitMs}ms for a session")
        val fresh = withTimeoutOrNull(CheckWaitMs) { running.await() }
        return fresh?.value
    }

    suspend fun forget() {
        mutex.withLock {
            session = null
            loaded = true
        }
        kvStore.put(SessionKey, null)
        kvStore.put(SessionExpiresKey, null)
        logger.w("session forgotten")
    }

    fun needsSession(serverUrl: String): Boolean = hostOf(serverUrl) in SessionHosts

    fun withSession(url: String, value: String?): String =
        if (value.isNullOrEmpty()) url else "$url${if ('?' in url) '&' else '?'}s=${enc(value)}"

    private suspend fun startCheck(): Deferred<Session?>? = mutex.withLock {
        checking?.takeIf { it.isActive }?.let { return@withLock it }
        val rest = CheckRestMs[failedChecks.coerceAtMost(CheckRestMs.lastIndex)]
        if (nowMs() - lastFailedAtMs < rest) return@withLock null
        val deferred = scope.async {
            val fresh = runCatching { newSession() }.getOrElse {
                logger.w("web check failed: ${it.message}")
                null
            }
            mutex.withLock {
                checking = null
                if (fresh != null) {
                    failedChecks = 0
                } else {
                    failedChecks++
                    lastFailedAtMs = nowMs()
                }
            }
            fresh
        }
        checking = deferred
        deferred
    }

    private suspend fun newSession(): Session? {
        val check = webCheck ?: run {
            logger.w("web check unavailable, no session can be obtained")
            return null
        }
        logger.i("web check start")
        val token = check.run(CheckUrl, TurnstileField)
        if (token.isNullOrEmpty()) {
            logger.w("web check finished without a token")
            return null
        }
        val body = buildJsonObject { put("token", token) }.toString().encodeToByteArray()
        val response = runCatching { httpClient.post(SessionUrl, headers, body, "application/json") }
            .getOrElse {
                logger.w("session exchange failed: ${it.message}")
                return null
            }
        if (!response.ok) {
            logger.w("session exchange rejected with HTTP ${response.code}")
            return null
        }
        val root = runCatching { json.parseToJsonElement(response.body) as? JsonObject }.getOrNull()
            ?: run {
                logger.w("session exchange returned an unreadable response")
                return null
            }
        val value = root.string("session").orEmpty()
        val now = nowSeconds()
        val rawExpires = (root["expires"] as? JsonPrimitive)?.longOrNull
        // no session back means none is needed for a while, same as one without an end time
        val expiresAtS = if (value.isEmpty()) {
            now + NoSessionS
        } else {
            MonochromeSessionParser.normalizeExpirySec(value, rawExpires?.toString().orEmpty())
                .takeIf { it > now } ?: (now + NoSessionS)
        }
        val fresh = Session(value, expiresAtS)
        mutex.withLock { session = fresh }
        kvStore.put(SessionKey, value)
        kvStore.put(SessionExpiresKey, expiresAtS.toString())
        logger.i("session exchange succeeded, expires in ${expiresAtS - now}s")
        return fresh
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            val value = kvStore.get(SessionKey)
            val expiresAtS = kvStore.get(SessionExpiresKey)?.toLongOrNull()
            session = if (value != null && expiresAtS != null) Session(value, expiresAtS) else null
            loaded = true
        }
    }

    private fun liveSession(): Session? = session?.takeIf { it.expiresAtS > nowSeconds() }

    private fun JsonObject.string(name: String): String? =
        (this[name] as? JsonPrimitive)?.contentOrNull

    private fun nowSeconds(): Long = nowMs() / 1000

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull().orEmpty()

    companion object {
        private const val TAG = "MonochromeSession"
        const val CheckUrl = "https://monochrome.st/challenge"
        const val TurnstileField = "cf-turnstile-response"
        const val SessionUrl = "https://apiv2.monochrome.st/session"
        const val SessionKey = "mono_session"
        const val SessionExpiresKey = "mono_session_expires"
        private val SessionHosts = setOf(
            "apiv2.monochrome.st",
            "apiv2n2.monochrome.st",
            "search-api.monochrome.st",
            "tracks.monochrome.st",
            "senl.monochrome.st",
        )
        const val RenewAheadS = 1800L
        const val NoSessionS = 2400L
        const val CheckWaitMs = 8_000L
        private val CheckRestMs = longArrayOf(0L, 60_000L, 300_000L, 900_000L)
        private val headers = mapOf(
            "Accept" to "application/json",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
        )
    }
}
