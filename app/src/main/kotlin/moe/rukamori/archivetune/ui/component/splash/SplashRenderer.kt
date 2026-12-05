/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.component.splash

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

const val LINK_BINS: Int = 16

class SplashRenderer {
    val starPath = Path()
    private val defaultLoops = listOf(0 until SplashSlots.SLOT_COUNT)

    private var cachedDensity = -1f
    private val slotLookup = arrayOfNulls<SplashParticle>(128)

    private var cachedBinsColor: Color = Color.Unspecified
    private val linkBins = Array(LINK_BINS) { Color.Transparent }

    private var cachedSprite1Color: Color = Color.Unspecified
    private var sprite1: ImageBitmap? = null
    private var cachedSprite2Color: Color = Color.Unspecified
    private var sprite2: ImageBitmap? = null
    private var failSprite: ImageBitmap? = null

    private class CachedRadialGradient {
        var brush: Brush? = null
        var radius: Float = -1f
        var color: Color = Color.Unspecified
        var alphaBin: Int = -1
        var center: Offset = Offset.Unspecified
    }

    private val flashGlowCache = CachedRadialGradient()

    private var cachedGlowBrush: Brush? = null
    private var cachedGlowRadius: Float = -1f
    private var cachedGlowColor: Color = Color.Unspecified
    private var cachedGlowStrength: Float = -1f

    private fun getBins(contentColor: Color): Array<Color> {
        if (cachedBinsColor != contentColor) {
            cachedBinsColor = contentColor
            for (i in 0 until LINK_BINS) {
                linkBins[i] = contentColor.copy(alpha = (i + 0.5f) / LINK_BINS.toFloat())
            }
        }
        return linkBins
    }

    private fun glowSprite(base: Color): ImageBitmap {
        val size = 128
        val bmp = ImageBitmap(size, size)
        val c = size / 2f
        val alphas = SplashConfig.Look.Glow.SPRITE_ALPHAS
        val stops = SplashConfig.Look.Glow.SPRITE_STOPS
        val colors = IntArray(alphas.size) { i -> base.copy(alpha = alphas[i]).toArgb() }
        val paint = android.graphics.Paint().apply {
            shader = android.graphics.RadialGradient(
                c, c, c, colors, stops, android.graphics.Shader.TileMode.CLAMP
            )
        }
        android.graphics.Canvas(bmp.asAndroidBitmap()).drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        return bmp
    }

    private fun spriteFor(isCross: Boolean, color: Color): ImageBitmap {
        if (isCross) {
            return failSprite ?: glowSprite(Fu.fail.color).also { failSprite = it }
        }
        if (cachedSprite1Color == color && sprite1 != null) return sprite1!!
        if (cachedSprite2Color == color && sprite2 != null) return sprite2!!
        if (sprite1 == null || cachedSprite1Color == Color.Unspecified) {
            cachedSprite1Color = color
            return glowSprite(color).also { sprite1 = it }
        }
        cachedSprite2Color = color
        return glowSprite(color).also { sprite2 = it }
    }

    var linkStrokeWidthPx: Float = 1.5f
        private set
    var shockwaveStroke: Stroke = Stroke(width = 2f)
        private set

    private var maxHaloPx: Float = 0f
    private var floatYPx: Float = 0f
    private var flashRadiusPx: Float = 0f
    private var linkDistancePx: Float = 0f

    private fun diagonalGleamBoost(
        x: Float,
        y: Float,
        cx: Float,
        cy: Float,
        boxSize: Float,
        gleamProgress: Float,
    ): Float {
        if (gleamProgress < 0f || boxSize <= 0f) return 0f
        val diagNorm = (((-(x - cx) + (y - cy)) / (boxSize * 1.15f)) + 0.5f).coerceIn(0f, 1f)
        val front = -0.2f + gleamProgress * 1.4f
        val dist = abs(diagNorm - front)
        return max(0f, 1f - dist / 0.24f).pow(2)
    }

    fun ensureDensity(density: Float) {
        if (cachedDensity != density) {
            cachedDensity = density
            linkStrokeWidthPx = SplashConfig.Look.Links.LINE_WIDTH_DP * density
            shockwaveStroke = Stroke(width = SplashConfig.Wave.STROKE_WIDTH_DP * density)
            maxHaloPx = SplashConfig.Effects.MAX_HALO_DP * density
            floatYPx = SplashConfig.Effects.FLOAT_Y_DP * density
            flashRadiusPx = SplashConfig.Look.Flash.RADIUS_DP * density
            linkDistancePx = SplashConfig.Effects.LINK_DISTANCE_DP * density
        }
    }

    fun DrawScope.render(
        engine: SplashEngine,
        isDark: Boolean = true,
        contentColor: Color = Color.White,
        primaryColor: Color = Color.White
    ) {
        ensureDensity(density)
        drawFormationGlow(engine, isDark, primaryColor)

        val timeSec = engine.currentTimeMs / 1000f
        val isErrorCross = engine.shape == SplashSlots.SHAPE_CROSS && engine.currentPhase == SplashPhase.Error
        val swingDeg = if (isErrorCross) sin(timeSec * SplashConfig.Effects.SWING_SPEED) * SplashConfig.Effects.SWING_ANGLE_DEG else 0f
        val breathScale = if (isErrorCross) 1f + sin(timeSec * SplashConfig.Effects.BREATH_SPEED) * SplashConfig.Effects.BREATH_SCALE else 1f
        val floatY = if (isErrorCross) sin(timeSec * SplashConfig.Effects.FLOAT_Y_SPEED) * floatYPx else 0f

        translate(top = floatY) {
            rotate(degrees = swingDeg, pivot = center) {
                scale(scale = breathScale, pivot = center) {
                    drawFormationLinks(engine, contentColor)
                    drawParticles(engine, contentColor)
                    if (engine.phase == "ignite") {
                        drawIgnite(engine, isDark, contentColor, primaryColor)
                    }
                }
            }
        }

        drawShockwave(
            shockwave = engine.shockwave,
            color = if (engine.shape == SplashSlots.SHAPE_CROSS) Fu.fail.color else contentColor,
        )
        drawScreenFlash(engine, isDark, primaryColor)
    }

    fun DrawScope.drawFormationGlow(
        engine: SplashEngine,
        isDark: Boolean = true,
        primaryColor: Color = Color.White
    ) {
        val effectiveForm = if (engine.shape == SplashSlots.SHAPE_CROSS) {
            val threshold = maxOf(30f, engine.width * 0.15f)
            val convergence = if (engine.memberCount > 0) {
                (1f - (engine.totalMemberDist / (engine.memberCount * threshold))).coerceIn(0f, 1f)
            } else {
                0f
            }
            if (engine.currentPhase == SplashPhase.Error) 1f else (engine.formStrength * convergence).coerceIn(0f, 1f)
        } else {
            engine.formStrength
        }
        if (effectiveForm <= SplashConfig.Look.Cutoffs.FORM_GLOW || size.height <= 0f) return
        val baseColor = if (engine.shape == SplashSlots.SHAPE_CROSS) {
            Fu.fail.color
        } else if (isDark) {
            Fu.ok.color
        } else {
            primaryColor
        }
        val r = size.height * SplashConfig.Look.Glow.HEIGHT_FACTOR
        if (r <= 0f) return
        val c = center
        val strength = (effectiveForm * 20f).toInt() / 20f
        if (cachedGlowBrush == null || cachedGlowRadius != r || cachedGlowColor != baseColor || cachedGlowStrength != strength) {
            cachedGlowRadius = r
            cachedGlowColor = baseColor
            cachedGlowStrength = strength
            cachedGlowBrush = Brush.radialGradient(
                0.0f to baseColor.copy(alpha = (strength * SplashConfig.Look.Glow.STRENGTH_ALPHA_BASE).coerceIn(0f, 1f)),
                SplashConfig.Look.Glow.STOP_MID to baseColor.copy(alpha = (strength * SplashConfig.Look.Glow.STRENGTH_ALPHA_MID).coerceIn(0f, 1f)),
                1.0f to Color.Transparent,
                center = c,
                radius = r
            )
        }
        cachedGlowBrush?.let { brush ->
            drawCircle(brush = brush, radius = r, center = c)
        }
    }

    fun DrawScope.drawFormationLinks(
        engine: SplashEngine,
        contentColor: Color = Color.White
    ) {
        if (engine.formStrength <= SplashConfig.Look.Cutoffs.FORM_LINKS ||
            (engine.phase != "gather" && engine.phase != "ignite" && engine.phase != "burst" && engine.phase != "error" && engine.phase != "transit")
        ) return

        val boxSize = SplashSlots.boxSize(engine.shape, engine.width, engine.height, density)
        val maxDist = maxOf(boxSize * 0.65f, linkDistancePx)
        if (maxDist <= 0f) return

        val maxDistSq = maxDist * maxDist
        val invMaxDist = 1f / maxDist

        val linkColor = if (engine.shape == SplashSlots.SHAPE_CROSS) Fu.fail.color else contentColor
        val bins = getBins(linkColor)

        for (j in slotLookup.indices) slotLookup[j] = null
        for (p in engine.particles) {
            if (p.isMember && p.slotIndex >= 0 && p.slotIndex < slotLookup.size) {
                slotLookup[p.slotIndex] = p
            }
        }

        val loops = engine.currentShapeData.loops.ifEmpty { defaultLoops }
        val slotCount = if (engine.currentShapeData.slots.isNotEmpty()) engine.currentShapeData.slots.size else SplashSlots.SLOT_COUNT
        for (range in loops) {
            val count = range.count()
            for (i in 0 until count) {
                val idx1 = range.first + i
                val idx2 = range.first + ((i + 1) % count)
                if (idx1 !in slotLookup.indices || idx2 !in slotLookup.indices) continue
                val p1 = slotLookup[idx1] ?: continue
                val p2 = slotLookup[idx2] ?: continue

                val dx1 = p1.x - p1.targetX
                val dy1 = p1.y - p1.targetY
                val dist1Sq = dx1 * dx1 + dy1 * dy1

                val dx2 = p2.x - p2.targetX
                val dy2 = p2.y - p2.targetY
                val dist2Sq = dx2 * dx2 + dy2 * dy2

                val conv1 = if (dist1Sq < maxDistSq) max(0f, 1f - kotlin.math.sqrt(dist1Sq) * invMaxDist) else 0f
                val conv2 = if (dist2Sq < maxDistSq) max(0f, 1f - kotlin.math.sqrt(dist2Sq) * invMaxDist) else 0f
                val isCross = engine.shape == SplashSlots.SHAPE_CROSS
                val crossAlpha = if (isCross) {
                    val threshold = maxOf(30f, engine.width * 0.15f)
                    val convergence = if (engine.memberCount > 0) {
                        (1f - (engine.totalMemberDist / (engine.memberCount * threshold))).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    if (engine.currentPhase == SplashPhase.Error) 1f else (engine.formStrength * convergence).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val appearFactor = ((engine.formStrength - SplashConfig.Look.Links.APPEAR_MIN_FORM) / SplashConfig.Look.Links.APPEAR_RANGE).coerceIn(0f, 1f)
                val rawAlpha = appearFactor * min(conv1, conv2) * SplashConfig.Look.Links.RAW_ALPHA_FACTOR * crossAlpha

                if (rawAlpha > SplashConfig.Look.Cutoffs.RAW_ALPHA_LINKS) {
                    val segNorm = (idx1 + 0.5f) / slotCount.toFloat()
                    var waveDist = abs(segNorm - engine.pulseWave)
                    if (waveDist > 0.5f) waveDist = 1.0f - waveDist
                    val pulseBoost = max(0f, 1f - waveDist / SplashConfig.Look.Links.WAVE_DIST_FACTOR).pow(2)
                    val gleamBoost = diagonalGleamBoost(
                        x = (p1.x + p2.x) * 0.5f,
                        y = (p1.y + p2.y) * 0.5f,
                        cx = center.x,
                        cy = center.y,
                        boxSize = boxSize,
                        gleamProgress = engine.gleamProgress,
                    )
                    val waveBoost = max(pulseBoost, gleamBoost * 1.4f)

                    val bin = ((rawAlpha + waveBoost * SplashConfig.Look.Links.WAVE_BOOST_BIN).coerceIn(0f, 1f) * LINK_BINS).toInt().coerceIn(0, LINK_BINS - 1)
                    drawLine(
                        color = bins[bin],
                        start = Offset(p1.x, p1.y),
                        end = Offset(p2.x, p2.y),
                        strokeWidth = linkStrokeWidthPx * (1f + waveBoost * SplashConfig.Look.Links.WAVE_BOOST_WIDTH)
                    )
                }
            }
        }
    }

    fun DrawScope.drawParticles(
        engine: SplashEngine,
        contentColor: Color = Color.White
    ) {
        val particles = engine.particles
        val isCross = engine.shape == SplashSlots.SHAPE_CROSS
        val isDust = engine.phase == "dust"
        val globalOp = if (isDust) engine.globalOpacity else 1f
        val memberColor = if (isCross) Fu.fail.color else contentColor
        val memberCore = if (isCross) Fu.fail.coreColor else contentColor
        val slotCount = if (engine.currentShapeData.slots.isNotEmpty()) engine.currentShapeData.slots.size else SplashSlots.SLOT_COUNT
        val maxHalo = maxHaloPx
        val sprite = spriteFor(isCross, contentColor)
        val boxSize = SplashSlots.boxSize(engine.shape, engine.width, engine.height, density)

        for (i in particles.indices) {
            val p = particles[i]
            val glow = engine.formStrength.coerceIn(0f, 1f)
            val color = if (p.isMember) {
                if (p.isRare) memberCore else memberColor
            } else {
                if (isCross) Fu.fail.color else contentColor
            }
            val memberAlpha = SplashConfig.Look.Halo.MEMBER_ALPHA_BASE * (SplashConfig.Look.Halo.GLOW_MIX_BASE + SplashConfig.Look.Halo.GLOW_MIX_FACTOR * glow)
            val floaterAlpha = SplashConfig.Look.Halo.FLOATER_ALPHA_BASE * p.depth * p.lum * (1f - SplashConfig.Look.Halo.GLOW_MIX_FACTOR * glow)
            val baseAlpha = if (p.isMember) memberAlpha else floaterAlpha
            val alpha = (baseAlpha * globalOp * engine.particleAlpha).coerceIn(0f, 1f)

            if (alpha > SplashConfig.Look.Cutoffs.PARTICLE_ALPHA && p.radius > 0f) {
                var waveBoost = 0f
                if (p.isMember && p.slotIndex >= 0 && glow > 0.5f) {
                    val slotNorm = p.slotIndex / slotCount.toFloat()
                    var waveDist = abs(slotNorm - engine.pulseWave)
                    if (waveDist > 0.5f) waveDist = 1.0f - waveDist
                    val pulseBoost = max(0f, 1f - waveDist / 0.14f).pow(2)
                    val gleamBoost = diagonalGleamBoost(
                        x = p.x,
                        y = p.y,
                        cx = center.x,
                        cy = center.y,
                        boxSize = boxSize,
                        gleamProgress = engine.gleamProgress,
                    )
                    waveBoost = max(pulseBoost, gleamBoost * 1.1f)
                }

                val px = p.x
                val py = p.y
                val currentRadius = p.radius * (1f + waveBoost * 0.75f)

                val vOuter = (currentRadius * (9.0f + p.depth * 4.5f)).coerceAtMost(maxHalo)
                drawImage(
                    image = sprite,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(128, 128),
                    dstOffset = IntOffset(
                        (px - vOuter / 2f).roundToInt(),
                        (py - vOuter / 2f).roundToInt()
                    ),
                    dstSize = IntSize(vOuter.roundToInt(), vOuter.roundToInt()),
                    alpha = min(1f, alpha * SplashConfig.Look.Halo.OUTER_SPRITE_ALPHA)
                )

                val vMid = (currentRadius * 4.5f).coerceAtMost(maxHalo)
                drawImage(
                    image = sprite,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(128, 128),
                    dstOffset = IntOffset(
                        (px - vMid / 2f).roundToInt(),
                        (py - vMid / 2f).roundToInt()
                    ),
                    dstSize = IntSize(vMid.roundToInt(), vMid.roundToInt()),
                    alpha = min(1f, alpha * 1.0f)
                )

                val coreCol = if (waveBoost > SplashConfig.Look.Halo.CORE_WAVE_BOOST_THRESHOLD) memberCore else color
                drawCircle(
                    color = coreCol.copy(alpha = min(1f, alpha * 1.0f)),
                    radius = currentRadius * 0.7f,
                    center = Offset(px, py)
                )
            }
        }
    }

    fun DrawScope.drawFourPointStar(
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Float,
        color: Color = Color.White,
        haloColor: Color = Color.White
    ) {
        if (alpha <= SplashConfig.Look.Cutoffs.STAR_ALPHA || radius <= 0f) return

        val center = Offset(cx, cy)
        val haloRadius = radius * SplashConfig.Look.Halo.STAR_BODY_HALO_FACTOR
        val vStarHalo = (haloRadius * 2f).roundToInt()
        val isFail = color == Fu.fail.coreColor || color == Fu.fail.color
        val sprite = spriteFor(isFail, if (isFail) Fu.fail.color else haloColor)
        drawImage(
            image = sprite,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(128, 128),
            dstOffset = IntOffset((center.x - vStarHalo / 2f).roundToInt(), (center.y - vStarHalo / 2f).roundToInt()),
            dstSize = IntSize(vStarHalo, vStarHalo),
            alpha = (alpha * SplashConfig.Look.Halo.STAR_SPRITE_ALPHA).coerceIn(0f, 1f)
        )

        starPath.reset()
        val inner = radius * 0.08f
        starPath.moveTo(cx, cy - radius)
        starPath.quadraticTo(cx + inner, cy - inner, cx + radius, cy)
        starPath.quadraticTo(cx + inner, cy + inner, cx, cy + radius)
        starPath.quadraticTo(cx - inner, cy + inner, cx - radius, cy)
        starPath.quadraticTo(cx - inner, cy - inner, cx, cy - radius)
        starPath.close()

        drawPath(
            path = starPath,
            color = color.copy(alpha = alpha.coerceIn(0f, 1f))
        )
    }

    fun DrawScope.drawIgnite(
        engine: SplashEngine,
        isDark: Boolean = true,
        contentColor: Color = Color.White,
        primaryColor: Color = Color.White
    ) {
        val coreColor = if (engine.shape == SplashSlots.SHAPE_CROSS) Fu.fail.coreColor else contentColor
        val haloColor = if (engine.shape == SplashSlots.SHAPE_CROSS) Fu.fail.color else if (isDark) Color.White else primaryColor

        val elapsed = engine.phaseElapsedMs
        val limit = if (engine.isShort) SplashConfig.Timings.IGNITE_SHORT_MS else SplashConfig.Timings.IGNITE_FULL_MS
        val stagger = if (engine.isShort) SplashConfig.Effects.STAR_STAGGER_SHORT_MS else SplashConfig.Effects.STAR_STAGGER_MS
        val window = limit * 0.85f
        val starBase = size.height * SplashConfig.Look.Halo.STAR_BASE_HEIGHT_FACTOR
        val haloRadius = starBase * SplashConfig.Look.Halo.STAR_HALO_FACTOR
        val tips = engine.currentShapeData.tips
        for (d in tips.indices) {
            val p = ((elapsed - d * stagger) / window).coerceIn(0f, 1f)
            if (p <= 0f || p >= 1f) continue
            val flare = sin(p * Math.PI.toFloat())
            val tip = tips[d]
            if (haloRadius > 0f) {
                val rawAlpha = (flare * SplashConfig.Look.Halo.STAR_FLARE_ALPHA).coerceIn(0f, 1f)
                if (rawAlpha > SplashConfig.Look.Cutoffs.STAR_ALPHA) {
                    val isFail = engine.shape == SplashSlots.SHAPE_CROSS
                    val sprite = spriteFor(isFail, if (isFail) Fu.fail.color else haloColor)
                    val vHalo = (haloRadius * 2f).roundToInt()
                    drawImage(
                        image = sprite,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(128, 128),
                        dstOffset = IntOffset((tip.x - vHalo / 2f).roundToInt(), (tip.y - vHalo / 2f).roundToInt()),
                        dstSize = IntSize(vHalo, vHalo),
                        alpha = rawAlpha,
                    )
                }
            }
            drawFourPointStar(
                cx = tip.x,
                cy = tip.y,
                radius = starBase * flare,
                alpha = flare,
                color = coreColor,
                haloColor = haloColor
            )
        }
    }

    fun DrawScope.drawShockwave(
        shockwave: SplashShockwave?,
        color: Color = Color.White,
    ) {
        val sw = shockwave ?: return
        if (sw.radius <= 0f || sw.maxRadius <= 0f) return
        val t = (sw.elapsedMs / sw.durationMs).coerceIn(0f, 1f)
        val fade = (1f - t).pow(SplashConfig.Wave.FADE_POWER)
        val effectiveAlpha = (sw.alpha * fade).coerceIn(0f, 1f)
        if (effectiveAlpha <= SplashConfig.Look.Cutoffs.PARTICLE_ALPHA) return
        val strokePx = (0.8f + (1f - t) * 2.4f) * density
        drawCircle(
            color = color.copy(alpha = effectiveAlpha),
            radius = sw.radius,
            center = Offset(sw.x, sw.y),
            style = Stroke(width = strokePx),
        )
    }

    fun DrawScope.drawScreenFlash(
        engine: SplashEngine,
        isDark: Boolean = true,
        primaryColor: Color = Color.White
    ) {
        if (engine.currentPhase != SplashPhase.Burst || engine.phaseElapsedMs > SplashConfig.Look.Flash.DURATION_MS) return
        val progress = (engine.phaseElapsedMs / SplashConfig.Look.Flash.DURATION_MS).coerceIn(0f, 1f)
        val alpha = SplashConfig.Look.Flash.MAX_ALPHA * (1f - progress).pow(3)
        if (alpha <= SplashConfig.Look.Cutoffs.FLASH_ALPHA) return
        val radius = flashRadiusPx
        val flashColor = if (isDark) Color.White else primaryColor
        val alphaBin = (alpha * 20f).toInt()
        val c = center
        if (alphaBin > 0) {
            val brush = if (flashGlowCache.brush == null || flashGlowCache.radius != radius || flashGlowCache.color != flashColor || flashGlowCache.alphaBin != alphaBin || flashGlowCache.center != c) {
                flashGlowCache.radius = radius
                flashGlowCache.color = flashColor
                flashGlowCache.alphaBin = alphaBin
                flashGlowCache.center = c
                Brush.radialGradient(
                    0.0f to flashColor.copy(alpha = alphaBin / 20f),
                    1.0f to Color.Transparent,
                    center = c,
                    radius = radius,
                ).also { flashGlowCache.brush = it }
            } else {
                flashGlowCache.brush!!
            }
            drawCircle(
                brush = brush,
                radius = radius,
                center = c,
            )
        }
    }
}
