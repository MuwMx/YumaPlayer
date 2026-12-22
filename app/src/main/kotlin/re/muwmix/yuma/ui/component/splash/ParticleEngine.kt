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
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class ParticleEngine(
    initialTier: ParticleTier = ParticleTier.MEDIUM,
    savedCeiling: ParticleTier = ParticleTier.HIGH,
    onSaveTier: ((tier: ParticleTier, ceiling: ParticleTier?) -> Unit)? = null,
    private val onFlash: ((Float) -> Unit)? = null,
) {
    private val renderer = ParticleRenderer()
    private val particles = ArrayList<Particle>(64)
    private val membersScratch = ArrayList<Particle>(32)
    private var components: List<List<Particle>> = emptyList()
    private var layout: ShapeLayout? = null
    private val ripples = ArrayList<Ripple>(RIPPLE_MAX_COUNT)

    private var quality: ParticleQualityPreset = ParticleQuality.preset(initialTier)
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
        private set
    var screenFlash: Float = 0f
        private set
    private var flashShown = 0f

    private var timeSec = 0f
    private var formStrength = 0f
    private var globalOpacity = 0f
    private var unboundedFrames = 0f
    private var pulseWave = 0f
    private var focusShift = 0f
    private var memberCount = 0
    private var skipFrame = false
    private var currentNowMs = 0.0

    private var ringRun: RingRun? = null
    private var crossRun: CrossRun? = null
    private var ringCache = FloatArray(0)
    private var ringCacheAngle = Float.NaN
    private var ringCacheRadius = Float.NaN

    var isStarted: Boolean = false
        private set

    val hasActiveRun: Boolean
        get() = ringRun != null || crossRun != null

    val isPrewarmReady: Boolean
        get() =
            (phaseName == ParticlePhase.RING && ringRun?.stage == RingStage.SPIN) ||
                    (phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW)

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
        val floaters = quality.floaters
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
            var extra = currentFloaters - preset.floaters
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

    private fun relayoutCross(rematch: Boolean) {
        var count = 0
        for (i in particles.indices) {
            if (particles[i].isMember) count++
        }
        if (count == 0) return
        val newLayout = ParticleFormations.buildCrossLayout(count, widthDp, heightDp)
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

    private fun cancelRuns() {
        ringRun?.let { prev ->
            ringRun = null
            prev.onDone?.invoke()
            prev.onDone = null
        }
        crossRun?.let { prev ->
            crossRun = null
            prev.onDone?.invoke()
            prev.onDone = null
        }
    }

    fun playRing(
        xDp: Float = widthDp * 0.5f,
        yDp: Float = heightDp * 0.5f,
        onBurst: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        cancelRuns()
        screenFlash = 0f

        val startAngle = Random.nextFloat() * TWO_PI
        val members = ParticleFormations.selectNearestMembers(
            particles = particles,
            memberLimit = quality.members,
            cx = xDp,
            cy = yDp,
            outMembers = membersScratch,
        )
        memberCount = members.size
        ParticleFormations.assignRingOrder(members, xDp, yDp, startAngle)

        ringCacheAngle = Float.NaN
        ringCacheRadius = Float.NaN
        ringRun = RingRun(xDp, yDp, startAngle, onBurst, onDone)
        phaseName = ParticlePhase.RING
    }

    fun playCross(
        onBurst: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
    ) {
        cancelRuns()
        screenFlash = 0f
        pulseWave = 0f

        val cx = widthDp * 0.5f
        val cy = heightDp * 0.5f + focusShift
        memberCount = ParticleFormations.selectNearestMembers(
            particles = particles,
            memberLimit = quality.members,
            cx = cx,
            cy = cy,
            outMembers = membersScratch,
        ).size
        if (particles.isNotEmpty()) {
            relayoutCross(rematch = true)
        }
        crossRun = CrossRun(onBurst, onDone)
        phaseName = ParticlePhase.CROSS
    }

    fun burstCross(onBurst: (() -> Unit)? = null) {
        val currentLayout = layout ?: return
        val run = crossRun
        if (run != null && run.stage != CrossStage.TAIL) {
            run.stage = CrossStage.TAIL
            run.stageElapsed = 0f
            val cb = onBurst ?: run.onBurst
            run.onBurst = null
            formStrength = 0f
            triggerBurst(currentLayout.centerX, currentLayout.centerY, 0f, 0f)
            cb?.invoke()
            return
        }
        formStrength = 0f
        triggerBurst(currentLayout.centerX, currentLayout.centerY, 0f, 0f)
        phaseName = ParticlePhase.IDLE
        onBurst?.invoke()
    }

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

    private fun triggerBurst(originX: Float, originY: Float, angleOffset: Float, swirlCarry: Float) {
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

    private fun ringRadius(): Float = max(30f, min(widthDp, heightDp) * 0.072f)

    private fun ringSlots(cx: Float, cy: Float, radius: Float, angle: Float): FloatArray {
        if (ringCache.size == memberCount * 2 && ringCacheAngle == angle && ringCacheRadius == radius) {
            return ringCache
        }
        ringCacheAngle = angle
        ringCacheRadius = radius
        ringCache = ParticleFormations.fillRingSlots(ringCache, memberCount, cx, cy, radius, angle)
        return ringCache
    }

    private fun ringSettledRatio(run: RingRun): Float {
        val radius = ringRadius()
        val ring = ringSlots(run.x, run.y, radius, run.angle)
        val tol = max(22f, radius * 0.38f)
        val tolSq = tol * tol
        var total = 0
        var settled = 0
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

    private fun crossSettledRatio(): Float {
        val currentLayout = layout ?: return 1f
        val tol = max(18f, currentLayout.height * 0.11f)
        val tolSq = tol * tol
        var total = 0
        var settled = 0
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

    private fun tickPhase(dtMs: Float, step: Float) {
        when (phaseName) {
            ParticlePhase.IDLE -> {
                formStrength = max(0f, formStrength - 0.03f * step)
                globalOpacity += clamp(IDLE_OPACITY - globalOpacity, -0.015f * step, 0.015f * step)
                screenFlash = max(0f, screenFlash - 0.014f * step)
            }
            ParticlePhase.CROSS -> tickCross(dtMs, step)
            ParticlePhase.RING -> tickRing(dtMs, step)
        }
    }

    private fun tickCross(dtMs: Float, step: Float) {
        val run = crossRun ?: run {
            phaseName = ParticlePhase.IDLE
            return
        }
        run.stageElapsed += dtMs
        globalOpacity = min(PROCESSING_OPACITY, globalOpacity + 0.035f * step)

        when (run.stage) {
            CrossStage.GATHER -> {
                run.gatherElapsed += dtMs
                run.implodeProgress = 0f
                formStrength = smoothstep(0f, 1f, min(1f, run.gatherElapsed / 320f))
                if (
                    (run.gatherElapsed >= CROSS_GATHER_MIN_MS && crossSettledRatio() >= CONVERGENCE_THRESHOLD) ||
                    run.gatherElapsed >= CROSS_GATHER_MAX_MS
                ) {
                    run.stage = CrossStage.SHOW
                    run.stageElapsed = 0f
                    pulseWave = 0f
                }
            }
            CrossStage.SHOW -> {
                run.implodeProgress = 0f
                formStrength = 0.94f + sin(timeSec * 1.6f) * 0.06f
                pulseWave = (pulseWave + 0.16f * step) % max(1, memberCount)
                if (run.stageElapsed >= CROSS_SHOW_MS) {
                    run.stage = CrossStage.TAIL
                    run.stageElapsed = 0f
                    run.implodeProgress = 0f
                    formStrength = 0f
                    val currentLayout = layout
                    if (currentLayout != null) {
                        triggerBurst(currentLayout.centerX, currentLayout.centerY, 0f, 0f)
                    }
                    val cb = run.onBurst
                    run.onBurst = null
                    cb?.invoke()
                }
            }
            CrossStage.TAIL -> {
                formStrength = 0f
                screenFlash = max(0f, screenFlash - 0.014f * step)
                if (run.stageElapsed >= CROSS_TAIL_MS) {
                    val done = run.onDone
                    run.onDone = null
                    crossRun = null
                    phaseName = ParticlePhase.IDLE
                    done?.invoke()
                }
            }
        }
    }

    private fun tickRing(dtMs: Float, step: Float) {
        val run = ringRun ?: run {
            phaseName = ParticlePhase.IDLE
            return
        }
        run.stageElapsed += dtMs
        globalOpacity = min(PROCESSING_OPACITY, globalOpacity + 0.035f * step)

        when (run.stage) {
            RingStage.GATHER -> {
                run.gatherElapsed += dtMs
                run.implodeProgress = 0f
                formStrength = smoothstep(0f, 1f, min(1f, run.gatherElapsed / 260f))
                run.angle += 0.08f * step
                run.spinRatio = 0f
                if (
                    (run.gatherElapsed >= RING_GATHER_MIN_MS && ringSettledRatio(run) >= CONVERGENCE_THRESHOLD) ||
                    run.gatherElapsed >= RING_GATHER_MAX_MS
                ) {
                    run.stage = RingStage.SPIN
                    run.stageElapsed = 0f
                }
            }
            RingStage.SPIN -> {
                val spinRatio = clamp(run.stageElapsed / RING_SPIN_MS, 0f, 1f)
                run.spinRatio = spinRatio
                run.implodeProgress = 0f
                formStrength = 1f
                run.angle += (0.12f + spinRatio * 0.16f) * step
                if (run.stageElapsed >= RING_SPIN_MS) {
                    run.stage = RingStage.IMPLODE
                    run.stageElapsed = 0f
                }
            }
            RingStage.IMPLODE -> {
                val p = clamp(run.stageElapsed / IMPLODE_MS, 0f, 1f)
                run.implodeProgress = p
                run.spinRatio = 1f
                formStrength = 1f
                run.angle += (0.28f + p * 0.14f) * step
                if (run.stageElapsed >= IMPLODE_MS) {
                    run.stage = RingStage.TAIL
                    run.stageElapsed = 0f
                    run.spinRatio = 0f
                    run.implodeProgress = 0f
                    formStrength = 0f
                    triggerBurst(run.x, run.y, run.angle, 0.22f)
                    val cb = run.onBurst
                    run.onBurst = null
                    cb?.invoke()
                }
            }
            RingStage.TAIL -> {
                formStrength = 0f
                screenFlash = max(0f, screenFlash - 0.014f * step)
                if (run.stageElapsed >= RING_TAIL_MS) {
                    val done = run.onDone
                    run.onDone = null
                    ringRun = null
                    phaseName = ParticlePhase.IDLE
                    done?.invoke()
                }
            }
        }
    }

    private fun stepSimulation(step: Float, nowMs: Double) {
        val currentLayout = layout ?: return
        val isPreBurstRing = phaseName == ParticlePhase.RING && ringRun != null && ringRun?.stage != RingStage.TAIL
        val isPreBurstCross = phaseName == ParticlePhase.CROSS && crossRun != null && crossRun?.stage != CrossStage.TAIL
        val isImploding = phaseName == ParticlePhase.RING && ringRun?.stage == RingStage.IMPLODE
        val isForming = isPreBurstRing || isPreBurstCross || formStrength > 0.2f
        val wave =
            if (phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW && formStrength > 0.5f) {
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
                    run != null -> 0.3f
                    isCrossGather -> 0.21f
                    else -> 0.14f
                }
            val activeRingRadius =
                if (run != null) {
                    if (isRingImplode) ringRadius() * (1f - run.implodeProgress).pow(1.8f) else ringRadius()
                } else {
                    0f
                }
            val activeRingSlots =
                if (run != null) ringSlots(run.x, run.y, activeRingRadius, run.angle) else null

            ParticlePhysics.applyFormationForces(
                particles = particles,
                layout = currentLayout,
                ringSlots = activeRingSlots,
                springK = springBase * formStrength,
                isCrossShow = phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW,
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

        val isPreBurstRing = phaseName == ParticlePhase.RING && ringRun != null && ringRun?.stage != RingStage.TAIL
        val isPreBurstCross = phaseName == ParticlePhase.CROSS && crossRun != null && crossRun?.stage != CrossStage.TAIL
        val wave =
            if (phaseName == ParticlePhase.CROSS && crossRun?.stage == CrossStage.SHOW && formStrength > 0.5f) {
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

        val ringSpinBoost = if (isPreBurstRing) (ringRun?.spinRatio ?: 0f) * 0.26f else 0f
        val implodeBoost =
            if (phaseName == ParticlePhase.RING && ringRun?.stage == RingStage.IMPLODE) {
                (ringRun?.implodeProgress ?: 0f) * 0.3f
            } else {
                0f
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
            globalOpacity = globalOpacity,
            formStrength = formStrength,
            wideHalo = quality.wideHalo,
            isPreBurstRing = isPreBurstRing,
            ringGlowScale = RING_GLOW_SCALE,
            ringSpinBoost = ringSpinBoost,
            implodeBoost = implodeBoost,
            wave = wave,
            memberCount = memberCount,
        )

        if (formStrength > 0.18f) {
            if (isPreBurstRing) {
                ringRun?.let { run ->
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
                        radius = ringRadius() * (2.15f + ringSpinBoost * 0.9f) * shrink,
                        alphaScale = RING_GLOW_SCALE,
                    )
                }
            } else if (isPreBurstCross) {
                renderer.drawFormationGlow(
                    canvas = canvas,
                    glowSprite = sprites.glowSprite,
                    formStrength = formStrength,
                    cx = currentLayout.centerX,
                    cy = currentLayout.centerY,
                    radius = currentLayout.height * 0.9f,
                    alphaScale = 1f,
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

    private companion object {
        const val VANISH_Y_RATIO = 0.46f
        const val RING_GATHER_MIN_MS = 240f
        const val RING_GATHER_MAX_MS = 720f
        const val RING_SPIN_MS = 500f
        const val RING_TAIL_MS = 520f
        const val RING_GLOW_SCALE = 0.7f

        const val CROSS_GATHER_MIN_MS = 320f
        const val CROSS_GATHER_MAX_MS = 840f
        const val CROSS_SHOW_MS = 680f
        const val CROSS_TAIL_MS = 520f

        const val IMPLODE_MS = 150f
        const val CONVERGENCE_THRESHOLD = 0.92f
        const val BURST_FLASH_PEAK = 0.16f
        const val UNBOUNDED_FRAMES = 95f
        const val PROCESSING_OPACITY = 0.92f
        const val IDLE_OPACITY = 0.74f
        const val RIPPLE_MAX_COUNT = 6
    }
}