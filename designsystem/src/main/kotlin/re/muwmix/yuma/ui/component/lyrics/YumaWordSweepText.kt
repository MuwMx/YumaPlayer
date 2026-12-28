/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.lyrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

internal class AlphaTransState {
    private var fromAlpha: Float = -1f
    private var toAlpha: Float = -1f
    private var startWallSec: Double = 0.0

    fun current(
        targetAlpha: Float,
        nowWallSec: Double,
        durationSec: Float,
        ease: YumaCubicBezier,
    ): Float {
        if (fromAlpha < 0f) {
            fromAlpha = targetAlpha
            toAlpha = targetAlpha
            return targetAlpha
        }
        val dur = durationSec.coerceAtLeast(0.001f)
        if (abs(targetAlpha - toAlpha) > 1e-4f) {
            fromAlpha = sample(nowWallSec, dur, ease)
            toAlpha = targetAlpha
            startWallSec = nowWallSec
        }
        return sample(nowWallSec, dur, ease)
    }

    private fun sample(nowWallSec: Double, dur: Float, ease: YumaCubicBezier): Float {
        if (abs(toAlpha - fromAlpha) <= 1e-4f) return toAlpha
        val p = ((nowWallSec - startWallSec) / dur).toFloat().coerceIn(0f, 1f)
        if (p >= 1f) {
            fromAlpha = toAlpha
            return toAlpha
        }
        return lerpFloat(fromAlpha, toAlpha, ease.at(p))
    }
}

internal class WordRunScratch {
    var wobbleActive: BooleanArray = BooleanArray(0)
        private set
    var wobbleCx: FloatArray = FloatArray(0)
        private set
    var wobbleTx: FloatArray = FloatArray(0)
        private set
    var wobbleSx: FloatArray = FloatArray(0)
        private set

    private var cachedGlowShadow: Shadow? = null
    private var lastSweepColor: Color = Color.Unspecified
    private var lastSweepLtrColors: List<Color>? = null
    private var lastSweepRtlColors: List<Color>? = null
    private var cachedWordBrush: Brush? = null
    private var cachedWordBrushColor: Color = Color.Unspecified
    private var cachedWordBrushIsRtl: Boolean = false
    private var cachedWordBrushStartX: Float = Float.NaN
    private var cachedWordBrushEndX: Float = Float.NaN
    private var cachedMaskBrush: Brush? = null
    private var cachedMaskBrushIsRtl: Boolean = false
    private var cachedMaskBrushStartX: Float = Float.NaN
    private var cachedMaskBrushEndX: Float = Float.NaN
    private var cachedCharBrush: Brush? = null
    private var cachedCharBrushColor: Color = Color.Unspecified
    private var cachedCharBrushStartX: Float = Float.NaN
    private var cachedCharBrushEndX: Float = Float.NaN

    fun ensureGroups(count: Int) {
        if (wobbleActive.size < count) {
            wobbleActive = BooleanArray(count)
            wobbleCx = FloatArray(count)
            wobbleTx = FloatArray(count)
            wobbleSx = FloatArray(count)
        }
    }

    fun hasWobble(groupIndex: Int): Boolean =
        groupIndex in wobbleActive.indices && wobbleActive[groupIndex]

    fun getGlowShadow(color: Color, blurRadius: Float): Shadow {
        val prev = cachedGlowShadow
        if (prev != null && prev.color == color && prev.blurRadius == blurRadius) {
            return prev
        }
        return Shadow(color = color, offset = Offset.Zero, blurRadius = blurRadius).also {
            cachedGlowShadow = it
        }
    }

    private fun sweepColors(color: Color, isRtl: Boolean): List<Color> {
        if (color != lastSweepColor || lastSweepLtrColors == null || lastSweepRtlColors == null) {
            val transparent = color.copy(alpha = 0f)
            lastSweepColor = color
            lastSweepLtrColors = listOf(color, transparent)
            lastSweepRtlColors = listOf(transparent, color)
        }
        return if (isRtl) lastSweepRtlColors!! else lastSweepLtrColors!!
    }

    fun getMaskBrush(
        isRtl: Boolean,
        startX: Float,
        endX: Float,
    ): Brush {
        val prev = cachedMaskBrush
        if (prev != null &&
            cachedMaskBrushIsRtl == isRtl &&
            cachedMaskBrushStartX == startX &&
            cachedMaskBrushEndX == endX
        ) {
            return prev
        }
        val colors = if (isRtl) WHITE_MASK_RTL else WHITE_MASK_LTR
        return Brush.horizontalGradient(
            colors = colors,
            startX = startX,
            endX = endX,
        ).also {
            cachedMaskBrush = it
            cachedMaskBrushIsRtl = isRtl
            cachedMaskBrushStartX = startX
            cachedMaskBrushEndX = endX
        }
    }

    fun getWordBrush(
        color: Color,
        isRtl: Boolean,
        startX: Float,
        endX: Float,
    ): Brush {
        val prev = cachedWordBrush
        if (prev != null &&
            cachedWordBrushColor == color &&
            cachedWordBrushIsRtl == isRtl &&
            cachedWordBrushStartX == startX &&
            cachedWordBrushEndX == endX
        ) {
            return prev
        }
        return Brush.horizontalGradient(
            colors = sweepColors(color, isRtl),
            startX = startX,
            endX = endX,
        ).also {
            cachedWordBrush = it
            cachedWordBrushColor = color
            cachedWordBrushIsRtl = isRtl
            cachedWordBrushStartX = startX
            cachedWordBrushEndX = endX
        }
    }

    fun getCharSweepBrush(
        color: Color,
        startX: Float,
        endX: Float,
    ): Brush {
        val prev = cachedCharBrush
        if (prev != null &&
            cachedCharBrushColor == color &&
            cachedCharBrushStartX == startX &&
            cachedCharBrushEndX == endX
        ) {
            return prev
        }
        return Brush.horizontalGradient(
            colors = sweepColors(color, isRtl = false),
            startX = startX,
            endX = endX,
        ).also {
            cachedCharBrush = it
            cachedCharBrushColor = color
            cachedCharBrushStartX = startX
            cachedCharBrushEndX = endX
        }
    }
}

private val WHITE_MASK_LTR = listOf(Color.White, Color.Transparent)
private val WHITE_MASK_RTL = listOf(Color.Transparent, Color.White)

internal class LinePlaybackTracker {
    var selected: Boolean = false
    var exitStartWallSec: Double? = null
    var exitSongSec: Double = 0.0
    var lastLineIndex: Int = -1
    val alphaTrans: AlphaTransState = AlphaTransState()
    val scratch: WordRunScratch = WordRunScratch()
}

@Composable
fun YumaKaraokeSingleLine(
    line: YumaLyricsLine,
    nextLineStartSec: Double,
    positionMsProvider: () -> Long,
    modifier: Modifier = Modifier,
    style: YumaLyricsStyle = YumaLyricsStyle(),
    lineAlphaProvider: () -> Float = { 1f },
    animFrameProvider: () -> Long = { 0L },
    maxLines: Int = 2,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(40f)
        val prepared = remember(
            line,
            maxWidthPx,
            style,
            layoutDirection,
            maxLines,
        ) {
            prepareLyricsLine(
                line = line,
                lineIndex = 0,
                lines = listOf(line),
                fullWidthPx = maxWidthPx,
                style = style,
                textMeasurer = textMeasurer,
                density = density,
                layoutDirection = layoutDirection,
                singleLine = true,
                maxLines = maxLines,
            )
        }
        val isOverflowing = prepared.measuredWidthPx > maxWidthPx
        val widthDp = with(density) {
            prepared.measuredWidthPx.coerceIn(1f, maxWidthPx).toDp()
        }
        YumaLyricsLineCanvas(
            prepared = prepared,
            nextLineStartSec = nextLineStartSec,
            positionMsProvider = positionMsProvider,
            lineAlphaProvider = lineAlphaProvider,
            style = style,
            fillMaxWidth = false,
            animFrameProvider = animFrameProvider,
            modifier = Modifier
                .width(widthDp)
                .then(if (isOverflowing) Modifier.clipToBounds() else Modifier),
        )
    }
}

@Composable
internal fun YumaLyricsLineCanvas(
    prepared: PreparedLyricsLine,
    nextLineStartSec: Double,
    positionMsProvider: () -> Long,
    lineAlphaProvider: () -> Float,
    style: YumaLyricsStyle,
    modifier: Modifier = Modifier,
    fillMaxWidth: Boolean = true,
    animFrameProvider: () -> Long = { 0L },
) {
    val density = LocalDensity.current
    val tracker = remember(prepared) { LinePlaybackTracker() }
    val heightDp = with(density) { prepared.totalHeightPx.toDp() }
    val layerPaint = remember { Paint() }

    Canvas(
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .height(heightDp.coerceAtLeast(1.dp)),
    ) {
        animFrameProvider()
        val posMs = positionMsProvider()
        val tSec = posMs / 1000.0
        val nowWallSec = System.nanoTime() / 1_000_000_000.0
        val tokens = style.tokens
        val timing = tokens.timing
        val motion = tokens.motion
        val visual = tokens.visual
        val targetOpacity = lineAlphaProvider().coerceIn(0f, 1f)
        val lineOpacity = tracker.alphaTrans.current(
            targetAlpha = targetOpacity,
            nowWallSec = nowWallSec,
            durationSec = motion.opacityTransitionSecs,
            ease = motion.ease,
        ).coerceIn(0f, 1f)
        if (lineOpacity <= 0.001f) return@Canvas

        if (tracker.lastLineIndex != prepared.lineIndex) {
            tracker.lastLineIndex = prepared.lineIndex
            tracker.selected = false
            tracker.exitStartWallSec = null
        }

        var bgLastEndSec = Double.NEGATIVE_INFINITY
        for (w in prepared.words) {
            if (w.isBackground) {
                bgLastEndSec = max(bgLastEndSec, w.startSec + max(w.durSec, 0.0))
            }
        }
        val baseLineEndSec = max(nextLineStartSec, prepared.startSec + prepared.durSec + timing.lineEndTailSec)
        val lineEndSec = if (bgLastEndSec > Double.NEGATIVE_INFINITY) {
            max(baseLineEndSec, bgLastEndSec + timing.backgroundHideDelaySec + timing.backgroundHideSec)
        } else {
            baseLineEndSec
        }
        val isSelected = tSec + 2.0 >= prepared.startSec && tSec < lineEndSec
        if (isSelected && !tracker.selected) {
            tracker.selected = true
            tracker.exitStartWallSec = null
        } else if (!isSelected && tracker.selected) {
            tracker.selected = false
            val staleSec = lineEndSec + timing.exitFadeSec + timing.lineEndTailSec
            tracker.exitStartWallSec = if (tSec <= staleSec) nowWallSec else null
            tracker.exitSongSec = tSec
        }
        val activeExitWall = tracker.exitStartWallSec
        if (activeExitWall != null && nowWallSec - activeExitWall > timing.exitFadeSec) {
            tracker.exitStartWallSec = null
        }

        val isLive = tracker.selected && tracker.exitStartWallSec == null && tSec >= prepared.startSec

        if (prepared.isInstrumental) {
            drawInstrumentalBreak(
                prepared = prepared,
                tSec = tSec,
                nowWallSec = nowWallSec,
                tracker = tracker,
                style = style,
                lineOpacity = lineOpacity,
            )
            return@Canvas
        }

        val exitSinceWallSec = tracker.exitStartWallSec?.let { nowWallSec - it }
        val bgPhraseFactor = backgroundPhraseFactor(prepared.words, tSec, tokens)
        val glowFromPx = visual.baseFontSizeSp * style.textScale * visual.glowRemRatio * density.density

        drawWordRun(
            words = prepared.words,
            groups = prepared.groups,
            tSec = tSec,
            isLive = isLive,
            exitSinceWallSec = exitSinceWallSec,
            exitSongSec = tracker.exitSongSec,
            style = style,
            layerPaint = layerPaint,
            scratch = tracker.scratch,
            baseOpacity = lineOpacity,
            activeAlpha = visual.activeAlpha,
            glowFromPx = glowFromPx,
            bgPhraseFactor = bgPhraseFactor,
            bgBlockHeightPx = prepared.bgBlockHeightPx,
        )

        // Decorations (romanization pill + translation)
        if (prepared.decos.isNotEmpty()) {
            val decoVis = lineOpacity

            for (deco in prepared.decos) {
                val dy = if (prepared.bgBlockHeightPx > 0f) -prepared.bgBlockHeightPx * (1f - bgPhraseFactor) else 0f
                if (deco.isPill && deco.pillRect != null) {
                    val r = deco.pillRect.translate(0f, dy)
                    val cornerRadiusPx = deco.fontSizePx * visual.romanizationPillCornerEm
                    val corner = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                    drawRoundRect(
                        color = style.textColor.copy(alpha = visual.romanizationPillFillAlpha * decoVis),
                        topLeft = r.topLeft,
                        size = r.size,
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = style.textColor.copy(alpha = visual.romanizationPillStrokeAlpha * decoVis),
                        topLeft = r.topLeft,
                        size = r.size,
                        cornerRadius = corner,
                        style = Stroke(width = 1f),
                    )
                }
                if (deco.timedWords.isNotEmpty()) {
                    withTransform({
                        if (dy != 0f) translate(top = dy)
                    }) {
                        drawWordRun(
                            words = deco.timedWords,
                            groups = deco.timedGroups,
                            tSec = tSec,
                            isLive = isLive,
                            exitSinceWallSec = exitSinceWallSec,
                            exitSongSec = tracker.exitSongSec,
                            style = style,
                            layerPaint = layerPaint,
                            scratch = tracker.scratch,
                            baseOpacity = decoVis,
                            activeAlpha = 1f,
                            glowFromPx = deco.fontSizePx * visual.glowRemRatio,
                            bgPhraseFactor = 1f,
                            bgBlockHeightPx = 0f,
                        )
                    }
                } else {
                    val baseAlpha = if (deco.isRomanization) visual.romanizationAlpha else visual.translationAlpha
                    drawText(
                        textLayoutResult = deco.textLayout,
                        color = style.textColor.copy(alpha = (baseAlpha * decoVis).coerceIn(0f, 1f)),
                        topLeft = Offset(deco.x, deco.y + dy),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawWordRun(
    words: List<PreparedWord>,
    groups: List<PreparedGroup>,
    tSec: Double,
    isLive: Boolean,
    exitSinceWallSec: Double?,
    exitSongSec: Double,
    style: YumaLyricsStyle,
    layerPaint: Paint,
    scratch: WordRunScratch,
    baseOpacity: Float,
    activeAlpha: Float,
    glowFromPx: Float,
    bgPhraseFactor: Float,
    bgBlockHeightPx: Float = 0f,
) {
    val tokens = style.tokens
    val motion = tokens.motion
    val visual = tokens.visual
    val isExiting = exitSinceWallSec != null

    scratch.ensureGroups(groups.size)
    for (i in groups.indices) {
        val gr = groups[i]
        if (motion.wobble.enabled && gr.wobbles && isLive && !isExiting) {
            val firstWord = words[gr.firstWordIndex]
            val wob = wobble(tSec - firstWord.startSec, motion.wobble, motion.ease, motion.easeInOut)
            if (abs(wob.second - 1f) > 1e-4f || abs(wob.first) > 1e-4f) {
                scratch.wobbleActive[i] = true
                scratch.wobbleCx[i] = gr.centerX
                scratch.wobbleTx[i] = wob.first * firstWord.fontSizePx
                scratch.wobbleSx[i] = wob.second
            } else {
                scratch.wobbleActive[i] = false
            }
        } else {
            scratch.wobbleActive[i] = false
        }
    }

    val bgAlphaFactor = ((bgPhraseFactor - visual.backgroundAlphaFadeFloor) / (1f - visual.backgroundAlphaFadeFloor).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
    val dimColor = style.textColor.copy(alpha = (visual.dimAlpha * baseOpacity).coerceIn(0f, 1f))
    val bgDimColor = style.textColor.copy(alpha = (visual.dimAlpha * visual.backgroundAlpha * baseOpacity * bgAlphaFactor).coerceIn(0f, 1f))

    // Pass 1: dim layer
    for (word in words) {
        if (word.isBackground && bgAlphaFactor <= 0.001f) continue
        val bgSlidePx = if (word.isBackground) {
            if (bgBlockHeightPx > 0f) -(1f - bgPhraseFactor) * bgBlockHeightPx else -(1f - bgPhraseFactor) * visual.backgroundSlideEm * word.fontSizePx
        } else {
            0f
        }
        val pass1Color = if (word.isBackground) bgDimColor else dimColor
        drawWordPass(
            word = word,
            scratch = scratch,
            groupIndex = word.groupIndex,
            tSec = tSec,
            isLive = isLive,
            isExiting = isExiting,
            tokens = tokens,
            color = pass1Color,
            brush = null,
            shadow = null,
            translateY = bgSlidePx,
        )
    }

    // Pass 2: lit layer + glyph-contour glow
    for (word in words) {
        if (word.isBackground && bgAlphaFactor <= 0.001f) continue
        val look = computeWordLook(
            wordStartSec = word.startSec,
            wordDurSec = word.durSec,
            isLineSynced = word.isLineSynced,
            isLong = word.isLong,
            tSec = tSec,
            isLive = isLive,
            exitSinceWallSec = exitSinceWallSec,
            exitSongSec = exitSongSec,
            glowFromPx = glowFromPx,
            tokens = tokens,
        )
        if (look.opacity <= 0f || look.end <= 0f) continue

        val bgSlidePx = if (word.isBackground) {
            if (bgBlockHeightPx > 0f) -(1f - bgPhraseFactor) * bgBlockHeightPx else -(1f - bgPhraseFactor) * visual.backgroundSlideEm * word.fontSizePx
        } else {
            0f
        }
        val litAlpha = look.opacity * baseOpacity *
            (if (word.isBackground) visual.backgroundAlpha * bgAlphaFactor else activeAlpha)
        val litColor = style.textColor.copy(alpha = litAlpha.coerceIn(0f, 1f))
        val isFullyLit = look.start >= 1f

        val shouldDrawGlow = glowFromPx > 0f && look.glowRadiusPx > 0.05f && look.glowAlpha >= visual.glowInvisibleAlpha
        if (shouldDrawGlow) {
            val glowAlpha = (look.glowAlpha * look.opacity * baseOpacity * (if (word.isBackground) bgAlphaFactor else 1f)).coerceIn(0f, 1f)
            val glowColor = style.textColor.copy(alpha = glowAlpha)
            val glowShadow = scratch.getGlowShadow(glowColor, look.glowRadiusPx)
            val sigma = look.glowRadiusPx * 0.5f
            val pad = 3f * sigma
            val rawBox = transformedWordRect(word, scratch, word.groupIndex)
            val wordBox = if (bgSlidePx != 0f) rawBox.translate(0f, bgSlidePx) else rawBox
            val layerRect = Rect(
                left = wordBox.left - pad,
                top = wordBox.top - pad,
                right = wordBox.right + pad,
                bottom = wordBox.bottom + pad,
            )
            if (isFullyLit) {
                drawWordPass(
                    word = word,
                    scratch = scratch,
                    groupIndex = word.groupIndex,
                    tSec = tSec,
                    isLive = isLive,
                    isExiting = isExiting,
                    tokens = tokens,
                    color = glowColor,
                    brush = null,
                    shadow = glowShadow,
                    translateY = bgSlidePx,
                )
            } else {
                drawContext.canvas.saveLayer(layerRect, layerPaint)
                drawWordPass(
                    word = word,
                    scratch = scratch,
                    groupIndex = word.groupIndex,
                    tSec = tSec,
                    isLive = isLive,
                    isExiting = isExiting,
                    tokens = tokens,
                    color = glowColor,
                    brush = null,
                    shadow = glowShadow,
                    translateY = bgSlidePx,
                )
                val maskBrush = buildWordMaskBrush(
                    word = word,
                    wordBox = wordBox,
                    startFrac = look.start,
                    endFrac = look.end,
                    scratch = scratch,
                    originX = wordBox.left,
                )
                if (maskBrush != null) {
                    drawRect(
                        brush = maskBrush,
                        topLeft = layerRect.topLeft,
                        size = layerRect.size,
                        blendMode = BlendMode.DstIn,
                    )
                }
                drawContext.canvas.restore()
            }
        }

        if (isFullyLit) {
            drawWordPass(
                word = word,
                scratch = scratch,
                groupIndex = word.groupIndex,
                tSec = tSec,
                isLive = isLive,
                isExiting = isExiting,
                tokens = tokens,
                color = litColor,
                brush = null,
                shadow = null,
                translateY = bgSlidePx,
            )
        } else {
            drawWordSweepPass(
                word = word,
                scratch = scratch,
                groupIndex = word.groupIndex,
                tSec = tSec,
                isLive = isLive,
                isExiting = isExiting,
                tokens = tokens,
                look = look,
                litColor = litColor,
                translateY = bgSlidePx,
            )
        }
    }
}

internal fun backgroundPhraseFactor(
    words: List<PreparedWord>,
    tSec: Double,
    tokens: YumaLyricsTokens,
): Float {
    var hasBg = false
    var bgStart = Double.POSITIVE_INFINITY
    var bgEnd = Double.NEGATIVE_INFINITY
    for (w in words) {
        if (!w.isBackground) continue
        hasBg = true
        if (w.startSec < bgStart) bgStart = w.startSec
        val endSec = w.startSec + max(w.durSec, 0.0)
        if (endSec > bgEnd) bgEnd = endSec
    }
    if (!hasBg) return 1f
    val revealStart = bgStart - tokens.timing.backgroundPreRevealSec.toDouble().coerceAtLeast(0.0)
    if (tSec < revealStart) return 0f
    val enterSec = tokens.timing.backgroundEnterSec.toDouble().coerceAtLeast(1e-4)
    val enterP = ((tSec - revealStart) / enterSec).toFloat().coerceIn(0f, 1f)
    val enterK = tokens.motion.ease.at(enterP)
    if (tSec <= bgEnd) return enterK
    val hideDelaySec = tokens.timing.backgroundHideDelaySec.toDouble()
    val hideSec = tokens.timing.backgroundHideSec.toDouble().coerceAtLeast(1e-4)
    val hideP = (((tSec - bgEnd) - hideDelaySec) / hideSec).toFloat().coerceIn(0f, 1f)
    return (enterK * (1f - tokens.motion.easeIn.at(hideP))).coerceIn(0f, 1f)
}

private fun DrawScope.drawInstrumentalBreak(
    prepared: PreparedLyricsLine,
    tSec: Double,
    nowWallSec: Double,
    tracker: LinePlaybackTracker,
    style: YumaLyricsStyle,
    lineOpacity: Float,
) {
    val visual = style.tokens.visual
    val timing = style.tokens.timing
    val motion = style.tokens.motion
    val ease = motion.ease
    val e = tSec - prepared.startSec
    val d = max(prepared.durSec, 0.001)
    val p = (e / d).toFloat().coerceIn(0f, 1f)

    val lit = when {
        tracker.exitStartWallSec != null -> {
            val since = (nowWallSec - (tracker.exitStartWallSec ?: nowWallSec)).toFloat()
            1f - ease.at((since / timing.exitFadeSec).coerceIn(0f, 1f))
        }
        tracker.selected && e >= 0.0 -> ease.at((e / timing.instrumentalDotFadeInSec.coerceAtLeast(0.001f)).toFloat().coerceIn(0f, 1f))
        else -> 0f
    }

    val em = prepared.instrumentalSizePx
    val dotDiameter = em * visual.instrumentalDotSizeEm
    val baseR = dotDiameter * 0.5f
    val step = dotDiameter + em * visual.instrumentalDotGapEm
    val dim = visual.dimAlpha * lineOpacity
    val periodSec = visual.instrumentalDotWavePeriodSec.toDouble().coerceAtLeast(0.1)
    val leadSec = timing.instrumentalCollapseLeadSec.toDouble().coerceAtLeast(0.001)
    val collapseScale: Float
    val collapseAlpha: Float
    if (d > leadSec && e > d - leadSec) {
        val cp = ((e - (d - leadSec)) / leadSec).toFloat().coerceIn(0f, 1f)
        val c = motion.easeIn.at(cp)
        collapseScale = (1f - c).coerceAtLeast(0f)
        collapseAlpha = (1f - c).coerceIn(0f, 1f)
    } else {
        collapseScale = 1f
        collapseAlpha = 1f
    }

    for (i in 0 until 3) {
        val phase = 2.0 * PI * max(e, 0.0) / periodSec + i * visual.instrumentalDotPhaseOffsetRad
        val wave = sin(phase).toFloat()
        val cx = prepared.instrumentalX + baseR + step * i
        val floatDy = if (lit > 0f && collapseScale > 0.999f) wave * em * visual.instrumentalDotFloatEm * lit else 0f
        val cy = prepared.instrumentalCenterY + floatDy
        val pulseR = if (collapseScale > 0.999f) baseR * (1f + visual.instrumentalDotPulseScale * wave * lit) else baseR
        val r = pulseR * collapseScale
        val fill = ((p * 3f - i).coerceIn(0f, 1f) * lit).coerceAtLeast(0f)
        val alpha = ((dim + (lineOpacity - dim) * fill) * collapseAlpha).coerceIn(0f, 1f)
        if (r > 0.05f && alpha > 0.001f) {
            drawCircle(
                color = style.textColor.copy(alpha = alpha),
                radius = r,
                center = Offset(cx, cy),
            )
        }
    }
}

private fun transformedWordRect(
    word: PreparedWord,
    scratch: WordRunScratch,
    groupIndex: Int,
): Rect {
    if (!scratch.hasWobble(groupIndex)) {
        return Rect(word.x, word.y, word.x + word.width, word.y + word.height)
    }
    val cx = scratch.wobbleCx[groupIndex]
    val tx = scratch.wobbleTx[groupIndex]
    val sx = scratch.wobbleSx[groupIndex]
    val left = cx + (word.x - cx) * sx + tx
    val right = cx + (word.x + word.width - cx) * sx + tx
    return Rect(minOf(left, right), word.y, maxOf(left, right), word.y + word.height)
}

internal data class SweepGradientBounds(
    val startX: Float,
    val endX: Float,
    val isRtl: Boolean,
)

internal fun computeSweepGradientBounds(
    width: Float,
    isRtl: Boolean,
    startFrac: Float,
    endFrac: Float,
    originX: Float = 0f,
): SweepGradientBounds? {
    val w = width.coerceAtLeast(1f)
    return if (isRtl) {
        val xs = originX + w * (1f - startFrac)
        val xe = originX + w * (1f - endFrac) - 1f
        if (abs(xs - xe) < 0.5f) return null
        SweepGradientBounds(startX = xe, endX = xs, isRtl = true)
    } else {
        val xs = originX + w * startFrac
        val xe = originX + w * endFrac + 1f
        if (abs(xe - xs) < 0.5f) return null
        SweepGradientBounds(startX = xs, endX = xe, isRtl = false)
    }
}

private fun buildWordMaskBrush(
    word: PreparedWord,
    wordBox: Rect,
    startFrac: Float,
    endFrac: Float,
    scratch: WordRunScratch,
    originX: Float,
): Brush? {
    val bounds = computeSweepGradientBounds(
        width = wordBox.width,
        isRtl = word.isRtl,
        startFrac = startFrac,
        endFrac = endFrac,
        originX = originX,
    ) ?: return null
    return scratch.getMaskBrush(
        isRtl = bounds.isRtl,
        startX = bounds.startX,
        endX = bounds.endX,
    )
}

private fun buildWordSweepBrush(
    word: PreparedWord,
    wordBox: Rect,
    startFrac: Float,
    endFrac: Float,
    color: Color,
    scratch: WordRunScratch,
    originX: Float,
): Brush? {
    val bounds = computeSweepGradientBounds(
        width = wordBox.width,
        isRtl = word.isRtl,
        startFrac = startFrac,
        endFrac = endFrac,
        originX = originX,
    ) ?: return null
    return scratch.getWordBrush(
        color = color,
        isRtl = bounds.isRtl,
        startX = bounds.startX,
        endX = bounds.endX,
    )
}

private fun DrawScope.drawWordPass(
    word: PreparedWord,
    scratch: WordRunScratch,
    groupIndex: Int,
    tSec: Double,
    isLive: Boolean,
    isExiting: Boolean,
    tokens: YumaLyricsTokens,
    color: Color,
    brush: Brush?,
    shadow: Shadow?,
    translateY: Float = 0f,
) {
    val motion = tokens.motion
    val bounce = motion.wordBounce?.takeIf { isLive && !isExiting && !word.isLineSynced }
        ?.let { wordBounce(tSec - word.startSec, word.durSec, it) }

    val canUseLetters = word.useLetters && word.letterLayouts.size == word.text.length
    val effectiveShadow = shadow ?: Shadow.None
    withWobbleAndBounce(word, scratch, groupIndex, bounce, translateY) {
        if (!canUseLetters) {
            if (brush != null) {
                drawText(word.textLayout, brush = brush, topLeft = Offset(word.x, word.y), shadow = effectiveShadow)
            } else {
                drawText(word.textLayout, color = color, topLeft = Offset(word.x, word.y), shadow = effectiveShadow)
            }
        } else {
            val animateLetters = isLive && !isExiting
            val waves = if (animateLetters) {
                letterWaves(
                    letterCount = word.text.length,
                    wordDurSec = word.durSec,
                    floatSec = motion.letterWave.secs.toDouble(),
                    timing = tokens.timing,
                    crestFraction = motion.letterWave.crestFraction,
                )
            } else {
                null
            }
            val elapsed = tSec - word.startSec
            for (idx in word.text.indices) {
                val charLayout = word.letterLayouts[idx]
                val charX = word.x + word.letterStartXs[idx]
                val charY = word.y
                if (waves != null) {
                    val (liftEm, scale) = letterFloat(
                        elapsedSec = elapsed,
                        wave = waves[idx],
                        isLong = word.isLong,
                        tokens = motion.letterWave,
                        easeInOut = motion.easeInOut,
                        easeOut = motion.easeOut,
                    )
                    val liftPx = -liftEm * word.fontSizePx
                    val pivot = Offset(
                        x = charX + charLayout.size.width * 0.5f,
                        y = charY + charLayout.size.height * 0.5f,
                    )
                    withTransform({
                        if (liftPx != 0f) translate(top = liftPx)
                        if (abs(scale - 1f) > 1e-4f) scale(scale, scale, pivot = pivot)
                    }) {
                        if (brush != null) {
                            drawText(charLayout, brush = brush, topLeft = Offset(charX, charY), shadow = effectiveShadow)
                        } else {
                            drawText(charLayout, color = color, topLeft = Offset(charX, charY), shadow = effectiveShadow)
                        }
                    }
                } else {
                    if (brush != null) {
                        drawText(charLayout, brush = brush, topLeft = Offset(charX, charY), shadow = effectiveShadow)
                    } else {
                        drawText(charLayout, color = color, topLeft = Offset(charX, charY), shadow = effectiveShadow)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawWordSweepPass(
    word: PreparedWord,
    scratch: WordRunScratch,
    groupIndex: Int,
    tSec: Double,
    isLive: Boolean,
    isExiting: Boolean,
    tokens: YumaLyricsTokens,
    look: WordLook,
    litColor: Color,
    translateY: Float = 0f,
) {
    val motion = tokens.motion
    val bounce = motion.wordBounce?.takeIf { isLive && !isExiting && !word.isLineSynced }
        ?.let { wordBounce(tSec - word.startSec, word.durSec, it) }

    val canUseLetters = word.useLetters && word.letterLayouts.size == word.text.length
    if (!canUseLetters) {
        val wordBox = transformedWordRect(word, scratch, groupIndex)
        val brush = buildWordSweepBrush(word, wordBox, look.start, look.end, litColor, scratch, originX = 0f) ?: return
        withWobbleAndBounce(word, scratch, groupIndex, bounce, translateY) {
            drawText(word.textLayout, brush = brush, topLeft = Offset(word.x, word.y), shadow = Shadow.None)
        }
        return
    }

    val animateLetters = isLive && !isExiting
    val waves = if (animateLetters) {
        letterWaves(
            letterCount = word.text.length,
            wordDurSec = word.durSec,
            floatSec = motion.letterWave.secs.toDouble(),
            timing = tokens.timing,
            crestFraction = motion.letterWave.crestFraction,
        )
    } else {
        null
    }
    val n = word.text.length.coerceAtLeast(1).toFloat()
    val elapsed = tSec - word.startSec

    withWobbleAndBounce(word, scratch, groupIndex, bounce, translateY) {
        for (idx in word.text.indices) {
            val charLayout = word.letterLayouts[idx]
            val charX = word.x + word.letterStartXs[idx]
            val charY = word.y
            val charW = charLayout.size.width.toFloat().coerceAtLeast(1f)
            val xs = (look.start * n - idx) * charW
            val xe = (look.end * n - idx) * charW + 1f
            if (xe <= 0f) continue

            val (liftEm, scale) = if (waves != null) {
                letterFloat(
                    elapsedSec = elapsed,
                    wave = waves[idx],
                    isLong = word.isLong,
                    tokens = motion.letterWave,
                    easeInOut = motion.easeInOut,
                    easeOut = motion.easeOut,
                )
            } else {
                0f to 1f
            }
            val liftPx = -liftEm * word.fontSizePx
            val pivot = Offset(
                x = charX + charW * 0.5f,
                y = charY + charLayout.size.height * 0.5f,
            )
            withTransform({
                if (liftPx != 0f) translate(top = liftPx)
                if (abs(scale - 1f) > 1e-4f) scale(scale, scale, pivot = pivot)
            }) {
                if (xs >= charW) {
                    drawText(charLayout, color = litColor, topLeft = Offset(charX, charY), shadow = Shadow.None)
                } else {
                    val brush = scratch.getCharSweepBrush(
                        color = litColor,
                        startX = xs,
                        endX = xe,
                    )
                    drawText(charLayout, brush = brush, topLeft = Offset(charX, charY), shadow = Shadow.None)
                }
            }
        }
    }
}

private inline fun DrawScope.withWobbleAndBounce(
    word: PreparedWord,
    scratch: WordRunScratch,
    groupIndex: Int,
    bounce: Pair<Float, Float>?,
    translateY: Float = 0f,
    block: DrawScope.() -> Unit,
) {
    val hasWobble = scratch.hasWobble(groupIndex)
    if (!hasWobble && bounce == null && translateY == 0f) {
        block()
        return
    }
    withTransform({
        if (translateY != 0f) translate(top = translateY)
        if (hasWobble) {
            val cx = scratch.wobbleCx[groupIndex]
            val tx = scratch.wobbleTx[groupIndex]
            val sx = scratch.wobbleSx[groupIndex]
            if (tx != 0f) translate(left = tx)
            if (abs(sx - 1f) > 1e-4f) scale(sx, 1f, pivot = Offset(cx, word.y + word.height * 0.5f))
        }
        if (bounce != null) {
            val (liftEm, scale) = bounce
            val liftPx = -liftEm * word.fontSizePx
            if (liftPx != 0f) translate(top = liftPx)
            if (abs(scale - 1f) > 1e-4f) {
                scale(scale, scale, pivot = Offset(word.x + word.width * 0.5f, word.y + word.height * 0.5f))
            }
        }
    }) {
        block()
    }
}
