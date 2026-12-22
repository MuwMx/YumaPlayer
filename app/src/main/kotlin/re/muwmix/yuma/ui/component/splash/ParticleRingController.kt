/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

internal class ParticleRingController(
    private val engine: ParticleEngine,
) {
    var run: RingRun? = null
        private set
    private var ringCache = FloatArray(0)
    private var ringCacheAngle = Float.NaN
    private var ringCacheRadius = Float.NaN

    fun cancel() {
        run?.let { prev ->
            run = null
            prev.onDone?.invoke()
            prev.onDone = null
        }
    }

    fun playRing(
        xDp: Float,
        yDp: Float,
        onBurst: (() -> Unit)?,
        onDone: (() -> Unit)?,
        fadeOutOnTail: Boolean = false,
    ) {
        engine.cancelRuns()
        engine.screenFlash = 0f

        val startAngle = Random.nextFloat() * TWO_PI
        val members = ParticleFormations.selectNearestMembers(
            particles = engine.particles,
            memberLimit = engine.quality.members,
            cx = xDp,
            cy = yDp,
            outMembers = engine.membersScratch,
        )
        engine.memberCount = members.size
        ParticleFormations.assignRingOrder(members, xDp, yDp, startAngle)

        ringCacheAngle = Float.NaN
        ringCacheRadius = Float.NaN
        run = RingRun(xDp, yDp, startAngle, onBurst, onDone, fadeOutOnTail)
        engine.phaseName = ParticlePhase.RING
    }

    fun ringRadius(): Float = max(30f, min(engine.widthDp, engine.heightDp) * 0.072f)

    fun ringSlots(cx: Float, cy: Float, radius: Float, angle: Float): FloatArray {
        val count = engine.memberCount
        if (ringCache.size == count * 2 && ringCacheAngle == angle && ringCacheRadius == radius) {
            return ringCache
        }
        ringCacheAngle = angle
        ringCacheRadius = radius
        ringCache = ParticleFormations.fillRingSlots(ringCache, count, cx, cy, radius, angle)
        return ringCache
    }

    private fun ringSettledRatio(current: RingRun): Float {
        val radius = ringRadius()
        val ring = ringSlots(current.x, current.y, radius, current.angle)
        val tol = max(22f, radius * 0.38f)
        val tolSq = tol * tol
        var total = 0
        var settled = 0
        val particles = engine.particles
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.isMember) continue
            total++
            val baseIdx = p.ring * 2
            if (baseIdx + 1 >= ring.size) continue
            val dx = p.x - ring[baseIdx]
            val dy = p.y - ring[baseIdx + 1]
            if (dx * dx + dy * dy <= tolSq) settled++
        }
        return if (total > 0) settled.toFloat() / total.toFloat() else 1f
    }

    fun tickRing(dtMs: Float, step: Float) {
        val current = run ?: run {
            engine.phaseName = ParticlePhase.IDLE
            return
        }
        current.stageElapsed += dtMs
        if (!(current.stage == RingStage.TAIL && current.fadeOutOnTail)) {
            engine.globalOpacity = min(ParticleEngine.PROCESSING_OPACITY, engine.globalOpacity + 0.035f * step)
        }

        when (current.stage) {
            RingStage.GATHER -> {
                current.gatherElapsed += dtMs
                current.implodeProgress = 0f
                engine.formStrength = smoothstep(0f, 1f, min(1f, current.gatherElapsed / 260f))
                current.angle += 0.08f * step
                current.spinRatio = 0f
                if (
                    (current.gatherElapsed >= RING_GATHER_MIN_MS && ringSettledRatio(current) >= CONVERGENCE_THRESHOLD) ||
                    current.gatherElapsed >= RING_GATHER_MAX_MS
                ) {
                    current.stage = RingStage.SPIN
                    current.stageElapsed = 0f
                }
            }
            RingStage.SPIN -> {
                val spinRatio = clamp(current.stageElapsed / RING_SPIN_MS, 0f, 1f)
                current.spinRatio = spinRatio
                current.implodeProgress = 0f
                engine.formStrength = 1f
                current.angle += (0.12f + spinRatio * 0.16f) * step
                if (current.stageElapsed >= RING_SPIN_MS) {
                    current.stage = RingStage.IMPLODE
                    current.stageElapsed = 0f
                }
            }
            RingStage.IMPLODE -> {
                val p = clamp(current.stageElapsed / IMPLODE_MS, 0f, 1f)
                current.implodeProgress = p
                current.spinRatio = 1f
                engine.formStrength = 1f
                current.angle += (0.28f + p * 0.14f) * step
                if (current.stageElapsed >= IMPLODE_MS) {
                    current.stage = RingStage.TAIL
                    current.stageElapsed = 0f
                    current.spinRatio = 0f
                    current.implodeProgress = 0f
                    engine.formStrength = 0f
                    engine.triggerBurst(current.x, current.y, current.angle, 0.22f)
                    val cb = current.onBurst
                    current.onBurst = null
                    cb?.invoke()
                }
            }
            RingStage.TAIL -> {
                engine.formStrength = 0f
                engine.screenFlash = max(0f, engine.screenFlash - 0.014f * step)
                val tailMs = if (current.fadeOutOnTail) FADE_TAIL_MS else RING_TAIL_MS
                if (current.fadeOutOnTail) {
                    val t = clamp(current.stageElapsed / tailMs, 0f, 1f)
                    engine.globalOpacity = ParticleEngine.PROCESSING_OPACITY * (1f - t) * (1f - t)
                }
                if (current.stageElapsed >= tailMs) {
                    val done = current.onDone
                    current.onDone = null
                    run = null
                    engine.phaseName = ParticlePhase.IDLE
                    done?.invoke()
                }
            }
        }
    }

    internal companion object {
        const val RING_GATHER_MIN_MS = 240f
        const val RING_GATHER_MAX_MS = 720f
        const val RING_SPIN_MS = 500f
        const val RING_TAIL_MS = 520f
        const val FADE_TAIL_MS = 760f
        const val RING_GLOW_SCALE = 0.7f
        const val IMPLODE_MS = 150f
        const val CONVERGENCE_THRESHOLD = 0.92f
    }
}
