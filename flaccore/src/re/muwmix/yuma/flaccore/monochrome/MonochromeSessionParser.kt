/*
 * Yuma Player (2026)
 * © Rukamori — github.com/rukamori
 * © MuwMix — github.com/muwmx
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.flaccore.monochrome

data class MonochromeSessionToken(
    val token: String,
    val expiresSec: Long,
)

object MonochromeSessionParser {
    private const val MILLIS_THRESHOLD = 10_000_000_000L
    const val DEFAULT_MIN_VALID_MARGIN_SEC = 30L

    private val TOKEN_REGEX = Regex("""^[0-9]{10}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}$""")

    fun parseAndValidate(
        rawToken: String,
        rawExpires: String,
        nowSec: Long = System.currentTimeMillis() / 1000L,
        minMarginSec: Long = DEFAULT_MIN_VALID_MARGIN_SEC,
    ): MonochromeSessionToken? {
        val token = rawToken.trim()
        if (!TOKEN_REGEX.matches(token)) return null
        val expiresSec = normalizeExpirySec(token, rawExpires)
        if (expiresSec <= nowSec + minMarginSec) return null
        return MonochromeSessionToken(token = token, expiresSec = expiresSec)
    }

    fun normalizeExpirySec(token: String, rawExpires: String): Long {
        val parsed = rawExpires.trim().toLongOrNull() ?: 0L
        return when {
            parsed > MILLIS_THRESHOLD -> parsed / 1000L
            parsed > 0L -> parsed
            else -> token.substringBefore('.').toLongOrNull() ?: 0L
        }
    }
}
