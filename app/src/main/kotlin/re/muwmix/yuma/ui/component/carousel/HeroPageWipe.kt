/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Adapted from Mochy Music (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.component.carousel

import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

private val FeatherEase = floatArrayOf(0f, 0.104f, 0.352f, 0.648f, 0.896f, 1f)

@Composable
internal fun HeroPageWipe(
    pageOffset: () -> Float,
    curve: () -> Float,
    blur: Boolean,
    blurFactor: Float = 1f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurPx = if (blur) with(LocalDensity.current) { (HeroCarouselTokens.PageSwitchBlur * blurFactor).toPx() } else 0f
    val pageLayer = rememberGraphicsLayer()
    val sourceEdge = remember { PageWipeEdge() }
    val isWipeActive by remember {
        derivedStateOf {
            val a = abs(pageOffset())
            a >= HeroCarouselTokens.PageWipeSettled && a < HeroCarouselTokens.PageWipeHidden
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val d = pageOffset()
                translationX = -d * size.width
                alpha = if (abs(d) >= HeroCarouselTokens.PageWipeHidden) 0f else 1f
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .drawWithContent {
                    if (sourceEdge.update(pageOffset(), size, curve(), blurPx)) {
                        pageLayer.record { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                },
            content = content,
        )
        if (isWipeActive) {
            PageWipeCopy(
                pageLayer = pageLayer,
                pageOffset = pageOffset,
                curve = curve,
                blurPx = blurPx,
            )
        }
    }
}

private class PageWipeEdge {
    var incoming = false
    var centerX = 0f
    var centerY = 0f
    var inner = 0f
    var outer = 0f
    var blur = 0f

    fun update(d: Float, size: Size, curve: Float, blurPx: Float): Boolean {
        val a = abs(d)
        if (a < HeroCarouselTokens.PageWipeSettled || a >= HeroCarouselTokens.PageWipeHidden) return false
        val w = size.width
        val feather = w * HeroCarouselTokens.PageWipeFeather
        val progress = if (d > 0f) 1f - d else -d
        val off = w * HeroCarouselTokens.PageWipeCurveReach / curve.coerceIn(HeroCarouselTokens.PageWipeFlat, 1f)
        centerX = w + off
        centerY = size.height / 2f
        val from = off - feather
        val to = hypot(centerX, centerY)
        val r = from + (to - from) * progress
        incoming = d > 0f
        if (incoming) {
            inner = r
            outer = r + feather
        } else {
            inner = r - feather * HeroCarouselTokens.PageWipeTrail
            outer = inner + feather
        }
        blur = a * blurPx
        val erases = if (incoming) inner < to else outer > off
        return erases || blur > 0.5f
    }
}

@Composable
private fun PageWipeCopy(
    pageLayer: GraphicsLayer,
    pageOffset: () -> Float,
    curve: () -> Float,
    blurPx: Float,
) {
    val edge = remember { PageWipeEdge() }
    val maskCache = remember { PageWipeMaskCache() }

    HeroDownscaledBlur(
        radius = {
            val a = abs(pageOffset())
            if (a < HeroCarouselTokens.PageWipeSettled || a >= HeroCarouselTokens.PageWipeHidden) {
                0f
            } else {
                HeroBlurEffectCache.effectiveRadius(a * blurPx)
            }
        },
        tileMode = Shader.TileMode.CLAMP,
        mask = null,
        offscreen = { abs(pageOffset()) in HeroCarouselTokens.PageWipeSettled..HeroCarouselTokens.PageWipeHidden },
        modifier = Modifier.fillMaxSize(),
    ) { fullSize ->
        if (!edge.update(pageOffset(), fullSize, curve(), blurPx)) return@HeroDownscaledBlur
        val w = fullSize.width
        val h = fullSize.height
        val halfH = h / 2f

        fun fullyInside(radius: Float): Float =
            if (radius > halfH) min(w, edge.centerX - sqrt(radius * radius - halfH * halfH)) else w

        val left: Float
        val right: Float
        val maskLeft: Float
        val maskRight: Float

        if (edge.incoming) {
            left = (edge.centerX - edge.outer).coerceAtLeast(0f)
            right = w
            maskLeft = left
            maskRight = fullyInside(edge.inner)
        } else {
            left = 0f
            right = fullyInside(edge.inner)
            maskLeft = (edge.centerX - edge.outer).coerceAtLeast(0f)
            maskRight = right
        }

        if (right <= left) return@HeroDownscaledBlur

        clipRect(left, 0f, right, h) { drawLayer(pageLayer) }

        if (maskRight > maskLeft) {
            val brush = maskCache.brushFor(
                incoming = edge.incoming,
                startRatio = edge.inner / edge.outer,
                centerX = edge.centerX,
                centerY = edge.centerY,
                radius = edge.outer,
            )
            drawRect(
                brush = brush,
                topLeft = Offset(maskLeft, 0f),
                size = Size(maskRight - maskLeft, h),
                blendMode = BlendMode.DstOut,
            )
        }
    }
}

private class PageWipeMaskCache {
    private val stopsBuffer = Array(FeatherEase.size) { 0f to Color.Transparent }
    private var lastIncoming = false
    private var lastStart = Float.NaN
    private var lastCenterX = Float.NaN
    private var lastCenterY = Float.NaN
    private var lastRadius = Float.NaN
    private var cachedBrush: Brush? = null

    fun brushFor(
        incoming: Boolean,
        startRatio: Float,
        centerX: Float,
        centerY: Float,
        radius: Float,
    ): Brush {
        val s = startRatio.coerceIn(0f, 0.999f)
        val existing = cachedBrush
        if (existing != null &&
            lastIncoming == incoming &&
            lastStart == s &&
            lastCenterX == centerX &&
            lastCenterY == centerY &&
            lastRadius == radius
        ) {
            return existing
        }
        val inside = if (incoming) Color.Transparent else Color.Black
        val outside = if (incoming) Color.Black else Color.Transparent
        val lastIndex = FeatherEase.size - 1f
        for (i in FeatherEase.indices) {
            val t = i / lastIndex
            stopsBuffer[i] = (s + (1f - s) * t) to lerp(inside, outside, FeatherEase[i])
        }
        val brush = Brush.radialGradient(
            colorStops = stopsBuffer,
            center = Offset(centerX, centerY),
            radius = radius,
        )
        lastIncoming = incoming
        lastStart = s
        lastCenterX = centerX
        lastCenterY = centerY
        lastRadius = radius
        cachedBrush = brush
        return brush
    }
}

internal fun Modifier.heroPageMediaDrift(pageOffset: () -> Float): Modifier = graphicsLayer {
    val d = pageOffset().coerceIn(-1f, 1f)
    val scale = 1f + 2f * HeroCarouselTokens.PageMediaTravel * abs(d)
    scaleX = scale
    scaleY = scale
    translationX = d * size.width * HeroCarouselTokens.PageMediaTravel
}

internal fun Modifier.heroPageTextDrift(pageOffset: () -> Float): Modifier = graphicsLayer {
    val d = pageOffset()
    translationX = d * size.width * (HeroCarouselTokens.PageTextTravel + HeroCarouselTokens.PageMediaTravel)
    alpha = (1f - abs(d) * 1.9f).coerceIn(0f, 1f)
}
