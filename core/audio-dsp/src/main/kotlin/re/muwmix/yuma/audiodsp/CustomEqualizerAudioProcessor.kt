/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

@UnstableApi
class CustomEqualizerAudioProcessor(
    private val useLegacyLimiter: Boolean = true,
) : AudioProcessor {

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 2

    @Volatile private var design: ParametricEQ? = null
    @Volatile private var designVersion = 0
    private var builtVersion = -1

    @Volatile
    var lastAutoPreampCutDb: Double = 0.0
        private set

    private var bank: FilterBank? = null
    private var fadingFrom: FilterBank? = null
    private var fading = false
    private var fadePos = 0
    private var fadeLength = 0
    private var snapNextDesign = true

    private var work = DoubleArray(0)
    private var fadeWork = DoubleArray(0)
    private var pcm = ShortArray(0)
    private val limiter = PeakLimiter()

    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false
    private var tailPending = false
    private val tapId = System.identityHashCode(this)

    fun applyProfile(parametricEQ: ParametricEQ) {
        design = parametricEQ
        designVersion++
        if (sampleRate > 0 && channels > 0) {
            Timber.tag("CustomEqualizer").d(
                "applyProfile: version=%d enabled=true bands=%d preamp=%.2f sampleRate=%d channels=%d",
                designVersion,
                parametricEQ.bands.size,
                parametricEQ.preamp,
                sampleRate,
                channels,
            )
        }
    }

    fun disable() {
        design = null
        designVersion++
    }

    fun isEnabled(): Boolean = design != null

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            Timber.tag("CustomEqualizer").d(
                "bypass: unsupported encoding=%d (sampleRate=%d, channels=%d)",
                inputAudioFormat.encoding,
                inputAudioFormat.sampleRate,
                inputAudioFormat.channelCount,
            )
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount !in 1..8) {
            Timber.tag("CustomEqualizer").d(
                "bypass: unsupported channels=%d (sampleRate=%d, encoding=%d)",
                inputAudioFormat.channelCount,
                inputAudioFormat.sampleRate,
                inputAudioFormat.encoding,
            )
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }
        Timber.tag("CustomEqualizer").d(
            "configured: sampleRate=%d, channels=%d, encoding=%d",
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            inputAudioFormat.encoding,
        )
        pendingFormat = inputAudioFormat
        return inputAudioFormat
    }

    override fun isActive(): Boolean = pendingFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) {
            if (tailPending) drainTail()
            return
        }
        if (channels == 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        syncDesign()
        if (bank == null && !fading && (!useLegacyLimiter || limiter.isResting) && !AudioTap.wanted) {
            val out = replaceOutputBuffer(bytes)
            if (useLegacyLimiter) {
                limiter.delayPcm(inputBuffer, out)
            } else {
                out.put(inputBuffer)
            }
            out.flip()
            return
        }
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
        render(frames, replaceOutputBuffer(bytes))
    }

    private fun render(frames: Int, out: ByteBuffer) {
        syncDesign()
        val count = frames * channels
        if (fading) {
            System.arraycopy(work, 0, fadeWork, 0, count)
            fadingFrom?.process(fadeWork, frames)
        }
        bank?.process(work, frames)
        if (fading) mixFade(frames)
        if (useLegacyLimiter) limiter.process(work, frames)

        if (AudioTap.wanted) AudioTap.write(tapId, work, frames, channels, sampleRate)

        writeSamples(out, count)
        out.flip()
    }

    private fun drainTail() {
        val frames = if (useLegacyLimiter) limiter.latencyFrames else 0
        if (frames <= 0) {
            tailPending = false
            return
        }
        val bytes = frames * channels * bytesPerSample
        val out = replaceOutputBuffer(bytes)
        val count = frames * channels
        ensureWork(count)
        work.fill(0.0)
        limiter.process(work, frames)
        writeSamples(out, count)
        out.flip()
        tailPending = false
    }

    private fun writeSamples(out: ByteBuffer, count: Int) {
        if (encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until count) out.putFloat(work[i].toFloat())
        } else {
            if (useLegacyLimiter) {
                for (i in 0 until count) pcm[i] = toPcm(work[i])
            } else {
                for (i in 0 until count) pcm[i] = softClipToPcm(work[i])
            }
            for (i in 0 until count) out.putShort(pcm[i])
        }
    }

    private fun mixFade(frames: Int) {
        val inv = 1.0 / fadeLength
        var i = 0
        for (f in 0 until frames) {
            val t = ((fadePos + f) * inv).coerceIn(0.0, 1.0)
            val fromGain = 1.0 - t
            val toGain = t
            for (c in 0 until channels) {
                work[i] = fadeWork[i] * fromGain + work[i] * toGain
                i++
            }
        }
        fadePos += frames
        if (fadePos >= fadeLength) {
            fading = false
            fadingFrom = null
        }
    }

    private fun syncDesign() {
        if (builtVersion == designVersion) return
        builtVersion = designVersion
        Timber.tag("CustomEqualizer").d(
            "syncDesign: version=%d enabled=%s bands=%d preamp=%.2f sampleRate=%d channels=%d",
            designVersion,
            design != null,
            design?.bands?.size ?: 0,
            design?.preamp ?: 0.0,
            sampleRate,
            channels,
        )
        val next = design?.let { FilterBank.build(it, sampleRate, channels) }
        lastAutoPreampCutDb = design?.let { FilterBank.computeAutoPreampCutDb(it, sampleRate) } ?: 0.0
        if (snapNextDesign || sampleRate <= 0) {
            bank = next
            fading = false
            fadingFrom = null
            snapNextDesign = false
            return
        }
        next?.adoptState(bank)
        fadingFrom = bank
        bank = next
        fading = fadingFrom != null || bank != null
        fadePos = 0
        fadeLength = (sampleRate * FadeSeconds).toInt().coerceAtLeast(1)
    }

    private fun ensureWork(count: Int) {
        if (work.size < count) {
            work = DoubleArray(count)
            fadeWork = DoubleArray(count)
            pcm = ShortArray(count)
        }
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
        if (inputEnded) return
        inputEnded = true
        tailPending = useLegacyLimiter && limiter.latencyFrames > 0
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return out
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === EMPTY_BUFFER && !tailPending

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        tailPending = false
        val format = pendingFormat
        if (format != AudioProcessor.AudioFormat.NOT_SET &&
            (format.sampleRate != sampleRate || format.channelCount != channels || format.encoding != encoding)
        ) {
            sampleRate = format.sampleRate
            channels = format.channelCount
            encoding = format.encoding
            bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
            bank = null
            builtVersion = -1
            if (useLegacyLimiter) limiter.configure(sampleRate, channels, bytesPerSample)
        }
        bank?.reset()
        if (useLegacyLimiter) limiter.reset()
        fading = false
        fadingFrom = null
        if (bank == null) snapNextDesign = true
    }

    override fun reset() {
        flush()
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        encoding = C.ENCODING_INVALID
        bytesPerSample = 2
        bank = null
        builtVersion = -1
        snapNextDesign = true
    }

    private class FilterBank(
        private val count: Int,
        private val channels: Int,
        private val coefficients: DoubleArray,
        private val bandChannels: Array<EqChannel>,
        private val preampGain: Double,
        private val outputGain: Double,
    ) {
        private val state = DoubleArray(count * channels * 4)

        fun process(buffer: DoubleArray, frames: Int) {
            val total = frames * channels
            if (preampGain != 1.0) {
                for (i in 0 until total) buffer[i] *= preampGain
            }
            for (k in 0 until count) {
                val o = k * Biquad.Stride
                val b0 = coefficients[o]
                val b1 = coefficients[o + 1]
                val b2 = coefficients[o + 2]
                val a1 = coefficients[o + 3]
                val a2 = coefficients[o + 4]
                val chStart: Int
                val chEnd: Int
                when (bandChannels[k]) {
                    EqChannel.STEREO -> {
                        chStart = 0
                        chEnd = channels
                    }
                    EqChannel.LEFT -> {
                        chStart = 0
                        chEnd = 1
                    }
                    EqChannel.RIGHT -> {
                        if (channels >= 2) {
                            chStart = 1
                            chEnd = 2
                        } else {
                            chStart = 0
                            chEnd = 1
                        }
                    }
                }
                for (c in chStart until chEnd) {
                    val s = (k * channels + c) * 4
                    var x1 = state[s]
                    var x2 = state[s + 1]
                    var y1 = state[s + 2]
                    var y2 = state[s + 3]
                    var i = c
                    for (f in 0 until frames) {
                        val x = buffer[i]
                        val y = EqMath.flushDenormal(b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2)
                        x2 = x1
                        x1 = x
                        y2 = y1
                        y1 = y
                        buffer[i] = y
                        i += channels
                    }
                    state[s] = x1
                    state[s + 1] = x2
                    state[s + 2] = EqMath.flushDenormal(y1)
                    state[s + 3] = EqMath.flushDenormal(y2)
                }
            }
            if (outputGain != 1.0) {
                for (i in 0 until total) buffer[i] *= outputGain
            }
        }

        fun adoptState(previous: FilterBank?) {
            if (previous == null || previous.channels != channels) return
            val shared = minOf(count, previous.count) * channels * 4
            System.arraycopy(previous.state, 0, state, 0, shared)
        }

        fun reset() = state.fill(0.0)

        companion object {
            fun computeAutoPreampCutDb(eq: ParametricEQ, sampleRate: Int): Double {
                if (!eq.autoPreamp || sampleRate <= 0) return 0.0
                val bands = eq.bands.filter { Biquad.isAudible(it) && it.frequency < sampleRate / 2.0 }
                return EqMath.computeAutoPreampCutDb(
                    bands = bands,
                    preampDb = eq.preamp,
                    outputBoostDb = 0.0,
                    filterMode = eq.filterMode,
                    sampleRate = sampleRate,
                )
            }

            fun build(eq: ParametricEQ, sampleRate: Int, channels: Int): FilterBank? {
                if (sampleRate <= 0 || channels <= 0) return null
                val bands = eq.bands.filter { Biquad.isAudible(it) && it.frequency < sampleRate / 2.0 }
                val autoPreampCutDb = computeAutoPreampCutDb(eq, sampleRate)
                val effectivePreampDb = eq.preamp - autoPreampCutDb
                val preampGain = 10.0.pow((if (effectivePreampDb.isFinite()) effectivePreampDb else 0.0) / 20.0)
                val outputGain = 10.0.pow((if (eq.outputGain.isFinite()) eq.outputGain else 0.0) / 20.0)
                if (bands.isEmpty() && preampGain == 1.0 && outputGain == 1.0) return null
                val coefficients = DoubleArray(bands.size * Biquad.Stride)
                val bandChannels = Array(bands.size) { bands[it].channel }
                bands.forEachIndexed { index, band ->
                    Biquad.coefficients(
                        band = band,
                        sampleRate = sampleRate,
                        out = coefficients,
                        offset = index * Biquad.Stride,
                        filterMode = eq.filterMode,
                    )
                }
                return FilterBank(
                    bands.size,
                    channels,
                    coefficients,
                    bandChannels,
                    preampGain,
                    outputGain,
                )
            }
        }
    }

    companion object {
        private const val FadeSeconds = 0.01
        private const val SoftKnee = 0.95
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())

        internal fun softClipToPcm(sample: Double): Short {
            val a = abs(sample)
            val shaped = if (a <= SoftKnee) sample else {
                val sign = if (sample < 0.0) -1.0 else 1.0
                (SoftKnee + (1.0 - SoftKnee) * tanh((a - SoftKnee) / (1.0 - SoftKnee))) * sign
            }
            return toPcm(shaped)
        }
    }
}

internal fun toPcm(sample: Double): Short =
    Math.round(sample * 32768.0).coerceIn(-32768L, 32767L).toShort()

internal fun toPcm(sample: Float): Short =
    Math.round(sample * 32768f).coerceIn(-32768, 32767).toShort()

