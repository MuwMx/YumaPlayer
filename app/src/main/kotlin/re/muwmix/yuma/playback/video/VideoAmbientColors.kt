/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

@Immutable
internal data class VideoAmbientTones(
    val seamLeft: Color,
    val seamRight: Color,
    val deep: Color,
    val accent: Color,
) {
    fun seam(): Color = Color(
        red = (seamLeft.red + seamRight.red) / 2f,
        green = (seamLeft.green + seamRight.green) / 2f,
        blue = (seamLeft.blue + seamRight.blue) / 2f,
    )

    companion object {
        val Default = VideoAmbientTones(
            seamLeft = Color(0xFF2B2A2D),
            seamRight = Color(0xFF2B2A2D),
            deep = Color(0xFF1A191C),
            accent = Color(0xFF2B2A2D),
        )
    }
}

internal fun extractVideoAmbientTones(
    pixels: IntArray,
    width: Int,
    height: Int,
    insetX: Float = 0f,
    insetY: Float = 0f,
): VideoAmbientTones {
    if (width < 2 || height < 2 || pixels.size < width * height) return VideoAmbientTones.Default

    val left = (insetX * width).toInt().coerceIn(0, width / 2 - 1)
    val right = width - left
    val top = (insetY * height).toInt().coerceIn(0, height / 2 - 1)
    val bottom = height - top
    val span = (bottom - top).coerceAtLeast(1)
    val midX = (left + right) / 2
    val seamTop = top + (span * 0.6f).toInt()
    val accentBottom = top + (span * 0.4f).toInt()
    val step = if (width * height > 4_000) 3 else 1

    return VideoAmbientTones(
        seamLeft = tone(
            averageRegion(pixels, width, left, midX, seamTop, bottom, step),
            minLight = 0.14f,
            maxLight = 0.44f,
            saturation = 1.05f,
        ),
        seamRight = tone(
            averageRegion(pixels, width, midX, right, seamTop, bottom, step),
            minLight = 0.14f,
            maxLight = 0.44f,
            saturation = 1.05f,
        ),
        deep = tone(
            averageRegion(pixels, width, left, right, top, bottom, step),
            minLight = 0.08f,
            maxLight = 0.26f,
            saturation = 0.9f,
        ),
        accent = tone(
            averageRegion(pixels, width, left, right, top, accentBottom, step),
            minLight = 0.16f,
            maxLight = 0.42f,
            saturation = 1.25f,
        ),
    )
}

private fun averageRegion(
    pixels: IntArray,
    width: Int,
    x0: Int,
    x1: Int,
    y0: Int,
    y1: Int,
    step: Int,
): Color {
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0
    var y = y0
    while (y < y1) {
        val row = y * width
        var x = x0
        while (x < x1) {
            val c = pixels[row + x]
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
            n++
            x += step
        }
        y += step
    }
    if (n == 0) return Color.Black
    return Color(red = (r / n).toInt(), green = (g / n).toInt(), blue = (b / n).toInt())
}

private fun tone(color: Color, minLight: Float, maxLight: Float, saturation: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = (hsl[1] * saturation).coerceAtMost(0.62f)
    hsl[2] = hsl[2].coerceIn(minLight, maxLight)
    return Color(ColorUtils.HSLToColor(hsl))
}
