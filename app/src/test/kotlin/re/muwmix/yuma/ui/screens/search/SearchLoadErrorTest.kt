/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.search

import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.HttpRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException

class SearchLoadErrorTest {
    @Test
    fun disconnectedMapsToOffline() {
        assertEquals(
            SearchLoadError.OFFLINE,
            IllegalStateException("anything").toSearchLoadError(isConnected = false),
        )
    }

    @Test
    fun networkCausesMapToOfflineWhenConnected() {
        assertEquals(
            SearchLoadError.OFFLINE,
            UnknownHostException("no dns").toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.OFFLINE,
            ConnectException("refused").toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.OFFLINE,
            NoRouteToHostException("no route").toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.OFFLINE,
            IOException("outer", UnknownHostException("nested")).toSearchLoadError(isConnected = true),
        )
    }

    @Test
    fun guest403MapsToFailed() {
        assertEquals(
            SearchLoadError.FAILED,
            clientRequestException(HttpStatusCode.Forbidden).toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.FAILED,
            clientRequestException(HttpStatusCode.Forbidden)
                .toSearchLoadError(isConnected = true, hasLoginCookie = false),
        )
    }

    @Test
    fun authenticated403MapsToAuthRequired() {
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            clientRequestException(HttpStatusCode.Forbidden)
                .toSearchLoadError(isConnected = true, hasLoginCookie = true),
        )
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            clientRequestException(
                HttpStatusCode.Forbidden,
                """{"error":{"status":"UNAUTHENTICATED"}}""",
            ).toSearchLoadError(isConnected = true, hasLoginCookie = true),
        )
    }

    @Test
    fun authenticated403WithNonAuthBlockMapsToFailed() {
        listOf(
            "<!DOCTYPE html>",
            "<html><body>consent</body></html>",
            "unusual traffic",
            "CAPTCHA",
            "PROXY_AUTH",
            "PERMISSION_DENIED",
            "FAILED_PRECONDITION",
        ).forEach { body ->
            assertEquals(
                SearchLoadError.FAILED,
                clientRequestException(HttpStatusCode.Forbidden, body)
                    .toSearchLoadError(isConnected = true, hasLoginCookie = true),
            )
        }
    }

    @Test
    fun authenticated403WithPlainTextOrHtmlContentTypeAndNoAuthReasonMapsToFailed() {
        listOf("text/plain", "text/plain; charset=UTF-8", "text/html", "TEXT/HTML; charset=utf-8")
            .forEach { contentType ->
                assertEquals(
                    SearchLoadError.FAILED,
                    clientRequestException(
                        HttpStatusCode.Forbidden,
                        body = "{}",
                        contentType = contentType,
                    ).toSearchLoadError(isConnected = true, hasLoginCookie = true),
                )
            }
    }

    @Test
    fun authenticated403WithJsonContentTypeMapsToAuthRequired() {
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            clientRequestException(
                HttpStatusCode.Forbidden,
                body = "{}",
                contentType = "application/json",
            ).toSearchLoadError(isConnected = true, hasLoginCookie = true),
        )
    }

    @Test
    fun guest403WithJsonContentTypeMapsToFailed() {
        assertEquals(
            SearchLoadError.FAILED,
            clientRequestException(
                HttpStatusCode.Forbidden,
                body = "{}",
                contentType = "application/json",
            ).toSearchLoadError(isConnected = true, hasLoginCookie = false),
        )
    }

    @Test
    fun permissionDeniedWithExplicitAuthReasonMapsToAuthRequired() {
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            clientRequestException(
                HttpStatusCode.Forbidden,
                """{"error":{"status":"UNAUTHENTICATED","reason":"PERMISSION_DENIED"}}""",
            ).toSearchLoadError(isConnected = true, hasLoginCookie = true),
        )
    }

    @Test
    fun http401MapsToAuthRequiredEvenForGuest() {
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            clientRequestException(HttpStatusCode.Unauthorized).toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            clientRequestException(HttpStatusCode.Unauthorized)
                .toSearchLoadError(isConnected = true, hasLoginCookie = false),
        )
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            IllegalStateException(
                "wrapped",
                clientRequestException(HttpStatusCode.Unauthorized),
            ).toSearchLoadError(isConnected = true),
        )
    }

    @Test
    fun authReasonMessagesMapToAuthRequired() {
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            IllegalStateException("""{"error":{"status":"UNAUTHENTICATED"}}""")
                .toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            RuntimeException("LOGIN_REQUIRED").toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.AUTH_REQUIRED,
            RuntimeException("outer", RuntimeException("unauthenticated")).toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.OFFLINE,
            IOException("outer", RuntimeException("unauthenticated")).toSearchLoadError(isConnected = true),
        )
    }

    @Test
    fun serverAndGenericErrorsMapToFailed() {
        assertEquals(
            SearchLoadError.FAILED,
            clientRequestException(HttpStatusCode.InternalServerError, """{"error":{"status":"INTERNAL"}}""")
                .toSearchLoadError(isConnected = true),
        )
        assertEquals(
            SearchLoadError.FAILED,
            IllegalStateException("something broke").toSearchLoadError(isConnected = true),
        )
    }

    @Test
    fun networkFailureTakesPrecedenceOverAuthMessage() {
        val error = RuntimeException("UNAUTHENTICATED", ConnectException("refused"))
        assertEquals(SearchLoadError.OFFLINE, error.toSearchLoadError(isConnected = true))
    }

    private fun clientRequestException(
        status: HttpStatusCode,
        body: String = "{}",
        contentType: String? = null,
    ): ClientRequestException {
        val url = mockk<Url>(relaxed = true)
        val request =
            mockk<HttpRequest> {
                every { method } returns HttpMethod.Post
                every { this@mockk.url } returns url
            }
        val call =
            mockk<HttpClientCall> {
                every { this@mockk.request } returns request
            }
        val response =
            mockk<HttpResponse> {
                every { this@mockk.call } returns call
                every { this@mockk.status } returns status
                if (contentType != null) {
                    every { this@mockk.headers } returns headersOf(HttpHeaders.ContentType, contentType)
                }
            }
        return ClientRequestException(response, body)
    }
}
