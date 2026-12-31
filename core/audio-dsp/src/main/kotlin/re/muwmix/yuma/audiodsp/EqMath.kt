/*
 * Ported/adapted from Resona for YumaPlayer | Modified by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object EqMath {
    const val GRAPHIC_PEAK_Q = 1.65

    fun graphicPeakQ(bandCount: Int): Double = when (bandCount) {
        10 -> 1.18
        15 -> 2.15
        31 -> 4.32
        else -> GRAPHIC_PEAK_Q
    }

    fun flushDenormal(x: Double): Double =
        if (abs(x) < 1e-18 || !x.isFinite()) 0.0 else x

    private fun safeFc(fc: Double, fs: Double): Double? {
        if (!fc.isFinite() || !fs.isFinite() || fs <= 0.0) return null
        val upper = fs * 0.485
        if (upper <= 0.0) return null
        val lower = min(20.0, upper * 0.5)
        return fc.coerceIn(lower, upper)
    }

    fun calcMatchedPeaking(fc: Double, gainDb: Double, q: Double, fs: Double): DoubleArray? {
        if (!gainDb.isFinite() || !q.isFinite() || q <= 0.0) return null
        val fcSafe = safeFc(fc, fs) ?: return null
        val w0 = 2.0 * PI * fcSafe / fs
        val g = 10.0.pow(gainDb / 20.0)
        if (!g.isFinite() || g <= 0.0) return null
        val qd = 1.0 / (2.0 * q * sqrt(g))
        if (!qd.isFinite() || qd <= 0.0) return null
        val a2 = exp(-2.0 * qd * w0)
        val a1 = if (qd <= 1.0) {
            -2.0 * exp(-qd * w0) * cos(w0 * sqrt(1.0 - qd * qd))
        } else {
            -2.0 * exp(-qd * w0) * cosh(w0 * sqrt(qd * qd - 1.0))
        }
        if (!a1.isFinite() || !a2.isFinite()) return null

        val a0Sq = (1.0 + a1 + a2).let { it * it }
        val a1Sq = (1.0 - a1 + a2).let { it * it }
        val a2Term = -4.0 * a2
        val sHalf = sin(w0 * 0.5)
        val phi1 = sHalf * sHalf
        val phi0 = 1.0 - phi1
        val phi2 = 4.0 * phi0 * phi1
        if (!phi2.isFinite() || phi2 < 1e-8) return null

        val omNyq = PI / w0
        val u = 1.0 - omNyq * omNyq
        val v = omNyq / q
        val nyqMagSq = (u * u + g * v * v) / (u * u + (v * v) / g)
        if (!nyqMagSq.isFinite()) return null
        val b0Sq = a0Sq
        val b1Sq = a1Sq * nyqMagSq
        val numW0 = g * g * (a0Sq * phi0 + a1Sq * phi1 + a2Term * phi2)
        val b2Term = (numW0 - b0Sq * phi0 - b1Sq * phi1) / phi2
        if (!b2Term.isFinite()) return null

        val rtB0 = sqrt(b0Sq.coerceAtLeast(0.0))
        val rtB1 = sqrt(b1Sq.coerceAtLeast(0.0))
        val wSum = 0.5 * (rtB0 + rtB1)
        val disc = wSum * wSum + b2Term
        if (!disc.isFinite() || disc < 0.0) return null
        val sd = sqrt(disc)
        val b0 = 0.5 * (wSum + sd)
        val b2 = 0.5 * (wSum - sd)
        val b1 = 0.5 * (rtB0 - rtB1)
        if (!b0.isFinite() || !b1.isFinite() || !b2.isFinite()) return null
        return doubleArrayOf(
            flushDenormal(b0),
            flushDenormal(b1),
            flushDenormal(b2),
            flushDenormal(a1),
            flushDenormal(a2),
        )
    }

    fun calcMatchedHighShelf(fc: Double, gainDb: Double, q: Double, fs: Double): DoubleArray? {
        if (!gainDb.isFinite() || !q.isFinite() || q <= 0.0) return null
        val fcSafe = safeFc(fc, fs) ?: return null
        val w0 = 2.0 * PI * fcSafe / fs
        val a = 10.0.pow(gainDb / 40.0)
        if (!a.isFinite() || a <= 0.0) return null
        val wp = min(w0 * sqrt(a), PI * 0.96)
        val zeta = 1.0 / (2.0 * q.coerceIn(0.35, 4.0))
        val a2 = exp(-2.0 * zeta * wp)
        val a1 = if (zeta <= 1.0) {
            -2.0 * exp(-zeta * wp) * cos(wp * sqrt(1.0 - zeta * zeta))
        } else {
            -2.0 * exp(-zeta * wp) * cosh(wp * sqrt(zeta * zeta - 1.0))
        }
        if (!a1.isFinite() || !a2.isFinite()) return null

        val a0Sq = (1.0 + a1 + a2).let { it * it }
        val a1Sq = (1.0 - a1 + a2).let { it * it }
        val a2Term = -4.0 * a2
        val sHalf = sin(w0 * 0.5)
        val phi1 = sHalf * sHalf
        val phi0 = 1.0 - phi1
        val phi2 = 4.0 * phi0 * phi1
        if (!phi2.isFinite() || phi2 < 1e-8) return null

        val om = PI / w0
        val om2 = om * om
        val qTerm = a * om2 / (q * q)
        if (!qTerm.isFinite()) return null
        val nyqMagSq = (a * a) *
            (((1.0 - a * om2).let { it * it } + qTerm) /
                ((a - om2).let { it * it } + qTerm).coerceAtLeast(1e-12))
        if (!nyqMagSq.isFinite()) return null
        val b0Sq = a0Sq
        val b1Sq = a1Sq * nyqMagSq
        val numW0 = (a * a) * (a0Sq * phi0 + a1Sq * phi1 + a2Term * phi2)
        val b2Term = (numW0 - b0Sq * phi0 - b1Sq * phi1) / phi2
        if (!b2Term.isFinite()) return null

        val rtB0 = sqrt(b0Sq.coerceAtLeast(0.0))
        val rtB1 = sqrt(b1Sq.coerceAtLeast(0.0))
        val wSum = 0.5 * (rtB0 + rtB1)
        val disc = wSum * wSum + b2Term
        if (!disc.isFinite() || disc < 0.0) return null
        val sd = sqrt(disc)
        val b0 = 0.5 * (wSum + sd)
        val b2 = 0.5 * (wSum - sd)
        val b1 = 0.5 * (rtB0 - rtB1)
        if (!b0.isFinite() || !b1.isFinite() || !b2.isFinite()) return null
        return doubleArrayOf(
            flushDenormal(b0),
            flushDenormal(b1),
            flushDenormal(b2),
            flushDenormal(a1),
            flushDenormal(a2),
        )
    }

    fun buildToneShelf(
        isBass: Boolean,
        gainDb: Double,
        freqHz: Double,
        slopeQ: Double,
        fs: Double,
        filterMode: EqFilterMode,
    ): DoubleArray? {
        if (!gainDb.isFinite() || abs(gainDb) < 0.04) return null
        if (!freqHz.isFinite() || !slopeQ.isFinite() || !fs.isFinite() || fs <= 0.0) return null
        val upperFc = fs * 0.47
        if (upperFc <= 0.0) return null
        val lowerFc = min(25.0, upperFc * 0.5)
        val fc = freqHz.coerceIn(lowerFc, upperFc)
        val a = 10.0.pow(gainDb / 40.0)
        if (!a.isFinite() || a <= 0.0) return null
        val s = slopeQ.coerceIn(0.4, 1.5)
        val qEff = 1.0 / sqrt(((a + 1.0 / a) * (1.0 / s - 1.0) + 2.0).coerceAtLeast(0.05))
        if (!qEff.isFinite() || qEff <= 0.0) return null
        if (!isBass && filterMode == EqFilterMode.MATCHED_VICANEK) {
            calcMatchedHighShelf(fc, gainDb, qEff, fs)?.let { return it }
        }
        val w0 = 2.0 * PI * fc.coerceAtMost(fs * 0.44) / fs
        val cs = cos(w0)
        val sn = sin(w0)
        val alpha = (sn / 2.0) * sqrt(
            ((a + 1.0 / a) * (1.0 / s - 1.0) + 2.0).coerceAtLeast(0.01),
        )
        val t = 2.0 * sqrt(a) * alpha
        val b0: Double
        val b1: Double
        val b2: Double
        val a1: Double
        val a2: Double
        if (isBass) {
            val a0 = (a + 1.0) + (a - 1.0) * cs + t
            b0 = (a * ((a + 1.0) - (a - 1.0) * cs + t)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cs)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * cs - t)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cs)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * cs - t) / a0
        } else {
            val a0 = (a + 1.0) - (a - 1.0) * cs + t
            b0 = (a * ((a + 1.0) + (a - 1.0) * cs + t)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cs)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * cs - t)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cs)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * cs - t) / a0
        }
        if (!b0.isFinite() || !b1.isFinite() || !b2.isFinite() || !a1.isFinite() || !a2.isFinite()) {
            return null
        }
        return doubleArrayOf(
            flushDenormal(b0),
            flushDenormal(b1),
            flushDenormal(b2),
            flushDenormal(a1),
            flushDenormal(a2),
        )
    }

    private fun collectFilters(
        bands: List<ParametricEQBand>,
        filterMode: EqFilterMode,
        sampleRate: Int,
    ): Pair<List<DoubleArray>, List<DoubleArray>> {
        val bankL = ArrayList<DoubleArray>(16)
        val bankR = ArrayList<DoubleArray>(16)
        val scratch = DoubleArray(Biquad.Stride)
        for (band in bands) {
            if (!band.enabled) continue
            when (band.filterType) {
                FilterType.PK, FilterType.LSC, FilterType.HSC -> {
                    if (!band.gain.isFinite() || abs(band.gain) < 0.04) continue
                }
                else -> Unit
            }
            if (!band.frequency.isFinite() || !band.gain.isFinite() || !band.q.isFinite()) continue
            if (band.frequency <= 0.0 || band.q <= 0.0) continue
            Biquad.coefficients(
                type = band.filterType,
                frequency = band.frequency,
                gainDb = band.gain,
                quality = band.q,
                sampleRate = sampleRate,
                out = scratch,
                offset = 0,
                filterMode = filterMode,
            )
            val c = scratch.copyOf()
            when (band.channel) {
                EqChannel.STEREO -> {
                    bankL.add(c)
                    bankR.add(c)
                }
                EqChannel.LEFT -> bankL.add(c)
                EqChannel.RIGHT -> bankR.add(c)
            }
        }
        return bankL to bankR
    }

    private fun magDb(c: DoubleArray, c1: Double, s1: Double, c2: Double, s2: Double): Double {
        val nRe = c[0] + c[1] * c1 + c[2] * c2
        val nIm = -c[1] * s1 - c[2] * s2
        val dRe = 1.0 + c[3] * c1 + c[4] * c2
        val dIm = -c[3] * s1 - c[4] * s2
        val num = nRe * nRe + nIm * nIm
        val den = (dRe * dRe + dIm * dIm).coerceAtLeast(1e-18)
        return 10.0 * log10((num / den).coerceAtLeast(1e-12))
    }

    internal class TrigGrid(
        val points: Int,
        val fs: Double,
        val minF: Double,
        val maxF: Double,
        val c1: DoubleArray,
        val s1: DoubleArray,
        val c2: DoubleArray,
        val s2: DoubleArray,
    )

    @Volatile private var cachedCurveGrid: TrigGrid? = null
    @Volatile private var cachedPeakGrid: TrigGrid? = null

    internal fun getGrid(
        points: Int,
        fs: Double,
        minF: Double,
        maxF: Double,
        isPeak: Boolean,
    ): TrigGrid {
        val prev = if (isPeak) cachedPeakGrid else cachedCurveGrid
        if (prev != null && prev.points == points && prev.fs == fs && prev.minF == minF && prev.maxF == maxF) {
            return prev
        }
        val ratio = maxF / minF
        val denom = (points - 1).coerceAtLeast(1).toDouble()
        val c1 = DoubleArray(points)
        val s1 = DoubleArray(points)
        val c2 = DoubleArray(points)
        val s2 = DoubleArray(points)
        for (p in 0 until points) {
            val freq = minF * ratio.pow(p / denom)
            val w = 2.0 * PI * freq / fs
            c1[p] = cos(w)
            s1[p] = sin(w)
            c2[p] = cos(2.0 * w)
            s2[p] = sin(2.0 * w)
        }
        return TrigGrid(points, fs, minF, maxF, c1, s1, c2, s2).also {
            if (isPeak) cachedPeakGrid = it else cachedCurveGrid = it
        }
    }

    fun computeBandCurve(
        band: ParametricEQBand,
        points: Int = 72,
        filterMode: EqFilterMode = EqFilterMode.RBJ,
        sampleRate: Int = 48_000,
    ): DoubleArray {
        val sr = sampleRate.coerceAtLeast(8000)
        val fs = sr.toDouble()
        val bank = collectFilters(listOf(band), filterMode, sr).first
        val grid = getGrid(points, fs, 20.0, 20_000.0, isPeak = false)
        return DoubleArray(points) { p ->
            var db = 0.0
            val c1 = grid.c1[p]
            val s1 = grid.s1[p]
            val c2 = grid.c2[p]
            val s2 = grid.s2[p]
            for (c in bank) db += magDb(c, c1, s1, c2, s2)
            db
        }
    }

    fun computeResponseCurve(
        bands: List<ParametricEQBand>,
        preampDb: Double = 0.0,
        points: Int = 72,
        filterMode: EqFilterMode = EqFilterMode.RBJ,
        sampleRate: Int = 48_000,
    ): DoubleArray {
        val sr = sampleRate.coerceAtLeast(8000)
        val fs = sr.toDouble()
        val (bankL, bankR) = collectFilters(bands, filterMode, sr)
        val preamp = if (preampDb.isFinite()) preampDb else 0.0
        val grid = getGrid(points, fs, 20.0, 20_000.0, isPeak = false)
        return DoubleArray(points) { p ->
            val c1 = grid.c1[p]
            val s1 = grid.s1[p]
            val c2 = grid.c2[p]
            val s2 = grid.s2[p]
            var dbL = 0.0
            var dbR = 0.0
            for (c in bankL) dbL += magDb(c, c1, s1, c2, s2)
            for (c in bankR) dbR += magDb(c, c1, s1, c2, s2)
            val eqDb = if (abs(dbL) >= abs(dbR)) dbL else dbR
            preamp + eqDb
        }
    }

    fun computeAutoPreampCutDb(
        bands: List<ParametricEQBand>,
        preampDb: Double,
        outputBoostDb: Double = 0.0,
        filterMode: EqFilterMode = EqFilterMode.RBJ,
        sampleRate: Int = 48_000,
        dvcHeadroomDb: Double = 0.0,
    ): Double {
        val sr = sampleRate.coerceAtLeast(8000)
        val fs = sr.toDouble()
        val (bankL, bankR) = collectFilters(bands, filterMode, sr)
        var peak = 0.0
        if (bankL.isNotEmpty() || bankR.isNotEmpty()) {
            val maxF = min(19_500.0, fs * 0.46)
            val grid = getGrid(96, fs, 24.0, maxF, isPeak = true)
            for (p in 0 until grid.points) {
                val c1 = grid.c1[p]
                val s1 = grid.s1[p]
                val c2 = grid.c2[p]
                val s2 = grid.s2[p]
                var dbL = 0.0
                var dbR = 0.0
                for (c in bankL) dbL += magDb(c, c1, s1, c2, s2)
                for (c in bankR) dbR += magDb(c, c1, s1, c2, s2)
                val db = max(dbL, dbR)
                if (db > peak) peak = db
            }
        }
        val preamp = if (preampDb.isFinite()) preampDb else 0.0
        val boost = if (outputBoostDb.isFinite()) outputBoostDb.coerceAtLeast(0.0) else 0.0
        val headroom = if (dvcHeadroomDb.isFinite()) dvcHeadroomDb.coerceAtLeast(0.0) else 0.0
        val over = preamp + peak + boost - headroom
        return if (over.isFinite() && over > 0.0) over else 0.0
    }
}
