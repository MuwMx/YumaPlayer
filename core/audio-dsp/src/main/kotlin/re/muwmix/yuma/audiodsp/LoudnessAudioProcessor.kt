/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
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
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh

@UnstableApi
class LoudnessAudioProcessor(
    private val config: AudioFxConfigProvider,
    private val useLegacyLimiter: Boolean = true,
) : AudioProcessor {

    private var pendingFormat = AudioProcessor.AudioFormat.NOT_SET
    private var sampleRate = 0
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private var bytesPerSample = 2

    private var buffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    private var amount = 0f
    private var gain = 1f
    private var limiterGain = 1f
    private var limiterRelease = 0f

    private var compRmsSq = 0f
    private var compEnvDb = 0f
    private var compScL = 0f
    private var compScR = 0f
    private var compWet = 0f

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if ((inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
                inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.channelCount !in 1..2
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
        val params = config.loudness
        val target = if (params.enabled) 1f else 0f
        val out = replaceOutputBuffer(bytes)
        if (target == 0f && amount == 0f && compWet <= 0f) {
            config.loudnessReductionDb = 0f
            out.put(inputBuffer)
            out.flip()
            return
        }

        val compression = params.compression.coerceIn(0f, 1f)
        val compEnabled = params.enabled && compression > 0f
        val threshold = params.thresholdDb.coerceIn(-60f, 0f)
        val ratio = (1f + (params.ratio.coerceIn(1f, 20f) - 1f) * compression).coerceIn(1f, 20f)
        val slope = (1f / ratio) - 1f
        val attackMs = params.attackMs.coerceIn(0.5f, 200f)
        val releaseMs = params.releaseMs.coerceIn(5f, 1000f)
        val kneeDb = params.kneeDb.coerceIn(0f, 24f)
        val makeupDb = params.makeupDb.coerceIn(0f, 24f) + legacyMakeupDb(compression)
        val sidechainHz = params.sidechainHz

        val fs = sampleRate.toFloat()
        val compAtt = 1f - exp(-1f / ((attackMs / 1000f) * fs))
        val compRel = 1f - exp(-1f / ((releaseMs / 1000f) * fs))
        val rmsAlpha = 1f - exp(-1f / (RmsSeconds * fs))
        val scAlpha = if (sidechainHz >= fs * 0.42f) {
            1f
        } else {
            1f - exp(-2f * PI.toFloat() * max(20f, sidechainHz) / fs)
        }
        val wetStep = 1f / max(64f, WetSeconds * fs)
        val boost = params.boostDb.coerceIn(0f, 12f)
        val targetGain = 10f.pow(boost / 20f)
        val toggleStep = 1f / (fs * ToggleSeconds)

        val frames = bytes / (bytesPerSample * channels)
        val scale = 1f / 32768f
        val isFloat = encoding == C.ENCODING_PCM_FLOAT
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        var f = 0
        while (f < frames) {
            val block = minOf(Block, frames - f)
            val gainStep = (targetGain - gain) / block
            for (b in 0 until block) {
                val inL: Float
                val inR: Float
                if (isFloat) {
                    inL = input.getFloat()
                    inR = if (channels == 2) input.getFloat() else inL
                } else {
                    inL = input.getShort() * scale
                    inR = if (channels == 2) input.getShort() * scale else inL
                }

                if (compEnabled) {
                    if (compWet < 1f) compWet = min(1f, compWet + wetStep)
                } else if (compWet > 0f) {
                    compWet = max(0f, compWet - wetStep)
                }

                var l = inL
                var r = inR
                if (compWet > 0f) {
                    val dl: Float
                    val dr: Float
                    if (scAlpha < 0.999f) {
                        compScL += scAlpha * (l - compScL)
                        compScR += scAlpha * (r - compScR)
                        dl = compScL
                        dr = compScR
                    } else {
                        dl = l
                        dr = r
                    }
                    val sq = max(dl * dl, dr * dr)
                    compRmsSq += rmsAlpha * (sq - compRmsSq)
                    val over = 10f * log10(max(1e-12f, compRmsSq)) - threshold
                    val targetGr = when {
                        kneeDb <= 0f -> if (over > 0f) over * slope else 0f
                        over >= kneeDb * 0.5f -> over * slope
                        over > -kneeDb * 0.5f -> {
                            val x = over + kneeDb * 0.5f
                            slope * (x * x) / (2f * kneeDb)
                        }
                        else -> 0f
                    }
                    compEnvDb += (if (targetGr < compEnvDb) compAtt else compRel) * (targetGr - compEnvDb)
                    val cg = exp((compEnvDb + makeupDb) * DbToLn)
                    val effGain = 1f + (cg - 1f) * compWet
                    l *= effGain
                    r *= effGain
                } else {
                    compEnvDb = 0f
                    compRmsSq = 0f
                    compScL = 0f
                    compScR = 0f
                }

                gain += gainStep
                l *= gain
                r *= gain
                if (useLegacyLimiter) {
                    val peakOut = max(abs(l), abs(r)) * limiterGain
                    limiterGain = if (peakOut > Ceiling) limiterGain * Ceiling / peakOut
                    else limiterGain + (1f - limiterGain) * limiterRelease
                    l *= limiterGain
                    r *= limiterGain
                }

                amount = if (target > amount) min(target, amount + toggleStep) else max(target, amount - toggleStep)

                if (isFloat) {
                    out.putFloat(inL + (l - inL) * amount)
                    if (channels == 2) out.putFloat(inR + (r - inR) * amount)
                } else {
                    out.putShort(toPcm(inL + (l - inL) * amount))
                    if (channels == 2) out.putShort(toPcm(inR + (r - inR) * amount))
                }
            }
            f += block
        }
        compRmsSq = EqMath.flushDenormal(compRmsSq.toDouble()).toFloat()
        compEnvDb = EqMath.flushDenormal(compEnvDb.toDouble()).toFloat()
        compScL = EqMath.flushDenormal(compScL.toDouble()).toFloat()
        compScR = EqMath.flushDenormal(compScR.toDouble()).toFloat()
        val reductionDb = if (compEnabled && compWet > 0.1f) {
            max(0f, -compEnvDb)
        } else {
            0f
        }
        config.loudnessReductionDb = if (reductionDb.isFinite()) reductionDb else 0f
        out.flip()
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
            sampleRate = format.sampleRate
            channels = format.channelCount
            encoding = format.encoding
            bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
            limiterRelease = 1f - exp(-1f / (0.08f * sampleRate))
        }
        val params = config.loudness
        val compEnabled = params.enabled && params.compression > 0f
        amount = if (params.enabled) 1f else 0f
        gain = 10f.pow(params.boostDb.coerceIn(0f, 12f) / 20f)
        limiterGain = 1f
        compRmsSq = 0f
        compEnvDb = 0f
        compScL = 0f
        compScR = 0f
        compWet = if (compEnabled) 1f else 0f
    }

    override fun reset() {
        flush()
        pendingFormat = AudioProcessor.AudioFormat.NOT_SET
        sampleRate = 0
        channels = 0
        encoding = C.ENCODING_INVALID
        bytesPerSample = 2
    }

    private fun legacyMakeupDb(compression: Float): Float {
        if (compression <= 0f) return 0f
        val legacyThreshold = -10f - 24f * compression
        val legacySlope = 1f - 1f / (1f + 3f * compression)
        return -legacyThreshold * legacySlope * 0.5f
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        private const val Block = 32
        private const val ToggleSeconds = 0.15f
        private const val RmsSeconds = 0.010f
        private const val WetSeconds = 0.010f
        private const val Ceiling = 0.944f
        private const val Knee = 0.95f
        private const val DbToLn = 0.11512925f

        private fun toPcm(sample: Float): Short {
            val a = abs(sample)
            val shaped = if (a <= Knee) sample else {
                (Knee + (1f - Knee) * tanh((a - Knee) / (1f - Knee))) * if (sample < 0) -1f else 1f
            }
            return (shaped * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }
}
