/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
class MasterLimiterAudioProcessor(
    private val config: AudioFxConfigProvider,
) : AudioProcessor {

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 2
    private var bytesPerFrame = 0

    private var work = FloatArray(0)
    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false
    private var tailPending = false
    private val limiter = UnifiedTruePeakLimiter()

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
        if (bytes == 0) {
            if (tailPending) drainTail()
            return
        }
        if (channels == 0 || bytesPerFrame <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val frames = bytes / bytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val count = frames * channels
        ensureWork(count)
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        if (encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until count) work[i] = input.getFloat()
        } else {
            for (i in 0 until count) work[i] = input.getShort() / 32768f
        }
        val params = config.limiter
        limiter.process(
            buffer = work,
            frames = frames,
            ceilingLinear = UnifiedTruePeakLimiter.ceilingFromDb(params.ceilingDb),
            releaseMs = params.releaseMs.toDouble(),
            enabled = params.enabled,
        )
        config.limiterReductionDb = limiter.gainReductionDb
        val out = replaceOutputBuffer(frames * bytesPerFrame)
        writeSamples(out, count)
        out.flip()
    }

    private fun drainTail() {
        if (channels == 0 || bytesPerFrame <= 0) {
            tailPending = false
            return
        }
        val frames = limiter.latencyFrames
        if (frames <= 0) {
            tailPending = false
            return
        }
        val count = frames * channels
        ensureWork(count)
        work.fill(0f, 0, count)
        val params = config.limiter
        limiter.process(
            buffer = work,
            frames = frames,
            ceilingLinear = UnifiedTruePeakLimiter.ceilingFromDb(params.ceilingDb),
            releaseMs = params.releaseMs.toDouble(),
            enabled = params.enabled,
        )
        config.limiterReductionDb = limiter.gainReductionDb
        val out = replaceOutputBuffer(frames * bytesPerFrame)
        writeSamples(out, count)
        out.flip()
        tailPending = false
    }

    private fun writeSamples(out: ByteBuffer, count: Int) {
        if (encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until count) out.putFloat(work[i])
        } else {
            for (i in 0 until count) out.putShort(toPcm(work[i]))
        }
    }

    private fun ensureWork(count: Int) {
        if (work.size < count) work = FloatArray(count)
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
        tailPending = limiter.latencyFrames > 0 && (config.limiter.enabled || limiter.isProcessing)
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
        if (format != AudioProcessor.AudioFormat.NOT_SET) {
            val formatChanged = format.sampleRate != sampleRate ||
                format.channelCount != channels ||
                format.encoding != encoding
            sampleRate = format.sampleRate
            channels = format.channelCount
            encoding = format.encoding
            bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
            bytesPerFrame = bytesPerSample * channels
            val params = config.limiter
            if (formatChanged) {
                limiter.configure(sampleRate, channels, params.releaseMs.toDouble(), params.enabled)
            } else {
                limiter.reset(params.enabled)
            }
        }
    }

    override fun reset() {
        flush()
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        encoding = C.ENCODING_INVALID
        bytesPerSample = 2
        bytesPerFrame = 0
        work = FloatArray(0)
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
    }
}
