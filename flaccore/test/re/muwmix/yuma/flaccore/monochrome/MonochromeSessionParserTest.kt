// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.flaccore.monochrome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MonochromeSessionParserTest {

    private val nowSec = 1_800_000_000L
    private val tokenPrefixSec = 1_893_456_000L
    private val token = "$tokenPrefixSec.abcdefgh.ABCDEFGH12345678"

    @Test
    fun `valid token with expiry in seconds is accepted`() {
        val expiresSec = nowSec + 3600
        val parsed = MonochromeSessionParser.parseAndValidate(token, expiresSec.toString(), nowSec)
        assertNotNull(parsed)
        assertEquals(token, parsed?.token)
        assertEquals(expiresSec, parsed?.expiresSec)
    }

    @Test
    fun `millisecond expiry is normalized to seconds`() {
        val expiresSec = nowSec + 3600
        val parsed = MonochromeSessionParser.parseAndValidate(token, (expiresSec * 1000L).toString(), nowSec)
        assertNotNull(parsed)
        assertEquals(expiresSec, parsed?.expiresSec)
        assertEquals(
            expiresSec,
            MonochromeSessionParser.normalizeExpirySec(token, (expiresSec * 1000L).toString()),
        )
    }

    @Test
    fun `expired token is rejected`() {
        val parsed = MonochromeSessionParser.parseAndValidate(token, (nowSec - 100).toString(), nowSec)
        assertNull(parsed)
    }

    @Test
    fun `malformed token is rejected`() {
        val expiresSec = nowSec + 3600
        assertNull(MonochromeSessionParser.parseAndValidate("not-a-token", expiresSec.toString(), nowSec))
        assertNull(MonochromeSessionParser.parseAndValidate("123.abcdefgh.ABCDEFGH12345678", expiresSec.toString(), nowSec))
        assertNull(MonochromeSessionParser.parseAndValidate(token, expiresSec.toString(), nowSec + expiresSec))
    }

    @Test
    fun `normalizeExpirySec falls back to token prefix when raw expiry is invalid`() {
        assertEquals(tokenPrefixSec, MonochromeSessionParser.normalizeExpirySec(token, ""))
        assertEquals(tokenPrefixSec, MonochromeSessionParser.normalizeExpirySec(token, "abc"))
        assertEquals(0L, MonochromeSessionParser.normalizeExpirySec("abc.def.ghi", ""))
    }
}
