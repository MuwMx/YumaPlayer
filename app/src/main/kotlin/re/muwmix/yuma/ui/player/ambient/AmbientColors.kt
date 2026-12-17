/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.ambient

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.playback.video.rgbToHsl
import kotlin.math.abs

private const val FadeMs = 1_400
private const val MinChange = 0.035f
private const val PublishMs = 33L
private const val PicturePx = 32
private const val CacheSize = 48

private const val SeamRegionStartY = 0.60f

// Левый/нижний тёмный подтон
private const val SeamLeftSatBoost = 1.20f
private const val SeamLeftMinSat = 0.20f
private const val SeamLeftMaxSat = 0.85f
private const val SeamLeftMinLight = 0.08f
private const val SeamLeftMaxLight = 0.24f

// Правый/центральный основной насыщенный цвет
private const val SeamRightSatBoost = 1.35f
private const val SeamRightMinSat = 0.35f
private const val SeamRightMaxSat = 0.95f
private const val SeamRightMinLight = 0.28f
private const val SeamRightMaxLight = 0.48f

// Глубокая тёмная база
private const val DeepSatBoost = 1.15f
private const val DeepMaxSat = 0.80f
private const val DeepMinLight = 0.03f
private const val DeepMaxLight = 0.11f

// Верхний светлый/акцентный блик
private const val GrayscaleSatThreshold = 0.08f
private const val AccentTargetBrightness = 0.82f
private const val AccentSatWeight = 0.70f
private const val AccentLumaWeight = 0.60f
private const val AccentSatBoost = 1.15f
private const val AccentMinSat = 0.15f
private const val AccentMaxSat = 0.90f
private const val AccentMinLight = 0.55f
private const val AccentMaxLight = 0.86f

internal const val ToneSeamLeft = 0
internal const val ToneSeamRight = 1
internal const val ToneDeep = 2
internal const val ToneAccent = 3
internal const val ToneCount = 4

private val DefaultBackgroundBase = Color(0xFF2B2A2D)

@Stable
class AmbientColors internal constructor(private val scope: CoroutineScope) {
    private var shownTones by mutableStateOf(List(ToneCount) { DefaultBackgroundBase })
    private var target: List<Color>? = null
    private var picture: List<Color>? = null
    var isLive by mutableStateOf(false)
        private set
    private var fade: Job? = null

    fun tone(index: Int): Color = shownTones.getOrElse(index) { DefaultBackgroundBase }

    fun seam(): Color {
        val a = shownTones.getOrElse(ToneSeamLeft) { DefaultBackgroundBase }
        val b = shownTones.getOrElse(ToneSeamRight) { DefaultBackgroundBase }
        return Color((a.red + b.red) / 2f, (a.green + b.green) / 2f, (a.blue + b.blue) / 2f)
    }

    fun picture(colors: List<Color>) {
        picture = colors
        if (!isLive) ease(colors)
    }

    fun live(colors: List<Color>) {
        isLive = true
        ease(colors)
    }

    fun forgetLive() {
        isLive = false
    }

    fun endLive() {
        if (!isLive) return
        isLive = false
        picture?.let(::ease)
    }

    private fun ease(next: List<Color>) {
        if (next.size < ToneCount) return
        val last = target
        if (last != null && last.indices.all { distance(last[it], next[it]) < MinChange }) return
        target = next
        val from = shownTones
        fade?.cancel()
        fade = scope.launch {
            val start = withFrameMillis { it }
            var handedOut = start
            while (true) {
                val now = withFrameMillis { it }
                val t = ((now - start).toFloat() / FadeMs).coerceIn(0f, 1f)
                if (t >= 1f) break
                if (now - handedOut >= PublishMs) {
                    handedOut = now
                    val k = FastOutSlowInEasing.transform(t)
                    shownTones = List(ToneCount) { lerp(from[it], next[it], k) }
                }
            }
            shownTones = next
        }
    }

    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))
}

internal val LocalAmbientColors = staticCompositionLocalOf<AmbientColors?> { null }

@Composable
fun rememberAmbientColors(): AmbientColors {
    val scope = rememberCoroutineScope()
    return remember(scope) { AmbientColors(scope) }
}

@Composable
fun FollowPicture(colors: AmbientColors, url: String?) {
    val context = LocalContext.current
    LaunchedEffect(colors, url) {
        colors.forgetLive()
        if (url.isNullOrBlank()) return@LaunchedEffect
        val tones = pictureTones(context, url) ?: return@LaunchedEffect
        colors.picture(tones)
    }
}

private val pictureCache = LruCache<String, List<Color>>(CacheSize)

suspend fun pictureTones(context: Context, url: String): List<Color>? {
    pictureCache.get(url)?.let { return it }
    val bitmap = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(PicturePx, PicturePx)
                .allowHardware(false)
                .build()
            context.imageLoader.execute(request).image?.toBitmap()
        }.getOrNull()
    } ?: return null

    return withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return@withContext null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        extractAmbientTones(pixels, w, h)
    }?.also { pictureCache.put(url, it) }
}

internal fun extractAmbientTones(pixels: IntArray, width: Int, height: Int): List<Color> {
    if (pixels.isEmpty() || width <= 0 || height <= 0 || pixels.size < width * height) {
        return List(ToneCount) { DefaultBackgroundBase }
    }

    val midX = width / 2
    val seamY = (height * SeamRegionStartY).toInt().coerceIn(0, height - 1)
    val topThirdEnd = (height / 3).coerceAtLeast(1)

    var leftR = 0L; var leftG = 0L; var leftB = 0L; var leftCount = 0
    var rightR = 0L; var rightG = 0L; var rightB = 0L; var rightCount = 0
    var deepR = 0L; var deepG = 0L; var deepB = 0L; var deepCount = 0
    var topR = 0L; var topG = 0L; var topB = 0L; var topCount = 0

    var bestPixel = 0
    var bestScore = -1f
    var maxSat = 0f

    for (y in 0 until height) {
        val row = y * width
        val isSeamY = y >= seamY
        val isTopThird = y < topThirdEnd
        for (x in 0 until width) {
            val c = pixels[row + x]
            val ri = (c shr 16) and 0xFF
            val gi = (c shr 8) and 0xFF
            val bi = c and 0xFF

            deepR += ri; deepG += gi; deepB += bi; deepCount++
            if (x < midX) {
                if (isSeamY) {
                    leftR += ri; leftG += gi; leftB += bi; leftCount++
                }
            } else {
                rightR += ri; rightG += gi; rightB += bi; rightCount++
            }
            if (isTopThird) {
                topR += ri; topG += gi; topB += bi; topCount++
            }

            val r = ri / 255f
            val g = gi / 255f
            val b = bi / 255f
            val maxChannel = maxOf(r, maxOf(g, b))
            val minChannel = minOf(r, minOf(g, b))
            val delta = maxChannel - minChannel
            val sat = if (delta == 0f) {
                0f
            } else {
                val denom = 1f - abs(maxChannel + minChannel - 1f)
                if (denom <= 0f) 0f else (delta / denom).coerceIn(0f, 1f)
            }
            if (sat > maxSat) maxSat = sat
            val score = (sat * AccentSatWeight + maxChannel * AccentLumaWeight) *
                (1f - abs(maxChannel - AccentTargetBrightness))
            if (score > bestScore) {
                bestScore = score
                bestPixel = c
            }
        }
    }

    val hsl = FloatArray(3)
    val seamLeft = clampTone(avgArgb(leftR, leftG, leftB, leftCount), SeamLeftSatBoost, SeamLeftMinSat, SeamLeftMaxSat, SeamLeftMinLight, SeamLeftMaxLight, hsl)
    val seamRight = clampTone(avgArgb(rightR, rightG, rightB, rightCount), SeamRightSatBoost, SeamRightMinSat, SeamRightMaxSat, SeamRightMinLight, SeamRightMaxLight, hsl)
    val deep = clampTone(avgArgb(deepR, deepG, deepB, deepCount), DeepSatBoost, 0f, DeepMaxSat, DeepMinLight, DeepMaxLight, hsl)
    val accentBase = if (maxSat < GrayscaleSatThreshold) avgArgb(topR, topG, topB, topCount) else bestPixel
    val accent = clampTone(accentBase, AccentSatBoost, AccentMinSat, AccentMaxSat, AccentMinLight, AccentMaxLight, hsl)
    return listOf(seamLeft, seamRight, deep, accent)
}

private fun avgArgb(r: Long, g: Long, b: Long, count: Int): Int {
    if (count == 0) return 0xFF000000.toInt()
    return (0xFF shl 24) or ((r / count).toInt() shl 16) or ((g / count).toInt() shl 8) or (b / count).toInt()
}

private fun clampTone(argb: Int, satBoost: Float, minSat: Float, maxSat: Float, minLight: Float, maxLight: Float, hsl: FloatArray): Color {
    rgbToHsl((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, hsl)
    val sat = (hsl[1] * satBoost).coerceIn(minSat, maxSat)
    val light = hsl[2].coerceIn(minLight, maxLight)
    return Color.hsl(hsl[0], sat, light)
}
