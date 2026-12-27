/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import kotlin.math.abs

internal const val PixelWaveCycleMs = 1600
internal const val PixelWaveHalfWidth = 0.28f

internal fun pixelWaveStrength(position: Float, wavePos: Float): Float {
    val waveDist = abs(position - wavePos)
    val wrapped = if (waveDist < 0.5f) waveDist else 1f - waveDist
    val t = (1f - wrapped / PixelWaveHalfWidth).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun pixelHeadHandoff(slotFrac: Float): Float =
    ((slotFrac - 0.5f) / 0.5f).coerceIn(0f, 1f)

internal fun pixelRawPosition(fraction: Float, count: Int): Float =
    fraction * (count - 1).coerceAtLeast(1)

internal fun pixelFullIndex(rawPos: Float, count: Int): Int =
    rawPos.toInt().coerceIn(0, (count - 1).coerceAtLeast(0))

internal fun pixelSlotFraction(rawPos: Float, fullIdx: Int): Float =
    (rawPos - fullIdx).coerceIn(0f, 1f)
