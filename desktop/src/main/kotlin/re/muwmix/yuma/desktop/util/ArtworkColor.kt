/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Color as AwtColor

/**
 * Picks a readable accent color from the dominant colorful area of an artwork.
 * Falls back to null when the image is missing or effectively grayscale.
 */
object ArtworkColor {
    private val cache = object : LinkedHashMap<String, Color?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color?>?): Boolean = size > 48
    }

    suspend fun accent(url: String?): Color? {
        val key = ImageLoader.normalizeArtworkUrl(url) ?: return null
        synchronized(cache) {
            if (cache.containsKey(key)) return cache[key]
        }
        val bitmap = ImageLoader.load(key) ?: return null
        val accent = withContext(Dispatchers.Default) { extractAccent(bitmap) }
        synchronized(cache) { cache[key] = accent }
        return accent
    }

    private fun extractAccent(bitmap: ImageBitmap): Color? = runCatching {
        val pixels = bitmap.toPixelMap()
        if (pixels.width == 0 || pixels.height == 0) return@runCatching null
        val stepX = (pixels.width / 28).coerceAtLeast(1)
        val stepY = (pixels.height / 28).coerceAtLeast(1)
        val buckets = 24
        val weights = FloatArray(buckets)
        val sumR = FloatArray(buckets)
        val sumG = FloatArray(buckets)
        val sumB = FloatArray(buckets)
        var y = 0
        while (y < pixels.height) {
            var x = 0
            while (x < pixels.width) {
                val color = pixels[x, y]
                if (color.alpha > 0.6f) {
                    val hsb = AwtColor.RGBtoHSB(
                        (color.red * 255f).toInt().coerceIn(0, 255),
                        (color.green * 255f).toInt().coerceIn(0, 255),
                        (color.blue * 255f).toInt().coerceIn(0, 255),
                        null,
                    )
                    val hue = hsb[0]
                    val saturation = hsb[1]
                    val brightness = hsb[2]
                    if (saturation > 0.18f && brightness > 0.14f && brightness < 0.96f) {
                        val bucket = (hue * buckets).toInt().coerceIn(0, buckets - 1)
                        val weight = saturation * (1f - kotlin.math.abs(brightness - 0.55f) * 0.9f)
                        if (weight > 0f) {
                            weights[bucket] += weight
                            sumR[bucket] += color.red * weight
                            sumG[bucket] += color.green * weight
                            sumB[bucket] += color.blue * weight
                        }
                    }
                }
                x += stepX
            }
            y += stepY
        }
        var best = -1
        var bestWeight = 0f
        for (i in weights.indices) {
            if (weights[i] > bestWeight) {
                bestWeight = weights[i]
                best = i
            }
        }
        if (best < 0 || bestWeight <= 0f) return@runCatching null
        Color(
            red = sumR[best] / bestWeight,
            green = sumG[best] / bestWeight,
            blue = sumB[best] / bestWeight,
        )
    }.getOrNull()
}
