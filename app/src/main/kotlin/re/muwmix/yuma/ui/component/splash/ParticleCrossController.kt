/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class ParticleCrossController(
    private val engine: ParticleEngine,
) {
    var run: CrossRun? = null
        private set

    fun cancel() {
        run?.let { prev ->
            run = null
            prev.onDone?.invoke()
            prev.onDone = null
        }
    }

    fun playCross(
        onBurst: (() -> Unit)?,
        onDone: (() -> Unit)?,
        fadeOutOnTail: Boolean = false,
    ) {
        engine.cancelRuns()
        engine.screenFlash = 0f
        engine.pulseWave = 0f

        val cx = engine.widthDp * 0.5f
        val cy = engine.heightDp * 0.5f + engine.focusShift
        engine.memberCount = ParticleFormations.selectNearestMembers(
            particles = engine.particles,
            memberLimit = engine.quality.members,
            cx = cx,
            cy = cy,
            outMembers = engine.membersScratch,
        ).size
        if (engine.particles.isNotEmpty()) {
            engine.relayoutCross(rematch = true)
        }
        run = CrossRun(onBurst, onDone, fadeOutOnTail)
        engine.phaseName = ParticlePhase.CROSS
    }

    fun burstCross(onBurst: (() -> Unit)?) {
        val currentLayout = engine.layout ?: return
        val current = run
        if (current != null && current.stage != CrossStage.TAIL) {
            current.stage = CrossStage.TAIL
            current.stageElapsed = 0f
            val cb = onBurst ?: current.onBurst
            current.onBurst = null
            engine.formStrength = 0f
            engine.triggerBurst(currentLayout.centerX, currentLayout.centerY, 0f, 0f)
            cb?.invoke()
            return
        }
        engine.formStrength = 0f
        engine.triggerBurst(currentLayout.centerX, currentLayout.centerY, 0f, 0f)
        engine.phaseName = ParticlePhase.IDLE
        onBurst?.invoke()
    }

    private fun crossSettledRatio(): Float {
        val currentLayout = engine.layout ?: return 1f
        val tol = max(18f, currentLayout.height * 0.11f)
        val tolSq = tol * tol
        var total = 0
        var settled = 0
        val particles = engine.particles
        for (i in particles.indices) {
            val p = particles[i]
            if (!p.isMember) continue
            total++
            val dx = p.x - p.targetX
            val dy = p.y - p.targetY
            if (dx * dx + dy * dy <= tolSq) settled++
        }
        return if (total > 0) settled.toFloat() / total.toFloat() else 1f
    }

    fun tickCross(dtMs: Float, step: Float) {
        val current = run ?: run {
            engine.phaseName = ParticlePhase.IDLE
            return
        }
        current.stageElapsed += dtMs
        if (!(current.stage == CrossStage.TAIL && current.fadeOutOnTail)) {
            engine.globalOpacity = min(ParticleEngine.PROCESSING_OPACITY, engine.globalOpacity + 0.035f * step)
        }

        when (current.stage) {
            CrossStage.GATHER -> {
                current.gatherElapsed += dtMs
                current.implodeProgress = 0f
                engine.formStrength = smoothstep(0f, 1f, min(1f, current.gatherElapsed / 320f))
                if (
                    (current.gatherElapsed >= CROSS_GATHER_MIN_MS && crossSettledRatio() >= CONVERGENCE_THRESHOLD) ||
                    current.gatherElapsed >= CROSS_GATHER_MAX_MS
                ) {
                    current.stage = CrossStage.SHOW
                    current.stageElapsed = 0f
                    engine.pulseWave = 0f
                }
            }
            CrossStage.SHOW -> {
                current.implodeProgress = 0f
                engine.formStrength = 0.94f + sin(engine.timeSec * 1.6f) * 0.06f
                engine.pulseWave = (engine.pulseWave + 0.16f * step) % max(1, engine.memberCount)
                if (current.stageElapsed >= CROSS_SHOW_MS) {
                    current.stage = CrossStage.TAIL
                    current.stageElapsed = 0f
                    current.implodeProgress = 0f
                    engine.formStrength = 0f
                    val currentLayout = engine.layout
                    if (currentLayout != null) {
                        engine.triggerBurst(currentLayout.centerX, currentLayout.centerY, 0f, 0f)
                    }
                    val cb = current.onBurst
                    current.onBurst = null
                    cb?.invoke()
                }
            }
            CrossStage.TAIL -> {
                engine.formStrength = 0f
                engine.screenFlash = max(0f, engine.screenFlash - 0.014f * step)
                val tailMs = if (current.fadeOutOnTail) FADE_TAIL_MS else CROSS_TAIL_MS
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
        const val CROSS_GATHER_MIN_MS = 320f
        const val CROSS_GATHER_MAX_MS = 840f
        const val CROSS_SHOW_MS = 680f
        const val CROSS_TAIL_MS = 520f
        const val FADE_TAIL_MS = 760f
        const val CONVERGENCE_THRESHOLD = 0.92f
    }
}
