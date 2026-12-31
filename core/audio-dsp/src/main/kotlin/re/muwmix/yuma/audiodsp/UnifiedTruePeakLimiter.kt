/*
 * Ported/adapted from Resona for YumaPlayer | Modified by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

class UnifiedTruePeakLimiter {

    var latencyFrames: Int = 0
        private set

    val isProcessing: Boolean
        get() = priming || wet > 0.0

    @Volatile
    var gainReductionDb: Float = 0f

    private var sampleRate = 0.0
    private var channels = 0
    private var limM = 0
    private var winLen = 0
    private var delayLen = 0
    private var invM = 1.0
    private var mqMask = 0

    private var delay = DoubleArray(0)
    private var box1 = DoubleArray(0)
    private var box2 = DoubleArray(0)
    private var box1Sum = 0.0
    private var box2Sum = 0.0
    private var boxPos = 0
    private var delayPos = 0
    private var counter = 0L

    private var mqIdx = LongArray(0)
    private var mqVal = DoubleArray(0)
    private var mqHead = 0
    private var mqTail = 0

    private var tp1 = DoubleArray(0)
    private var tp2 = DoubleArray(0)
    private var tp3 = DoubleArray(0)

    private var env = 1.0
    private var sustainGr = 0.0
    private var relFast = 0.0
    private var relSlow = 0.0
    private var susAlpha = 0.0
    private var wetStep = 0.0
    private var wet = 1.0
    private var priming = false
    private var loadedReleaseMs = DEFAULT_RELEASE_MS

    private var frameIn = DoubleArray(0)
    private var delayed = DoubleArray(0)

    fun configure(
        sampleRate: Int,
        channels: Int,
        releaseMs: Double = DEFAULT_RELEASE_MS,
        enabled: Boolean = true,
    ) {
        val fs = max(8_000, sampleRate).toDouble()
        this.sampleRate = fs
        this.channels = channels.coerceIn(1, MAX_CHANNELS)
        limM = (0.00125 * fs).roundToInt().coerceIn(16, MAX_M)
        invM = 1.0 / limM.toDouble()
        winLen = 2 * limM
        delayLen = 2 * limM - 2
        latencyFrames = delayLen + 2

        var cap = 64
        while (cap <= winLen + 16 && cap < MAX_MQ_CAP) cap = cap shl 1
        mqMask = cap - 1
        mqIdx = LongArray(cap)
        mqVal = DoubleArray(cap) { 1.0 }

        delay = DoubleArray(this.channels * delayLen)
        box1 = DoubleArray(limM) { 1.0 }
        box2 = DoubleArray(limM) { 1.0 }
        tp1 = DoubleArray(this.channels)
        tp2 = DoubleArray(this.channels)
        tp3 = DoubleArray(this.channels)
        frameIn = DoubleArray(this.channels)
        delayed = DoubleArray(this.channels)

        relFast = 1.0 - exp(-1.0 / (0.028 * fs))
        susAlpha = 1.0 - exp(-1.0 / (0.065 * fs))
        wetStep = 1.0 / max(48.0, 0.005 * fs)
        setReleaseMsInternal(sanitizeRelease(releaseMs))
        reset(enabled)
    }

    fun reset(enabled: Boolean = true) {
        if (channels <= 0 || limM <= 0) {
            wet = if (enabled) 1.0 else 0.0
            priming = false
            gainReductionDb = 0f
            return
        }
        resetLimiterState()
        wet = if (enabled) 1.0 else 0.0
        priming = false
        gainReductionDb = 0f
    }

    fun process(
        buffer: FloatArray,
        frames: Int,
        ceilingLinear: Double = DEFAULT_CEILING,
        releaseMs: Double = DEFAULT_RELEASE_MS,
        enabled: Boolean = true,
    ) {
        if (channels <= 0 || limM <= 0 || frames <= 0) return
        val ceiling = if (ceilingLinear.isFinite()) ceilingLinear.coerceIn(0.5, 0.995) else DEFAULT_CEILING
        val rel = sanitizeRelease(releaseMs)
        if (rel != loadedReleaseMs) setReleaseMsInternal(rel)
        val wantLim = enabled
        var minLimGain = 1.0
        var frame = 0
        while (frame < frames) {
            val base = frame * channels
            if (wantLim) {
                if (wet == 0.0 && !priming) {
                    resetLimiterState()
                    priming = true
                }
            } else {
                priming = false
                if (wet > 0.0) {
                    wet -= wetStep
                    if (wet < 0.0) wet = 0.0
                }
            }
            if (priming || wet > 0.0) {
                for (c in 0 until channels) frameIn[c] = buffer[base + c].toDouble()
                val g = processLimiterFrame(ceiling)
                if (priming) {
                    if (counter >= delayLen + 2L) {
                        priming = false
                        wet += wetStep
                        if (wet > 1.0) wet = 1.0
                    }
                } else if (wantLim && wet < 1.0) {
                    wet += wetStep
                    if (wet > 1.0) wet = 1.0
                }
                if (wet > 0.0) {
                    if (g < minLimGain) minLimGain = g
                    if (wet >= 0.9999) {
                        for (c in 0 until channels) {
                            buffer[base + c] = (delayed[c] * g).toFloat()
                        }
                    } else {
                        val w = wet
                        for (c in 0 until channels) {
                            val dry = buffer[base + c].toDouble()
                            val limited = delayed[c] * g
                            buffer[base + c] = (dry + (limited - dry) * w).toFloat()
                        }
                    }
                }
            }
            frame++
        }
        gainReductionDb = if (wantLim && wet > 0.0 && minLimGain < 0.999) {
            (-20.0 * log10(max(0.05, minLimGain))).toFloat().coerceAtLeast(0f)
        } else {
            0f
        }
    }

    private fun processLimiterFrame(ceil: Double): Double {
        var pk = 0.0
        for (c in 0 until channels) {
            val x0 = frameIn[c]
            val p1 = tp1[c]
            val p2 = tp2[c]
            val p3 = tp3[c]
            val s25 = -0.0703125 * p3 + 0.8671875 * p2 + 0.2265625 * p1 - 0.0234375 * x0
            val s50 = -0.0625 * p3 + 0.5625 * p2 + 0.5625 * p1 - 0.0625 * x0
            val s75 = -0.0234375 * p3 + 0.2265625 * p2 + 0.8671875 * p1 - 0.0703125 * x0
            val chPeak = max(max(abs(p2), abs(p1)), max(abs(s50), max(abs(s25), abs(s75))))
            if (chPeak > pk) pk = chPeak
            val offset = c * delayLen + delayPos
            delayed[c] = delay[offset]
            delay[offset] = p2
            tp3[c] = p2
            tp2[c] = p1
            tp1[c] = x0
        }
        delayPos++
        if (delayPos >= delayLen) delayPos = 0

        val peak = if (pk.isFinite()) pk else 1e6
        val gReq = if (peak > ceil) max(0.01, ceil / peak) else 1.0
        val idx = counter
        counter++
        while (mqHead != mqTail && mqIdx[mqHead] + winLen.toLong() <= idx) {
            mqHead = (mqHead + 1) and mqMask
        }
        while (mqHead != mqTail && mqVal[(mqTail - 1) and mqMask] >= gReq) {
            mqTail = (mqTail - 1) and mqMask
        }
        mqIdx[mqTail] = idx
        mqVal[mqTail] = gReq
        mqTail = (mqTail + 1) and mqMask
        val gMin = mqVal[mqHead]

        sustainGr += susAlpha * ((1.0 - gMin) - sustainGr)
        if (gMin < env) {
            env = gMin
        } else {
            val tRel = (sustainGr / 0.18).coerceIn(0.0, 1.0)
            env += (relFast + tRel * (relSlow - relFast)) * (gMin - env)
        }
        env = env.coerceIn(0.01, 1.0)

        box1Sum += env - box1[boxPos]
        box1[boxPos] = env
        val b1 = (box1Sum * invM).coerceIn(0.01, 1.0)

        box2Sum += b1 - box2[boxPos]
        box2[boxPos] = b1
        val gFinal = (box2Sum * invM).coerceIn(0.01, 1.0)

        boxPos++
        if (boxPos >= limM) boxPos = 0
        if ((idx and 4095L) == 4095L) {
            var s1 = 0.0
            var s2 = 0.0
            for (i in 0 until limM) {
                s1 += box1[i]
                s2 += box2[i]
            }
            box1Sum = s1
            box2Sum = s2
        }
        return gFinal
    }

    private fun resetLimiterState() {
        delay.fill(0.0)
        box1.fill(1.0)
        box2.fill(1.0)
        box1Sum = limM.toDouble()
        box2Sum = limM.toDouble()
        boxPos = 0
        delayPos = 0
        counter = 0L
        mqHead = 0
        mqTail = 0
        env = 1.0
        sustainGr = 0.0
        tp1.fill(0.0)
        tp2.fill(0.0)
        tp3.fill(0.0)
        priming = false
    }

    private fun sanitizeRelease(value: Double): Double =
        if (value.isFinite() && value > 0.0) value.coerceIn(5.0, 2000.0) else DEFAULT_RELEASE_MS

    private fun setReleaseMsInternal(ms: Double) {
        loadedReleaseMs = ms
        relSlow = 1.0 - exp(-1.0 / ((ms / 1000.0) * sampleRate))
    }

    companion object {
        const val DEFAULT_CEILING_DB = -0.2f
        const val DEFAULT_RELEASE_MS = 115.0
        private const val MAX_CHANNELS = 8
        private const val MAX_M = 256
        private const val MAX_MQ_CAP = 1024
        private const val DEFAULT_CEILING = 0.9772372209558108

        fun ceilingFromDb(ceilingDb: Float): Double {
            val db = if (ceilingDb.isFinite()) ceilingDb.toDouble() else DEFAULT_CEILING_DB.toDouble()
            return 10.0.pow(db / 20.0).coerceIn(0.5, 0.995)
        }
    }
}
