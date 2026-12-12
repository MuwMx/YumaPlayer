// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

// RecapVisuals.kt
//
// The pieces the Recap page, the recap story and Stats share: one clock, the dot grid, the giant
// slow-moving words behind everything, the moving cover/artist gradient, odometer numbers and the
// gradient-to-white text. All of them animate in draw or layer lambdas only, so a running page
// redraws but never recomposes.

package moe.rukamori.archivetune.ui.screens.recap

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import moe.rukamori.archivetune.ui.utils.resize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Clock

/**
 * One time base for the page and the story. The giant words' positions are a pure function of it,
 * so when the story takes over from the page the column carries on exactly where it was.
 */
internal object RecapClock {
    private val epoch = System.nanoTime()
    fun seconds(frameNanos: Long): Double = (frameNanos - epoch) / 1_000_000_000.0
}

@Stable
internal class RecapTime {
    var frameNanos by mutableLongStateOf(System.nanoTime())

    val seconds: Double get() = RecapClock.seconds(frameNanos)

    /** Seconds wrapped to a small range, for sin/cos sway where float precision matters more than continuity. */
    val sway: Float get() = (seconds % 3600.0).toFloat()
}

/**
 * Ticks every frame while [running] and not [held]. Read it only inside draw/graphicsLayer lambdas.
 * [held] is read as a lambda so flipping it never recomposes the caller.
 */
@Composable
internal fun rememberRecapTime(running: Boolean = true, held: () -> Boolean = { false }): RecapTime {
    val time = remember { RecapTime() }
    val isHeld by rememberUpdatedState(held)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (true) {
            if (isHeld()) snapshotFlow { isHeld() }.first { !it }
            withInfiniteAnimationFrameNanos { time.frameNanos = it }
        }
    }
    return time
}

// ---------------------------------------------------------------------------------------------
// Easing

internal fun easeOutCubic(t: Float): Float = 1f - (1f - t) * (1f - t) * (1f - t)
internal fun easeInCubic(t: Float): Float = t * t * t
internal fun easeInOutCubic(t: Float): Float =
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

internal fun easeOutBack(t: Float, overshoot: Float = 1.5f): Float {
    val c3 = overshoot + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + overshoot * x * x
}

internal fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Item [index] of [count]'s share of a staggered 0..1 [progress]; each item runs for [length] of it. */
internal fun stagger(progress: Float, index: Int, count: Int, length: Float = 0.55f): Float {
    if (count <= 1) return progress.coerceIn(0f, 1f)
    val start = index * (1f - length) / (count - 1)
    return ((progress - start) / length).coerceIn(0f, 1f)
}

// ---------------------------------------------------------------------------------------------
// Giant words

/** The text-plane font size: one size everywhere, so a column handed between screens matches. */
internal val GiantFontSize = 178.dp

@Stable
internal class GiantRow(word: String, filled: Boolean) {
    var word by mutableStateOf(word)

    /** 0 = empty, 1 = full. Falling, it slides out to [side]; rising, it slides in from [side]. */
    val fill = Animatable(if (filled) 1f else 0f)
    var side by mutableFloatStateOf(1f)

    suspend fun slideOut(durationMs: Int = 520) {
        side = -1f
        fill.animateTo(0f, androidx.compose.animation.core.tween(durationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }

    suspend fun slideIn(newWord: String = word, durationMs: Int = 900) {
        if (fill.value <= 0.001f) {
            word = newWord
        } else if (newWord != word) {
            slideOut()
            word = newWord
        }
        side = 1f
        fill.animateTo(1f, androidx.compose.animation.core.tween(durationMs, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
}

/**
 * Rows of one huge word, endlessly sliding. Rotated 90° the rows read as columns (the page header
 * shows only row 0, hugging the right edge); turning the plane back is the story's "warp" from
 * columns into rows. Rows are indexed -[half]..[half] from the plane's centre.
 */
@Stable
internal class GiantTextState(word: String, val half: Int = 4, filledRows: IntRange = 0..0) {
    val rows: List<GiantRow> = (-half..half).map { GiantRow(word, it in filledRows) }
    fun row(index: Int): GiantRow = rows[index + half]

    val rotation = Animatable(90f)

    /** Plane centre as a fraction of the width. */
    val centerX = Animatable(PageColumnCenterX)

    /** Plane centre's offset from the vertical middle, in px, screen space. */
    val offsetY = Animatable(0f)
    val scale = Animatable(1f)
    val alpha = Animatable(1f)

    /** Read in draw, so a colour made of animated values follows them without recomposing. */
    var color: () -> Color = { Color(0xFF272727) }

    companion object {
        const val PageColumnCenterX = 0.86f
    }
}

/** Half-resolution bitmaps of each word, so a 178dp glyph run is a textured quad, not a path fill. */
private class GiantWordCache(private val measurer: TextMeasurer) {
    class Word(val image: ImageBitmap, val tileWidth: Float, val drawSize: IntSize, val capCenterY: Float)

    private val words = HashMap<String, Word>()

    fun get(word: String, fontPx: Float, density: Density): Word = words.getOrPut(word) {
        val renderScale = 0.5f
        val sizePx = fontPx * renderScale
        val style = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (sizePx / density.density / density.fontScale).sp,
            letterSpacing = (-0.03).em,
            color = Color.White,
        )
        val layout = measurer.measure(word, style, softWrap = false, maxLines = 1, overflow = TextOverflow.Visible)
        val w = layout.size.width.coerceAtLeast(1)
        val h = layout.size.height.coerceAtLeast(1)
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(w.toFloat(), h.toFloat())) {
            drawText(layout)
        }
        // Inter's cap height is ~0.727 em: centre the capitals, not the line box, on the row
        val capCenter = layout.firstBaseline - 0.727f * sizePx / 2f
        Word(
            image = image,
            tileWidth = (w + sizePx * 0.22f) / renderScale,
            drawSize = IntSize((w / renderScale).roundToInt(), (h / renderScale).roundToInt()),
            capCenterY = capCenter / renderScale,
        )
    }
}

/**
 * Draws a [GiantTextState] across the whole of its bounds. [centerY] puts the plane's centre
 * somewhere other than the middle - the page header pins it to the middle of the *screen*, so the
 * column it shows is the very one the full-screen story continues.
 */
internal fun Modifier.giantText(
    state: GiantTextState,
    time: RecapTime,
    measurer: TextMeasurer,
    centerY: (DrawScope.() -> Float)? = null,
): Modifier = drawWithCache {
    val cache = GiantWordCache(measurer)
    val fontPx = GiantFontSize.toPx()
    val capHeight = 0.727f * fontPx
    val pitch = capHeight * 1.16f
    val baseSpeed = 22.dp.toPx()
    var lastColor = Color.Unspecified
    var filter: ColorFilter? = null
    onDrawBehind {
        val planeAlpha = state.alpha.value
        if (planeAlpha <= 0.003f) return@onDrawBehind
        val color = state.color()
        if (color != lastColor) {
            lastColor = color
            filter = ColorFilter.tint(color, BlendMode.SrcIn)
        }
        val span = hypot(size.width, size.height) * 1.1f / state.scale.value.coerceAtLeast(0.2f)
        val seconds = time.seconds
        withTransform({
            translate(state.centerX.value * size.width, (centerY?.invoke(this@onDrawBehind) ?: (size.height / 2f)) + state.offsetY.value)
            rotate(state.rotation.value, pivot = Offset.Zero)
            scale(state.scale.value, state.scale.value, pivot = Offset.Zero)
        }) {
            state.rows.forEachIndexed { i, row ->
                val fill = row.fill.value
                if (fill <= 0.002f) return@forEachIndexed
                val index = i - state.half
                val word = cache.get(row.word, fontPx, this)
                val direction = if (index % 2 == 0) -1.0 else 1.0
                val speed = baseSpeed * (1.0 + 0.18 * ((index + 8) % 3))
                val phase = ((seconds * speed) % word.tileWidth) * direction
                val slide = (1f - easeOutCubic(fill)) * span * row.side
                val base = phase.toFloat() + slide
                val tiles = ceil((base + span / 2f) / word.tileWidth)
                var x = base - tiles * word.tileWidth
                val top = index * pitch - word.capCenterY
                while (x < span / 2f) {
                    drawImage(
                        image = word.image,
                        dstOffset = IntOffset(x.roundToInt(), top.roundToInt()),
                        dstSize = word.drawSize,
                        alpha = planeAlpha * fill,
                        colorFilter = filter,
                    )
                    x += word.tileWidth
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Moving gradient from a picture

/** Four tones taken from a cover or an artist photo, dark enough that white text always reads. */
@Stable
internal class RecapPalette(val c0: Color, val c1: Color, val c2: Color, val c3: Color) {
    companion object {
        val Story = RecapPalette(Color(0xFF0C0C0C), Color(0xFF0C0C0C), Color(0xFF0C0C0C), Color(0xFF0C0C0C))

        /** The mock's red, for when a picture can't be read. */
        val Fallback = RecapPalette(Color(0xFF732C2A), Color(0xFF7A3B26), Color(0xFF4E1D1C), Color(0xFF6B3324))
    }
}

internal fun lerp(a: RecapPalette, b: RecapPalette, t: Float): RecapPalette = when {
    t <= 0f -> a
    t >= 1f -> b
    else -> RecapPalette(lerp(a.c0, b.c0, t), lerp(a.c1, b.c1, t), lerp(a.c2, b.c2, t), lerp(a.c3, b.c3, t))
}

internal object RecapPalettes {
    private val cache = LruCache<String, RecapPalette>(24)

    suspend fun extract(context: Context, url: String?): RecapPalette {
        if (url.isNullOrBlank()) return RecapPalette.Fallback
        cache.get(url)?.let { return it }
        return try {
            withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context)
                    .data(url.resize(120, 120))
                    .size(96, 96)
                    .allowHardware(false)
                    .build()
                val bitmap = context.imageLoader.execute(request).image?.toBitmap()
                    ?: return@withContext RecapPalette.Fallback
                val palette = withContext(Dispatchers.Default) {
                    val p = Palette.from(bitmap).maximumColorCount(16).generate()
                    val dominant = p.swatches.maxByOrNull { it.population }?.rgb ?: return@withContext RecapPalette.Fallback
                    RecapPalette(
                        c0 = tone(dominant, 0.30f, 0f),
                        c1 = tone(p.vibrantSwatch?.rgb ?: p.lightVibrantSwatch?.rgb ?: dominant, 0.35f, 14f),
                        c2 = tone(p.darkVibrantSwatch?.rgb ?: p.darkMutedSwatch?.rgb ?: dominant, 0.19f, -10f),
                        c3 = tone(p.mutedSwatch?.rgb ?: p.lightMutedSwatch?.rgb ?: dominant, 0.26f, 24f),
                    )
                }
                cache.put(url, palette)
                palette
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            RecapPalette.Fallback
        }
    }

    // the swatch's hue at a fixed lightness, saturation capped; [hueShift] keeps two swatches of
    // the same colour from collapsing into one flat tone
    private fun tone(argb: Int, lightness: Float, hueShift: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        val grey = hsl[1] < 0.08f
        hsl[0] = (hsl[0] + if (grey) 0f else hueShift + 360f) % 360f
        hsl[1] = if (grey) hsl[1] else hsl[1].coerceIn(0.32f, 0.68f)
        hsl[2] = lightness
        return Color(ColorUtils.HSLToColor(hsl))
    }
}

internal suspend fun shareRecapGraphicsLayer(
    context: Context,
    graphicsLayer: GraphicsLayer,
    year: Int,
) {
    val rawBitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && rawBitmap.config == Bitmap.Config.HARDWARE) {
        rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        rawBitmap
    }
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File(dir, "yuma_recap_${year}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
    }
    withContext(Dispatchers.Main) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
