/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import kotlin.math.PI
import kotlin.math.sin

const val TWO_PI: Float = (PI * 2.0).toFloat()

enum class ParticleTier {
    LOW,
    MEDIUM,
    HIGH,
}

enum class ParticleShape {
    RING,
    CROSS,
    LOGO,
    BOLT,
}

enum class ParticlePhase {
    IDLE,
    RING,
    CROSS,
}

enum class RingStage {
    GATHER,
    SPIN,
    IMPLODE,
    TAIL,
}

enum class CrossStage {
    GATHER,
    SHOW,
    TAIL,
}

data class ParticleQualityPreset(
    val tier: ParticleTier,
    val members: Int,
    val floaters: Int,
    val wideHalo: Boolean,
)

class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var depth: Float,
    val seed: Float,
    var baseRadius: Float,
    var radius: Float,
    val phase: Float,
    val pulse: Float,
    val breath: Float,
    val lum: Float,
    var z: Float,
) {
    var ax: Float = 0f
    var ay: Float = 0f
    var isMember: Boolean = false
    var ring: Int = 0
    var targetX: Float = 0f
    var targetY: Float = 0f
    var zoom: Float = 1f
    var burstEnergy: Float = 0f
}

class Slot(
    var x: Float,
    var y: Float,
    val comp: Int,
    val order: Int,
)

class ShapeLayout(
    val slots: List<Slot>,
    var centerX: Float,
    var centerY: Float,
    val height: Float,
)

class Ripple(
    val x: Float,
    val y: Float,
    val strength: Float,
    val tsMs: Double,
)

class RingRun(
    val x: Float,
    val y: Float,
    var angle: Float,
    var onBurst: (() -> Unit)?,
    var onDone: (() -> Unit)?,
    val fadeOutOnTail: Boolean = false,
) {
    var stage: RingStage = RingStage.GATHER
    var stageElapsed: Float = 0f
    var gatherElapsed: Float = 0f
    var spinRatio: Float = 0f
    var implodeProgress: Float = 0f
}

class CrossRun(
    var onBurst: (() -> Unit)?,
    var onDone: (() -> Unit)?,
    val fadeOutOnTail: Boolean = false,
) {
    var stage: CrossStage = CrossStage.GATHER
    var stageElapsed: Float = 0f
    var gatherElapsed: Float = 0f
    var implodeProgress: Float = 0f
}

fun clamp(v: Float, minVal: Float, maxVal: Float): Float =
    when {
        v < minVal -> minVal
        v > maxVal -> maxVal
        else -> v
    }

fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f)
    return t * t * (3f - 2f * t)
}

fun flowNoise(x: Float, y: Float, seed: Float): Float {
    val p = seed * TWO_PI
    return (
            sin(x * 1.37f + y * 0.71f + p) * 0.5f +
                    sin(x * 2.13f - y * 1.17f + p * 1.83f) * 0.3f +
                    sin(x * 0.61f + y * 1.93f + p * 0.47f) * 0.2f
            )
}

object ParticleQuality {
    val HIGH = ParticleQualityPreset(ParticleTier.HIGH, members = 24, floaters = 30, wideHalo = true)
    val MEDIUM = ParticleQualityPreset(ParticleTier.MEDIUM, members = 24, floaters = 20, wideHalo = true)
    val LOW = ParticleQualityPreset(ParticleTier.LOW, members = 24, floaters = 12, wideHalo = false)

    fun preset(tier: ParticleTier): ParticleQualityPreset =
        when (tier) {
            ParticleTier.HIGH -> HIGH
            ParticleTier.MEDIUM -> MEDIUM
            ParticleTier.LOW -> LOW
        }
}

class TierWatcher(
    private val current: ParticleTier,
    private val savedCeiling: ParticleTier = ParticleTier.HIGH,
    private val onSaveTier: ((tier: ParticleTier, ceiling: ParticleTier?) -> Unit)? = null,
) {
    private val frames = FloatArray(SAMPLE_COUNT)
    private val sorted = FloatArray(SAMPLE_COUNT)
    private var count = 0
    private var skip = SKIP_FRAMES
    private var settled = false

    fun add(frameMs: Float): ParticleTier? {
        if (settled) return null
        if (skip > 0) {
            skip--
            return null
        }
        frames[count++] = frameMs
        if (count < SAMPLE_COUNT) return null

        settled = true
        System.arraycopy(frames, 0, sorted, 0, SAMPLE_COUNT)
        sorted.sort()
        val p50 = sorted[SAMPLE_COUNT shr 1]
        val p90 = sorted[(SAMPLE_COUNT * 0.9f).toInt().coerceAtMost(SAMPLE_COUNT - 1)]

        var next = current
        var ceiling: ParticleTier? = null

        when {
            p50 > 33f -> next = ParticleTier.LOW
            p50 > 22f -> next = if (current == ParticleTier.HIGH) ParticleTier.MEDIUM else ParticleTier.LOW
            p50 < 18f && p90 < 26f && current != ParticleTier.HIGH -> {
                next = if (current == ParticleTier.LOW) ParticleTier.MEDIUM else ParticleTier.HIGH
            }
        }

        if (next.ordinal < current.ordinal) {
            ceiling = if (current == ParticleTier.HIGH) ParticleTier.MEDIUM else ParticleTier.LOW
        } else if (next.ordinal > savedCeiling.ordinal) {
            next = savedCeiling
        }

        onSaveTier?.invoke(next, ceiling)
        if (next == current) return null
        return if (next == ParticleTier.LOW || (next == ParticleTier.MEDIUM && current == ParticleTier.HIGH)) {
            next
        } else {
            null
        }
    }

    private companion object {
        const val SKIP_FRAMES = 30
        const val SAMPLE_COUNT = 90
    }
}