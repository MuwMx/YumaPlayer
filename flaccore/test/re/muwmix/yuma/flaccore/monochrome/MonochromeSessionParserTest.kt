/*
 * Yuma Player (2026)
 * © Rukamori — github.com/rukamori
 * © MuwMix — github.com/muwmx
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.flaccore.monochrome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MonochromeSessionParserTest {

    @Test
    fun `accepts valid token with seconds expiry`() {
        val parsed = MonochromeSessionParser.parseAndValidate(
            rawToken = "1800000000.AbbuiW-VZLYQ.aaAoIGYNXNCvRPpJQ6CBsOg0Qi6R1NvmYTZSMndzKss",
            rawExpires = "1800000000",
            nowSec = 1799990000L,
        )
        assertNotNull(parsed)
        assertEquals(1800000000L, parsed!!.expiresSec)
    }

    @Test
    fun `normalizes millisecond expiry to seconds`() {
        val parsed = MonochromeSessionParser.parseAndValidate(
            rawToken = "1800000000.AbbuiW-VZLYQ.aaAoIGYNXNCvRPpJQ6CBsOg0Qi6R1NvmYTZSMndzKss",
            rawExpires = "1800000000000",
            nowSec = 1799990000L,
        )
        assertNotNull(parsed)
        assertEquals(1800000000L, parsed!!.expiresSec)
    }

    @Test
    fun `rejects expired token`() {
        val parsed = MonochromeSessionParser.parseAndValidate(
            rawToken = "1700000000.AbbuiW-VZLYQ.aaAoIGYNXNCvRPpJQ6CBsOg0Qi6R1NvmYTZSMndzKss",
            rawExpires = "1700000000",
            nowSec = 1799990000L,
        )
        assertNull(parsed)
    }

    @Test
    fun `rejects malformed token`() {
        val parsed = MonochromeSessionParser.parseAndValidate(
            rawToken = "not-a-valid-token",
            rawExpires = "1800000000",
            nowSec = 1799990000L,
        )
        assertNull(parsed)
    }
}
