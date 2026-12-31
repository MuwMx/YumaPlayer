/*
 * Ported/adapted from Resona for YumaPlayer | Modified by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp

@UnstableApi
class ToneStereoAudioProcessor(
    private val config: AudioFxConfigProvider,
    @Suppress("UNUSED_PARAMETER") externalDspActive: () -> Boolean = { false },
) : AudioProcessor {

    @Volatile
    var dcBlockerEnabled: Boolean = false

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 2

    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    private var work = DoubleArray(0)
    private var dcX = DoubleArray(0)
    private var dcY = DoubleArray(0)
    private var toneState = DoubleArray(0)
    private var fadeToneState = DoubleArray(0)
    private var toneFading = false
    private var toneFadePos = 0
    private var toneFadeLength = 0
    private var fadeBassCoef: DoubleArray? = null
    private var fadeTrebleCoef: DoubleArray? = null
    private var dcCoef = 0.0
    private var paramSmooth = 0.0
    private var swAlpha = 0.0
    private var swSideLp = 0.0
    private var curWidth = 1.0
    private var curBalL = 1.0
    private var curBalR = 1.0

    private var bassCoef: DoubleArray? = null
    private var trebleCoef: DoubleArray? = null
    private var builtToneEnabled = false
    private var builtBassDb = 0.0
    private var builtBassHz = 0.0
    private var builtTrebleDb = 0.0
    private var builtTrebleHz = 0.0
    private var builtFilterMode = EqFilterMode.RBJ
    private var builtCrossoverHz = -1.0

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if ((inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
                inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.channelCount !in 1..8 ||
            inputAudioFormat.sampleRate <= 0
        ) {
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }
        pendingFormat = inputAudioFormat
        return inputAudioFormat
    }

    override fun isActive(): Boolean = pendingFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        if (channels == 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val tone = config.tone
        val widthParams = config.stereoWidth
        val filterMode = config.eqFilterMode
        syncTone(tone, filterMode)
        syncWidthAlpha(widthParams.crossoverHz)

        val balanceRaw = config.balance
        val balance = if (balanceRaw.isFinite()) balanceRaw.coerceIn(-1f, 1f).toDouble() else 0.0
        val balLTarget = if (balance > 0.0) 1.0 - balance else 1.0
        val balRTarget = if (balance < 0.0) 1.0 + balance else 1.0
        val widthRaw = widthParams.width
        val widthTarget = if (widthParams.enabled) {
            if (widthRaw.isFinite()) widthRaw.coerceIn(0f, 1.5f).toDouble() else 1.0
        } else {
            1.0
        }

        val toneActive = tone.enabled || bassCoef != null || trebleCoef != null || toneFading
        val widthApplies = channels == 2
        val balanceApplies = channels >= 2
        val widthActive = widthApplies && (abs(widthTarget - 1.0) > 0.0005 || abs(curWidth - 1.0) > 0.0005)
        val balanceActive = balanceApplies &&
            (abs(balLTarget - 1.0) > 0.0005 || abs(balRTarget - 1.0) > 0.0005 ||
                abs(curBalL - 1.0) > 0.0005 || abs(curBalR - 1.0) > 0.0005)
        val needProcess = toneActive || widthActive || balanceActive || dcBlockerEnabled

        if (!needProcess) {
            val out = replaceOutputBuffer(bytes)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val useDcBlocker = dcBlockerEnabled || toneActive || widthActive || balanceActive
        val frames = bytes / (bytesPerSample * channels)
        val count = frames * channels
        ensureWork(count)
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        if (encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until count) work[i] = input.getFloat().toDouble()
        } else {
            val scale = 1.0 / 32768.0
            for (i in 0 until count) work[i] = input.getShort() * scale
        }
        processFrames(frames, useDcBlocker, widthTarget, balLTarget, balRTarget)
        writeSamples(replaceOutputBuffer(bytes), count)
        outputBuffer.flip()
    }

    private fun processFrames(
        frames: Int,
        useDcBlocker: Boolean,
        widthTarget: Double,
        balLTarget: Double,
        balRTarget: Double,
    ) {
        val bass = bassCoef
        val treble = trebleCoef
        val fading = toneFading
        val oldBass = if (fading) fadeBassCoef else null
        val oldTreble = if (fading) fadeTrebleCoef else null
        val fadeInv = if (fading) 1.0 / toneFadeLength.toDouble() else 0.0
        val fadeBase = toneFadePos
        val stereo = channels == 2
        val segment = channels
        for (f in 0 until frames) {
            if (stereo) curWidth += paramSmooth * (widthTarget - curWidth)
            if (channels >= 2) {
                curBalL += paramSmooth * (balLTarget - curBalL)
                curBalR += paramSmooth * (balRTarget - curBalR)
            }
            val fadeT = if (fading) ((fadeBase + f) * fadeInv).coerceIn(0.0, 1.0) else 0.0
            val oldGain = 1.0 - fadeT
            val base = f * segment
            for (c in 0 until channels) {
                var x = work[base + c]
                if (useDcBlocker) {
                    val y = x - dcX[c] + dcCoef * dcY[c]
                    dcX[c] = x
                    val flushed = EqMath.flushDenormal(y)
                    dcY[c] = flushed
                    x = flushed
                }
                if (fading) {
                    var oldX = x
                    if (oldBass != null) oldX = applyShelf(oldBass, 0, c, oldX, fadeToneState)
                    if (oldTreble != null) oldX = applyShelf(oldTreble, 1, c, oldX, fadeToneState)
                    var newX = x
                    if (bass != null) newX = applyShelf(bass, 0, c, newX, toneState)
                    if (treble != null) newX = applyShelf(treble, 1, c, newX, toneState)
                    x = oldX * oldGain + newX * fadeT
                } else {
                    if (bass != null) x = applyShelf(bass, 0, c, x, toneState)
                    if (treble != null) x = applyShelf(treble, 1, c, x, toneState)
                }
                work[base + c] = EqMath.flushDenormal(x)
            }
            if (stereo && abs(curWidth - 1.0) > 0.003) {
                val l = work[base]
                val r = work[base + 1]
                val mid = 0.5 * (l + r)
                val side = 0.5 * (l - r)
                swSideLp = EqMath.flushDenormal(swSideLp + swAlpha * (side - swSideLp))
                val sideOut = if (curWidth > 1.0) {
                    swSideLp + (side - swSideLp) * curWidth
                } else {
                    side * curWidth
                }
                work[base] = mid + sideOut
                work[base + 1] = mid - sideOut
            }
            if (channels >= 2) {
                val l = work[base] * curBalL
                val r = work[base + 1] * curBalR
                work[base] = EqMath.flushDenormal(l)
                work[base + 1] = EqMath.flushDenormal(r)
            }
        }
        if (fading) {
            toneFadePos = fadeBase + frames
            if (toneFadePos >= toneFadeLength) {
                toneFading = false
                toneFadePos = 0
                toneFadeLength = 0
                fadeBassCoef = null
                fadeTrebleCoef = null
            }
        }
    }

    private fun applyShelf(coef: DoubleArray, filterIndex: Int, channel: Int, x: Double, state: DoubleArray): Double {
        val s = (filterIndex * channels + channel) * 4
        val x1 = state[s]
        val x2 = state[s + 1]
        val y1 = state[s + 2]
        val y2 = state[s + 3]
        val y = EqMath.flushDenormal(
            coef[0] * x + coef[1] * x1 + coef[2] * x2 - coef[3] * y1 - coef[4] * y2,
        )
        state[s] = x
        state[s + 1] = x1
        state[s + 2] = y
        state[s + 3] = y1
        return y
    }

    private fun syncTone(tone: ToneParams, filterMode: EqFilterMode, snap: Boolean = false) {
        val bassDb = if (tone.bassDb.isFinite()) tone.bassDb.toDouble() else 0.0
        val bassHz = if (tone.bassHz.isFinite() && tone.bassHz > 0f) tone.bassHz.toDouble() else 90.0
        val trebleDb = if (tone.trebleDb.isFinite()) tone.trebleDb.toDouble() else 0.0
        val trebleHz = if (tone.trebleHz.isFinite() && tone.trebleHz > 0f) tone.trebleHz.toDouble() else 8000.0
        if (tone.enabled == builtToneEnabled &&
            bassDb == builtBassDb &&
            bassHz == builtBassHz &&
            trebleDb == builtTrebleDb &&
            trebleHz == builtTrebleHz &&
            filterMode == builtFilterMode
        ) {
            return
        }
        builtToneEnabled = tone.enabled
        builtBassDb = bassDb
        builtBassHz = bassHz
        builtTrebleDb = trebleDb
        builtTrebleHz = trebleHz
        builtFilterMode = filterMode
        val oldBass = bassCoef
        val oldTreble = trebleCoef
        val newBass: DoubleArray?
        val newTreble: DoubleArray?
        if (sampleRate <= 0 || !tone.enabled) {
            newBass = null
            newTreble = null
        } else {
            val fs = sampleRate.toDouble()
            newBass = EqMath.buildToneShelf(true, bassDb, bassHz, ToneShelfQ, fs, filterMode)
            newTreble = EqMath.buildToneShelf(false, trebleDb, trebleHz, ToneShelfQ, fs, filterMode)
        }
        val changed = !sameCoefs(oldBass, newBass) || !sameCoefs(oldTreble, newTreble)
        if (snap) {
            toneFading = false
            toneFadePos = 0
            toneFadeLength = 0
            fadeBassCoef = null
            fadeTrebleCoef = null
        } else if (changed && sampleRate > 0 &&
            (oldBass != null || oldTreble != null || newBass != null || newTreble != null)
        ) {
            if (fadeToneState.size < toneState.size) fadeToneState = DoubleArray(toneState.size)
            toneState.copyInto(fadeToneState)
            fadeBassCoef = oldBass
            fadeTrebleCoef = oldTreble
            toneFading = true
            toneFadePos = 0
            toneFadeLength = (sampleRate * FadeSeconds).toInt().coerceAtLeast(1)
        }
        bassCoef = newBass
        trebleCoef = newTreble
        if (!tone.enabled) toneState.fill(0.0)
        if (newBass == null) zeroFilterState(0)
        if (newTreble == null) zeroFilterState(1)
    }

    private fun sameCoefs(a: DoubleArray?, b: DoubleArray?): Boolean =
        if (a == null || b == null) a === b else a.contentEquals(b)

    private fun zeroFilterState(filterIndex: Int) {
        for (c in 0 until channels) {
            val s = (filterIndex * channels + c) * 4
            if (s + 3 < toneState.size) {
                toneState[s] = 0.0
                toneState[s + 1] = 0.0
                toneState[s + 2] = 0.0
                toneState[s + 3] = 0.0
            }
        }
    }

    private fun syncWidthAlpha(crossoverHz: Float) {
        val hz = if (crossoverHz.isFinite() && crossoverHz > 0f) crossoverHz.toDouble() else DefaultCrossoverHz
        if (hz == builtCrossoverHz && sampleRate > 0) return
        builtCrossoverHz = hz
        if (sampleRate <= 0) {
            swAlpha = 0.0
            return
        }
        val fs = sampleRate.toDouble()
        val fc = hz.coerceIn(minOf(20.0, fs * 0.45), fs * 0.45)
        swAlpha = 1.0 - exp(-2.0 * PI * fc / fs)
        swSideLp = 0.0
    }

    private fun writeSamples(out: ByteBuffer, count: Int) {
        if (encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until count) out.putFloat(work[i].toFloat())
        } else {
            for (i in 0 until count) out.putShort(CustomEqualizerAudioProcessor.softClipToPcm(work[i]))
        }
    }

    private fun ensureWork(count: Int) {
        if (work.size < count) work = DoubleArray(count)
    }

    private fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (buffer.capacity() < size) {
            buffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        } else {
            buffer.clear()
        }
        outputBuffer = buffer
        return buffer
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === EMPTY_BUFFER

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        val format = pendingFormat
        if (format != AudioProcessor.AudioFormat.NOT_SET) {
            val formatChanged = format.sampleRate != sampleRate ||
                format.channelCount != channels ||
                format.encoding != encoding
            sampleRate = format.sampleRate
            channels = format.channelCount
            encoding = format.encoding
            bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
            if (formatChanged || dcX.size != channels) {
                dcX = DoubleArray(channels)
                dcY = DoubleArray(channels)
                toneState = DoubleArray(2 * channels * 4)
                fadeToneState = DoubleArray(2 * channels * 4)
                work = DoubleArray(0)
                builtToneEnabled = !config.tone.enabled
                builtCrossoverHz = -1.0
            }
            val fs = sampleRate.toDouble()
            dcCoef = exp(-2.0 * PI * 5.0 / fs)
            paramSmooth = 1.0 - exp(-1.0 / (0.012 * fs))
        }
        dcX.fill(0.0)
        dcY.fill(0.0)
        toneState.fill(0.0)
        fadeToneState.fill(0.0)
        toneFading = false
        toneFadePos = 0
        toneFadeLength = 0
        fadeBassCoef = null
        fadeTrebleCoef = null
        swSideLp = 0.0
        val tone = config.tone
        syncTone(tone, config.eqFilterMode, snap = true)
        syncWidthAlpha(config.stereoWidth.crossoverHz)
        val balanceRaw = config.balance
        val balance = if (balanceRaw.isFinite()) balanceRaw.coerceIn(-1f, 1f).toDouble() else 0.0
        curBalL = if (balance > 0.0) 1.0 - balance else 1.0
        curBalR = if (balance < 0.0) 1.0 + balance else 1.0
        val widthRaw = config.stereoWidth.width
        curWidth = if (config.stereoWidth.enabled && widthRaw.isFinite()) {
            widthRaw.coerceIn(0f, 1.5f).toDouble()
        } else {
            1.0
        }
    }

    override fun reset() {
        flush()
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        encoding = C.ENCODING_INVALID
        bytesPerSample = 2
        work = DoubleArray(0)
        dcX = DoubleArray(0)
        dcY = DoubleArray(0)
        toneState = DoubleArray(0)
        fadeToneState = DoubleArray(0)
        toneFading = false
        toneFadePos = 0
        toneFadeLength = 0
        fadeBassCoef = null
        fadeTrebleCoef = null
        bassCoef = null
        trebleCoef = null
        builtToneEnabled = false
        builtCrossoverHz = -1.0
    }

    companion object {
        private const val ToneShelfQ = 0.707
        private const val DefaultCrossoverHz = 150.0
        private const val FadeSeconds = 0.01
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
    }
}
