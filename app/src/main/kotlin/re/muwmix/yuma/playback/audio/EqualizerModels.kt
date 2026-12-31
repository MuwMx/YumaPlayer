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
import re.muwmix.yuma.audiodsp.EqChannel
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.FilterType
import re.muwmix.yuma.audiodsp.ParametricEQ
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.StandardEq15Frequencies
import re.muwmix.yuma.audiodsp.StandardEq31Frequencies
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt

@Serializable
data class EqParametricBandDto(
    val frequency: Double = 1000.0,
    val gain: Double = 0.0,
    val q: Double = 1.41,
    val filterType: String = "PK",
    val enabled: Boolean = true,
    val channel: String = "STEREO",
)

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
    val schemaVersion: Int? = null,
    val mode: String? = null,
    val filterMode: String? = null,
    val parametricBands: List<EqParametricBandDto>? = null,
    val graphicBandCount: Int? = null,
    val outputGainDb: Float? = null,
    val autoPreamp: Boolean? = null,
)

fun AudioLabEqSettings.toEqProfile(id: String, name: String): EqProfile {
    val resolvedGraphicCount = when (graphicBandCount) {
        15 -> 15
        31 -> 31
        else -> 10
    }
    val frequencies = when (resolvedGraphicCount) {
        15 -> StandardEq15Frequencies
        31 -> StandardEq31Frequencies
        else -> StandardEqFrequencies
    }
    val gainsDb = when (resolvedGraphicCount) {
        15 -> padGains(graphic15Db, 15)
        31 -> padGains(graphic31Db, 31)
        else -> padGains(bandGainsDb, 10)
    }
    return EqProfile(
        id = id,
        name = name,
        bandCenterFreqHz = frequencies.toList(),
        bandLevelsMb = gainsDb.map { (it * 100f).roundToInt() },
        outputGainMb = (preampDb * 100f).roundToInt(),
        preampDb = preampDb,
        schemaVersion = 2,
        mode = mode.name,
        filterMode = filterMode.name,
        parametricBands = parametricBands.map {
            EqParametricBandDto(
                frequency = it.frequency,
                gain = it.gain,
                q = it.q,
                filterType = it.filterType.name,
                enabled = it.enabled,
                channel = it.channel.name,
            )
        },
        graphicBandCount = resolvedGraphicCount,
        outputGainDb = outputGainDb,
        autoPreamp = autoPreamp,
    )
}

private fun padGains(gains: List<Float>, count: Int): List<Float> =
    List(count) { index ->
        val gain = gains.getOrNull(index) ?: 0f
        if (gain.isFinite()) gain else 0f
    }

fun EqProfile.toAudioLabEqSettings(enabled: Boolean = true): AudioLabEqSettings {
    val rawPreamp = preampDb ?: (outputGainMb / 100f)
    val preamp = if (rawPreamp.isFinite()) rawPreamp.coerceIn(-12f, 12f) else 0f
    val legacyProfile = schemaVersion == null || schemaVersion == 1
    val explicitGraphicCount = graphicBandCount?.takeIf { it == 10 || it == 15 || it == 31 }
    val resolvedGraphicCount = when {
        explicitGraphicCount != null -> explicitGraphicCount
        legacyProfile -> 10
        else -> when (bandCenterFreqHz.size) {
            15 -> 15
            31 -> 31
            else -> 10
        }
    }
    val bandGains10 = resolveGraphicGains(bandCenterFreqHz, bandLevelsMb, StandardEqFrequencies)
    val graphic15Gains = resolveGraphicGains(bandCenterFreqHz, bandLevelsMb, StandardEq15Frequencies)
    val graphic31Gains = resolveGraphicGains(bandCenterFreqHz, bandLevelsMb, StandardEq31Frequencies)
    return AudioLabEqSettings(
        enabled = enabled,
        presetId = id,
        preampDb = preamp,
        bandGainsDb = bandGains10,
        mode = EqMode.entries.firstOrNull { it.name.equals(mode, ignoreCase = true) } ?: EqMode.GRAPHIC,
        filterMode = EqFilterMode.entries.firstOrNull { it.name.equals(filterMode, ignoreCase = true) } ?: EqFilterMode.RBJ,
        graphicBandCount = resolvedGraphicCount,
        graphic15Db = graphic15Gains,
        graphic31Db = graphic31Gains,
        parametricBands = parametricBands.orEmpty()
            .mapNotNull { it.toParametricBand() }
            .take(ParametricEQ.MAX_BANDS),
        outputGainDb = (outputGainDb ?: 0f).let { if (it.isFinite()) it.coerceIn(-12f, 12f) else 0f },
        autoPreamp = autoPreamp ?: false,
    )
}

private fun resolveGraphicGains(
    frequenciesHz: List<Int>,
    levelsMb: List<Int>,
    targetFrequenciesHz: List<Int>,
): List<Float> {
    val targetCount = targetFrequenciesHz.size
    val resolvedLevels = if (frequenciesHz == targetFrequenciesHz && levelsMb.size == targetCount) {
        levelsMb
    } else {
        remapLevelsByLogFrequency(frequenciesHz, levelsMb, targetFrequenciesHz)
            ?: resampleLevelsByIndex(levelsMb, targetCount)
    }
    return resolvedLevels.map { (it / 100f).coerceIn(-12f, 12f) }
}

private fun EqParametricBandDto.toParametricBand(): ParametricEQBand? {
    if (!frequency.isFinite() || !gain.isFinite() || !q.isFinite()) return null
    val resolvedFilterType = FilterType.entries
        .firstOrNull { it.name.equals(filterType, ignoreCase = true) }
        ?: FilterType.PK
    val resolvedChannel = EqChannel.entries
        .firstOrNull { it.name.equals(channel, ignoreCase = true) }
        ?: EqChannel.STEREO
    return ParametricEQBand(
        frequency = frequency.coerceIn(
            ParametricEQ.EDITOR_MIN_FREQUENCY_HZ,
            ParametricEQ.EDITOR_MAX_FREQUENCY_HZ,
        ),
        gain = gain.coerceIn(
            ParametricEQ.EDITOR_MIN_GAIN_DB,
            ParametricEQ.EDITOR_MAX_GAIN_DB,
        ),
        q = q.coerceIn(ParametricEQ.EDITOR_MIN_Q, ParametricEQ.EDITOR_MAX_Q),
        filterType = resolvedFilterType,
        enabled = enabled,
        channel = resolvedChannel,
    )
}

private fun remapLevelsByLogFrequency(
    frequenciesHz: List<Int>,
    levelsMb: List<Int>,
    targetFrequenciesHz: List<Int>,
): List<Int>? {
    if (frequenciesHz.isEmpty() || frequenciesHz.size != levelsMb.size) return null
    if (frequenciesHz.any { it <= 0 }) return null

    val points = frequenciesHz
        .zip(levelsMb)
        .sortedBy { it.first }
    val logFrequencies = points.map { ln(it.first.toDouble()) }

    return targetFrequenciesHz.map { target ->
        val targetLog = ln(target.toDouble())
        when {
            target <= points.first().first -> points.first().second
            target >= points.last().first -> points.last().second
            else -> {
                var upper = 1
                while (upper < points.lastIndex && points[upper].first < target) {
                    upper++
                }
                val lower = upper - 1
                val lowerLog = logFrequencies[lower]
                val upperLog = logFrequencies[upper]
                val span = upperLog - lowerLog
                if (span <= 0.0) {
                    points[lower].second
                } else {
                    val t = (targetLog - lowerLog) / span
                    val lowerLevel = points[lower].second
                    val upperLevel = points[upper].second
                    (lowerLevel + (upperLevel - lowerLevel) * t).roundToInt()
                }
            }
        }
    }
}

fun EqProfile.toAudioLabEqPreset(): AudioLabEqPreset {
    val settings = toAudioLabEqSettings()
    val gainsDb = when (settings.graphicBandCount) {
        15 -> settings.graphic15Db
        31 -> settings.graphic31Db
        else -> settings.bandGainsDb
    }
    return AudioLabEqPreset(
        id = id,
        name = name.trim().ifBlank { "Custom" },
        gainsDb = gainsDb,
        preampDb = settings.preampDb,
        mode = settings.mode,
        graphicBandCount = settings.graphicBandCount,
        parametricBands = settings.parametricBands,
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
