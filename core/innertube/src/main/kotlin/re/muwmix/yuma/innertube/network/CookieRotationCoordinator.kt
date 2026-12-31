/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.innertube.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import re.muwmix.yuma.innertube.utils.parseCookieString
import re.muwmix.yuma.innertube.utils.sha1
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private val BASE_IDENTITY_COOKIE_KEYS =
    listOf(
        "SAPISID",
        "__Secure-3PAPISID",
        "__Secure-1PAPISID",
        "APISID",
        "SID",
        "HSID",
        "SSID",
    )

private val ROTATE_INTERVAL_REGEX = """\[\s*"identity\.hfcr"\s*,\s*(\d+)\s*]""".toRegex()
private val ERROR_REASON_REGEX = """"(?:status|reason)"\s*:\s*"([A-Za-z0-9_]{1,48})"""".toRegex()

fun isAllowedCookieDomain(host: String): Boolean {
    val normalized = host.trim().lowercase(Locale.US).trimEnd('.')
    if (normalized.isEmpty()) return false
    return normalized == "youtube.com" ||
        normalized == "google.com" ||
        normalized.endsWith(".youtube.com") ||
        normalized.endsWith(".google.com")
}

fun parseSetCookieHeader(header: String): Pair<String, String>? {
    val pairSegment = header.substringBefore(';')
    val equalsIndex = pairSegment.indexOf('=')
    if (equalsIndex <= 0) return null
    val name = pairSegment.substring(0, equalsIndex).trim()
    if (name.isEmpty()) return null
    val value = pairSegment.substring(equalsIndex + 1).trim()
    return name to value
}

fun isClearingCookieValue(value: String): Boolean {
    val trimmed = value.trim()
    if (trimmed.isEmpty() || trimmed == "\"\"") return true
    return trimmed.equals("deleted", ignoreCase = true) ||
        trimmed.equals("expired", ignoreCase = true)
}

data class CookieMergeResult(
    val merged: String,
    val updatedKeys: List<String>,
)

fun mergeCookieStrings(
    existing: String?,
    setCookieHeaders: List<String>,
    allowClear: Boolean = false,
): CookieMergeResult {
    val cookieMap = LinkedHashMap<String, String>()
    existing?.split(';')?.forEach { segment ->
        val part = segment.trim()
        if (part.isEmpty()) return@forEach
        val equalsIndex = part.indexOf('=')
        if (equalsIndex <= 0) return@forEach
        val key = part.substring(0, equalsIndex).trim()
        if (key.isNotEmpty()) {
            cookieMap[key] = part.substring(equalsIndex + 1).trim()
        }
    }

    val updatedKeys = mutableListOf<String>()
    setCookieHeaders.forEach { header ->
        val (key, value) = parseSetCookieHeader(header) ?: return@forEach
        if (isClearingCookieValue(value) && !allowClear) return@forEach
        if (cookieMap[key] != value) {
            cookieMap[key] = value
            if (!updatedKeys.contains(key)) {
                updatedKeys += key
            }
        }
    }

    val merged = cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
    return CookieMergeResult(merged = merged, updatedKeys = updatedKeys)
}

fun extractCookieKeyNames(cookie: String?): List<String> {
    if (cookie.isNullOrBlank()) return emptyList()
    return cookie
        .split(';')
        .mapNotNull { segment ->
            val part = segment.trim()
            if (part.isEmpty()) return@mapNotNull null
            val equalsIndex = part.indexOf('=')
            if (equalsIndex <= 0) return@mapNotNull null
            part.substring(0, equalsIndex).trim().takeIf { it.isNotEmpty() }
        }.distinct()
}

fun accountIdentityKey(authState: PlaybackAuthState): String {
    val cookieMap = authState.cookie?.let(::parseCookieString).orEmpty()
    val identity =
        buildString {
            append("hasLogin=").append(authState.hasLoginCookie).append('\n')
            BASE_IDENTITY_COOKIE_KEYS.forEach { key ->
                append(key).append('=').append(cookieMap[key].orEmpty()).append('\n')
            }
            append("delegated=").append(authState.delegatedSessionId.orEmpty())
        }
    return sha1(identity)
}

fun parseRotateIntervalSeconds(body: String): Long? {
    if (body.isBlank() || body.trimStart().startsWith("<")) return null
    val rawValue = ROTATE_INTERVAL_REGEX.find(body)?.groupValues?.getOrNull(1) ?: return null
    val seconds = rawValue.toLongOrNull() ?: return null
    return seconds.coerceIn(60L, 3600L)
}

fun extractInnerTubeErrorReason(body: String?): String? {
    if (body.isNullOrBlank()) return null
    return ERROR_REASON_REGEX.find(body)?.groupValues?.getOrNull(1)
}

data class RotateCookiesResponse(
    val httpStatus: Int,
    val contentType: String?,
    val body: String,
    val setCookieHeaders: List<String>,
)

enum class RotateOutcome {
    UPDATED,
    SKIPPED_GUEST,
    SKIPPED_STALE,
    SKIPPED_COOLDOWN,
    FAILED_HTTP,
    FAILED_CONTENT,
    FAILED_NO_COOKIES,
    FAILED_EXCEPTION,
}

data class AuthRequestTag(
    val generation: Long,
    val accountKey: String,
    val cookieSnapshot: String?,
)

class CookieRotationCoordinator(
    private val readAuthState: () -> PlaybackAuthState,
    private val writeAuthState: (PlaybackAuthState) -> Unit,
    private val rotateExecutor: suspend (cookie: String) -> RotateCookiesResponse,
    var onPersistCookie: (suspend (cookie: String, expectedAccountKey: String) -> Unit)? = null,
    var onPersistVisitorData: (suspend (visitorData: String) -> Unit)? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val debounceMs: Long = 1_500L,
    private val defaultCooldownMs: Long = 60_000L,
    private val maxBackoffMs: Long = 300_000L,
    private val dataSyncIdRefreshCooldownMs: Long = 300_000L,
    private val persistScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    var logger: (isWarning: Boolean, message: String) -> Unit = { _, _ -> },
) {
    private val mutex = Mutex()
    private val stateLock = Any()
    private val generation = AtomicLong(0L)

    private var lastRotateAttemptMs = 0L
    private var currentCooldownMs = defaultCooldownMs
    private var consecutiveFailures = 0
    private var pendingPersistJob: Job? = null
    private var pendingVisitorPersistJob: Job? = null
    private var lastRotatedCookie: String? = null
    private var lastSyncedDataStoreCookie: String? = null
    private var lastDataSyncIdRefreshMs = -1L

    fun currentGeneration(): Long = generation.get()

    fun captureRequestTag(authState: PlaybackAuthState): AuthRequestTag =
        AuthRequestTag(
            generation = generation.get(),
            accountKey = accountIdentityKey(authState),
            cookieSnapshot = normalizeCookieSnapshot(authState.cookie),
        )

    fun captureRequestTagForCookie(cookieHeader: String?): AuthRequestTag? {
        val header = normalizeCookieSnapshot(cookieHeader) ?: return null
        val gen = generation.get()
        val current = readAuthState()
        val taggedState = current.copy(cookie = header)
        if (!taggedState.hasLoginCookie) return null
        return AuthRequestTag(
            generation = gen,
            accountKey = accountIdentityKey(taggedState),
            cookieSnapshot = header,
        )
    }

    fun onAccountBoundaryChanged(reason: String) {
        synchronized(stateLock) {
            generation.incrementAndGet()
            pendingPersistJob?.cancel()
            pendingPersistJob = null
            pendingVisitorPersistJob?.cancel()
            pendingVisitorPersistJob = null
            lastRotateAttemptMs = 0L
            currentCooldownMs = defaultCooldownMs
            consecutiveFailures = 0
            lastRotatedCookie = null
            lastSyncedDataStoreCookie = null
            lastDataSyncIdRefreshMs = -1L
        }
        logAuthEvent(false, "event=account_boundary reason=${sanitizeReason(reason)}")
    }

    suspend fun onPassiveSetCookies(
        host: String,
        setCookieHeaders: List<String>,
        requestTag: AuthRequestTag,
    ) {
        if (setCookieHeaders.isEmpty() || !isAllowedCookieDomain(host)) return
        if (requestTag.cookieSnapshot.isNullOrBlank()) return

        mutex.withLock {
            if (requestTag.generation != generation.get()) return@withLock
            val current = readAuthState()
            if (!current.hasLoginCookie) return@withLock
            if (accountIdentityKey(current) != requestTag.accountKey) return@withLock

            var updatedKeys: List<String> = emptyList()
            var mergedCookie: String? = null
            synchronized(stateLock) {
                if (requestTag.generation != generation.get()) return@withLock
                val result = mergeCookieStrings(current.cookie, setCookieHeaders, allowClear = false)
                if (result.updatedKeys.isNotEmpty()) {
                    val updated = current.copy(cookie = result.merged).normalized()
                    writeAuthState(updated)
                    val normalizedMerged = updated.cookie ?: result.merged
                    lastRotatedCookie = normalizedMerged
                    mergedCookie = normalizedMerged
                    updatedKeys = result.updatedKeys
                }
            }
            val cookieToPersist = mergedCookie
            if (updatedKeys.isEmpty() || cookieToPersist == null) return@withLock

            logAuthEvent(
                false,
                "event=set_cookie host=$host updatedKeys=${updatedKeys.joinToString(",")}",
            )
            scheduleCookiePersistLocked(
                gen = requestTag.generation,
                accountKey = requestTag.accountKey,
                cookie = cookieToPersist,
            )
        }
    }

    fun enqueuePassiveSetCookies(
        host: String,
        setCookieHeaders: List<String>,
        requestTag: AuthRequestTag,
    ) {
        if (setCookieHeaders.isEmpty() || !isAllowedCookieDomain(host)) return
        persistScope.launch {
            onPassiveSetCookies(host, setCookieHeaders, requestTag)
        }
    }

    suspend fun rotateCookiesIfNeeded(
        requestTag: AuthRequestTag,
        triggerPath: String,
        httpStatus: Int,
    ): RotateOutcome {
        val safePath = sanitizePath(triggerPath)
        return mutex.withLock {
            if (requestTag.generation != generation.get()) return@withLock RotateOutcome.SKIPPED_STALE
            val current = readAuthState()
            if (!current.hasLoginCookie) return@withLock RotateOutcome.SKIPPED_GUEST
            val currentKey = accountIdentityKey(current)
            if (currentKey != requestTag.accountKey) return@withLock RotateOutcome.SKIPPED_STALE

            val snapshot = requestTag.cookieSnapshot
            if (!snapshot.isNullOrBlank() && current.cookie != snapshot) {
                logAuthEvent(false, "event=rotate_reuse path=$safePath")
                return@withLock RotateOutcome.UPDATED
            }

            val now = clockMs()
            val cooldownRejected =
                synchronized(stateLock) {
                    val lastAttempt = lastRotateAttemptMs
                    if (lastAttempt > 0L && now - lastAttempt < currentCooldownMs) {
                        true
                    } else {
                        lastRotateAttemptMs = now
                        false
                    }
                }
            if (cooldownRejected) {
                logAuthEvent(false, "event=rotate_skip_cooldown path=$safePath")
                return@withLock RotateOutcome.SKIPPED_COOLDOWN
            }

            val attemptCookie = current.cookie ?: return@withLock RotateOutcome.SKIPPED_GUEST
            val attemptGen = requestTag.generation
            val attemptKey = currentKey

            fun failAttempt(
                outcome: RotateOutcome,
                reason: String,
            ): RotateOutcome {
                val failures =
                    synchronized(stateLock) {
                        if (attemptGen != generation.get()) return@synchronized null
                        registerFailureLocked()
                    } ?: return RotateOutcome.SKIPPED_STALE
                logAuthEvent(
                    true,
                    "event=rotate_fail path=$safePath reason=$reason failures=$failures",
                )
                return outcome
            }

            val response =
                try {
                    rotateExecutor(attemptCookie)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    return@withLock failAttempt(
                        RotateOutcome.FAILED_EXCEPTION,
                        "exception:${e::class.simpleName}",
                    )
                }

            if (response.httpStatus !in 200..299) {
                return@withLock failAttempt(RotateOutcome.FAILED_HTTP, "http_${response.httpStatus}")
            }

            val trimmedBody = response.body.trim()
            val isHtmlContent =
                response.contentType?.contains("text/html", ignoreCase = true) == true ||
                    trimmedBody.startsWith("<") ||
                    trimmedBody.startsWith("<!DOCTYPE", ignoreCase = true)
            if (isHtmlContent) {
                return@withLock failAttempt(RotateOutcome.FAILED_CONTENT, "content")
            }

            if (response.setCookieHeaders.isEmpty()) {
                return@withLock failAttempt(RotateOutcome.FAILED_NO_COOKIES, "no_set_cookie")
            }

            val nextCooldownMs =
                parseRotateIntervalSeconds(response.body)
                    ?.let { (it * 1000L).coerceIn(60_000L, 600_000L) }
                    ?: defaultCooldownMs

            var outcome = RotateOutcome.UPDATED
            var updatedKeys: List<String> = emptyList()
            var persistedCookie: String? = null
            synchronized(stateLock) {
                if (attemptGen != generation.get()) {
                    outcome = RotateOutcome.SKIPPED_STALE
                    return@synchronized
                }
                val latest = readAuthState()
                if (!latest.hasLoginCookie || accountIdentityKey(latest) != attemptKey) {
                    outcome = RotateOutcome.SKIPPED_STALE
                    return@synchronized
                }
                val result = mergeCookieStrings(latest.cookie, response.setCookieHeaders, allowClear = false)
                if (result.updatedKeys.isEmpty()) {
                    val failures = registerFailureLocked()
                    logAuthEvent(
                        true,
                        "event=rotate_fail path=$safePath reason=no_cookie_change failures=$failures",
                    )
                    outcome = RotateOutcome.FAILED_NO_COOKIES
                    return@synchronized
                }

                val updated = latest.copy(cookie = result.merged).normalized()
                writeAuthState(updated)
                val normalizedMerged = updated.cookie ?: result.merged
                consecutiveFailures = 0
                currentCooldownMs = nextCooldownMs
                lastRotatedCookie = normalizedMerged
                updatedKeys = result.updatedKeys
                persistedCookie = normalizedMerged
            }

            if (outcome != RotateOutcome.UPDATED) return@withLock outcome

            logAuthEvent(
                false,
                "event=rotate_ok path=$safePath status=$httpStatus rotateStatus=${response.httpStatus} updatedKeys=${updatedKeys.joinToString(",")}",
            )
            persistedCookie?.let { cookie ->
                scheduleCookiePersistLocked(
                    gen = attemptGen,
                    accountKey = attemptKey,
                    cookie = cookie,
                )
            }
            RotateOutcome.UPDATED
        }
    }

    suspend fun flushPendingPersist() {
        val job = synchronized(stateLock) { pendingPersistJob }
        job?.join()
    }

    fun scheduleVisitorDataPersist(visitorData: String) {
        val trimmed = visitorData.trim()
        if (trimmed.isEmpty()) return
        val callback = onPersistVisitorData ?: return
        val gen = generation.get()
        synchronized(stateLock) {
            pendingVisitorPersistJob?.cancel()
            pendingVisitorPersistJob =
                persistScope.launch {
                    if (gen != generation.get()) return@launch
                    try {
                        callback(trimmed)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        logAuthEvent(true, "event=persist_visitor_fail reason=${e::class.simpleName}")
                    }
                }
        }
    }

    fun shouldIgnoreStaleDataStoreCookie(incomingCookie: String?): Boolean {
        val incoming = normalizeCookieSnapshot(incomingCookie)
        synchronized(stateLock) {
            val rotated = lastRotatedCookie ?: return false
            if (incoming == rotated) {
                lastSyncedDataStoreCookie = rotated
                lastRotatedCookie = null
                return false
            }
            val rotatedKey = accountIdentityKey(PlaybackAuthState(cookie = rotated))
            val incomingKey = accountIdentityKey(PlaybackAuthState(cookie = incoming))
            if (rotatedKey != incomingKey) {
                lastSyncedDataStoreCookie = null
                lastRotatedCookie = null
                return false
            }
            return true
        }
    }

    fun canAttemptDataSyncIdRefresh(): Boolean =
        synchronized(stateLock) {
            val lastAttempt = lastDataSyncIdRefreshMs
            lastAttempt < 0L || clockMs() - lastAttempt >= dataSyncIdRefreshCooldownMs
        }

    fun markDataSyncIdRefreshAttempt() {
        synchronized(stateLock) {
            lastDataSyncIdRefreshMs = clockMs()
        }
    }

    fun logAuthEvent(isWarning: Boolean, message: String) {
        val safeMessage = message.replace('\n', ' ').replace('\r', ' ').take(512)
        logger(isWarning, safeMessage)
    }

    private fun scheduleCookiePersistLocked(
        gen: Long,
        accountKey: String,
        cookie: String,
    ) {
        val callback = onPersistCookie ?: return
        synchronized(stateLock) {
            pendingPersistJob?.cancel()
            pendingPersistJob =
                persistScope.launch {
                    delay(debounceMs)
                    val stillCurrentGeneration = synchronized(stateLock) { gen == generation.get() }
                    if (!stillCurrentGeneration) return@launch
                    val allowed =
                        mutex.withLock {
                            gen == generation.get() &&
                                readAuthState().let { state ->
                                    state.hasLoginCookie && accountIdentityKey(state) == accountKey
                                }
                        }
                    if (!allowed) return@launch
                    try {
                        callback(cookie, accountKey)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        logAuthEvent(true, "event=persist_cookie_fail reason=${e::class.simpleName}")
                    }
                }
        }
    }

    private fun registerFailureLocked(): Int {
        consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(10)
        val multiplier = 1L shl consecutiveFailures
        currentCooldownMs = (defaultCooldownMs * multiplier).coerceAtMost(maxBackoffMs)
        return consecutiveFailures
    }
}

private fun normalizeCookieSnapshot(value: String?): String? {
    val trimmed = value?.trim() ?: return null
    if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
    return trimmed
}

private fun sanitizeReason(reason: String): String {
    val filtered = reason.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    return filtered.take(48).ifEmpty { "unknown" }
}

private fun sanitizePath(path: String): String {
    val withoutQuery = path.substringBefore('?').substringBefore('#')
    val safe = withoutQuery
        .filter { it.isLetterOrDigit() || it == '/' || it == '_' || it == '-' || it == '.' }
        .take(80)
    return safe.ifEmpty { "unknown" }
}
