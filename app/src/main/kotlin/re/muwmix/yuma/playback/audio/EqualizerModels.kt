/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Serializable
data class EqProfile(
    val id: String,
    val name: String,
    val bandCenterFreqHz: List<Int> = emptyList(),
    val bandLevelsMb: List<Int> = emptyList(),
    val outputGainMb: Int = 0,
    val preampDb: Float? = null,
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
)

fun AudioLabEqSettings.toEqProfile(id: String, name: String): EqProfile = EqProfile(
    id = id,
    name = name,
    bandCenterFreqHz = StandardEqFrequencies.toList(),
    bandLevelsMb = bandGainsDb.map { (it * 100f).roundToInt() },
    outputGainMb = (preampDb * 100f).roundToInt(),
    preampDb = preampDb,
)

fun EqProfile.toAudioLabEqSettings(enabled: Boolean = true): AudioLabEqSettings {
    val preamp = (preampDb ?: (outputGainMb / 100f)).coerceIn(-12f, 12f)
    val gainsDb = resampleLevelsByIndex(bandLevelsMb, StandardEqFrequencies.size)
        .map { (it / 100f).coerceIn(-12f, 12f) }
    return AudioLabEqSettings(
        enabled = enabled,
        presetId = id,
        preampDb = preamp,
        bandGainsDb = gainsDb,
    )
}

fun EqProfile.toAudioLabEqPreset(): AudioLabEqPreset {
    val settings = toAudioLabEqSettings()
    return AudioLabEqPreset(
        id = id,
        name = name.trim().ifBlank { "Custom" },
        gainsDb = settings.bandGainsDb,
        preampDb = settings.preampDb,
    )
}

fun resampleLevelsByIndex(
    levelsMb: List<Int>,
    targetCount: Int,
): List<Int> {
    if (targetCount <= 0) return emptyList()
    if (levelsMb.isEmpty()) return List(targetCount) { 0 }
    if (levelsMb.size == targetCount) return levelsMb
    if (targetCount == 1) return listOf(levelsMb.sum() / levelsMb.size)

    val lastIndex = levelsMb.lastIndex.toFloat().coerceAtLeast(1f)
    return List(targetCount) { i ->
        val pos = i.toFloat() * lastIndex / (targetCount - 1).toFloat()
        val lo = floor(pos).toInt().coerceIn(0, levelsMb.lastIndex)
        val hi = ceil(pos).toInt().coerceIn(0, levelsMb.lastIndex)
        val t = (pos - lo.toFloat()).coerceIn(0f, 1f)
        val a = levelsMb[lo]
        val b = levelsMb[hi]
        (a + ((b - a) * t)).toInt()
    }
}

@Serializable
data class EqProfilesPayload(
    @SerialName("profiles")
    val profiles: List<EqProfile> = emptyList(),
)

data class EqCapabilities(
    val bandCount: Int,
    val minBandLevelMb: Int,
    val maxBandLevelMb: Int,
    val centerFreqHz: List<Int>,
    val systemPresets: List<String>,
)

data class EqSettings(
    val enabled: Boolean,
    val bandLevelsMb: List<Int>,
    val outputGainEnabled: Boolean,
    val outputGainMb: Int,
    val bassBoostEnabled: Boolean,
    val bassBoostStrength: Int,
    val virtualizerEnabled: Boolean,
    val virtualizerStrength: Int,
)

internal object EqualizerJson {
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
}
