/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import android.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

class ParticleEngine(
    initialTier: ParticleTier = ParticleTier.MEDIUM,
    savedCeiling: ParticleTier = ParticleTier.HIGH,
    onSaveTier: ((tier: ParticleTier, ceiling: ParticleTier?) -> Unit)? = null,
    private val onFlash: ((Float) -> Unit)? = null,
    private val includeFloaters: Boolean = true,
) {
    private val renderer = ParticleRenderer()
    internal val particles = ArrayList<Particle>(64)
    internal val membersScratch = ArrayList<Particle>(32)
    private var components: List<List<Particle>> = emptyList()
    internal var layout: ShapeLayout? = null
    private val ripples = ArrayList<Ripple>(RIPPLE_MAX_COUNT)

    internal var quality: ParticleQualityPreset = ParticleQuality.preset(initialTier)
    private val tierWatch = TierWatcher(initialTier, savedCeiling, onSaveTier)

    private var cachedAccentArgb: Int = 0
    private var sprites: ParticleSpriteSet = ParticleSprites.build(ParticleSprites.FallbackAccent).also {
        cachedAccentArgb = ParticleSprites.FallbackAccent.toArgb()
    }
    private var coreR = 255
    private var coreG = 255
    private var coreB = 255
    private var flashR = 255
    private var flashG = 255
    private var flashB = 255

    var widthDp: Float = 0f
        private set
    var heightDp: Float = 0f
        private set
    private var vanishX = 0f
    private var vanishY = 0f

    var phaseName: ParticlePhase = ParticlePhase.IDLE
        internal set
    var screenFlash: Float = 0f
        internal set
    private var flashShown = 0f

    internal var timeSec = 0f
    internal var formStrength = 0f
    internal var globalOpacity = 0f
    private var backgroundBrightness: Float = 1f
    private var brightnessBlend: Float = 1f
    internal var activeStaticShape: ParticleShape = ParticleShape.CROSS
    private var unboundedFrames = 0f
    internal var pulseWave = 0f
    internal var focusShift = 0f
    internal var memberCount = 0
    private var skipFrame = false
    private var currentNowMs = 0.0

    private val ringController = ParticleRingController(this)
    private val crossController = ParticleCrossController(this)

    var isStarted: Boolean = false
        private set

    val hasActiveRun: Boolean
        get() = ringController.run != null || crossController.run != null

    val isPrewarmReady: Boolean
        get() =
            (phaseName == ParticlePhase.RING && ringController.run?.stage == RingStage.SPIN) ||
                    (phaseName == ParticlePhase.CROSS && crossController.run?.stage == CrossStage.SHOW)

    fun setColors(
        accentColor: Color,
        coreColor: Color = Color.White,
        flashColor: Color = Color.White,
    ) {
        val nextAccentArgb = accentColor.toArgb()
        if (nextAccentArgb != cachedAccentArgb) {
            cachedAccentArgb = nextAccentArgb
            sprites = ParticleSprites.build(accentColor)
        }
        val cArgb = coreColor.toArgb()
        coreR = android.graphics.Color.red(cArgb)
        coreG = android.graphics.Color.green(cArgb)
        coreB = android.graphics.Color.blue(cArgb)

        val fArgb = flashColor.toArgb()
        flashR = android.graphics.Color.red(fArgb)
        flashG = android.graphics.Color.green(fArgb)
        flashB = android.graphics.Color.blue(fArgb)
    }

    fun setBackgroundBrightness(brightness: Float) {
        backgroundBrightness = brightness.coerceIn(0.15f, 2f)
    }

    fun start(wDp: Float, hDp: Float) {
        resize(wDp, hDp)
        if (isStarted || widthDp <= 0f || heightDp <= 0f) return
        isStarted = true
        spawn()
        phaseName = ParticlePhase.IDLE
        currentNowMs = System.nanoTime() / 1_000_000.0
    }

    fun resize(wDp: Float, hDp: Float) {
        if (wDp <= 0f || hDp <= 0f) return
        if (abs(wDp - widthDp) < 2f && abs(hDp - heightDp) < 2f) return
        widthDp = wDp
        heightDp = hDp
        vanishX = wDp * 0.5f
        vanishY = hDp * VANISH_Y_RATIO
        if (particles.isNotEmpty()) {
            relayoutCross(rematch = false)
        }
    }

    private fun spawn() {
        val members = quality.members
        val floaters = if (includeFloaters) quality.floaters else 0
        layout = ParticleFormations.buildCrossLayout(members, widthDp, heightDp)
        particles.clear()
        for (i in 0 until members + floaters) {
            val p = ParticlePhysics.createParticle(
                x = Random.nextFloat() * widthDp,
                y = Random.nextFloat() * heightDp,
                vx = (Random.nextFloat() - 0.5f) * 0.4f,
                vy = (Random.nextFloat() - 0.5f) * 0.4f,
                depth = 0.15f + Random.nextFloat() * 0.85f,
                seed = Random.nextFloat(),
            )
            p.isMember = i < members
            particles.add(p)
        }
        particles.sortBy { it.depth }
        memberCount = ParticleFormations.selectNearestMembers(
            particles = particles,
            memberLimit = members,
            cx = widthDp * 0.5f,
            cy = heightDp * 0.5f,
            outMembers = membersScratch,
        ).size
        applyLayout()
    }

    private fun applyLayout() {
        val currentLayout = layout ?: return
        membersScratch.clear()
        for (i in particles.indices) {
            if (particles[i].isMember) membersScratch.add(particles[i])
        }
        val assignment = ParticleFormations.matchSlots(membersScratch, currentLayout.slots)
        val byComp = LinkedHashMap<Int, ArrayList<Pair<Particle, Int>>>()

        for (i in membersScratch.indices) {
            val slotIdx = assignment[i]
            if (slotIdx < 0 || slotIdx >= currentLayout.slots.size) continue
            val slot = currentLayout.slots[slotIdx]
            val p = membersScratch[i]
            p.targetX = slot.x
            p.targetY = slot.y
            val bucket = byComp.getOrPut(slot.comp) { ArrayList() }
            bucket.add(p to slot.order)
        }

        components = byComp.values.map { list ->
            list.sortBy { it.second }
            list.map { it.first }
        }
        memberCount = membersScratch.size

        var ringIdx = 0
        for (ci in components.indices) {
            val comp = components[ci]
            for (i in comp.indices) {
                comp[i].ring = ringIdx++
            }
        }
    }

    private fun applyTier(tier: ParticleTier) {
        val preset = ParticleQuality.preset(tier)
        quality = preset
        if (particles.isNotEmpty()) {
            var currentFloaters = 0
            for (i in particles.indices) {
                if (!particles[i].isMember) currentFloaters++
            }
            val targetFloaters = if (includeFloaters) preset.floaters else 0
            var extra = currentFloaters - targetFloaters
            if (extra > 0) {
                val it = particles.iterator()
                while (it.hasNext() && extra > 0) {
                    if (!it.next().isMember) {
                        it.remove()
                        extra--
                    }
                }
            }
        }
    }

    internal fun relayoutCross(rematch: Boolean) {
        var count = 0
        for (i in particles.indices) {
            if (particles[i].isMember) count++
        }
        if (count == 0) return
        crossController.clearBaseTargets()
        val newLayout = ParticleFormations.buildStaticLayout(activeStaticShape, count, widthDp, heightDp)
        if (focusShift != 0f) ParticleFormations.shiftLayoutY(newLayout, focusShift)
        layout = newLayout

        if (!rematch && components.isNotEmpty()) {
            var slotIdx = 0
            for (ci in components.indices) {
                val comp = components[ci]
                for (i in comp.indices) {
                    if (slotIdx >= newLayout.slots.size) break
                    val slot = newLayout.slots[slotIdx++]
                    comp[i].targetX = slot.x
                    comp[i].targetY = slot.y
                }
            }
            return
        }
        applyLayout()
    }

    internal fun cancelRuns() {
        ringController.cancel()
        crossController.cancel()
    }

    fun playRing(
        xDp: Float = widthDp * 0.5f,
        yDp: Float = heightDp * 0.5f,
        onBurst: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        fadeOutOnTail: Boolean = false,
    ) = ringController.playRing(xDp, yDp, onBurst, onDone, fadeOutOnTail)

    fun playCross(
        onBurst: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        fadeOutOnTail: Boolean = false,
    ) = crossController.playCross(onBurst, onDone, fadeOutOnTail)

    fun playShape(
        shape: ParticleShape,
        fadeOutOnTail: Boolean = false,
        onBurst: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        if (shape == ParticleShape.RING) {
            ringController.playRing(widthDp * 0.5f, heightDp * 0.5f, onBurst, onDone, fadeOutOnTail)
        } else {
            activeStaticShape = shape
            crossController.playCross(onBurst, onDone, fadeOutOnTail)
        }
    }

    fun burstCross(onBurst: (() -> Unit)? = null) = crossController.burstCross(onBurst)

    fun release() {
        screenFlash = 0f
        cancelRuns()
        formStrength = 0f
        phaseName = ParticlePhase.IDLE
        syncFlash()
    }

    fun focus(ratio: Float) {
        val currentLayout = layout ?: return
        val targetShift = heightDp * ratio
        val dy = targetShift - focusShift
        if (abs(dy) < 0.5f) return
        focusShift = targetShift
        ParticleFormations.shiftLayoutY(currentLayout, dy)
        for (i in particles.indices) {
            if (particles[i].isMember) particles[i].targetY += dy
        }
        crossController.shiftBaseTargets(dy)
    }

    fun ripple(xDp: Float, yDp: Float, strength: Float = 1f) {
        if (ripples.size >= RIPPLE_MAX_COUNT) return
        val ts = System.nanoTime() / 1_000_000.0
        ripples.add(Ripple(xDp, yDp, strength, ts))
    }

    /**
     * Advances simulation by one frame. Returns false if skipped for LOW-tier idle throttling.
     */
    fun update(dtMsRaw: Float, nowMs: Double = System.nanoTime() / 1_000_000.0): Boolean {
        if (!isStarted || widthDp <= 0f || heightDp <= 0f) return false
        val dtMs = dtMsRaw.coerceIn(1f, 50f)
        val step = clamp(dtMs / 16.67f, 0.05f, 2.5f)

        if (
            quality.tier == ParticleTier.LOW &&
            phaseName == ParticlePhase.IDLE &&
            ripples.isEmpty()
        ) {
            skipFrame = !skipFrame
            if (skipFrame) return false
        }

        currentNowMs = nowMs
        timeSec += dtMs * 0.001f

        val downgrade = tierWatch.add(dtMs)
        if (downgrade != null) applyTier(downgrade)

        tickPhase(dtMs, step)
        stepSimulation(step, nowMs)
        syncFlash()
        return true
    }

    internal fun triggerBurst(originX: Float, originY: Float, angleOffset: Float, swirlCarry: Float) {
        unboundedFrames = UNBOUNDED_FRAMES
        screenFlash = BURST_FLASH_PEAK
        ParticlePhysics.detonateParticles(
            particles = particles,
            originX = originX,
            originY = originY,
            w = widthDp,
            h = heightDp,
            memberCount = memberCount,
            angleOffset = angleOffset,
            swirlCarry = swirlCarry,
        )
    }

    private fun tickPhase(dtMs: Float, step: Float) {
        val targetBrightness = if (hasActiveRun) 1f else backgroundBrightness
        brightnessBlend += clamp(targetBrightness - brightnessBlend, -0.025f * step, 0.025f * step)
        when (phaseName) {
            ParticlePhase.IDLE -> {
                formStrength = max(0f, formStrength - 0.03f * step)
                globalOpacity += clamp(IDLE_OPACITY - globalOpacity, -0.015f * step, 0.015f * step)
                screenFlash = max(0f, screenFlash - 0.014f * step)
            }
            ParticlePhase.CROSS -> crossController.tickCross(dtMs, step)
            ParticlePhase.RING -> ringController.tickRing(dtMs, step)
        }
    }

    private fun stepSimulation(step: Float, nowMs: Double) {
        val currentLayout = layout ?: return
        val ringRun = ringController.run
        val crossRun = crossController.run
        val isPreBurstRing = phaseName == ParticlePhase.RING && ringRun != null && ringRun.stage != RingStage.TAIL
        val isPreBurstCross = phaseName == ParticlePhase.CROSS && crossRun != null && crossRun.stage != CrossStage.TAIL
        val isCrossAnticipating = crossController.isAnticipating
        val isImploding = (phaseName == ParticlePhase.RING && ringRun?.stage == RingStage.IMPLODE) || isCrossAnticipating
        val isForming = isPreBurstRing || isPreBurstCross || formStrength > 0.2f
        val wave =
            if (phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW && !isCrossAnticipating && formStrength > 0.5f) {
                pulseWave
            } else {
                -1f
            }

        ParticlePhysics.applyCruise(particles, vanishX, vanishY, widthDp, heightDp, step, isForming)

        if (formStrength > 0.01f) {
            val run = if (isPreBurstRing) ringRun else null
            val isRingImplode = run?.stage == RingStage.IMPLODE
            val isCrossGather = phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.GATHER
            val springBase =
                when {
                    isRingImplode -> 0.44f
                    isCrossAnticipating -> 0.38f
                    run != null -> 0.3f
                    isCrossGather -> 0.21f
                    else -> 0.14f
                }
            val activeRingRadius =
                if (run != null) {
                    if (isRingImplode) {
                        ringController.ringRadius() * (1f - run.implodeProgress).pow(1.8f)
                    } else {
                        ringController.ringRadius()
                    }
                } else {
                    0f
                }
            val activeRingSlots =
                if (run != null) ringController.ringSlots(run.x, run.y, activeRingRadius, run.angle) else null

            ParticlePhysics.applyFormationForces(
                particles = particles,
                layout = currentLayout,
                ringSlots = activeRingSlots,
                springK = springBase * formStrength,
                isCrossShow = phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW && !isCrossAnticipating,
                isCrossImplode = false,
                crossImplodeProgress = crossRun?.implodeProgress ?: 0f,
                time = timeSec,
                wave = wave,
                memberCount = memberCount,
            )
        }

        ParticlePhysics.applyRipples(particles, ripples, nowMs)

        val wrap = unboundedFrames <= 0f
        if (unboundedFrames > 0f) unboundedFrames -= step

        val diag = hypot(widthDp, heightDp)
        val gatherMaxSpeed = clamp(diag / 52f, 16f, 38f)
        val burstMaxSpeed = clamp(diag * 0.022f, 24f, 46f)
        val dampBound = (if (isImploding) 0.74f else 0.8f).pow(step)
        val dampBurst = 0.946f.pow(step)
        val dampFree = 0.972f.pow(step)
        val boundLimit = if (isImploding) max(gatherMaxSpeed, 30f) else gatherMaxSpeed
        val zoomEase = 1f - 0.95f.pow(step)

        for (i in particles.indices) {
            val p = particles[i]
            val bound = isForming && p.isMember
            val damping =
                when {
                    bound -> dampBound
                    p.burstEnergy > 0.25f -> dampBurst
                    else -> dampFree
                }
            ParticlePhysics.stepParticle(
                p = p,
                w = widthDp,
                h = heightDp,
                time = timeSec,
                bound = bound,
                wrap = wrap,
                boundMaxSpeed = boundLimit,
                burstMaxSpeed = burstMaxSpeed,
                step = step,
                damping = damping,
            )
            if (p.zoom != 1f) {
                p.zoom = if (abs(1f - p.zoom) < 0.01f) 1f else p.zoom + (1f - p.zoom) * zoomEase
            }
        }
    }

    fun render(
        canvas: Canvas,
        density: Float,
        drawFlashOverlay: Boolean = true,
    ) {
        val currentLayout = layout ?: return
        if (!isStarted || widthDp <= 0f || heightDp <= 0f) return

        val ringRun = ringController.run
        val crossRun = crossController.run
        val isPreBurstRing = phaseName == ParticlePhase.RING && ringRun != null && ringRun.stage != RingStage.TAIL
        val isPreBurstCross = phaseName == ParticlePhase.CROSS && crossRun != null && crossRun.stage != CrossStage.TAIL
        val isCrossAnticipating = crossController.isAnticipating
        val wave =
            if (phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW && !isCrossAnticipating && formStrength > 0.5f) {
                pulseWave
            } else {
                -1f
            }

        val saveCount = canvas.save()
        canvas.scale(density, density)

        if (isPreBurstCross && formStrength > 0.05f) {
            renderer.drawFormationLinks(
                canvas = canvas,
                components = components,
                layout = currentLayout,
                sprites = sprites,
                formStrength = formStrength,
                wave = wave,
                memberCount = memberCount,
                fadeMultiplier = 1f,
            )
        }

        val ringSpinBoost = if (isPreBurstRing) ringRun.spinRatio * 0.26f else 0f
        val implodeBoost =
            when {
                phaseName == ParticlePhase.RING && ringRun?.stage == RingStage.IMPLODE ->
                    ringRun.implodeProgress * 0.3f
                isPreBurstCross ->
                    crossRun.implodeProgress * 0.2f
                else -> 0f
            }

        renderer.renderParticles(
            canvas = canvas,
            particles = particles,
            sprites = sprites,
            coreR = coreR,
            coreG = coreG,
            coreB = coreB,
            ripples = ripples,
            nowMs = currentNowMs,
            w = widthDp,
            h = heightDp,
            vanishX = vanishX,
            vanishY = vanishY,
            globalOpacity = (globalOpacity * brightnessBlend).coerceIn(0f, 1f),
            formStrength = formStrength,
            wideHalo = quality.wideHalo,
            isPreBurstRing = isPreBurstRing,
            ringGlowScale = ParticleRingController.RING_GLOW_SCALE,
            ringSpinBoost = ringSpinBoost,
            implodeBoost = implodeBoost,
            wave = wave,
            memberCount = memberCount,
        )

        if (formStrength > 0.18f) {
            if (isPreBurstRing) {
                ringRun.let { run ->
                    val shrink =
                        if (run.stage == RingStage.IMPLODE) {
                            max(0.28f, 1f - run.implodeProgress * 0.72f)
                        } else {
                            1f
                        }
                    renderer.drawFormationGlow(
                        canvas = canvas,
                        glowSprite = sprites.glowSprite,
                        formStrength = formStrength,
                        cx = run.x,
                        cy = run.y,
                        radius = ringController.ringRadius() * (2.15f + ringSpinBoost * 0.9f) * shrink,
                        alphaScale = ParticleRingController.RING_GLOW_SCALE,
                    )
                }
            } else if (isPreBurstCross) {
                val squeeze = crossRun.implodeProgress
                renderer.drawFormationGlow(
                    canvas = canvas,
                    glowSprite = sprites.glowSprite,
                    formStrength = formStrength,
                    cx = currentLayout.centerX,
                    cy = currentLayout.centerY,
                    radius = currentLayout.height * (0.9f - squeeze * 0.14f),
                    alphaScale = 0.65f + squeeze * 0.16f,
                )
            }
        }

        if (drawFlashOverlay) {
            renderer.drawScreenFlash(canvas, widthDp, heightDp, flashR, flashG, flashB, screenFlash)
        }
        canvas.restoreToCount(saveCount)
    }

    private fun syncFlash() {
        val nextFlash = if (screenFlash > 0.003f) screenFlash else 0f
        if (nextFlash == flashShown) return
        flashShown = nextFlash
        onFlash?.invoke(nextFlash)
    }

    internal companion object {
        const val VANISH_Y_RATIO = 0.46f
        const val BURST_FLASH_PEAK = 0.16f
        const val UNBOUNDED_FRAMES = 95f
        const val PROCESSING_OPACITY = 0.80f
        const val IDLE_OPACITY = 0.74f
        const val RIPPLE_MAX_COUNT = 6
    }
}
