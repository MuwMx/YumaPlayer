/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParametricEQParserTest {

    @Test
    fun parsesAutoeqFiltersAndSkipsDisabledBands() {
        val text = """
            Preamp: -6.5 dB
            Filter 1: ON LSC Fc 105 Hz Gain 5.0 dB Q 0.70
            Filter 2: ON PK Fc 1000 Hz Gain -2.5 dB Q 1.41
            Filter 3: OFF PK Fc 4000 Hz Gain 3.0 dB Q 2.00
            Filter 4: ON HSC Fc 8000 Hz Gain 2.0 dB Q 0.70
            Filter 5: ON HPQ Fc 20 Hz Gain 0.0 dB Q 0.71
            Filter 6: ON LPQ Fc 18000 Hz Gain 0.0 dB Q 0.71
            Source: AutoEQ
            Device: Test Headphones
        """.trimIndent()

        val eq = ParametricEQParser.parseText(text)

        assertNotNull(eq)
        eq!!
        assertEquals(-6.5, eq.preamp, 1e-9)
        assertEquals(5, eq.bands.size)
        assertEquals(FilterType.LSC, eq.bands[0].filterType)
        assertEquals(105.0, eq.bands[0].frequency, 1e-9)
        assertEquals(5.0, eq.bands[0].gain, 1e-9)
        assertEquals(0.70, eq.bands[0].q, 1e-9)
        assertEquals(FilterType.PK, eq.bands[1].filterType)
        assertEquals(FilterType.HSC, eq.bands[2].filterType)
        assertEquals(FilterType.HPQ, eq.bands[3].filterType)
        assertEquals(FilterType.LPQ, eq.bands[4].filterType)
        assertEquals("AutoEQ", eq.metadata["Source"])
        assertEquals("Test Headphones", eq.metadata["Device"])
    }

    @Test
    fun toFileFormatRoundTripsThroughParser() {
        val eq = ParametricEQ(
            preamp = -3.0,
            bands = listOf(
                ParametricEQBand(105.0, 4.5, 0.7, FilterType.LSC),
                ParametricEQBand(1000.0, -2.0, 1.41, FilterType.PK),
                ParametricEQBand(8000.0, 3.0, 0.7, FilterType.HSC),
            ),
        )

        val formatted = ParametricEQParser.toFileFormat(eq)
        val parsed = ParametricEQParser.parseText(formatted)

        assertNotNull(parsed)
        parsed!!
        assertEquals(eq.preamp, parsed.preamp, 1e-9)
        assertEquals(eq.bands.size, parsed.bands.size)
        eq.bands.forEachIndexed { index, expected ->
            val actual = parsed.bands[index]
            assertEquals(expected.filterType, actual.filterType)
            assertEquals(expected.frequency, actual.frequency, 1e-6)
            assertEquals(expected.gain, actual.gain, 1e-6)
            assertEquals(expected.q, actual.q, 0.005)
        }
    }

    @Test
    fun rejectsOutOfBoundsAndEmptyProfiles() {
        val violations = listOf(
            ParametricEQ(preamp = 60.0, bands = listOf(ParametricEQBand(1000.0, 0.0, 1.0))),
            ParametricEQ(preamp = 0.0, bands = emptyList()),
            ParametricEQ(
                preamp = 0.0,
                bands = List(ParametricEQ.MAX_BANDS + 1) {
                    ParametricEQBand(1000.0, 0.0, 1.0)
                },
            ),
            ParametricEQ(preamp = 0.0, bands = listOf(ParametricEQBand(0.0, 0.0, 1.0))),
            ParametricEQ(preamp = 0.0, bands = listOf(ParametricEQBand(1001.0, 31.0, 1.0))),
            ParametricEQ(preamp = 0.0, bands = listOf(ParametricEQBand(1000.0, 0.0, 21.0))),
        )
        violations.forEach { eq ->
            assertTrue("Expected validation errors for $eq", ParametricEQParser.validate(eq).isNotEmpty())
        }
        assertTrue(ParametricEQParser.validate(ParametricEQ(0.0, listOf(ParametricEQBand(1000.0, 0.0, 1.0)))).isEmpty())
    }

    @Test
    fun parseTextReturnsNullWhenNoUsableBandsOrInvalidValues() {
        assertNull(ParametricEQParser.parseText("Source: empty"))
        assertNull(ParametricEQParser.parseText("Preamp: 0 dB\nFilter 1: OFF PK Fc 1000 Hz Gain 3 dB Q 1.0"))
        assertNull(ParametricEQParser.parseText("Preamp: 0 dB\nFilter 1: ON PK Fc 0 Hz Gain 3 dB Q 1.0"))
        assertNull(ParametricEQParser.parseText("Preamp: 100 dB\nFilter 1: ON PK Fc 1000 Hz Gain 3 dB Q 1.0"))
        assertFalse(
            ParametricEQParser.validate(
                ParametricEQ(0.0, listOf(ParametricEQBand(1000.0, 0.0, 1.0, FilterType.LPQ))),
            ).isNotEmpty(),
        )
    }
}
