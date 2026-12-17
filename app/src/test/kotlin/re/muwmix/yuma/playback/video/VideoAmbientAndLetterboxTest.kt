/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.ui.player.ambient.ToneCount
import re.muwmix.yuma.ui.player.ambient.extractAmbientTones

class VideoAmbientAndLetterboxTest {

    @Test
    fun `analyzeVideoFrame detects horizontal letterbox bars and matches standalone extractors`() {
        val width = 32
        val height = 32
        val barRows = 6
        val black = 0xFF050505.toInt()
        val vividBlue = 0xFF2878E6.toInt()
        val pixels = IntArray(width * height) { index ->
            val y = index / width
            if (y < barRows || y >= height - barRows) black else vividBlue
        }

        val fused = analyzeVideoFrame(pixels, width, height, insetX = 0f, insetY = 0.1875f)
        val standaloneReading = VideoLetterbox.analyze(pixels, width, height)
        val standaloneTones = extractVideoAmbientTones(pixels, width, height, insetX = 0f, insetY = 0.1875f)

        assertEquals(standaloneReading, fused.reading)
        assertEquals(standaloneTones, fused.tones)
        assertEquals(AxisReading.Inset(0f), fused.reading.horizontal)
        assertTrue(fused.reading.vertical is AxisReading.Inset)
        val expectedInset = (barRows + 1).toFloat() / height
        assertEquals(expectedInset, (fused.reading.vertical as AxisReading.Inset).inset, 0.0001f)
    }

    @Test
    fun `analyzeVideoFrame returns zero insets on uniform bright frame`() {
        val width = 24
        val height = 24
        val pixels = IntArray(width * height) { 0xFF90B0D0.toInt() }

        val fused = analyzeVideoFrame(pixels, width, height)

        assertEquals(AxisReading.Inset(0f), fused.reading.vertical)
        assertEquals(AxisReading.Inset(0f), fused.reading.horizontal)
    }

    @Test
    fun `analyzeVideoFrame returns unknown on dark or undersized frames`() {
        val darkPixels = IntArray(16 * 16) { 0xFF020202.toInt() }
        val darkResult = analyzeVideoFrame(darkPixels, 16, 16)
        assertEquals(AxisReading.Unknown, darkResult.reading.vertical)
        assertEquals(AxisReading.Unknown, darkResult.reading.horizontal)

        val tinyResult = analyzeVideoFrame(IntArray(4), 1, 4)
        assertEquals(AxisReading.Unknown, tinyResult.reading.vertical)
        assertEquals(AxisReading.Unknown, tinyResult.reading.horizontal)
        assertEquals(VideoAmbientTones.Default, tinyResult.tones)
    }

    @Test
    fun `extractAmbientTones handles colored, grayscale, and empty synthetic frames`() {
        assertEquals(ToneCount, extractAmbientTones(IntArray(0), 0, 0).size)

        val width = 16
        val height = 16
        val colored = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            when {
                y < height / 3 -> 0xFFE65050.toInt()
                x < width / 2 -> 0xFF204080.toInt()
                else -> 0xFF30A070.toInt()
            }
        }
        assertEquals(ToneCount, extractAmbientTones(colored, width, height).size)

        val grayscale = IntArray(width * height) { index ->
            val y = index / width
            if (y < height / 3) 0xFF909090.toInt() else 0xFF303030.toInt()
        }
        assertEquals(ToneCount, extractAmbientTones(grayscale, width, height).size)
    }
}
