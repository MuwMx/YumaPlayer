/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal object ParticlePhysics {
    private const val NOISE_TIME_SCALE = 0.05f
    private const val NOISE_SPACE_SCALE = 0.0022f
    private const val DRIFT_FORCE = 0.019f
    private const val IDLE_SPEED_BASE = 0.7f
    private const val IDLE_SPEED_DEPTH = 0.55f
    private const val RARE_CHANCE = 0.055f
    private const val CRUISE_STRENGTH = 0.0016f

    private const val RIPPLE_SPEED = 250f
    private const val RIPPLE_DECAY = 0.62f
    private const val RIPPLE_RADIUS = 72f
    private const val RIPPLE_MAX_AGE_MS = 1700.0

    fun createParticle(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        depth: Float,
        seed: Float,
    ): Particle {
        val s = seed.toDouble()
        val c = abs((sin(s * 127.1) * 43758.5453) % 1.0).toFloat()
        val f = abs((sin(s * 311.7 + 74.7) * 43758.5453) % 1.0).toFloat()
        val rare = c < RARE_CHANCE
        val radius = (1.1f + depth * 3.4f + f * 1.5f) * (if (rare) 1.48f else 1f)

        return Particle(
            x = x,
            y = y,
            vx = vx,
            vy = vy,
            depth = depth,
            seed = seed,
            baseRadius = radius,
            radius = radius,
            phase = seed * TWO_PI,
            pulse = 0.35f + f * 0.9f,
            breath = 0.06f + c * 0.22f,
            lum = (0.55f + f * 0.55f) * (if (rare) 1.5f else 1f),
            z = 1f / (0.3f + depth),
        )
    }

    fun wavePulse(idx: Int, wave: Float, memberCount: Int): Float {
        var d = abs(idx - wave)
        val half = memberCount * 0.5f
        if (d > half) d = memberCount - d
        return if (d < 2f) smoothstep(0f, 1f, 1f - d * 0.5f) else 0f
    }

    fun stepParticle(
        p: Particle,
        w: Float,
        h: Float,
        time: Float,
        bound: Boolean,
        wrap: Boolean,
        boundMaxSpeed: Float,
        burstMaxSpeed: Float,
        step: Float,
        damping: Float,
    ) {
        if (!bound) {
            val angle =
                flowNoise(
                    (p.x + p.y * 0.7f) * NOISE_SPACE_SCALE,
                    time * NOISE_TIME_SCALE,
                    p.seed,
                ) * PI.toFloat()
            val force = DRIFT_FORCE * (0.4f + p.depth * 0.6f)
            p.ax += cos(angle) * force
            p.ay += sin(angle) * force
        }

        p.vx = (p.vx + p.ax * step) * damping
        p.vy = (p.vy + p.ay * step) * damping
        p.ax = 0f
        p.ay = 0f

        val idleMax = IDLE_SPEED_BASE + p.depth * IDLE_SPEED_DEPTH
        val maxSpeed =
            when {
                bound -> boundMaxSpeed
                p.burstEnergy > 0.02f -> max(idleMax, burstMaxSpeed * (0.35f + p.burstEnergy * 0.65f))
                wrap -> idleMax
                else -> max(12f, burstMaxSpeed * 0.55f)
            }

        val speedSq = p.vx * p.vx + p.vy * p.vy
        if (speedSq > maxSpeed * maxSpeed) {
            val scale = maxSpeed / sqrt(speedSq)
            p.vx *= scale
            p.vy *= scale
        }

        p.x += p.vx * step
        p.y += p.vy * step
        p.radius = p.baseRadius * (1f + sin(time * p.pulse + p.phase) * p.breath)

        if (p.burstEnergy > 0f) {
            p.burstEnergy = max(0f, p.burstEnergy - 0.028f * step)
            if (p.burstEnergy <= 0.01f) p.burstEnergy = 0f
        }

        if (!wrap) return
        val pad = 48f
        if (p.x < -pad) p.x = w + pad
        else if (p.x > w + pad) p.x = -pad
        if (p.y < -pad) p.y = h + pad
        else if (p.y > h + pad) p.y = -pad
    }

    fun applyCruise(
        particles: List<Particle>,
        vanishX: Float,
        vanishY: Float,
        w: Float,
        h: Float,
        step: Float,
        forming: Boolean,
    ) {
        val rate = CRUISE_STRENGTH * step
        val pad = 30f

        for (i in particles.indices) {
            val p = particles[i]
            if (p.isMember && forming) continue
            if (p.burstEnergy > 0.05f) continue
            val scale = 1f + rate / p.z
            p.x = vanishX + (p.x - vanishX) * scale
            p.y = vanishY + (p.y - vanishY) * scale
            if (p.x < -pad || p.x > w + pad || p.y < -pad || p.y > h + pad) {
                p.x = Random.nextFloat() * w
                p.y = Random.nextFloat() * h
                p.z = 1f / (0.3f + p.depth)
                p.vx *= 0.2f
                p.vy *= 0.2f
                p.zoom = 0.05f
            }
        }
    }

    fun applyFormationForces(
        particles: List<Particle>,
        layout: ShapeLayout,
        ringSlots: FloatArray?,
        springK: Float,
        isCrossShow: Boolean,
        isCrossImplode: Boolean,
        crossImplodeProgress: Float,
        time: Float,
        wave: Float,
        memberCount: Int,
    ) {
        val swayY = if (isCrossShow) sin(time * 0.55f) * 5f else 0f
        val rot = if (isCrossShow) sin(time * 0.42f) * 0.042f else 0f
        val breath = if (isCrossShow) 1f + sin(time * 0.72f) * 0.045f else 1f
        val crossScale = if (isCrossImplode) (1f - crossImplodeProgress).pow(1.8f) else breath
        val cosR = cos(rot)
        val sinR = sin(rot)
        val cx = layout.centerX
        val cy = layout.centerY

        for (i in particles.indices) {
            val p = particles[i]
            if (!p.isMember) continue
            if (ringSlots != null) {
                val baseIdx = p.ring * 2
                if (baseIdx + 1 < ringSlots.size) {
                    p.ax += (ringSlots[baseIdx] - p.x) * springK
                    p.ay += (ringSlots[baseIdx + 1] - p.y) * springK
                }
                continue
            }

            var tx = p.targetX
            var ty = p.targetY
            if (isCrossShow || isCrossImplode) {
                val rx = (tx - cx) * crossScale
                val ry = (ty - cy) * crossScale
                tx = cx + rx * cosR - ry * sinR
                ty = cy + rx * sinR + ry * cosR + swayY

                if (isCrossShow && wave >= 0f) {
                    val wv = wavePulse(p.ring, wave, memberCount)
                    if (wv > 0f) {
                        val dx = p.x - cx
                        val dy = p.y - cy
                        val dist = hypot(dx, dy) + 0.1f
                        val push = wv * 0.3f
                        p.ax += (dx / dist) * push
                        p.ay += (dy / dist) * push
                    }
                }
            }

            p.ax += (tx - p.x) * springK
            p.ay += (ty - p.y) * springK
        }
    }

    fun detonateParticles(
        particles: List<Particle>,
        originX: Float,
        originY: Float,
        w: Float,
        h: Float,
        memberCount: Int,
        angleOffset: Float,
        swirlCarry: Float,
    ) {
        val diag = hypot(w, h)
        val basePower = clamp(diag * 0.0155f, 16f, 30f)
        val totalMembers = max(1, memberCount)

        for (i in particles.indices) {
            val p = particles[i]
            val dx = p.x - originX
            val dy = p.y - originY
            val dist = hypot(dx, dy)

            if (p.isMember) {
                val nx: Float
                val ny: Float
                if (dist > 14f) {
                    nx = dx / dist
                    ny = dy / dist
                } else {
                    val a =
                        (p.ring.toFloat() / totalMembers.toFloat()) * TWO_PI +
                                angleOffset +
                                (Random.nextFloat() - 0.5f) * 0.24f
                    nx = cos(a)
                    ny = sin(a)
                }

                val speed = basePower * (0.72f + Random.nextFloat() * 0.62f)
                val carryX = if (swirlCarry > 0f) p.vx * swirlCarry else 0f
                val carryY = if (swirlCarry > 0f) p.vy * swirlCarry else 0f
                p.vx = nx * speed + carryX + (Random.nextFloat() - 0.5f) * 1.8f
                p.vy = ny * speed + carryY + (Random.nextFloat() - 0.5f) * 1.8f
                p.burstEnergy = 1f
            } else {
                val safeDist = dist + 0.1f
                val falloff = clamp(1f - dist / (diag * 0.65f), 0.25f, 1f)
                val speed = basePower * (0.24f + Random.nextFloat() * 0.2f) * falloff
                p.vx += (dx / safeDist) * speed
                p.vy += (dy / safeDist) * speed
                p.burstEnergy = max(p.burstEnergy, 0.3f * falloff)
            }
        }
    }

    fun applyRipples(
        particles: List<Particle>,
        ripples: MutableList<Ripple>,
        nowMs: Double,
    ) {
        if (ripples.isEmpty()) return
        while (ripples.isNotEmpty() && nowMs - ripples[0].tsMs >= RIPPLE_MAX_AGE_MS) {
            ripples.removeAt(0)
        }
        for (ri in ripples.indices) {
            val r = ripples[ri]
            val age = ((nowMs - r.tsMs) * 0.001).toFloat()
            val front = age * RIPPLE_SPEED
            for (pi in particles.indices) {
                val p = particles[pi]
                val dist = hypot(p.x - r.x, p.y - r.y)
                val diff = abs(dist - front)
                if (diff >= RIPPLE_RADIUS || dist <= 1f) continue
                val push =
                    (1f - diff / RIPPLE_RADIUS) *
                            r.strength *
                            max(0f, 1f - age * RIPPLE_DECAY) *
                            0.38f
                p.ax += ((p.x - r.x) / dist) * push
                p.ay += ((p.y - r.y) / dist) * push
            }
        }
    }

    fun computeRipplePop(
        p: Particle,
        ripples: List<Ripple>,
        nowMs: Double,
    ): Float {
        var best = 0f
        for (ri in ripples.indices) {
            val r = ripples[ri]
            val age = ((nowMs - r.tsMs) * 0.001).toFloat()
            val front = age * RIPPLE_SPEED
            val dist = hypot(p.x - r.x, p.y - r.y)
            val diff = abs(dist - front)
            if (diff >= RIPPLE_RADIUS) continue
            val s =
                (1f - diff / RIPPLE_RADIUS) *
                        r.strength *
                        max(0f, 1f - age * RIPPLE_DECAY)
            if (s > best) best = s
        }
        return 1f + best * 1.1f
    }
}