/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.utils.GlobalLog

class YumaAuthDiagnosticFormatterTest {
    @Test
    fun sanitizeDiagnosticText_redactsSensitiveValues() {
        val raw =
            "event=auth_http_error path=/youtubei/v1/search?query=secretSong&token=abc123 " +
                "user@example.com 203.0.113.7 proxy=user:pass@proxy.example.com " +
                "cookie=SID=secret-sid; SAPISID=secret-sapisid " +
                "proxyPassword=hunter2 token=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.signature-value-1234567890"

        val sanitized = YumaAuthLogger.sanitizeDiagnosticText(raw)

        assertTrue(sanitized.contains("event=auth_http_error"))
        assertFalse(sanitized.contains("secretSong"))
        assertFalse(sanitized.contains("abc123"))
        assertFalse(sanitized.contains("user@example.com"))
        assertFalse(sanitized.contains("203.0.113.7"))
        assertFalse(sanitized.contains("user:pass"))
        assertFalse(sanitized.contains("secret-sid"))
        assertFalse(sanitized.contains("secret-sapisid"))
        assertFalse(sanitized.contains("hunter2"))
        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9"))
    }

    @Test
    fun sanitizeDiagnosticText_redactsSecurePapisidQuotedKeysAndAuthHeaders() {
        val raw =
            "__Secure-1PAPISID=secret-1p; __Secure-3PAPISID=secret-3p " +
                """{"password": "json-secret", "token": "tok-secret"} """ +
                "Proxy-Authorization: Basic dXNlcjpwYXNz Authorization: Basic YWRtaW46cGFzcw=="

        val sanitized = YumaAuthLogger.sanitizeDiagnosticText(raw)

        assertFalse(sanitized.contains("secret-1p"))
        assertFalse(sanitized.contains("secret-3p"))
        assertFalse(sanitized.contains("json-secret"))
        assertFalse(sanitized.contains("tok-secret"))
        assertFalse(sanitized.contains("dXNlcjpwYXNz"))
        assertFalse(sanitized.contains("YWRtaW46cGFzcw=="))
        assertFalse(sanitized.contains("Basic"))
        assertTrue(sanitized.contains("password=[redacted]"))
        assertTrue(sanitized.contains("Proxy-Authorization=[redacted]"))
        assertTrue(sanitized.contains("Authorization=[redacted]"))
    }

    @Test
    fun formatDiagnosticSummary_includesOnlySafeFields() {
        GlobalLog.clear()
        try {
            GlobalLog.append(
                4,
                YumaAuthLogger.TAG,
                "event=rotate_fail path=search?q=secret proxyPassword=hunter2",
            )
            GlobalLog.append(4, "OtherTag", "event=other_tag_entry")
            val authState =
                PlaybackAuthState(
                    cookie = "SID=secret-sid; SAPISID=secret-sapisid; __Secure-1PSIDTS=secret-rot",
                    visitorData = "visitor-secret",
                    dataSyncId = "12345||delegated-secret",
                ).normalized()

            val summary =
                YumaAuthLogger.formatDiagnosticSummary(
                    appVersion = "1.2.3",
                    authState = authState,
                    proxyMode = "selector",
                    extraError = "failed user@example.com at 203.0.113.4?token=secret-token",
                    maxEntries = 25,
                )

            assertTrue(summary.contains("appVersion=1.2.3"))
            assertTrue(summary.contains("hasLoginCookie=true"))
            assertTrue(summary.contains("hasDataSyncId=true"))
            assertTrue(summary.contains("hasVisitorData=true"))
            assertTrue(summary.contains("cookieKeys=SID,SAPISID,__Secure-1PSIDTS"))
            assertTrue(summary.contains("proxyMode=selector"))
            assertTrue(summary.contains("event=rotate_fail"))
            assertFalse(summary.contains("event=other_tag_entry"))
            assertFalse(summary.contains("secret-sid"))
            assertFalse(summary.contains("secret-sapisid"))
            assertFalse(summary.contains("secret-rot"))
            assertFalse(summary.contains("visitor-secret"))
            assertFalse(summary.contains("delegated-secret"))
            assertFalse(summary.contains("hunter2"))
            assertFalse(summary.contains("user@example.com"))
            assertFalse(summary.contains("203.0.113.4"))
            assertFalse(summary.contains("secret-token"))
        } finally {
            GlobalLog.clear()
        }
    }

    @Test
    fun formatDiagnosticSummary_respectsMaxEntriesAndTagFilter() {
        GlobalLog.clear()
        try {
            repeat(5) { index ->
                GlobalLog.append(4, YumaAuthLogger.TAG, "event=batch_$index")
            }
            GlobalLog.append(4, "OtherTag", "event=other_tag_entry")

            val summary =
                YumaAuthLogger.formatDiagnosticSummary(
                    appVersion = "1.2.3",
                    authState = PlaybackAuthState.EMPTY,
                    proxyMode = "none",
                    maxEntries = 2,
                )

            assertTrue(summary.contains("event=batch_3"))
            assertTrue(summary.contains("event=batch_4"))
            assertFalse(summary.contains("event=batch_0"))
            assertFalse(summary.contains("event=batch_1"))
            assertFalse(summary.contains("event=batch_2"))
            assertFalse(summary.contains("event=other_tag_entry"))
        } finally {
            GlobalLog.clear()
        }
    }
}
