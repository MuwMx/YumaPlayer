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
import kotlin.math.abs

internal interface VarispeedNativeBridge {
    val isAvailable: Boolean

    fun create(): Long

    fun configure(handle: Long, sampleRate: Int, channels: Int, maxInputFrames: Int)

    fun reset(handle: Long)

    fun destroy(handle: Long)

    fun process(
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

    fun setLimiterBypass(handle: Long, bypass: Boolean) = Unit
}

@UnstableApi
class VarispeedEffectsAudioProcessor internal constructor(
    bridge: VarispeedNativeBridge?,
    private val bypassLimiter: Boolean = false,
) : AudioProcessor {

    constructor() : this(null)

    constructor(bypassLimiter: Boolean) : this(null, bypassLimiter)

    @Volatile
    var pinnedEffect: VarispeedEffect? = null

    @Volatile
    private var crossmixSpeedTarget: Float = 1.0f

    @Volatile
    private var crossmixSpeedCurrent: Float = 1.0f

    private var crossmixSpeedStepPerFrame: Float = 0.0f
    private var crossmixSpeedRemainingFrames: Int = 0

    @Volatile
    private var crossmixSpeedPendingGlideSeconds: Float = 0.0f

    @Volatile
    private var crossmixGlideGen: Int = 0
    private var lastObservedGlideGen: Int = 0

    private val bridge: VarispeedNativeBridge = bridge ?: object : VarispeedNativeBridge {
        override val isAvailable: Boolean get() = nativeLoaded

        override fun create(): Long = if (nativeLoaded) nativeCreate() else 0L

        override fun configure(handle: Long, sampleRate: Int, channels: Int, maxInputFrames: Int) {
            nativeConfigure(handle, sampleRate, channels, maxInputFrames)
        }

        override fun reset(handle: Long) {
            nativeReset(handle)
        }

        override fun destroy(handle: Long) {
            nativeDestroy(handle)
        }

        override fun process(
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
        ): Long = nativeProcess(
            handle,
            inputBuf,
            inputPos,
            inputFrames,
            outputBuf,
            outputPos,
            maxOutputFrames,
            encoding,
            speed,
            reverb,
            volume,
            isEndOfStream,
        )

        override fun setLimiterBypass(handle: Long, bypass: Boolean) {
            nativeSetLimiterBypass(handle, bypass)
        }
    }

    companion object {
        private const val MaxNativeInputFrames = 16_384
        private const val OutputMarginFrames = 4_096
        private const val NeutralTolerance = 1e-4f
        private const val SpeedSnapTolerance = 1e-5f
        private val EmptyBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        private val NeutralEffect: VarispeedEffect = VarispeedEffect()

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
    private var mergeBuffer: ByteBuffer = EmptyBuffer
    private var outputBuffer: ByteBuffer = EmptyBuffer
    private var bufferCapacityFrames = 0

    private var inputEnded = false
    private var nativeEnded = false
    private var nativeDirty = false
    private var bypassLogged = false

    private fun resolveEffect(): VarispeedEffect =
        if (VarispeedEffectsState.isSessionLocked) {
            NeutralEffect
        } else {
            pinnedEffect ?: VarispeedEffectsState.current
        }

    private fun sanitizeSpeed(speed: Float): Float =
        if (speed.isFinite()) speed.coerceIn(VarispeedEffect.MIN_SPEED, VarispeedEffect.MAX_SPEED) else 1.0f

    private fun sanitizeReverb(reverb: Float): Float =
        if (reverb.isFinite()) reverb.coerceIn(VarispeedEffect.MIN_REVERB, VarispeedEffect.MAX_REVERB) else 0.0f

    private fun combinedSpeed(effect: VarispeedEffect): Float =
        (sanitizeSpeed(effect.speed) * crossmixSpeedCurrent)
            .coerceIn(VarispeedEffect.MIN_SPEED, VarispeedEffect.MAX_SPEED)

    private fun isNeutral(effect: VarispeedEffect): Boolean =
        abs(combinedSpeed(effect) - 1.0f) < NeutralTolerance &&
            abs(crossmixSpeedTarget - 1.0f) < NeutralTolerance &&
            sanitizeReverb(effect.reverb) <= NeutralTolerance &&
            abs(VarispeedEffectsState.outputVolume - 1.0f) < NeutralTolerance

    private fun shouldBypassNative(effect: VarispeedEffect): Boolean =
        bypassLimiter &&
            !nativeDirty &&
            !nativeEnded &&
            !hasUnreadOutput() &&
            isNeutral(effect)

    fun effectiveSpeed(): Float {
        if (!bridge.isAvailable || handle == 0L) return 1.0f
        val speed = combinedSpeed(resolveEffect())
        return if (abs(speed - 1.0f) < NeutralTolerance) 1.0f else speed
    }

    fun setCrossmixSpeed(target: Float, glideSeconds: Float = 0f) {
        val clamped = if (target.isFinite()) {
            target.coerceIn(VarispeedEffect.MIN_SPEED, VarispeedEffect.MAX_SPEED)
        } else {
            1.0f
        }
        val glide = if (glideSeconds.isFinite() && glideSeconds > 0f) glideSeconds else 0f
        if (glide <= 0f) {
            crossmixSpeedTarget = clamped
            crossmixSpeedCurrent = clamped
            crossmixSpeedPendingGlideSeconds = 0f
        } else {
            crossmixSpeedTarget = clamped
            crossmixSpeedPendingGlideSeconds = glide
        }
        crossmixGlideGen++
    }

    private fun advanceCrossmixSpeed(frames: Int) {
        val gen = crossmixGlideGen
        if (gen != lastObservedGlideGen) {
            val target = crossmixSpeedTarget
            val glide = crossmixSpeedPendingGlideSeconds
            if (crossmixGlideGen == gen) {
                lastObservedGlideGen = gen
                if (glide <= 0f || sampleRate <= 0) {
                    crossmixSpeedCurrent = target
                    crossmixSpeedStepPerFrame = 0f
                    crossmixSpeedRemainingFrames = 0
                } else {
                    val totalFrames = (glide * sampleRate).toInt().coerceAtLeast(1)
                    crossmixSpeedStepPerFrame = (target - crossmixSpeedCurrent) / totalFrames
                    crossmixSpeedRemainingFrames = totalFrames
                }
            }
        }
        val remaining = crossmixSpeedRemainingFrames
        if (remaining <= 0) {
            crossmixSpeedCurrent = crossmixSpeedTarget
            crossmixSpeedStepPerFrame = 0f
            return
        }
        if (frames <= 0) return
        if (frames >= remaining || abs(crossmixSpeedCurrent - crossmixSpeedTarget) <= SpeedSnapTolerance) {
            crossmixSpeedCurrent = crossmixSpeedTarget
            crossmixSpeedStepPerFrame = 0f
            crossmixSpeedRemainingFrames = 0
        } else {
            crossmixSpeedCurrent += crossmixSpeedStepPerFrame * frames
            crossmixSpeedRemainingFrames = remaining - frames
        }
    }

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
        nativeDirty = false
        outputBuffer = EmptyBuffer
        buffer = EmptyBuffer
        staging = EmptyBuffer
        mergeBuffer = EmptyBuffer
        bufferCapacityFrames = 0

        if (!bridge.isAvailable) {
            logBypass("native library yuma_analysis unavailable, bypassing varispeed effects")
            return inputAudioFormat
        }
        bypassLogged = false

        if (handle == 0L) {
            handle = bridge.create()
        }
        if (handle != 0L) {
            bridge.configure(handle, sampleRate, channels, MaxNativeInputFrames)
            bridge.setLimiterBypass(handle, bypassLimiter)
            ensureOutputCapacityFrames(MaxNativeInputFrames * 2 + OutputMarginFrames)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        bridge.isAvailable && pendingFormat != AudioProcessor.AudioFormat.NOT_SET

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

        if (!bridge.isAvailable || handle == 0L) {
            logBypass("native processor unavailable, copying audio unfiltered")
            val maxFrames = Int.MAX_VALUE / bytesPerFrame
            val frames = ((remaining.toLong() + bytesPerFrame - 1L) / bytesPerFrame)
                .coerceAtMost(maxFrames.toLong())
                .toInt()
            ensureOutputCapacityFrames(frames)
            if (hasUnreadOutput()) {
                val merge = prepareMergedOutput(remaining)
                merge.put(inputBuffer)
                val totalBytes = merge.position()
                merge.position(0)
                merge.limit(totalBytes)
                merge.order(ByteOrder.nativeOrder())
                outputBuffer = merge
            } else {
                buffer.clear()
                buffer.put(inputBuffer)
                buffer.flip()
                outputBuffer = buffer
            }
            return
        }

        val frames = remaining / bytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        advanceCrossmixSpeed(frames)
        val effect = resolveEffect()
        if (shouldBypassNative(effect)) {
            val maxFrames = Int.MAX_VALUE / bytesPerFrame
            val inputFrames = ((remaining.toLong() + bytesPerFrame - 1L) / bytesPerFrame)
                .coerceAtMost(maxFrames.toLong())
                .toInt()
            ensureOutputCapacityFrames(inputFrames)
            buffer.clear()
            buffer.put(inputBuffer)
            buffer.flip()
            outputBuffer = buffer
            return
        }

        val maxFrames = Int.MAX_VALUE / bytesPerFrame
        val requestedFrames = (frames.toLong() * 2L + OutputMarginFrames)
            .coerceAtMost(maxFrames.toLong())
            .toInt()
        ensureOutputCapacityFrames(requestedFrames)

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

        val merge = if (hasUnreadOutput()) prepareMergedOutput(buffer.capacity()) else null
        nativeDirty = true
        val packed = bridge.process(
            handle = handle,
            inputBuf = source,
            inputPos = sourcePosition,
            inputFrames = frames,
            outputBuf = buffer,
            outputPos = 0,
            maxOutputFrames = bufferCapacityFrames,
            encoding = encoding,
            speed = combinedSpeed(effect),
            reverb = sanitizeReverb(effect.reverb),
            volume = VarispeedEffectsState.outputVolume,
            isEndOfStream = false,
        )
        val consumed = (packed ushr 32).toInt().coerceIn(0, frames)
        val produced = (packed and 0xFFFF_FFFFL).toInt().coerceAtLeast(0)

        inputBuffer.position(startPosition + consumed * bytesPerFrame)
        val producedBytes = produced.coerceAtMost(bufferCapacityFrames) * bytesPerFrame
        if (merge != null) {
            finishMergedOutput(merge, producedBytes)
        } else if (produced > 0) {
            buffer.position(0)
            buffer.limit(producedBytes)
            buffer.order(ByteOrder.nativeOrder())
            outputBuffer = buffer
        }
    }

    internal fun drainEndOfStream() {
        if (!bridge.isAvailable || handle == 0L) {
            nativeEnded = true
            return
        }
        ensureOutputCapacityFrames(MaxNativeInputFrames * 2 + OutputMarginFrames)
        val effect = resolveEffect()
        val merge = if (hasUnreadOutput()) prepareMergedOutput(buffer.capacity()) else null
        nativeDirty = true
        val packed = bridge.process(
            handle = handle,
            inputBuf = EmptyBuffer,
            inputPos = 0,
            inputFrames = 0,
            outputBuf = buffer,
            outputPos = 0,
            maxOutputFrames = bufferCapacityFrames,
            encoding = encoding,
            speed = combinedSpeed(effect),
            reverb = sanitizeReverb(effect.reverb),
            volume = VarispeedEffectsState.outputVolume,
            isEndOfStream = true,
        )
        val produced = (packed and 0xFFFF_FFFFL).toInt().coerceAtLeast(0)
        val producedBytes = produced.coerceAtMost(bufferCapacityFrames) * bytesPerFrame
        if (merge != null) {
            finishMergedOutput(merge, producedBytes)
            if (produced <= 0) nativeEnded = true
        } else if (produced > 0) {
            buffer.position(0)
            buffer.limit(producedBytes)
            buffer.order(ByteOrder.nativeOrder())
            outputBuffer = buffer
        } else {
            nativeEnded = true
        }
    }

    private fun hasUnreadOutput(): Boolean =
        outputBuffer !== EmptyBuffer && outputBuffer.hasRemaining()

    private fun prepareMergedOutput(expectedNewBytes: Int): ByteBuffer {
        val source = outputBuffer
        val unread = source.remaining()
        val required = (unread.toLong() + expectedNewBytes.coerceAtLeast(0).toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        if (source === mergeBuffer && mergeBuffer.capacity() >= required) {
            mergeBuffer.order(ByteOrder.nativeOrder())
            mergeBuffer.compact()
            return mergeBuffer
        }
        if (mergeBuffer.capacity() < required) {
            mergeBuffer = ByteBuffer.allocateDirect(required).order(ByteOrder.nativeOrder())
        } else {
            mergeBuffer.clear()
            mergeBuffer.order(ByteOrder.nativeOrder())
        }
        mergeBuffer.put(source.duplicate())
        mergeBuffer.limit(mergeBuffer.capacity())
        return mergeBuffer
    }

    private fun finishMergedOutput(merge: ByteBuffer, producedBytes: Int) {
        if (producedBytes > 0) {
            buffer.position(0)
            buffer.limit(producedBytes)
            merge.put(buffer)
        }
        val totalBytes = merge.position()
        merge.position(0)
        merge.limit(totalBytes)
        merge.order(ByteOrder.nativeOrder())
        outputBuffer = merge
    }

    private fun ensureOutputCapacityFrames(frames: Int) {
        if (frames <= 0 || bytesPerFrame <= 0) return
        val maxFrames = Int.MAX_VALUE / bytesPerFrame
        val clampedFrames = frames.coerceAtMost(maxFrames)
        val requiredBytes = (clampedFrames.toLong() * bytesPerFrame).toInt()
        if (buffer.capacity() >= requiredBytes) {
            bufferCapacityFrames = buffer.capacity() / bytesPerFrame
            return
        }
        val capacity = maxOf(clampedFrames, MaxNativeInputFrames * 2 + OutputMarginFrames)
            .coerceAtMost(maxFrames)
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
        if (!nativeDirty) {
            nativeEnded = true
            return
        }
        nativeEnded = !bridge.isAvailable || handle == 0L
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
        nativeDirty = false
        if (bridge.isAvailable && handle != 0L) {
            bridge.reset(handle)
        }
    }

    override fun reset() {
        outputBuffer = EmptyBuffer
        inputEnded = false
        nativeEnded = false
        nativeDirty = false
        if (handle != 0L) {
            if (bridge.isAvailable) bridge.destroy(handle)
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
        mergeBuffer = EmptyBuffer
        bufferCapacityFrames = 0
        crossmixSpeedTarget = 1.0f
        crossmixSpeedCurrent = 1.0f
        crossmixSpeedStepPerFrame = 0.0f
        crossmixSpeedRemainingFrames = 0
        crossmixSpeedPendingGlideSeconds = 0.0f
    }

    @Suppress("DEPRECATION")
    protected fun finalize() {
        val currentHandle = handle
        handle = 0L
        if (currentHandle != 0L && bridge.isAvailable) {
            bridge.destroy(currentHandle)
        }
    }

    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeConfigure(handle: Long, sampleRate: Int, channels: Int, maxInputFrames: Int)
    private external fun nativeReset(handle: Long)
    private external fun nativeSetLimiterBypass(handle: Long, bypass: Boolean)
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
