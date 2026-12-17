/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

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

internal data class VideoFrameAnalysis(
    val reading: FrameReading,
    val tones: VideoAmbientTones,
)

internal fun extractVideoAmbientTones(
    pixels: IntArray,
    width: Int,
    height: Int,
    insetX: Float = 0f,
    insetY: Float = 0f,
): VideoAmbientTones = analyzeVideoFrame(
    pixels = pixels,
    width = width,
    height = height,
    insetX = insetX,
    insetY = insetY,
    collectLetterbox = false,
    collectAmbient = true,
).tones

internal fun analyzeVideoFrame(
    pixels: IntArray,
    width: Int,
    height: Int,
    insetX: Float = 0f,
    insetY: Float = 0f,
    collectLetterbox: Boolean = true,
    collectAmbient: Boolean = true,
): VideoFrameAnalysis {
    val unknown = FrameReading(AxisReading.Unknown, AxisReading.Unknown)
    val doLetterbox = collectLetterbox && width >= 8 && height >= 8 && pixels.size >= width * height
    val doAmbient = collectAmbient && width >= 2 && height >= 2 && pixels.size >= width * height
    if (!doLetterbox && !doAmbient) return VideoFrameAnalysis(unknown, VideoAmbientTones.Default)

    val left = if (doAmbient) (insetX * width).toInt().coerceIn(0, width / 2 - 1) else 0
    val right = if (doAmbient) width - left else 0
    val top = if (doAmbient) (insetY * height).toInt().coerceIn(0, height / 2 - 1) else 0
    val bottom = if (doAmbient) height - top else 0
    val span = (bottom - top).coerceAtLeast(1)
    val midX = (left + right) / 2
    val seamTop = top + (span * 0.6f).toInt()
    val accentBottom = top + (span * 0.4f).toInt()

    val rowDark = if (doLetterbox) IntArray(height) else null
    val rowBright = if (doLetterbox) IntArray(height) else null
    val rowSum = if (doLetterbox) LongArray(height) else null
    val colDark = if (doLetterbox) IntArray(width) else null
    val colBright = if (doLetterbox) IntArray(width) else null
    val colSum = if (doLetterbox) LongArray(width) else null
    var brightPixels = 0

    var deepR = 0L; var deepG = 0L; var deepB = 0L; var deepN = 0
    var accR = 0L; var accG = 0L; var accB = 0L; var accN = 0
    var slR = 0L; var slG = 0L; var slB = 0L; var slN = 0
    var srR = 0L; var srG = 0L; var srB = 0L; var srN = 0

    val yStart = if (doLetterbox) 0 else top
    val yEnd = if (doLetterbox) height else bottom
    val xStart = if (doLetterbox) 0 else left
    val xEnd = if (doLetterbox) width else right

    for (y in yStart until yEnd) {
        val rowOffset = y * width
        var rDark = 0
        var rBright = 0
        var rSum = 0L
        val inAmbientY = doAmbient && y in top until bottom
        val isSeamY = inAmbientY && y >= seamTop
        val isAccentY = inAmbientY && y < accentBottom
        for (x in xStart until xEnd) {
            val c = pixels[rowOffset + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            if (doLetterbox) {
                val l = (r * 77 + g * 150 + b * 29) shr 8
                if (l <= VideoLetterbox.DARK_LUMA) {
                    rDark++
                    colDark!![x]++
                }
                if (l >= VideoLetterbox.BRIGHT_LUMA) {
                    rBright++
                    colBright!![x]++
                    brightPixels++
                }
                rSum += l
                colSum!![x] += l
            }
            if (inAmbientY && x in left until right) {
                deepR += r; deepG += g; deepB += b; deepN++
                if (isAccentY) {
                    accR += r; accG += g; accB += b; accN++
                }
                if (isSeamY) {
                    if (x < midX) {
                        slR += r; slG += g; slB += b; slN++
                    } else {
                        srR += r; srG += g; srB += b; srN++
                    }
                }
            }
        }
        if (doLetterbox) {
            rowDark!![y] = rDark
            rowBright!![y] = rBright
            rowSum!![y] = rSum
        }
    }

    val reading = if (doLetterbox) {
        VideoLetterbox.readFrame(
            rowDark = rowDark!!,
            rowBright = rowBright!!,
            rowSum = rowSum!!,
            colDark = colDark!!,
            colBright = colBright!!,
            colSum = colSum!!,
            width = width,
            height = height,
            brightPixels = brightPixels,
        )
    } else {
        unknown
    }

    val tones = if (doAmbient) {
        val hsl = FloatArray(3)
        VideoAmbientTones(
            seamLeft = tone(avgArgb(slR, slG, slB, slN), minLight = 0.14f, maxLight = 0.44f, saturation = 1.05f, hsl = hsl),
            seamRight = tone(avgArgb(srR, srG, srB, srN), minLight = 0.14f, maxLight = 0.44f, saturation = 1.05f, hsl = hsl),
            deep = tone(avgArgb(deepR, deepG, deepB, deepN), minLight = 0.08f, maxLight = 0.26f, saturation = 0.9f, hsl = hsl),
            accent = tone(avgArgb(accR, accG, accB, accN), minLight = 0.16f, maxLight = 0.42f, saturation = 1.25f, hsl = hsl),
        )
    } else {
        VideoAmbientTones.Default
    }

    return VideoFrameAnalysis(reading, tones)
}

private fun avgArgb(r: Long, g: Long, b: Long, n: Int): Int {
    if (n == 0) return 0xFF000000.toInt()
    return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
}

private fun tone(argb: Int, minLight: Float, maxLight: Float, saturation: Float, hsl: FloatArray): Color {
    rgbToHsl((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, hsl)
    val sat = (hsl[1] * saturation).coerceIn(0f, 0.62f)
    val light = hsl[2].coerceIn(minLight, maxLight)
    return Color.hsl(hsl[0], sat, light)
}

internal fun rgbToHsl(r: Int, g: Int, b: Int, out: FloatArray) {
    val rf = r / 255f
    val gf = g / 255f
    val bf = b / 255f
    val max = maxOf(rf, gf, bf)
    val min = minOf(rf, gf, bf)
    val delta = max - min
    val l = (max + min) / 2f

    val h: Float
    val s: Float
    if (delta == 0f) {
        h = 0f
        s = 0f
    } else {
        val denom = 1f - abs(2f * l - 1f)
        s = if (denom <= 0f) 0f else delta / denom
        var rawH = when (max) {
            rf -> ((gf - bf) / delta) % 6f
            gf -> (bf - rf) / delta + 2f
            else -> (rf - gf) / delta + 4f
        } * 60f
        if (rawH < 0f) rawH += 360f
        h = rawH
    }

    out[0] = h.coerceIn(0f, 360f)
    out[1] = s.coerceIn(0f, 1f)
    out[2] = l.coerceIn(0f, 1f)
}
