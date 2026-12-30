/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
class VarispeedEffectsAudioProcessor : AudioProcessor {

    @Volatile
    var pinnedEffect: VarispeedEffect? = null

    companion object {
        private const val MaxNativeInputFrames = 16_384
        private const val OutputMarginFrames = 4_096
        private val EmptyBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())

        val nativeLoaded: Boolean by lazy {
            runCatching { System.loadLibrary("yuma_analysis") }.isSuccess
        }
    }

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 0
    private var bytesPerFrame = 0

    private var handle = 0L

    private var buffer: ByteBuffer = EmptyBuffer
    private var staging: ByteBuffer = EmptyBuffer
    private var outputBuffer: ByteBuffer = EmptyBuffer
    private var bufferCapacityFrames = 0

    private var inputEnded = false
    private var nativeEnded = false
    private var bypassLogged = false

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount < 1 || inputAudioFormat.sampleRate <= 0) {
            pendingFormat = AudioProcessor.AudioFormat.NOT_SET
            return AudioProcessor.AudioFormat.NOT_SET
        }

        pendingFormat = inputAudioFormat
        sampleRate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding
        bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        bytesPerFrame = bytesPerSample * channels

        inputEnded = false
        nativeEnded = false
        outputBuffer = EmptyBuffer
        buffer = EmptyBuffer
        staging = EmptyBuffer
        bufferCapacityFrames = 0

        if (!nativeLoaded) {
            logBypass("native library yuma_analysis unavailable, bypassing varispeed effects")
            return inputAudioFormat
        }
        bypassLogged = false

        if (handle == 0L) {
            handle = nativeCreate()
        }
        if (handle != 0L) {
            nativeConfigure(handle, sampleRate, channels, MaxNativeInputFrames)
            ensureOutputCapacityFrames(MaxNativeInputFrames * 2 + OutputMarginFrames)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        nativeLoaded && pendingFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) {
            if (inputEnded && !nativeEnded) drainEndOfStream()
            return
        }

        if (pendingFormat == AudioProcessor.AudioFormat.NOT_SET || channels <= 0 || bytesPerFrame <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        if (!nativeLoaded || handle == 0L) {
            logBypass("native processor unavailable, copying audio unfiltered")
            val frames = (remaining + bytesPerFrame - 1) / bytesPerFrame
            ensureOutputCapacityFrames(frames)
            buffer.clear()
            buffer.put(inputBuffer)
            buffer.flip()
            outputBuffer = buffer
            return
        }

        val frames = remaining / bytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        ensureOutputCapacityFrames(frames * 2 + OutputMarginFrames)

        val startPosition = inputBuffer.position()
        val source: ByteBuffer
        val sourcePosition: Int
        if (inputBuffer.isDirect) {
            source = inputBuffer
            sourcePosition = startPosition
        } else {
            ensureStaging(remaining)
            staging.clear()
            staging.put(inputBuffer.duplicate())
            staging.flip()
            source = staging
            sourcePosition = 0
        }

        val effect = (pinnedEffect ?: VarispeedEffectsState.current).sanitized()
        val packed = nativeProcess(
            handle = handle,
            inputBuf = source,
            inputPos = sourcePosition,
            inputFrames = frames,
            outputBuf = buffer,
            outputPos = 0,
            maxOutputFrames = bufferCapacityFrames,
            encoding = encoding,
            speed = effect.speed,
            reverb = effect.reverb,
            volume = VarispeedEffectsState.outputVolume,
            isEndOfStream = false,
        )
        val consumed = (packed ushr 32).toInt().coerceIn(0, frames)
        val produced = (packed and 0xFFFF_FFFFL).toInt().coerceAtLeast(0)

        inputBuffer.position(startPosition + consumed * bytesPerFrame)
        if (produced > 0) {
            buffer.position(0)
            buffer.limit(produced * bytesPerFrame)
            buffer.order(ByteOrder.nativeOrder())
            outputBuffer = buffer
        }
    }

    private fun drainEndOfStream() {
        if (!nativeLoaded || handle == 0L) {
            nativeEnded = true
            return
        }
        ensureOutputCapacityFrames(MaxNativeInputFrames * 2 + OutputMarginFrames)
        val effect = (pinnedEffect ?: VarispeedEffectsState.current).sanitized()
        val packed = nativeProcess(
            handle = handle,
            inputBuf = EmptyBuffer,
            inputPos = 0,
            inputFrames = 0,
            outputBuf = buffer,
            outputPos = 0,
            maxOutputFrames = bufferCapacityFrames,
            encoding = encoding,
            speed = effect.speed,
            reverb = effect.reverb,
            volume = VarispeedEffectsState.outputVolume,
            isEndOfStream = true,
        )
        val produced = (packed and 0xFFFF_FFFFL).toInt().coerceAtLeast(0)
        if (produced > 0) {
            buffer.position(0)
            buffer.limit(produced * bytesPerFrame)
            buffer.order(ByteOrder.nativeOrder())
            outputBuffer = buffer
        } else {
            nativeEnded = true
        }
    }

    private fun ensureOutputCapacityFrames(frames: Int) {
        if (frames <= 0 || bytesPerFrame <= 0) return
        val requiredBytes = frames * bytesPerFrame
        if (buffer.capacity() >= requiredBytes) {
            bufferCapacityFrames = buffer.capacity() / bytesPerFrame
            return
        }
        val capacity = maxOf(frames, MaxNativeInputFrames * 2 + OutputMarginFrames)
        buffer = ByteBuffer.allocateDirect(capacity * bytesPerFrame).order(ByteOrder.nativeOrder())
        bufferCapacityFrames = capacity
    }

    private fun ensureStaging(bytes: Int) {
        if (staging.capacity() < bytes) {
            staging = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
        }
    }

    private fun logBypass(message: String) {
        if (!bypassLogged) {
            bypassLogged = true
            Timber.tag("VarispeedFx").w(message)
        }
    }

    override fun queueEndOfStream() {
        if (inputEnded) return
        inputEnded = true
        nativeEnded = !nativeLoaded || handle == 0L
        if (!nativeEnded && outputBuffer === EmptyBuffer) {
            drainEndOfStream()
        }
    }

    override fun getOutput(): ByteBuffer {
        if (outputBuffer === EmptyBuffer && inputEnded && !nativeEnded) {
            drainEndOfStream()
        }
        val output = outputBuffer
        outputBuffer = EmptyBuffer
        return output
    }

    override fun isEnded(): Boolean =
        inputEnded && nativeEnded && outputBuffer === EmptyBuffer

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EmptyBuffer
        inputEnded = false
        nativeEnded = false
        if (nativeLoaded && handle != 0L) {
            nativeReset(handle)
        }
    }

    override fun reset() {
        outputBuffer = EmptyBuffer
        inputEnded = false
        nativeEnded = false
        if (handle != 0L) {
            if (nativeLoaded) nativeDestroy(handle)
            handle = 0L
        }
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        encoding = C.ENCODING_INVALID
        bytesPerSample = 0
        bytesPerFrame = 0
        buffer = EmptyBuffer
        staging = EmptyBuffer
        bufferCapacityFrames = 0
    }

    @Suppress("DEPRECATION")
    protected fun finalize() {
        val currentHandle = handle
        handle = 0L
        if (currentHandle != 0L && nativeLoaded) {
            nativeDestroy(currentHandle)
        }
    }

    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeConfigure(handle: Long, sampleRate: Int, channels: Int, maxInputFrames: Int)
    private external fun nativeReset(handle: Long)
    private external fun nativeProcess(
        handle: Long,
        inputBuf: ByteBuffer,
        inputPos: Int,
        inputFrames: Int,
        outputBuf: ByteBuffer,
        outputPos: Int,
        maxOutputFrames: Int,
        encoding: Int,
        speed: Float,
        reverb: Float,
        volume: Float,
        isEndOfStream: Boolean,
    ): Long
}
