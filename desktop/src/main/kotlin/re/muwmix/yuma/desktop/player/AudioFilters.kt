/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.player

import re.muwmix.yuma.desktop.data.EqualizerSettings
import java.util.Locale
import kotlin.math.abs

/**
 * Builds the mpv `af` chain for the 10-band equalizer, bass boost, preamp and limiter.
 * Returns an empty string when the equalizer is disabled or completely flat.
 */
fun buildAudioFilter(eq: EqualizerSettings): String {
    if (!eq.enabled) return ""
    val parts = mutableListOf<String>()
    fun f(value: Float) = String.format(Locale.US, "%.2f", value)
    if (abs(eq.preamp) >= 0.05f) parts += "volume=${f(eq.preamp)}dB"
    if (eq.bassBoost > 0.05f) parts += "bass=g=${f(eq.bassBoost)}:f=100:t=q:w=0.7"
    eq.bands.forEachIndexed { index, gain ->
        if (abs(gain) >= 0.05f && index < EqualizerSettings.BAND_FREQUENCIES.size) {
            parts += "equalizer=f=${EqualizerSettings.BAND_FREQUENCIES[index]}:t=q:w=1.41:g=${f(gain)}"
        }
    }
    if (parts.isEmpty()) return ""
    if (eq.limiter) parts += "alimiter=limit=0.95"
    return "lavfi=[${parts.joinToString(",")}]"
}
