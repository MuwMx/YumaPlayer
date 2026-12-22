/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val PARTICLE_LINK_BINS = 16
private const val HALO_ACCENT_MIX = 0.49f
private const val LINK_ACCENT_MIX = 0.41f
private const val GLOW_ACCENT_MIX = 0.63f

private fun argbInt(r: Int, g: Int, b: Int, alpha: Float): Int =
    android.graphics.Color.argb((alpha * 255f).roundToInt().coerceIn(0, 255), r, g, b)

private class SegmentBin(initialFloats: Int = 64) {
    var data = FloatArray(initialFloats)
    var size = 0

    fun clear() {
        size = 0
    }

    fun addSegment(x1: Float, y1: Float, x2: Float, y2: Float) {
        if (size + 4 > data.size) {
            data = data.copyOf(data.size * 2)
        }
        data[size++] = x1
        data[size++] = y1
        data[size++] = x2
        data[size++] = y2
    }
}

internal class ParticleSpriteSet(
    val linkR: Int,
    val linkG: Int,
    val linkB: Int,
    val particleSprite: Bitmap,
    val glowSprite: Bitmap,
)

internal object ParticleSprites {
    val FallbackAccent = Color(225, 29, 56)

    private fun mixWithWhiteChannel(channel: Int, amount: Float): Int =
        (255f + (channel - 255f) * amount).roundToInt().coerceIn(0, 255)

    fun build(accent: Color): ParticleSpriteSet {
        val rgb = accent.toArgb()
        val ar = android.graphics.Color.red(rgb)
        val ag = android.graphics.Color.green(rgb)
        val ab = android.graphics.Color.blue(rgb)

        val haloR = mixWithWhiteChannel(ar, HALO_ACCENT_MIX)
        val haloG = mixWithWhiteChannel(ag, HALO_ACCENT_MIX)
        val haloB = mixWithWhiteChannel(ab, HALO_ACCENT_MIX)

        val linkR = mixWithWhiteChannel(ar, LINK_ACCENT_MIX)
        val linkG = mixWithWhiteChannel(ag, LINK_ACCENT_MIX)
        val linkB = mixWithWhiteChannel(ab, LINK_ACCENT_MIX)

        val glowR = mixWithWhiteChannel(ar, GLOW_ACCENT_MIX)
        val glowG = mixWithWhiteChannel(ag, GLOW_ACCENT_MIX)
        val glowB = mixWithWhiteChannel(ab, GLOW_ACCENT_MIX)

        return ParticleSpriteSet(
            linkR = linkR,
            linkG = linkG,
            linkB = linkB,
            particleSprite = buildParticleBitmap(haloR, haloG, haloB),
            glowSprite = buildGlowBitmap(glowR, glowG, glowB),
        )
    }

    private fun buildParticleBitmap(r: Int, g: Int, b: Int): Bitmap {
        val size = 96
        val c = size * 0.5f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val colors = intArrayOf(
            argbInt(255, 255, 255, 1f),
            argbInt(r, g, b, 0.78f),
            argbInt(r, g, b, 0.36f),
            argbInt(r, g, b, 0.12f),
            argbInt(r, g, b, 0.03f),
            argbInt(r, g, b, 0f),
        )
        val stops = floatArrayOf(0f, 0.12f, 0.28f, 0.55f, 0.82f, 1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(c, c, c, colors, stops, Shader.TileMode.CLAMP)
        }
        Canvas(bmp).drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        return bmp
    }

    private fun buildGlowBitmap(r: Int, g: Int, b: Int): Bitmap {
        val size = 128
        val c = size * 0.5f
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val colors = intArrayOf(
            argbInt(r, g, b, 0.2f),
            argbInt(r, g, b, 0.08f),
            argbInt(r, g, b, 0f),
        )
        val stops = floatArrayOf(0f, 0.38f, 1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(c, c, c, colors, stops, Shader.TileMode.CLAMP)
        }
        Canvas(bmp).drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        return bmp
    }
}

internal class ParticleRenderer {
    private val linkBins = Array(PARTICLE_LINK_BINS) { SegmentBin() }
    private val dstRect = RectF()
    private val spritePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        isAntiAlias = true
        isDither = true
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    private val flashPaint = Paint().apply {
        style = Paint.Style.FILL
    }

    fun drawFormationLinks(
        canvas: Canvas,
        components: List<List<Particle>>,
        layout: ShapeLayout,
        sprites: ParticleSpriteSet,
        formStrength: Float,
        wave: Float,
        memberCount: Int,
        fadeMultiplier: Float,
    ) {
        val maxDist = layout.height * 0.5f
        if (maxDist <= 0f) return

        for (i in 0 until PARTICLE_LINK_BINS) linkBins[i].clear()

        for (ci in components.indices) {
            val comp = components[ci]
            val n = comp.size
            if (n < 2) continue
            for (i in 0 until n) {
                val a = comp[i]
                val b = comp[(i + 1) % n]
                val boost =
                    if (wave >= 0f) {
                        1f + max(
                            ParticlePhysics.wavePulse(a.ring, wave, memberCount),
                            ParticlePhysics.wavePulse(b.ring, wave, memberCount),
                        ) * 1.4f
                    } else {
                        1f
                    }
                val convA = max(0f, 1f - hypot(a.x - a.targetX, a.y - a.targetY) / maxDist)
                val convB = max(0f, 1f - hypot(b.x - b.targetX, b.y - b.targetY) / maxDist)
                val alpha = min(1f, formStrength * min(convA, convB) * 0.74f * boost) * fadeMultiplier
                if (alpha < 0.007f) continue
                val bin = (alpha * PARTICLE_LINK_BINS).toInt().coerceIn(0, PARTICLE_LINK_BINS - 1)
                linkBins[bin].addSegment(a.x, a.y, b.x, b.y)
            }
        }

        for (i in 0 until PARTICLE_LINK_BINS) {
            val bin = linkBins[i]
            if (bin.size == 0) continue
            val binAlpha = (i + 0.5f) / PARTICLE_LINK_BINS.toFloat()
            linkPaint.color = argbInt(sprites.linkR, sprites.linkG, sprites.linkB, binAlpha)
            canvas.drawLines(bin.data, 0, bin.size, linkPaint)
        }
    }

    fun renderParticles(
        canvas: Canvas,
        particles: List<Particle>,
        sprites: ParticleSpriteSet,
        coreR: Int,
        coreG: Int,
        coreB: Int,
        ripples: List<Ripple>,
        nowMs: Double,
        w: Float,
        h: Float,
        vanishX: Float,
        vanishY: Float,
        globalOpacity: Float,
        formStrength: Float,
        wideHalo: Boolean,
        isPreBurstRing: Boolean,
        ringGlowScale: Float,
        ringSpinBoost: Float,
        implodeBoost: Float,
        wave: Float,
        memberCount: Int,
    ) {
        val hasRipples = ripples.isNotEmpty()
        val halfDiag = hypot(w, h) * 0.5f
        val formed = formStrength > 0.2f
        val bmp = sprites.particleSprite

        for (i in particles.indices) {
            val p = particles[i]
            var pop = (if (hasRipples) ParticlePhysics.computeRipplePop(p, ripples, nowMs) else 1f) * p.zoom
            if (!(p.isMember && formed) && halfDiag > 0f) {
                pop *= 0.72f + 0.56f * min(1f, hypot(p.x - vanishX, p.y - vanishY) / halfDiag)
            }
            if (p.burstEnergy > 0.05f) {
                pop *= 1f + p.burstEnergy * 0.35f
            }

            val isRingMember = isPreBurstRing && p.isMember
            val memberGlow = if (isRingMember) formStrength * ringGlowScale else formStrength
            var glow =
                if (p.isMember) {
                    memberGlow + ringSpinBoost + implodeBoost + p.burstEnergy * 0.75f
                } else {
                    p.burstEnergy * 0.45f
                }

            if (wave >= 0f && p.isMember) {
                val wv = ParticlePhysics.wavePulse(p.ring, wave, memberCount)
                pop *= 1f + wv * 0.45f
                glow += wv * 0.35f
            }

            val alpha = globalOpacity * (0.46f + p.depth * 0.62f) * p.lum * (1f + glow * 0.65f)
            if (alpha <= 0.004f) continue

            val haloScale = if (isRingMember) ringGlowScale else 0.72f
            val r = p.radius * pop * (1f + glow * 0.35f)
            if (wideHalo) {
                val wide = r * (5.0f + p.depth * 2.5f) * (1f + glow * 0.85f)
                val halfWide = wide * 0.5f
                dstRect.set(p.x - halfWide, p.y - halfWide, p.x + halfWide, p.y + halfWide)
                spritePaint.alpha = (min(1f, alpha * 0.44f * haloScale) * 255f).roundToInt()
                canvas.drawBitmap(bmp, null, dstRect, spritePaint)
            }

            val mid = r * 2.6f * (1f + glow * 0.52f)
            val halfMid = mid * 0.5f
            dstRect.set(p.x - halfMid, p.y - halfMid, p.x + halfMid, p.y + halfMid)
            spritePaint.alpha = (min(1f, alpha * 0.88f * haloScale) * 255f).roundToInt()
            canvas.drawBitmap(bmp, null, dstRect, spritePaint)

            corePaint.color = argbInt(coreR, coreG, coreB, min(1f, alpha * 1.15f))
            canvas.drawCircle(p.x, p.y, r * 0.56f, corePaint)
        }
    }

    fun drawFormationGlow(
        canvas: Canvas,
        glowSprite: Bitmap,
        formStrength: Float,
        cx: Float,
        cy: Float,
        radius: Float,
        alphaScale: Float,
    ) {
        val alpha = ((formStrength * 20f).roundToInt() / 20f) * alphaScale
        if (alpha <= 0f || radius <= 0f) return
        dstRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        spritePaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(glowSprite, null, dstRect, spritePaint)
    }

    fun drawScreenFlash(
        canvas: Canvas,
        w: Float,
        h: Float,
        flashR: Int,
        flashG: Int,
        flashB: Int,
        alpha: Float,
    ) {
        if (alpha <= 0.003f) return
        flashPaint.color = argbInt(flashR, flashG, flashB, alpha)
        canvas.drawRect(0f, 0f, w, h, flashPaint)
    }
}