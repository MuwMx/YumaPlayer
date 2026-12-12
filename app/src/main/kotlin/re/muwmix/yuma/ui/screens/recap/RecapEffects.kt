// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import moe.rukamori.archivetune.ui.player.ambient.asAgslPaintShader
import moe.rukamori.archivetune.ui.player.ambient.createAgslShader
import moe.rukamori.archivetune.ui.player.ambient.setAgslUniform
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Dot grid

/** The square dot pattern behind the page header and the story: one tiled shader, one draw. */
internal fun Modifier.recapDots(
    color: () -> Color,
    alpha: () -> Float = { 1f },
    spacing: Dp = 17.dp,
    radius: Dp = 1.3.dp,
): Modifier = drawWithCache {
    val step = spacing.toPx().roundToInt().coerceAtLeast(4)
    val tile = ImageBitmap(step, step)
    androidx.compose.ui.graphics.Canvas(tile).drawCircle(
        Offset(step / 2f, step / 2f),
        radius.toPx(),
        Paint().apply {
            this.color = Color.White
            isAntiAlias = true
        },
    )
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    var lastColor = Color.Unspecified
    var filter: ColorFilter? = null
    // behind the content: over the giant words (drawn before this), under any children
    onDrawBehind {
        val a = alpha()
        if (a <= 0.004f) return@onDrawBehind
        val c = color()
        if (c != lastColor) {
            lastColor = c
            filter = ColorFilter.tint(c, BlendMode.SrcIn)
        }
        drawRect(brush, alpha = a, colorFilter = filter)
    }
}

// ---------------------------------------------------------------------------------------------
// Mesh gradient

/**
 * A slow mesh of the palette's four colours, bent by a gentle warp. Android 13+ draws it as one
 * shader pass (blob centres are worked out here, so the GPU does two sines a pixel); older phones
 * get three soft blobs over the base colour.
 */
@Composable
internal fun MeshGradient(
    palette: () -> RecapPalette,
    time: RecapTime,
    alpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) createAgslShader(MeshShaderSource) else null }
    Spacer(
        modifier = modifier.drawWithCache {
            onDrawBehind {
                val a = alpha()
                if (a <= 0.003f) return@onDrawBehind
                val p = palette()
                val t = time.sway * 0.22f
                val aspect = size.height / size.width
                val centers = floatArrayOf(
                    0.15f + 0.30f * sin(t * 0.9f), aspect * (0.18f + 0.14f * cos(t * 0.7f)),
                    0.85f + 0.22f * cos(t * 0.8f + 1.3f), aspect * (0.38f + 0.20f * sin(t * 0.6f + 2.1f)),
                    0.25f + 0.28f * cos(t * 0.55f + 3.2f), aspect * (0.72f + 0.16f * sin(t * 0.85f + 0.7f)),
                    0.80f + 0.20f * sin(t * 0.75f + 4.1f), aspect * (0.94f + 0.10f * cos(t * 0.95f)),
                )
                if (shader != null && Build.VERSION.SDK_INT >= 33) {
                    MeshShader.setUniforms(shader, size.width, size.height, t, centers, p)
                    drawRect(ShaderBrush(shader.asAgslPaintShader()), alpha = a)
                } else {
                    drawMeshFallback(p, centers, a)
                }
            }
        },
    )
}

private fun DrawScope.drawMeshFallback(p: RecapPalette, centers: FloatArray, alpha: Float) {
    drawRect(p.c0, alpha = alpha)
    val blobs = arrayOf(p.c1, p.c2, p.c3)
    val radius = size.width * 0.95f
    for (i in blobs.indices) {
        val c = Offset(centers[(i + 1) * 2] * size.width, centers[(i + 1) * 2 + 1] * size.width)
        drawCircle(
            Brush.radialGradient(listOf(blobs[i], blobs[i].copy(alpha = 0f)), center = c, radius = radius),
            radius = radius,
            center = c,
            alpha = alpha,
        )
    }
}

private object MeshShader {
    @RequiresApi(33)
    fun setUniforms(shader: Any, w: Float, h: Float, t: Float, centers: FloatArray, p: RecapPalette) {
        shader.setAgslUniform("resolution", w, h)
        shader.setAgslUniform("time", t)
        val s = shader as android.graphics.RuntimeShader
        s.setFloatUniform("a", centers[0], centers[1])
        s.setFloatUniform("b", centers[2], centers[3])
        s.setFloatUniform("c", centers[4], centers[5])
        s.setFloatUniform("d", centers[6], centers[7])
        s.setFloatUniform("c0", p.c0.red, p.c0.green, p.c0.blue)
        s.setFloatUniform("c1", p.c1.red, p.c1.green, p.c1.blue)
        s.setFloatUniform("c2", p.c2.red, p.c2.green, p.c2.blue)
        s.setFloatUniform("c3", p.c3.red, p.c3.green, p.c3.blue)
    }
}

private const val MeshShaderSource = """
uniform float2 resolution;
uniform float time;
uniform float2 a;
uniform float2 b;
uniform float2 c;
uniform float2 d;
uniform float3 c0;
uniform float3 c1;
uniform float3 c2;
uniform float3 c3;

float weight(float2 p, float2 q) {
    float2 v = p - q;
    float w = 1.0 / (0.03 + dot(v, v) * 2.4);
    return w * w;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord / resolution.x;
    p += 0.06 * float2(sin(p.y * 3.3 + time * 2.1), cos(p.x * 2.9 - time * 1.7));
    float wa = weight(p, a);
    float wb = weight(p, b);
    float wc = weight(p, c);
    float wd = weight(p, d);
    float3 col = (c0 * wa + c1 * wb + c2 * wc + c3 * wd) / (wa + wb + wc + wd);
    // a little dither so the dark ramps don't band
    float n = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453);
    col += (n - 0.5) / 255.0;
    return half4(half3(col), 1.0);
}
"""

// ---------------------------------------------------------------------------------------------
// Odometer

/**
 * [text] whose digits roll into place like an odometer as [progress] goes 0..1, staggered left to
 * right, while letters rise in. Drawn glyph by glyph with tabular digits, so nothing reflows.
 */
@Composable
internal fun OdometerText(
    text: String,
    style: TextStyle,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: () -> Color = { style.color },
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tnum = remember(style) { style.copy(fontFeatureSettings = "tnum") }
    val full = remember(text, tnum) { measurer.measure(text, tnum, softWrap = false, maxLines = 1) }
    val lefts = remember(full) { FloatArray(text.length) { full.getBoundingBox(it).left } }
    val glyphs = remember(text, tnum) {
        val chars = (text.toSet() + ('0'..'9')).filter { it != ' ' }
        chars.associateWith { measurer.measure(it.toString(), tnum, softWrap = false, maxLines = 1) }
    }
    val width = with(density) { full.size.width.toDp() }
    val height = with(density) { full.size.height.toDp() }
    Spacer(
        modifier = modifier
            .size(width, height)
            .drawWithCache {
                val lineH = full.size.height.toFloat()
                onDrawBehind {
                    val p = progress().coerceIn(0f, 1f)
                    val c = color()
                    for (i in text.indices) {
                        val ch = text[i]
                        if (ch == ' ') continue
                        val local = stagger(p, i, text.length, length = 0.62f)
                        if (local <= 0f) continue
                        val x = lefts[i]
                        if (ch.isDigit()) {
                            val digit = ch - '0'
                            val spins = 1 + i % 3
                            val value = (spins * 10 + digit) * easeOutCubic(local)
                            val base = floor(value).toInt()
                            val frac = value - base
                            val fadeIn = (local * 5f).coerceAtMost(1f)
                            clipRect(left = x - 4f, top = 0f, right = x + (glyphs[ch]?.size?.width ?: 0) + 4f, bottom = lineH) {
                                glyphs['0' + base % 10]?.let { drawText(it, color = c, topLeft = Offset(x, -frac * lineH), alpha = (1f - frac) * fadeIn) }
                                if (frac > 0.001f) {
                                    glyphs['0' + (base + 1) % 10]?.let { drawText(it, color = c, topLeft = Offset(x, (1f - frac) * lineH), alpha = frac * fadeIn) }
                                }
                            }
                        } else {
                            val e = easeOutCubic(local)
                            glyphs[ch]?.let { drawText(it, color = c, topLeft = Offset(x, (1f - e) * lineH * 0.35f), alpha = e) }
                        }
                    }
                }
            },
    )
}

// ---------------------------------------------------------------------------------------------
// Gradient text that settles to white

/**
 * Tints whatever it wraps (text) with a moving gradient of [colors], easing to plain white as
 * [whiteness] reaches 1. The offscreen layer only exists while the tint is showing.
 */
internal fun Modifier.gradientToWhite(colors: () -> List<Color>, whiteness: () -> Float, time: RecapTime): Modifier = this
    // SrcIn has to blend into the text's own buffer: without one it lands on everything already
    // drawn under the text and fills its whole box (the white bar under the artist photo)
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .then(
        Modifier.drawWithContent {
            drawContent()
            val w = whiteness()
            if (w >= 0.999f) return@drawWithContent
            val shift = ((time.seconds * 0.35) % 1.0).toFloat() * size.width * 2f
            val tinted = colors().map { lerp(it, Color.White, w) }
            drawRect(
                Brush.linearGradient(
                    tinted + tinted.first(),
                    start = Offset(-size.width * 2f + shift, 0f),
                    end = Offset(shift, size.height),
                    tileMode = TileMode.Repeated,
                ),
                blendMode = BlendMode.SrcIn,
            )
        },
    )

/** Brightened copies of a palette for text: the mesh tones themselves are too dark to read on it. */
internal fun RecapPalette.textColors(): List<Color> = listOf(c1, c3, c0, c2).map { c ->
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(c.toArgb(), hsl)
    hsl[1] = (hsl[1] + 0.2f).coerceAtMost(0.95f)
    hsl[2] = 0.78f
    Color(ColorUtils.HSLToColor(hsl))
}
