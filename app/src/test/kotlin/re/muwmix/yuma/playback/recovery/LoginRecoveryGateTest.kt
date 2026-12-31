/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.recovery

import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.HttpRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.mockk.every
import io.mockk.mockk
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.shouldRetryWithoutPlaybackLoginContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LoginRecoveryGateTest {
    private fun authState(
        cookie: String? = LOGGED_IN_COOKIE,
        dataSyncId: String? = "dsid||extra",
    ): PlaybackAuthState = PlaybackAuthState(cookie = cookie, dataSyncId = dataSyncId).normalized()

    @Test
    fun guestPromptsLoginImmediately() {
        assertTrue(shouldPromptLoginImmediately(PlaybackAuthState.EMPTY))
        assertTrue(shouldPromptLoginImmediately(authState(cookie = "SID=sid; HSID=hsid")))
        assertTrue(shouldPromptLoginImmediately(authState(cookie = null, dataSyncId = null)))
    }

    @Test
    fun signedInUserDefersToSessionRecoveryCheck() {
        assertFalse(shouldPromptLoginImmediately(authState()))
    }

    @Test
    fun confirmedAuthFailureDetectsHttp401AndAuthenticated403() {
        assertTrue(isConfirmedAuthFailure(clientRequestException(HttpStatusCode.Unauthorized)))
        assertTrue(
            isConfirmedAuthFailure(
                clientRequestException(HttpStatusCode.Unauthorized),
                hasLoginCookie = false,
            ),
        )
        assertTrue(
            isConfirmedAuthFailure(
                clientRequestException(HttpStatusCode.Forbidden),
                hasLoginCookie = true,
            ),
        )
        assertTrue(
            isConfirmedAuthFailure(
                IllegalStateException(
                    "wrapped",
                    clientRequestException(HttpStatusCode.Unauthorized),
                ),
            ),
        )
    }

    @Test
    fun guest403IsNotConfirmedAuthFailure() {
        assertFalse(
            isConfirmedAuthFailure(
                clientRequestException(HttpStatusCode.Forbidden),
                hasLoginCookie = false,
            ),
        )
    }

    @Test
    fun authenticated403WithNonAuthBlockIsNotConfirmedAuthFailure() {
        listOf(
            "<!DOCTYPE html>",
            "<html><body>consent</body></html>",
            "unusual traffic",
            "CAPTCHA",
            "PROXY_AUTH",
            "PERMISSION_DENIED",
            "FAILED_PRECONDITION",
        ).forEach { body ->
            assertFalse(
                isConfirmedAuthFailure(
                    clientRequestException(HttpStatusCode.Forbidden, body),
                    hasLoginCookie = true,
                ),
            )
        }
    }

    @Test
    fun confirmedAuthFailureDetectsAuthReasonMessages() {
        assertTrue(isConfirmedAuthFailure(RuntimeException("UNAUTHENTICATED")))
        assertTrue(isConfirmedAuthFailure(RuntimeException("login_required")))
        assertTrue(isConfirmedAuthFailure(RuntimeException("outer", IllegalStateException("UNAUTHENTICATED"))))
        assertTrue(
            isConfirmedAuthFailure(
                clientRequestException(
                    HttpStatusCode.Forbidden,
                    """{"error":{"status":"UNAUTHENTICATED","reason":"PERMISSION_DENIED"}}""",
                ),
                hasLoginCookie = true,
            ),
        )
    }

    @Test
    fun transientNetworkAndGenericErrorsAreNotConfirmedAuthFailures() {
        assertFalse(isConfirmedAuthFailure(null))
        assertFalse(isConfirmedAuthFailure(IOException("timeout")))
        assertFalse(isConfirmedAuthFailure(clientRequestException(HttpStatusCode.InternalServerError)))
        assertFalse(isConfirmedAuthFailure(clientRequestException(HttpStatusCode.BadRequest)))
        assertFalse(isConfirmedAuthFailure(IllegalStateException("something else")))
    }

    @Test
    fun scopedRetryRequiresInvalidLoginContextAndUnchangedAccount() {
        val failure =
            YTPlayerUtils.InvalidPlaybackLoginContextException(
                videoId = "video-1",
                targetUrl = "https://music.youtube.com/watch?v=video-1",
                cause = IllegalStateException("expired"),
            )
        val initial = authState()

        assertTrue(shouldRetryWithoutPlaybackLoginContext(initial, authState(), failure))

        assertFalse(
            shouldRetryWithoutPlaybackLoginContext(
                initial,
                authState(),
                IllegalStateException("other"),
            ),
        )
        assertFalse(
            shouldRetryWithoutPlaybackLoginContext(
                authState(dataSyncId = null),
                authState(dataSyncId = null),
                failure,
            ),
        )
        assertFalse(
            shouldRetryWithoutPlaybackLoginContext(
                initial,
                authState(dataSyncId = "other||extra"),
                failure,
            ),
        )
        assertFalse(
            shouldRetryWithoutPlaybackLoginContext(
                initial,
                authState(cookie = OTHER_COOKIE),
                failure,
            ),
        )
    }

    private fun clientRequestException(
        status: HttpStatusCode,
        body: String = "{}",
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
            }
        return ClientRequestException(response, body)
    }

    private companion object {
        const val LOGGED_IN_COOKIE =
            "SID=sid-1; SAPISID=sapisid-1; HSID=hsid-1; SSID=ssid-1; __Secure-1PSIDTS=old"
        const val OTHER_COOKIE =
            "SID=sid-2; SAPISID=sapisid-2; HSID=hsid-2; SSID=ssid-2; __Secure-1PSIDTS=old"
    }
}
