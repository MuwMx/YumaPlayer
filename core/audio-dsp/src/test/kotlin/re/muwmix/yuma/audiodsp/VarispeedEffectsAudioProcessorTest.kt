/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VarispeedEffectsAudioProcessorTest {

    private class FakeNativeBridge(
        override val isAvailable: Boolean = true,
    ) : VarispeedNativeBridge {
        private var channels = 0
        val drainChunks = ArrayDeque<ByteArray>()
        var processCalls = 0

        override fun create(): Long = if (isAvailable) 1L else 0L

        override fun configure(handle: Long, sampleRate: Int, channels: Int, maxInputFrames: Int) {
            this.channels = channels
        }

        override fun reset(handle: Long) = Unit

        override fun destroy(handle: Long) = Unit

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
        ): Long {
            processCalls++
            val bytesPerFrame = channels * (if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2)
            if (isEndOfStream) {
                val chunk = if (drainChunks.isNotEmpty()) drainChunks.removeFirst() else ByteArray(0)
                val frames = if (bytesPerFrame > 0) chunk.size / bytesPerFrame else 0
                if (chunk.isNotEmpty()) {
                    val destination = outputBuf.duplicate()
                    destination.position(outputPos)
                    destination.put(chunk)
                }
                return frames.toLong() and 0xFFFF_FFFFL
            }
            val frames = inputFrames.coerceAtMost(maxOutputFrames)
            if (frames > 0) {
                val source = inputBuf.duplicate()
                source.position(inputPos)
                val bytes = ByteArray(frames * bytesPerFrame)
                source.get(bytes)
                val destination = outputBuf.duplicate()
                destination.position(outputPos)
                destination.put(bytes)
            }
            return (frames.toLong() shl 32) or (frames.toLong() and 0xFFFF_FFFFL)
        }
    }

    private val stereoFormat = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)

    @Before
    fun setUp() {
        VarispeedEffectsState.reset()
    }

    @After
    fun tearDown() {
        VarispeedEffectsState.reset()
    }

    private fun pcm16Buffer(vararg samples: Short): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) {
            buffer.putShort(sample)
        }
        buffer.flip()
        return buffer
    }

    private fun pcm16Bytes(vararg samples: Short): ByteArray {
        val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.nativeOrder())
        for (sample in samples) {
            buffer.putShort(sample)
        }
        return buffer.array()
    }

    private fun pcm16Frames(frames: Int, channels: Int = 2): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * channels * 2).order(ByteOrder.nativeOrder())
        repeat(frames * channels) { buffer.putShort(0) }
        buffer.flip()
        return buffer
    }

    private fun readShorts(buffer: ByteBuffer): ShortArray {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val result = ShortArray(duplicate.remaining() / 2)
        for (index in result.indices) {
            result[index] = duplicate.short
        }
        return result
    }

    @Test
    fun consecutiveQueueInput_preservesUnreadAndNewFramesInOrder() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge)
        processor.configure(stereoFormat)

        processor.queueInput(pcm16Buffer(1, 2, 3, 4))
        processor.queueInput(pcm16Buffer(5, 6, 7, 8))

        val output = processor.getOutput()
        assertArrayEquals(shortArrayOf(1, 2, 3, 4, 5, 6, 7, 8), readShorts(output))
    }

    @Test
    fun drainEndOfStream_preservesUnreadOutputAndAppendsTail() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge)
        processor.configure(stereoFormat)

        processor.queueInput(pcm16Buffer(1, 2, 3, 4))
        bridge.drainChunks.addLast(pcm16Bytes(5, 6, 7, 8))
        processor.drainEndOfStream()

        val output = processor.getOutput()
        assertArrayEquals(shortArrayOf(1, 2, 3, 4, 5, 6, 7, 8), readShorts(output))
    }

    @Test
    fun isEnded_staysFalseUntilOutputDrainedAndNativeEnded() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge)
        processor.configure(stereoFormat)

        processor.queueInput(pcm16Buffer(1, 2, 3, 4))
        processor.queueEndOfStream()
        assertFalse(processor.isEnded())

        processor.drainEndOfStream()
        assertFalse(processor.isEnded())

        val output = processor.getOutput()
        assertTrue(output.hasRemaining())
        assertTrue(processor.isEnded())
    }

    @Test
    fun effectiveSpeed_prefersPinnedEffectAndBypassesWhenNativeUnavailable() {
        val availableBridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(availableBridge)
        processor.configure(stereoFormat)
        VarispeedEffectsState.current = VarispeedEffect(0.75f, 0f)
        assertEquals(0.75f, processor.effectiveSpeed(), 1e-6f)

        processor.pinnedEffect = VarispeedEffect(1.5f, 0f)
        assertEquals(1.5f, processor.effectiveSpeed(), 1e-6f)

        processor.pinnedEffect = null
        assertEquals(0.75f, processor.effectiveSpeed(), 1e-6f)

        val unavailableBridge = FakeNativeBridge(isAvailable = false)
        val bypassed = VarispeedEffectsAudioProcessor(unavailableBridge)
        bypassed.configure(stereoFormat)
        bypassed.pinnedEffect = VarispeedEffect(1.5f, 0f)
        assertEquals(1.0f, bypassed.effectiveSpeed(), 1e-6f)
    }

    @Test
    fun neutralBypass_skipsNativeAndPreservesSamples() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge, bypassLimiter = true)
        processor.configure(stereoFormat)

        processor.queueInput(pcm16Buffer(1, 2, 3, 4))

        assertEquals(0, bridge.processCalls)
        assertArrayEquals(shortArrayOf(1, 2, 3, 4), readShorts(processor.getOutput()))
    }

    @Test
    @Suppress("DEPRECATION")
    fun activeThenNeutral_keepsNativeUntilFlushToDrainTail() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge, bypassLimiter = true)
        processor.configure(stereoFormat)

        VarispeedEffectsState.current = VarispeedEffect(0.75f, 0f)
        processor.queueInput(pcm16Buffer(1, 2))
        assertEquals(1, bridge.processCalls)
        assertArrayEquals(shortArrayOf(1, 2), readShorts(processor.getOutput()))

        VarispeedEffectsState.current = VarispeedEffect()
        processor.queueInput(pcm16Buffer(3, 4))
        assertEquals(2, bridge.processCalls)
        assertArrayEquals(shortArrayOf(3, 4), readShorts(processor.getOutput()))

        processor.flush()
        processor.queueInput(pcm16Buffer(5, 6))
        assertEquals(2, bridge.processCalls)
        assertArrayEquals(shortArrayOf(5, 6), readShorts(processor.getOutput()))
    }

    @Test
    fun effectiveSpeed_snapsNeutralToleranceToUnity() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge, bypassLimiter = true)
        processor.configure(stereoFormat)

        VarispeedEffectsState.current = VarispeedEffect(1.00005f, 0f)

        assertEquals(1.0f, processor.effectiveSpeed(), 1e-6f)
    }

    @Test
    @Suppress("DEPRECATION")
    fun crossmixSpeed_immediateSetUpdatesEffectiveSpeedDisablesBypassAndSurvivesFlush() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge, bypassLimiter = true)
        processor.configure(stereoFormat)

        processor.setCrossmixSpeed(1.25f, glideSeconds = 0f)
        assertEquals(1.25f, processor.effectiveSpeed(), 1e-6f)

        processor.queueInput(pcm16Buffer(1, 2, 3, 4))
        assertEquals(1, bridge.processCalls)
        assertArrayEquals(shortArrayOf(1, 2, 3, 4), readShorts(processor.getOutput()))

        processor.flush()
        assertEquals(1.25f, processor.effectiveSpeed(), 1e-6f)
    }

    @Test
    fun crossmixSpeed_glideApproachesUnityMonotonicallyWithoutOvershoot() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge)
        processor.configure(stereoFormat)
        processor.setCrossmixSpeed(1.24f, glideSeconds = 0f)

        processor.setCrossmixSpeed(1.0f, glideSeconds = 0.1f)
        var previous = processor.effectiveSpeed()
        assertEquals(1.24f, previous, 1e-6f)

        repeat(20) {
            processor.queueInput(pcm16Frames(240))
            processor.getOutput()
            val current = processor.effectiveSpeed()
            assertTrue("glide must not overshoot: $current", current <= previous + 1e-5f)
            assertTrue("glide must stay at or above unity: $current", current >= 1.0f - 1e-5f)
            previous = current
        }
        assertEquals(1.0f, processor.effectiveSpeed(), 1e-6f)
    }

    @Test
    fun reset_clearsCrossmixSpeedBackToUnity() {
        val bridge = FakeNativeBridge()
        val processor = VarispeedEffectsAudioProcessor(bridge)
        processor.configure(stereoFormat)
        processor.setCrossmixSpeed(1.3f, glideSeconds = 0f)
        assertEquals(1.3f, processor.effectiveSpeed(), 1e-6f)

        processor.reset()
        processor.configure(stereoFormat)

        assertEquals(1.0f, processor.effectiveSpeed(), 1e-6f)
    }
}
