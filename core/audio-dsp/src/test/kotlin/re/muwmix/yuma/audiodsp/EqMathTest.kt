/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

class EqMathTest {

    private fun assertStable(values: DoubleArray?) {
        if (values == null) return
        assertEquals(Biquad.Stride, values.size)
        for (value in values) {
            assertTrue("Non-finite coefficient: $value", value.isFinite())
            assertTrue("Denormal coefficient: $value", value == 0.0 || abs(value) >= 1e-18)
        }
    }

    private fun analogPeakingDb(fc: Double, gainDb: Double, q: Double, freq: Double): Double {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * fc
        val w = 2.0 * PI * freq
        val diff = w0 * w0 - w * w
        val num = diff * diff + ((a / q) * w0 * w).let { it * it }
        val den = diff * diff + ((1.0 / (a * q)) * w0 * w).let { it * it }
        return 10.0 * log10(num / den)
    }

    @Test
    fun matchedPeakingIsCloserToAnalogThanRbjNearNyquist() {
        val outMatched = DoubleArray(Biquad.Stride)
        val outRbj = DoubleArray(Biquad.Stride)
        for (sampleRate in listOf(44_100, 48_000)) {
            Biquad.coefficients(
                type = FilterType.PK,
                frequency = 12_000.0,
                gainDb = 12.0,
                quality = 2.0,
                sampleRate = sampleRate,
                out = outMatched,
                filterMode = EqFilterMode.MATCHED_VICANEK,
            )
            Biquad.coefficients(
                type = FilterType.PK,
                frequency = 12_000.0,
                gainDb = 12.0,
                quality = 2.0,
                sampleRate = sampleRate,
                out = outRbj,
                filterMode = EqFilterMode.RBJ,
            )
            val analog = analogPeakingDb(12_000.0, 12.0, 2.0, 18_000.0)
            val matched = Biquad.magnitudeDb(outMatched, 0, 18_000.0, sampleRate)
            val rbj = Biquad.magnitudeDb(outRbj, 0, 18_000.0, sampleRate)
            assertTrue(
                "At $sampleRate Hz expected matched ($matched) closer to analog ($analog) than RBJ ($rbj)",
                abs(matched - analog) < abs(rbj - analog),
            )
        }
    }

    @Test
    fun fallbackStabilityForDegenerateInputs() {
        assertNull(EqMath.calcMatchedPeaking(20.0, 6.0, 1.0, 1e12))
        assertNull(EqMath.calcMatchedPeaking(1000.0, -60.0, 2.0, 8000.0))
        assertNull(EqMath.calcMatchedHighShelf(20.0, 6.0, 1.0, 1e12))

        val fsValues = listOf(8_000.0, 44_100.0, 48_000.0, 1e6)
        val freqs = listOf(-1e6, 0.0, 10.0, 23_999.0, 1e9, Double.NaN)
        val gains = listOf(-1e6, -60.0, 0.0, 60.0, 1e6, Double.NaN)
        val qs = listOf(0.0, 1e-9, 0.05, 1.0, 30.0, 1e9, Double.NaN)
        for (fs in fsValues) {
            for (fc in freqs) {
                for (gain in gains) {
                    for (q in qs) {
                        assertStable(EqMath.calcMatchedPeaking(fc, gain, q, fs))
                        assertStable(EqMath.calcMatchedHighShelf(fc, gain, q, fs))
                        assertStable(
                            EqMath.buildToneShelf(true, gain, fc, q, fs, EqFilterMode.MATCHED_VICANEK),
                        )
                        assertStable(
                            EqMath.buildToneShelf(false, gain, fc, q, fs, EqFilterMode.MATCHED_VICANEK),
                        )
                    }
                }
            }
        }

        val out = DoubleArray(Biquad.Stride)
        for (type in FilterType.values()) {
            for (mode in EqFilterMode.values()) {
                for (fc in freqs) {
                    for (gain in gains) {
                        for (q in qs) {
                            Biquad.coefficients(type, fc, gain, q, 48_000, out, 0, mode)
                            assertStable(out)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun buildToneShelfBoostsShelfAndBypassesTinyGain() {
        assertNull(EqMath.buildToneShelf(true, 0.03, 100.0, 0.7, 48_000.0, EqFilterMode.RBJ))
        assertNull(EqMath.buildToneShelf(false, -0.039, 8_000.0, 0.7, 48_000.0, EqFilterMode.MATCHED_VICANEK))
        assertNull(EqMath.buildToneShelf(true, 0.0, 100.0, 0.7, 48_000.0, EqFilterMode.MATCHED_VICANEK))

        val bass = EqMath.buildToneShelf(true, 6.0, 100.0, 0.7, 48_000.0, EqFilterMode.RBJ)
        assertNotNull(bass)
        val bassLow = Biquad.magnitudeDb(bass!!, 0, 50.0, 48_000)
        val bassHigh = Biquad.magnitudeDb(bass, 0, 5_000.0, 48_000)
        assertTrue("Expected bass shelf boost, got low=$bassLow high=$bassHigh", bassLow > bassHigh + 3.0)

        val treble = EqMath.buildToneShelf(false, 6.0, 8_000.0, 0.7, 48_000.0, EqFilterMode.MATCHED_VICANEK)
        assertNotNull(treble)
        val trebleHigh = Biquad.magnitudeDb(treble!!, 0, 16_000.0, 48_000)
        val trebleLow = Biquad.magnitudeDb(treble, 0, 200.0, 48_000)
        assertTrue("Expected matched treble shelf boost, got high=$trebleHigh low=$trebleLow", trebleHigh > trebleLow + 3.0)
    }

    @Test
    fun trigGridCachesCurveAndPeakGrids() {
        val curve1 = EqMath.getGrid(72, 48_000.0, 20.0, 20_000.0, isPeak = false)
        val curve2 = EqMath.getGrid(72, 48_000.0, 20.0, 20_000.0, isPeak = false)
        assertSame(curve1, curve2)
        assertEquals(72, curve1.points)
        assertEquals(20.0, curve1.minF, 0.0)
        assertEquals(20_000.0, curve1.maxF, 0.0)

        val peakMax = min(19_500.0, 48_000.0 * 0.46)
        val peak1 = EqMath.getGrid(96, 48_000.0, 24.0, peakMax, isPeak = true)
        val peak2 = EqMath.getGrid(96, 48_000.0, 24.0, peakMax, isPeak = true)
        assertSame(peak1, peak2)
        assertNotSame(curve1, peak1)
        assertEquals(96, peak1.points)
        assertEquals(24.0, peak1.minF, 0.0)
        assertEquals(peakMax, peak1.maxF, 0.0)

        val flat = EqMath.computeResponseCurve(emptyList(), preampDb = -3.0)
        assertEquals(72, flat.size)
        for (db in flat) assertEquals(-3.0, db, 1e-6)
    }

    @Test
    fun computeAutoPreampCutDbCoversBoostHeadroomAndModes() {
        val band = ParametricEQBand(
            frequency = 100.0,
            gain = 8.0,
            q = 1.0,
            filterType = FilterType.PK,
            enabled = true,
        )
        val full = EqMath.computeAutoPreampCutDb(listOf(band), preampDb = 0.0)
        assertTrue("Expected cut near 8 dB, got $full", full in 7.3..8.7)

        val withBoost = EqMath.computeAutoPreampCutDb(listOf(band), preampDb = 0.0, outputBoostDb = 3.0)
        assertEquals(full + 3.0, withBoost, 0.05)

        val withHeadroom = EqMath.computeAutoPreampCutDb(listOf(band), preampDb = 0.0, dvcHeadroomDb = 6.0)
        assertEquals((full - 6.0).coerceAtLeast(0.0), withHeadroom, 0.05)

        assertEquals(0.0, EqMath.computeAutoPreampCutDb(listOf(band), preampDb = -20.0), 1e-6)
        assertEquals(
            full,
            EqMath.computeAutoPreampCutDb(listOf(band), 0.0, filterMode = EqFilterMode.MATCHED_VICANEK),
            0.5,
        )
        assertEquals(0.0, EqMath.computeAutoPreampCutDb(emptyList(), preampDb = 0.0), 1e-6)

        val inactive = band.copy(gain = 0.03)
        assertEquals(0.0, EqMath.computeAutoPreampCutDb(listOf(inactive), preampDb = 0.0), 1e-6)
    }

    @Test
    fun graphicPeakQScalesWithBandCount() {
        val q10 = EqMath.graphicPeakQ(10)
        val q15 = EqMath.graphicPeakQ(15)
        val q31 = EqMath.graphicPeakQ(31)
        assertTrue("Expected q10 in 1.1..1.25, got $q10", q10 in 1.1..1.25)
        assertTrue("Expected q15 > q10, got $q15 vs $q10", q15 > q10)
        assertTrue("Expected q31 > q15, got $q31 vs $q15", q31 > q15)
        assertEquals(EqMath.GRAPHIC_PEAK_Q, EqMath.graphicPeakQ(7), 0.0)
    }

    @Test
    fun graphicEqSettingsUseBandCountScaledQ() {
        for (count in listOf(10, 15, 31)) {
            val settings = AudioLabEqSettings(
                enabled = true,
                mode = EqMode.GRAPHIC,
                graphicBandCount = count,
            )
            val bands = settings.toParametricEq().bands
            assertEquals(count, bands.size)
            val expectedQ = EqMath.graphicPeakQ(count)
            for (band in bands) assertEquals(expectedQ, band.q, 0.0)
        }
    }

    @Test
    fun flushDenormalHandlesSmallAndNonFiniteValues() {
        assertEquals(0.0, EqMath.flushDenormal(1e-30), 0.0)
        assertEquals(0.0, EqMath.flushDenormal(Double.NaN), 0.0)
        assertEquals(0.0, EqMath.flushDenormal(Double.POSITIVE_INFINITY), 0.0)
        assertEquals(0.5, EqMath.flushDenormal(0.5), 0.0)
    }
}
