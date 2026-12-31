/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.auth

import android.util.Log
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.network.extractCookieKeyNames
import re.muwmix.yuma.utils.GlobalLog

object YumaAuthLogger {
    const val TAG = "YumaAuth"

    private const val MAX_DIAGNOSTIC_TEXT_LENGTH = 512

    private val QUERY_STRING_REGEX = Regex("""\?[^\s]*""")
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val URL_CREDENTIALS_REGEX = Regex("""(?i)([a-z][a-z0-9+.-]*://)[^\s/@]+@""")
    private val BARE_CREDENTIALS_REGEX = Regex("""(?i)\b[a-z0-9._+-]+:[^\s@/]+@""")
    private val COOKIE_HEADER_REGEX =
        Regex("""(?i)"?\b(?:set-cookie|cookie)"?\s*[:=]\s*(?:"[^"]*"|[^\s,;]+)""")
    private val COOKIE_PAIR_REGEX =
        Regex(
            """(?i)\b(SID|SAPISID|APISID|HSID|SSID|SIDCC|LOGIN_INFO|VISITOR_INFO1_LIVE|YSC|PREF|__Secure-[^\s=;,]+|__Host-[^\s=;,]+)\s*=\s*(?:"[^"]*"|[^;\s,]+)""",
        )
    private val AUTH_HEADER_REGEX =
        Regex(
            """(?i)\b((?:Proxy-)?Authorization)\s*[:=]\s*(?:Basic|Bearer|Digest|Negotiate|NTLM)\s+\S+""",
        )
    private val SAPISIDHASH_REGEX = Regex("""(?i)\bSAPISIDHASH\s+\S+""")
    private val BEARER_TOKEN_REGEX = Regex("""(?i)\bBearer\s+\S+""")
    private val SENSITIVE_KEY_REGEX =
        Regex(
            """(?i)"?\b(proxyusername|proxypassword|proxy_password|proxy_user|username|password|passwd|pwd|token|access_token|refresh_token|id_token|secret|api_key|apikey|authorization|sapisid|sapisidhash|credential|credentials)"?\s*[:=]\s*(?:"[^"]*"|[^\s,;]+)""",
        )
    private val IPV4_REGEX = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val IPV6_REGEX =
        Regex(
            """(?i)\b(?:[0-9a-f]{1,4}:){7}[0-9a-f]{1,4}\b|\b[0-9a-f]{1,4}::[0-9a-f:]*[0-9a-f]\b""",
        )
    private val LONG_TOKEN_REGEX =
        Regex("""(?<![A-Za-z0-9+/=_.-])[A-Za-z0-9+/=_.-]{32,}(?![A-Za-z0-9+/=_.-])""")
    private val HOSTNAME_REGEX =
        Regex(
            """[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)*\.[a-z]{2,24}""",
            RegexOption.IGNORE_CASE,
        )

    fun log(isWarning: Boolean, message: String) {
        val safeMessage = message.replace('\n', ' ').replace('\r', ' ').take(512)
        if (isWarning) {
            Log.w(TAG, safeMessage)
            GlobalLog.append(Log.WARN, TAG, safeMessage)
        } else {
            Log.i(TAG, safeMessage)
            GlobalLog.append(Log.INFO, TAG, safeMessage)
        }
    }

    fun formatDiagnosticSummary(
        appVersion: String,
        authState: PlaybackAuthState,
        proxyMode: String,
        extraError: String? = null,
        maxEntries: Int = 25,
    ): String {
        val entries =
            GlobalLog.logs.value
                .asSequence()
                .filter { it.tag == TAG }
                .toList()
                .takeLast(maxEntries.coerceAtLeast(0))
        val cookieKeys = extractCookieKeyNames(authState.cookie).joinToString(",")
        return buildString {
            appendLine("appVersion=${sanitizeDiagnosticText(appVersion)}")
            appendLine("hasLoginCookie=${authState.hasLoginCookie}")
            appendLine("hasDataSyncId=${!authState.dataSyncId.isNullOrBlank()}")
            appendLine("hasVisitorData=${!authState.visitorData.isNullOrBlank()}")
            appendLine("cookieKeys=${sanitizeDiagnosticText(cookieKeys)}")
            appendLine("proxyMode=${sanitizeDiagnosticText(proxyMode)}")
            extraError
                ?.takeIf { it.isNotBlank() }
                ?.let { appendLine("extraError=${sanitizeDiagnosticText(it)}") }
            entries.forEach { entry ->
                appendLine(sanitizeDiagnosticText(GlobalLog.format(entry)))
            }
        }.trimEnd()
    }

    internal fun sanitizeDiagnosticText(raw: String): String {
        var text = raw.replace('\n', ' ').replace('\r', ' ')
        text = URL_CREDENTIALS_REGEX.replace(text) { match -> "${match.groupValues[1]}[redacted]@" }
        text = BARE_CREDENTIALS_REGEX.replace(text, "[redacted]@")
        text = EMAIL_REGEX.replace(text, "[redacted-email]")
        text = QUERY_STRING_REGEX.replace(text, "?[redacted]")
        text = COOKIE_HEADER_REGEX.replace(text, "[redacted-cookie]")
        text =
            COOKIE_PAIR_REGEX.replace(text) { match ->
                "${match.groupValues[1]}=[redacted]"
            }
        text =
            AUTH_HEADER_REGEX.replace(text) { match ->
                "${match.groupValues[1]}=[redacted]"
            }
        text = SAPISIDHASH_REGEX.replace(text, "SAPISIDHASH [redacted]")
        text = BEARER_TOKEN_REGEX.replace(text, "Bearer [redacted]")
        text =
            SENSITIVE_KEY_REGEX.replace(text) { match ->
                "${match.groupValues[1]}=[redacted]"
            }
        text = IPV4_REGEX.replace(text, "[redacted-ip]")
        text = IPV6_REGEX.replace(text, "[redacted-ip]")
        text =
            LONG_TOKEN_REGEX.replace(text) { match ->
                val token = match.value
                if (isUrlOrHostname(token, text, match.range.first)) {
                    token
                } else {
                    "[redacted-token]"
                }
            }
        return text.take(MAX_DIAGNOSTIC_TEXT_LENGTH)
    }

    private fun isUrlOrHostname(
        token: String,
        source: String,
        start: Int,
    ): Boolean {
        if (token.any { it == '=' || it == '_' || it == '+' }) return false
        val hasSchemePrefix =
            (start >= 3 && source.substring(start - 3, start) == "://") ||
                (token.startsWith("//") && start > 0 && source[start - 1] == ':')
        if (hasSchemePrefix) return true
        return HOSTNAME_REGEX.matches(token)
    }
}
