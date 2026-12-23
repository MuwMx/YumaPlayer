/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.innertube

import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.runBlocking
import re.muwmix.yuma.innertube.models.YouTubeClient
import re.muwmix.yuma.innertube.models.YouTubeLocale
import re.muwmix.yuma.innertube.network.InnerTubeHttp
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class InnerTubeGuestVisitorDataTest {
    private companion object {
        const val DEFAULT_VISITOR = "Cgt0ZXN0VmlzaXRvckRhdGE="
        const val BROWSE_VISITOR = "Cgticm93c2VWaXNpdG9yRGF0YQ=="
        const val OLD_VISITOR = "Cgt_oldVisitorToken_0001"
        const val NEW_VISITOR = "Cgt_newVisitorToken_0002"
    }

    private data class CapturedRequest(
        val path: String,
        val visitorHeader: String?,
        val originHeader: String?,
        val acceptLanguageHeader: String?,
        val authHeader: String?,
        val cookieHeader: String?,
        val body: String,
    )

    private fun createTestInnerTube(
        visitorResponseValue: String = DEFAULT_VISITOR,
        visitorResponses: List<String>? = null,
        searchStatusCode: (attempt: Int, visitorHeader: String?) -> Int = { _, _ -> 200 },
    ): Pair<InnerTube, MutableList<CapturedRequest>> {
        val captured = mutableListOf<CapturedRequest>()
        val swValues = visitorResponses ?: listOf(visitorResponseValue)
        var swRequestIndex = 0
        var searchAttempt = 0
        val interceptor =
            Interceptor { chain ->
                val request = chain.request()
                val path = request.url.encodedPath
                val bodyText =
                    request.body?.let { body ->
                        val buffer = Buffer()
                        body.writeTo(buffer)
                        buffer.readUtf8()
                    }.orEmpty()
                val visitorHeader = request.header("X-Goog-Visitor-Id")
                captured +=
                    CapturedRequest(
                        path = path,
                        visitorHeader = visitorHeader,
                        originHeader = request.header("Origin"),
                        acceptLanguageHeader = request.header("Accept-Language"),
                        authHeader = request.header("Authorization"),
                        cookieHeader = request.header("cookie"),
                        body = bodyText,
                    )
                var code = 200
                var message = "OK"
                val payload =
                    if (path.endsWith("sw.js_data")) {
                        val value = swValues[swRequestIndex.coerceAtMost(swValues.lastIndex)]
                        swRequestIndex++
                        ")]}'\n[[\"wrb.fr\",null,[\"$value\"]]]"
                    } else if (path.endsWith("search")) {
                        code = searchStatusCode(searchAttempt, visitorHeader)
                        searchAttempt++
                        if (code == 200) {
                            "{}"
                        } else {
                            message = "Forbidden"
                            "{\"error\":{\"code\":$code}}"
                        }
                    } else {
                        "{}"
                    }
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(message)
                    .body(payload.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        return InnerTube(InnerTubeHttp(testInterceptor = interceptor)) to captured
    }

    @Test
    fun guestSearch_whenVisitorDataMissing_lazilyTriggersEnsureVisitorData() = runBlocking {
        val (innerTube, captured) = createTestInnerTube(DEFAULT_VISITOR)

        innerTube.search(
            client = YouTubeClient.WEB_REMIX,
            query = "lofi",
            useAccountContext = false,
        )

        assertEquals(DEFAULT_VISITOR, innerTube.visitorData)
        assertTrue(captured.any { it.path.endsWith("sw.js_data") })
        val searchReq = captured.first { it.path.endsWith("search") }
        assertEquals(DEFAULT_VISITOR, searchReq.visitorHeader)
        assertTrue(searchReq.body.contains("\"visitorData\":\"$DEFAULT_VISITOR\""))
    }

    @Test
    fun guestSearch_setsOriginAndAcceptLanguageHeaders() = runBlocking {
        val (innerTube, captured) = createTestInnerTube(DEFAULT_VISITOR)
        innerTube.locale = YouTubeLocale(gl = "US", hl = "en")

        innerTube.search(
            client = YouTubeClient.WEB_REMIX,
            query = "lofi",
            useAccountContext = false,
        )

        val searchReq = captured.single { it.path.endsWith("search") }
        assertEquals(YouTubeClient.ORIGIN_YOUTUBE_MUSIC, searchReq.originHeader)
        assertEquals("en-US,en;q=0.9", searchReq.acceptLanguageHeader)
    }

    @Test
    fun guestSearch_when403_refreshesVisitorDataOnceAndRetries() = runBlocking {
        val (innerTube, captured) =
            createTestInnerTube(
                visitorResponses = listOf(OLD_VISITOR, NEW_VISITOR),
                searchStatusCode = { _, visitorHeader ->
                    if (visitorHeader == OLD_VISITOR) 403 else 200
                },
            )

        val response =
            innerTube.search(
                client = YouTubeClient.WEB_REMIX,
                query = "lofi",
                useAccountContext = false,
            )

        assertEquals(200, response.status.value)
        assertEquals(NEW_VISITOR, innerTube.visitorData)
        assertEquals(2, captured.count { it.path.endsWith("sw.js_data") })
        val searchRequests = captured.filter { it.path.endsWith("search") }
        assertEquals(2, searchRequests.size)
        assertEquals(OLD_VISITOR, searchRequests[0].visitorHeader)
        assertEquals(NEW_VISITOR, searchRequests[1].visitorHeader)
        assertTrue(searchRequests[1].body.contains("\"visitorData\":\"$NEW_VISITOR\""))
    }

    @Test
    fun guestSearch_when403Persists_stopsAfterOneRetryAndRethrows() = runBlocking {
        val (innerTube, captured) =
            createTestInnerTube(
                visitorResponses = listOf(OLD_VISITOR, NEW_VISITOR),
                searchStatusCode = { _, _ -> 403 },
            )

        try {
            innerTube.search(
                client = YouTubeClient.WEB_REMIX,
                query = "lofi",
                useAccountContext = false,
            )
            fail("Expected ClientRequestException")
        } catch (e: ClientRequestException) {
            assertEquals(403, e.response.status.value)
        }

        assertEquals(2, captured.count { it.path.endsWith("sw.js_data") })
        val searchRequests = captured.filter { it.path.endsWith("search") }
        assertEquals(2, searchRequests.size)
        assertEquals(OLD_VISITOR, searchRequests[0].visitorHeader)
        assertEquals(NEW_VISITOR, searchRequests[1].visitorHeader)
    }

    @Test
    fun guestBrowse_whenVisitorDataMissing_lazilyTriggersEnsureVisitorData() = runBlocking {
        val (innerTube, captured) = createTestInnerTube(BROWSE_VISITOR)

        innerTube.browse(
            client = YouTubeClient.WEB_REMIX,
            browseId = "FEmusic_home",
            setLogin = false,
        )

        assertEquals(BROWSE_VISITOR, innerTube.visitorData)
        assertTrue(captured.any { it.path.endsWith("sw.js_data") })
        val browseReq = captured.first { it.path.endsWith("browse") }
        assertEquals(BROWSE_VISITOR, browseReq.visitorHeader)
        assertTrue(browseReq.body.contains("\"visitorData\":\"$BROWSE_VISITOR\""))
    }

    @Test
    fun search_withUseAccountContextFalse_preservesVisitorData() = runBlocking {
        val (innerTube, captured) = createTestInnerTube()
        innerTube.cookie = "SAPISID=test_cookie"
        innerTube.dataSyncId = "sync_123"
        innerTube.visitorData = "CgtwcmVzZXJ2ZWQ="
        innerTube.useLoginForBrowse = true

        innerTube.search(
            client = YouTubeClient.WEB_REMIX,
            query = "ambient",
            useAccountContext = false,
        )

        assertTrue(captured.none { it.path.endsWith("sw.js_data") })
        val searchReq = captured.single { it.path.endsWith("search") }
        assertEquals("CgtwcmVzZXJ2ZWQ=", searchReq.visitorHeader)
        assertTrue(searchReq.body.contains("\"visitorData\":\"CgtwcmVzZXJ2ZWQ=\""))
        assertNull(searchReq.authHeader)
        assertNull(searchReq.cookieHeader)
    }
}
