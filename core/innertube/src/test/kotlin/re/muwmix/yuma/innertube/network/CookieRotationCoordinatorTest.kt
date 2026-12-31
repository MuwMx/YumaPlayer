/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.innertube.network

import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.header
import io.ktor.client.request.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

class CookieRotationCoordinatorTest {
    private companion object {
        const val COOKIE_A =
            "SID=sid-1; SAPISID=sapisid-1; HSID=hsid-1; SSID=ssid-1; " +
                "__Secure-1PSIDTS=old-1; __Secure-3PSIDTS=old-3; SIDCC=cc-old"
        const val COOKIE_B =
            "SID=sid-2; SAPISID=sapisid-2; HSID=hsid-2; SSID=ssid-2; " +
                "__Secure-1PSIDTS=old-2; __Secure-3PSIDTS=old-3; SIDCC=cc-old"
    }

    private fun authState(
        cookie: String? = COOKIE_A,
        dataSyncId: String? = "dsid-a||extra",
    ): PlaybackAuthState = PlaybackAuthState(cookie = cookie, dataSyncId = dataSyncId).normalized()

    @Test
    fun mergeCookieStrings_updatesRotatingKeysAndPreservesOrder() {
        val existing = "SID=sid-1; __Secure-1PSIDTS=old-1; HSID=hsid-1"
        val headers =
            listOf(
                "__Secure-1PSIDTS=new-1; Path=/; Secure; HttpOnly",
                "__Secure-3PSIDTS=new-3; Domain=.youtube.com",
                "SID=; Max-Age=0",
                "HSID=deleted",
                "SSID=EXPIRED",
                "APISID=\"\"",
                "=ignored; Path=/",
            )

        val result = mergeCookieStrings(existing, headers)

        assertEquals(
            "SID=sid-1; __Secure-1PSIDTS=new-1; HSID=hsid-1; __Secure-3PSIDTS=new-3",
            result.merged,
        )
        assertEquals(listOf("__Secure-1PSIDTS", "__Secure-3PSIDTS"), result.updatedKeys)
    }

    @Test
    fun mergeCookieStrings_allowClear_appliesClearingValues() {
        val existing = "SID=sid-1; HSID=hsid-1"
        val headers = listOf("SID=; Max-Age=0", "HSID=deleted", "APISID=\"\"")

        val result = mergeCookieStrings(existing, headers, allowClear = true)

        assertTrue(result.merged.contains("SID="))
        assertTrue(result.merged.contains("HSID=deleted"))
        assertTrue(result.merged.contains("APISID=\"\""))
        assertEquals(listOf("SID", "HSID", "APISID"), result.updatedKeys)
    }

    @Test
    fun mergeCookieStrings_unchangedHeader_hasNoUpdatedKeys() {
        val existing = "SID=sid-1; __Secure-1PSIDTS=old-1"
        val result =
            mergeCookieStrings(
                existing,
                listOf("__Secure-1PSIDTS=old-1; Path=/", "SID=deleted"),
            )

        assertEquals(existing, result.merged)
        assertTrue(result.updatedKeys.isEmpty())
    }

    @Test
    fun isAllowedCookieDomain_acceptsOnlyYoutubeAndGoogleHosts() {
        assertTrue(isAllowedCookieDomain("music.youtube.com"))
        assertTrue(isAllowedCookieDomain("accounts.google.com"))
        assertTrue(isAllowedCookieDomain("google.com"))
        assertTrue(isAllowedCookieDomain("youtube.com"))
        assertTrue(isAllowedCookieDomain("MUSIC.YOUTUBE.COM"))

        assertFalse(isAllowedCookieDomain("evilgoogle.com"))
        assertFalse(isAllowedCookieDomain("google.com.evil.com"))
        assertFalse(isAllowedCookieDomain("example.com"))
        assertFalse(isAllowedCookieDomain(""))
    }

    @Test
    fun parseSetCookieHeader_andClearingParsing() {
        assertEquals("foo" to "bar", parseSetCookieHeader("foo=bar; Path=/; Secure"))
        assertEquals("foo" to "", parseSetCookieHeader("foo="))
        assertNull(parseSetCookieHeader("=bar; Path=/"))
        assertNull(parseSetCookieHeader(" ; Path=/"))

        assertTrue(isClearingCookieValue(""))
        assertTrue(isClearingCookieValue("   "))
        assertTrue(isClearingCookieValue("deleted"))
        assertTrue(isClearingCookieValue("DELETED"))
        assertTrue(isClearingCookieValue("EXPIRED"))
        assertTrue(isClearingCookieValue("expired"))
        assertTrue(isClearingCookieValue("\"\""))
        assertFalse(isClearingCookieValue("0"))
        assertFalse(isClearingCookieValue("live-value"))
    }

    @Test
    fun extractCookieKeyNames_neverContainsValues() {
        val keys = extractCookieKeyNames("SID=secret-sid; SAPISID=secret-sapisid; __Secure-1PSIDTS=secret")
        assertEquals(listOf("SID", "SAPISID", "__Secure-1PSIDTS"), keys)
        assertTrue(keys.none { it.contains("secret") })
        assertTrue(extractCookieKeyNames(null).isEmpty())
    }

    @Test
    fun accountIdentityKey_ignoresRotatingCookiesButDetectsAccountChanges() {
        val base = authState(COOKIE_A)
        val rotated =
            authState(
                COOKIE_A
                    .replace("__Secure-1PSIDTS=old-1", "__Secure-1PSIDTS=new-1")
                    .replace("__Secure-3PSIDTS=old-3", "__Secure-3PSIDTS=new-3")
                    .replace("SIDCC=cc-old", "SIDCC=cc-new"),
            )
        assertEquals(accountIdentityKey(base), accountIdentityKey(rotated))

        val switched = authState(COOKIE_A.replace("SAPISID=sapisid-1", "SAPISID=sapisid-2"))
        assertNotEquals(accountIdentityKey(base), accountIdentityKey(switched))

        val differentDelegated = authState(COOKIE_A, dataSyncId = "dsid-b||extra")
        assertNotEquals(accountIdentityKey(base), accountIdentityKey(differentDelegated))

        val noLogin = authState(COOKIE_A.replace("SAPISID=sapisid-1; ", ""))
        assertFalse(noLogin.hasLoginCookie)
        assertNotEquals(accountIdentityKey(base), accountIdentityKey(noLogin))

        val loggedOut = authState(cookie = null, dataSyncId = null)
        assertNotEquals(accountIdentityKey(base), accountIdentityKey(loggedOut))
    }

    @Test
    fun parseRotateIntervalSeconds_safelyExtractsAndClamps() {
        assertEquals(600L, parseRotateIntervalSeconds("""[["identity.hfcr",600]]"""))
        assertEquals(60L, parseRotateIntervalSeconds("""["identity.hfcr", 5]"""))
        assertEquals(3600L, parseRotateIntervalSeconds("""[["identity.hfcr", 9999]]"""))
        assertEquals(600L, parseRotateIntervalSeconds(")]}'\n[[\"identity.hfcr\",600]]"))
        assertNull(parseRotateIntervalSeconds("<!DOCTYPE html><html></html>"))
        assertNull(parseRotateIntervalSeconds("{}"))
        assertNull(parseRotateIntervalSeconds(""))
    }

    @Test
    fun extractInnerTubeErrorReason_extractsOnlyShortEnumLikeTokens() {
        val body = """{"error":{"code":401,"status":"UNAUTHENTICATED","message":"user@example.com token-abc"}}"""
        assertEquals("UNAUTHENTICATED", extractInnerTubeErrorReason(body))
        assertEquals(
            "LOGIN_REQUIRED",
            extractInnerTubeErrorReason("""{"error":{"reason":"LOGIN_REQUIRED"}}"""),
        )
        assertNull(extractInnerTubeErrorReason("""{"error":{"message":"user@example.com"}}"""))
        assertNull(extractInnerTubeErrorReason("""{"error":{"status":"${"A".repeat(60)}"}}"""))
        assertNull(extractInnerTubeErrorReason(null))
    }

    @Test
    fun onPassiveSetCookies_rejectsStaleGenerationAndAccountKey() = runBlocking {
        var state = authState()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val original = state.cookie
        val tag = coordinator.captureRequestTag(state)

        coordinator.onAccountBoundaryChanged("switch_account")
        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=stale-update"),
            tag,
        )
        assertEquals(original, state.cookie)

        val wrongKeyTag = tag.copy(accountKey = "wrong-account-key")
        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=wrong-key-update"),
            wrongKeyTag,
        )
        assertEquals(original, state.cookie)
    }

    @Test
    fun onPassiveSetCookies_rejectsDisallowedHostAndBlankSnapshot() = runBlocking {
        var state = authState()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val original = state.cookie
        val tag = coordinator.captureRequestTag(state)

        coordinator.onPassiveSetCookies(
            "example.com",
            listOf("__Secure-1PSIDTS=evil-update"),
            tag,
        )
        assertEquals(original, state.cookie)

        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=blank-snapshot-update"),
            tag.copy(cookieSnapshot = null),
        )
        assertEquals(original, state.cookie)
    }

    @Test
    fun rotateCookiesIfNeeded_rejectsStaleGenerationAndAccountKey() = runBlocking {
        var state = authState()
        var executorCalls = 0
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    executorCalls++
                    RotateCookiesResponse(200, "application/json", "[]", listOf("__Secure-1PSIDTS=new-1"))
                },
                debounceMs = 0L,
            )
        val tag = coordinator.captureRequestTag(state)
        coordinator.onAccountBoundaryChanged("logout")

        val staleResult = coordinator.rotateCookiesIfNeeded(tag, "search", 401)
        assertEquals(RotateOutcome.SKIPPED_STALE, staleResult)
        assertEquals(0, executorCalls)

        val freshTag = coordinator.captureRequestTag(state)
        val wrongKeyResult =
            coordinator.rotateCookiesIfNeeded(freshTag.copy(accountKey = "other-key"), "search", 401)
        assertEquals(RotateOutcome.SKIPPED_STALE, wrongKeyResult)
        assertEquals(0, executorCalls)
    }

    @Test
    fun onAccountBoundaryChanged_cancelsPendingDebouncedPersist() = runBlocking {
        var state = authState(COOKIE_A)
        val persisted = mutableListOf<Pair<String, String>>()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                onPersistCookie = { cookie, key -> persisted += cookie to key },
                debounceMs = 150L,
            )
        val tag = coordinator.captureRequestTag(state)

        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=rotated-a"),
            tag,
        )
        coordinator.onAccountBoundaryChanged("switch_account")
        state = authState(COOKIE_B, dataSyncId = "dsid-b||extra")
        delay(300L)

        assertTrue(persisted.isEmpty())
    }

    @Test
    fun onPassiveSetCookies_persistsAfterDebounceWhenAccountUnchanged() = runBlocking {
        var state = authState()
        val persisted = mutableListOf<Pair<String, String>>()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                onPersistCookie = { cookie, key -> persisted += cookie to key },
                debounceMs = 10L,
            )
        val tag = coordinator.captureRequestTag(state)

        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=rotated-a"),
            tag,
        )
        coordinator.flushPendingPersist()

        assertEquals(1, persisted.size)
        assertTrue(persisted.single().first.contains("__Secure-1PSIDTS=rotated-a"))
        assertEquals(tag.accountKey, persisted.single().second)
    }

    @Test
    fun rotateCookiesIfNeeded_singleFlightAndCooldown() = runBlocking {
        var state = authState()
        var now = 1_000_000L
        var executorCalls = 0
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    val call = ++executorCalls
                    delay(100L)
                    val suffix = if (call == 1) "new" else "newer"
                    RotateCookiesResponse(
                        httpStatus = 200,
                        contentType = "application/json",
                        body = """[["identity.hfcr",600]]""",
                        setCookieHeaders =
                            listOf(
                                "__Secure-1PSIDTS=$suffix-1; Path=/; Secure",
                                "__Secure-3PSIDTS=$suffix-3; Path=/; Secure",
                            ),
                    )
                },
                clockMs = { now },
                debounceMs = 0L,
            )
        val tag = coordinator.captureRequestTag(state)

        val first = async(Dispatchers.IO) { coordinator.rotateCookiesIfNeeded(tag, "search", 401) }
        val second = async(Dispatchers.IO) { coordinator.rotateCookiesIfNeeded(tag, "search", 401) }
        assertEquals(RotateOutcome.UPDATED, first.await())
        assertEquals(RotateOutcome.UPDATED, second.await())
        assertEquals(1, executorCalls)
        assertTrue(state.cookie.orEmpty().contains("__Secure-1PSIDTS=new-1"))
        assertTrue(state.cookie.orEmpty().contains("__Secure-3PSIDTS=new-3"))
        assertTrue(state.cookie.orEmpty().contains("SAPISID=sapisid-1"))

        val freshTag = coordinator.captureRequestTag(state)
        val immediateRetry = coordinator.rotateCookiesIfNeeded(freshTag, "search", 401)
        assertEquals(RotateOutcome.SKIPPED_COOLDOWN, immediateRetry)
        assertEquals(1, executorCalls)

        now += 600_000L
        val afterCooldown = coordinator.rotateCookiesIfNeeded(freshTag, "search", 401)
        assertEquals(RotateOutcome.UPDATED, afterCooldown)
        assertEquals(2, executorCalls)
        assertTrue(state.cookie.orEmpty().contains("__Secure-1PSIDTS=newer-1"))
    }

    @Test
    fun rotateCookiesIfNeeded_handlesBadResponsesWithBackoffAndPreservesState() = runBlocking {
        val badCases =
            listOf(
                RotateCookiesResponse(
                    400,
                    "application/json",
                    "{}",
                    listOf("__Secure-1PSIDTS=new-1"),
                ) to RotateOutcome.FAILED_HTTP,
                RotateCookiesResponse(
                    200,
                    "text/html; charset=UTF-8",
                    "<html>consent</html>",
                    listOf("__Secure-1PSIDTS=new-1"),
                ) to RotateOutcome.FAILED_CONTENT,
                RotateCookiesResponse(
                    200,
                    "application/json",
                    "  <!DOCTYPE html><html></html>",
                    listOf("__Secure-1PSIDTS=new-1"),
                ) to RotateOutcome.FAILED_CONTENT,
                RotateCookiesResponse(
                    200,
                    "application/json",
                    """[["identity.hfcr",600]]""",
                    emptyList(),
                ) to RotateOutcome.FAILED_NO_COOKIES,
                RotateCookiesResponse(
                    200,
                    "application/json",
                    """[["identity.hfcr",600]]""",
                    listOf("SID=; Max-Age=0; Path=/", "SAPISID=deleted"),
                ) to RotateOutcome.FAILED_NO_COOKIES,
            )

        badCases.forEach { (response, expectedOutcome) ->
            var state = authState()
            val originalCookie = state.cookie
            var now = 50_000L
            val logs = mutableListOf<Pair<Boolean, String>>()
            val coordinator =
                CookieRotationCoordinator(
                    readAuthState = { state },
                    writeAuthState = { state = it },
                    rotateExecutor = { response },
                    clockMs = { now },
                    debounceMs = 0L,
                    logger = { warning, message -> logs += warning to message },
                )
            val tag = coordinator.captureRequestTag(state)

            val outcome = coordinator.rotateCookiesIfNeeded(tag, "search", 401)

            assertEquals(expectedOutcome, outcome)
            assertEquals(originalCookie, state.cookie)
            assertTrue(logs.any { it.second.contains("event=rotate_fail") })

            val immediate = coordinator.rotateCookiesIfNeeded(tag, "search", 401)
            assertEquals(RotateOutcome.SKIPPED_COOLDOWN, immediate)
        }
    }

    @Test
    fun rotateCookiesIfNeeded_transientExceptionBackoffProgression() = runBlocking {
        var state = authState()
        var now = 100_000L
        var executorCalls = 0
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    executorCalls++
                    throw IllegalStateException("boom")
                },
                clockMs = { now },
                debounceMs = 0L,
            )

        assertEquals(
            RotateOutcome.FAILED_EXCEPTION,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(1, executorCalls)

        now += 14_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_EXCEPTION,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(2, executorCalls)

        now += 29_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_EXCEPTION,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(3, executorCalls)

        now += 59_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_EXCEPTION,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(4, executorCalls)

        now += 119_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_EXCEPTION,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(5, executorCalls)

        now += 119_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_EXCEPTION,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(6, executorCalls)
    }

    @Test
    fun rotateCookiesIfNeeded_httpFailureBackoffProgression() = runBlocking {
        var state = authState()
        var now = 1_000_000L
        var executorCalls = 0
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    executorCalls++
                    RotateCookiesResponse(400, "application/json", "{}", emptyList())
                },
                clockMs = { now },
                debounceMs = 0L,
            )

        assertEquals(
            RotateOutcome.FAILED_HTTP,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 59_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_HTTP,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(2, executorCalls)

        now += 119_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_HTTP,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(3, executorCalls)

        now += 239_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_HTTP,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(4, executorCalls)

        now += 299_999L
        assertEquals(
            RotateOutcome.SKIPPED_COOLDOWN,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        now += 1L
        assertEquals(
            RotateOutcome.FAILED_HTTP,
            coordinator.rotateCookiesIfNeeded(coordinator.captureRequestTag(state), "search", 401),
        )
        assertEquals(5, executorCalls)
    }

    @Test
    fun shouldIgnoreStaleDataStoreCookie_tracksSameAccountAndClearsAfterMatch() = runBlocking {
        val oldCookie = "SID=sid-1; SAPISID=sapisid-1; HSID=hsid-1; SSID=ssid-1; __Secure-1PSIDTS=old"
        val newCookie = oldCookie.replace("__Secure-1PSIDTS=old", "__Secure-1PSIDTS=new")
        var state = authState(oldCookie)
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val tag = coordinator.captureRequestTag(state)

        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=new; Path=/"),
            tag,
        )
        assertEquals(newCookie, state.cookie)

        assertTrue(coordinator.shouldIgnoreStaleDataStoreCookie(authState(oldCookie)))
        assertFalse(coordinator.shouldIgnoreStaleDataStoreCookie(authState(newCookie)))
        assertFalse(coordinator.shouldIgnoreStaleDataStoreCookie(authState(oldCookie)))
    }

    @Test
    fun shouldIgnoreStaleDataStoreCookie_doesNotBlockDifferentAccount() = runBlocking {
        val oldCookie = "SID=sid-1; SAPISID=sapisid-1; HSID=hsid-1; SSID=ssid-1; __Secure-1PSIDTS=old"
        var state = authState(oldCookie)
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val tag = coordinator.captureRequestTag(state)
        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=new; Path=/"),
            tag,
        )

        assertFalse(
            coordinator.shouldIgnoreStaleDataStoreCookie(
                authState(COOKIE_B, dataSyncId = "dsid-b||extra"),
            ),
        )
        assertFalse(coordinator.shouldIgnoreStaleDataStoreCookie(authState(oldCookie)))
    }

    @Test
    fun shouldIgnoreStaleDataStoreCookie_respectsDelegatedSessionId() = runBlocking {
        val oldCookie = "SID=sid-1; SAPISID=sapisid-1; HSID=hsid-1; SSID=ssid-1; __Secure-1PSIDTS=old"
        var state = authState(oldCookie, dataSyncId = "dsid-a||extra")
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val tag = coordinator.captureRequestTag(state)
        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("__Secure-1PSIDTS=new; Path=/"),
            tag,
        )

        val differentDelegated =
            PlaybackAuthState(cookie = oldCookie, dataSyncId = "dsid-b||extra").normalized()
        assertFalse(coordinator.shouldIgnoreStaleDataStoreCookie(differentDelegated))
        assertFalse(coordinator.shouldIgnoreStaleDataStoreCookie(authState(oldCookie)))
    }

    @Test
    fun rotateCookiesIfNeeded_unrelatedPassiveCookieDoesNotTriggerRotateReuse() = runBlocking {
        var state = authState()
        var executorCalls = 0
        val logs = mutableListOf<Pair<Boolean, String>>()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    executorCalls++
                    RotateCookiesResponse(
                        200,
                        "application/json",
                        """[["identity.hfcr",600]]""",
                        listOf("__Secure-1PSIDTS=rotated-1; Path=/"),
                    )
                },
                debounceMs = 0L,
                logger = { warning, message -> logs += warning to message },
            )
        val tag = coordinator.captureRequestTag(state)

        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf(
                "YSC=ysc-new; Path=/; Secure",
                "VISITOR_INFO1_LIVE=visitor-new; Path=/; Secure",
            ),
            tag,
        )
        assertTrue(state.cookie.orEmpty().contains("YSC=ysc-new"))

        assertEquals(RotateOutcome.UPDATED, coordinator.rotateCookiesIfNeeded(tag, "search", 401))
        assertEquals(1, executorCalls)
        val cookie = state.cookie.orEmpty()
        assertTrue(cookie.contains("YSC=ysc-new"))
        assertTrue(cookie.contains("VISITOR_INFO1_LIVE=visitor-new"))
        assertTrue(cookie.contains("__Secure-1PSIDTS=rotated-1"))
        assertTrue(logs.none { it.second.contains("event=rotate_reuse") })
        assertTrue(logs.any { it.second.contains("event=rotate_ok") && it.second.contains("proxyMode=") })
    }

    @Test
    fun rotateCookiesIfNeeded_rotationKeyChangeTriggersRotateReuse() = runBlocking {
        listOf(
            "__Secure-1PSIDTS=passive-new; Path=/",
            "__Secure-3PSIDTS=passive-new; Path=/",
        ).forEach { header ->
            var state = authState()
            var executorCalls = 0
            val logs = mutableListOf<Pair<Boolean, String>>()
            val coordinator =
                CookieRotationCoordinator(
                    readAuthState = { state },
                    writeAuthState = { state = it },
                    rotateExecutor = {
                        executorCalls++
                        RotateCookiesResponse(200, "application/json", "[]", emptyList())
                    },
                    debounceMs = 0L,
                    logger = { warning, message -> logs += warning to message },
                )
            val tag = coordinator.captureRequestTag(state)
            coordinator.onPassiveSetCookies("music.youtube.com", listOf(header), tag)

            assertEquals(
                RotateOutcome.UPDATED,
                coordinator.rotateCookiesIfNeeded(tag, "search", 401),
            )
            assertEquals(0, executorCalls)
            assertTrue(logs.any { it.second.contains("event=rotate_reuse") })
        }
    }

    @Test
    fun rotateCookiesIfNeeded_sidccOnlyPassiveChangeStillCallsRotateCookies() = runBlocking {
        var state = authState()
        var executorCalls = 0
        val logs = mutableListOf<Pair<Boolean, String>>()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    executorCalls++
                    RotateCookiesResponse(
                        200,
                        "application/json",
                        """[["identity.hfcr",600]]""",
                        listOf("__Secure-1PSIDTS=rotated-1; Path=/"),
                    )
                },
                debounceMs = 0L,
                logger = { warning, message -> logs += warning to message },
            )
        val tag = coordinator.captureRequestTag(state)
        coordinator.onPassiveSetCookies(
            "music.youtube.com",
            listOf("SIDCC=passive-cc; Path=/"),
            tag,
        )
        assertTrue(state.cookie.orEmpty().contains("SIDCC=passive-cc"))

        assertEquals(RotateOutcome.UPDATED, coordinator.rotateCookiesIfNeeded(tag, "search", 401))
        assertEquals(1, executorCalls)
        assertTrue(state.cookie.orEmpty().contains("__Secure-1PSIDTS=rotated-1"))
        assertTrue(logs.none { it.second.contains("event=rotate_reuse") })
    }

    @Test
    fun onPassiveSetCookies_duringScopedDelegatedSessionBypassIsNotDropped() = runBlocking {
        val original = authState(COOKIE_A, dataSyncId = "dsid-a||extra")
        val originalKey = accountIdentityKey(original)
        var state = original
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val bypassToken =
            coordinator.enterScopedDelegatedSessionBypass(original.delegatedSessionId)
        try {
            state = original.copy(dataSyncId = null).normalized()
            val tag = coordinator.captureRequestTag(state)
            assertEquals(originalKey, tag.accountKey)

            coordinator.onPassiveSetCookies(
                "music.youtube.com",
                listOf("__Secure-1PSIDTS=bypass-new; Path=/"),
                tag,
            )
            assertTrue(state.cookie.orEmpty().contains("__Secure-1PSIDTS=bypass-new"))
        } finally {
            coordinator.exitScopedDelegatedSessionBypass(bypassToken)
        }
    }

    @Test
    fun onAccountBoundaryChanged_resetsPinnedDelegatedSessionIdBypass() = runBlocking {
        val brand = authState(COOKIE_A, dataSyncId = "dsid-brand||extra")
        val brandKey = accountIdentityKey(brand)
        var state = brand
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = { error("unused") },
                debounceMs = 0L,
            )
        val bypassToken = coordinator.enterScopedDelegatedSessionBypass(brand.delegatedSessionId)

        val bypassed = brand.copy(dataSyncId = null).normalized()
        assertEquals(brandKey, coordinator.captureRequestTag(bypassed).accountKey)

        coordinator.onAccountBoundaryChanged("switch_account")
        val primary = authState(COOKIE_B, dataSyncId = "dsid-primary")
        state = primary
        val primaryKey = accountIdentityKey(primary)
        assertNotEquals(brandKey, primaryKey)
        assertEquals(primaryKey, coordinator.captureRequestTag(primary).accountKey)

        coordinator.exitScopedDelegatedSessionBypass(bypassToken)
        assertEquals(primaryKey, coordinator.captureRequestTag(primary).accountKey)
    }

    @Test
    fun rotateCookiesClient_proxyModeReflectsConfiguration() {
        assertEquals("none", RotateCookiesClient().proxyMode())
        val fixedProxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 8080))
        assertEquals("fixed", RotateCookiesClient(proxy = { fixedProxy }).proxyMode())
        val selector = testProxySelector()
        assertEquals("selector", RotateCookiesClient(proxySelector = { selector }).proxyMode())
    }

    @Test
    fun configureRotateCookiesOkHttp_attachesProxyAuthenticatorForSelector() {
        val selector = testProxySelector()
        val client =
            OkHttpClient.Builder()
                .apply {
                    configureRotateCookiesOkHttp(
                        builder = this,
                        proxy = null,
                        proxySelector = selector,
                        proxyUsername = "proxy-user",
                        proxyPassword = "proxy-pass",
                        dns = Dns.SYSTEM,
                        dispatcher = Dispatcher(),
                    )
                }.build()

        assertEquals(selector, client.proxySelector)
        assertNull(client.proxy)
        assertTrue(client.proxyAuthenticator !== Authenticator.NONE)
        val request =
            Request.Builder()
                .url("https://accounts.google.com/RotateCookies")
                .build()
        val response =
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(407)
                .message("Proxy Authentication Required")
                .body("".toResponseBody("text/plain".toMediaType()))
                .build()
        val authenticated = client.proxyAuthenticator.authenticate(null, response)
        assertNotNull(authenticated)
        assertNotNull(authenticated?.header("Proxy-Authorization"))
    }

    private fun testProxySelector(): ProxySelector =
        object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> = emptyList()

            override fun connectFailed(
                uri: URI?,
                sa: SocketAddress?,
                ioe: IOException?,
            ) = Unit
        }

    @Test
    fun dataSyncIdRefreshGate_usesCooldown() {
        var now = 10_000L
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { authState() },
                writeAuthState = {},
                rotateExecutor = { error("unused") },
                clockMs = { now },
            )

        assertTrue(coordinator.canAttemptDataSyncIdRefresh())
        coordinator.markDataSyncIdRefreshAttempt()
        assertFalse(coordinator.canAttemptDataSyncIdRefresh())

        now += 299_999L
        assertFalse(coordinator.canAttemptDataSyncIdRefresh())
        now += 1L
        assertTrue(coordinator.canAttemptDataSyncIdRefresh())
    }

    @Test
    fun withAuthRetry_rotatesAndRetriesOnceOn401() = runBlocking {
        var state = authState()
        var rotateCalls = 0
        var attempts = 0
        val logs = mutableListOf<Pair<Boolean, String>>()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    rotateCalls++
                    RotateCookiesResponse(
                        200,
                        "application/json",
                        """[["identity.hfcr",600]]""",
                        listOf("__Secure-1PSIDTS=retry-new; Path=/"),
                    )
                },
                debounceMs = 0L,
                logger = { warning, message -> logs += warning to message },
            )
        val interceptor =
            Interceptor { chain ->
                attempts++
                val request = chain.request()
                val code = if (attempts == 1) 401 else 200
                val body =
                    if (code == 401) {
                        """{"error":{"code":401,"status":"UNAUTHENTICATED"}}"""
                    } else {
                        "{}"
                    }
                Response
                    .Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 401) "Unauthorized" else "OK")
                    .header("Content-Type", "application/json")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        val http = InnerTubeHttp(testInterceptor = interceptor)
        http.cookieRotation = coordinator

        val response =
            http.withAuthRetry("search?prettyPrint=false", { state }) {
                http.client.post("search") {
                    header("cookie", it.cookie.orEmpty())
                }
            }

        assertEquals(200, response.status.value)
        assertEquals(2, attempts)
        assertEquals(1, rotateCalls)
        assertTrue(state.cookie.orEmpty().contains("__Secure-1PSIDTS=retry-new"))
        assertTrue(
            logs.any {
                it.second.contains("event=auth_http_error path=search") &&
                    it.second.contains("proxyMode=none")
            },
        )
        assertTrue(logs.any { it.second.contains("event=rotate_ok") })
        assertTrue(logs.none { it.second.contains("sapisid-1") || it.second.contains("retry-new;") })
    }

    @Test
    fun withAuthRetry_retriesAtMostOnce() = runBlocking {
        var state = authState()
        var rotateCalls = 0
        var attempts = 0
        val logs = mutableListOf<Pair<Boolean, String>>()
        val coordinator =
            CookieRotationCoordinator(
                readAuthState = { state },
                writeAuthState = { state = it },
                rotateExecutor = {
                    rotateCalls++
                    RotateCookiesResponse(
                        200,
                        "application/json",
                        """[["identity.hfcr",600]]""",
                        listOf("__Secure-1PSIDTS=retry-new; Path=/"),
                    )
                },
                debounceMs = 0L,
                logger = { warning, message -> logs += warning to message },
            )
        val interceptor =
            Interceptor { chain ->
                attempts++
                val request = chain.request()
                Response
                    .Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .header("Content-Type", "application/json")
                    .body("""{"error":{"code":401,"status":"UNAUTHENTICATED"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        val http = InnerTubeHttp(testInterceptor = interceptor)
        http.cookieRotation = coordinator

        try {
            http.withAuthRetry("account/account_menu", { state }) {
                http.client.post("account/account_menu") {
                    header("cookie", it.cookie.orEmpty())
                }
            }
            fail("expected ClientRequestException")
        } catch (_: ClientRequestException) {
        }

        assertEquals(2, attempts)
        assertEquals(1, rotateCalls)
        assertTrue(logs.any { it.second.contains("event=auth_retry_failed path=account/account_menu") })
    }
}

