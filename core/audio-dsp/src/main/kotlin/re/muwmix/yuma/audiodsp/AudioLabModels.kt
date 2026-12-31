/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.audiodsp

val StandardEqFrequencies = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

val StandardEq15Frequencies = listOf(
    31, 50, 80, 125, 200, 315, 500, 800, 1250, 2000, 3150, 5000, 8000, 12500, 16000,
)

val StandardEq31Frequencies = listOf(
    31, 38, 47, 58, 71, 88, 108, 133, 164, 202, 249, 307, 378, 465, 573, 706,
    869, 1070, 1318, 1623, 1999, 2462, 3032, 3734, 4599, 5664, 6976, 8591, 10581, 13031, 16000,
)

enum class EqMode { GRAPHIC, PARAMETRIC }

enum class EqFilterMode { RBJ, MATCHED_VICANEK }

data class ToneParams(
    val enabled: Boolean = false,
    val bassDb: Float = 0f,
    val bassHz: Float = 90f,
    val trebleDb: Float = 0f,
    val trebleHz: Float = 8000f,
)

data class LimiterParams(
    val enabled: Boolean = true,
    val ceilingDb: Float = -0.2f,
    val releaseMs: Float = 115f,
)

data class StereoWidthParams(
    val enabled: Boolean = false,
    val width: Float = 1f,
    val crossoverHz: Float = 150f,
)

data class AudioLabEqSettings(
    val enabled: Boolean = false,
    val presetId: String = "flat",
    val preampDb: Float = 0f,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val mode: EqMode = EqMode.GRAPHIC,
    val filterMode: EqFilterMode = EqFilterMode.RBJ,
    val graphicBandCount: Int = 10,
    val graphic15Db: List<Float> = List(15) { 0f },
    val graphic31Db: List<Float> = List(31) { 0f },
    val parametricBands: List<ParametricEQBand> = emptyList(),
    val outputGainDb: Float = 0f,
    val autoPreamp: Boolean = false,
) {
    val activeBandGains: List<Float>
        get() = when (mode) {
            EqMode.PARAMETRIC -> parametricBands.map { it.gain.toFloat() }
            EqMode.GRAPHIC -> when (graphicBandCount) {
                15 -> graphic15Db
                31 -> graphic31Db
                else -> bandGainsDb
            }
        }

    fun toParametricEq(): ParametricEQ {
        val bands = when (mode) {
            EqMode.PARAMETRIC -> parametricBands.take(ParametricEQ.MAX_BANDS)
            EqMode.GRAPHIC -> {
                val (frequencies, gains) = when (graphicBandCount) {
                    15 -> StandardEq15Frequencies to graphic15Db
                    31 -> StandardEq31Frequencies to graphic31Db
                    else -> StandardEqFrequencies to bandGainsDb
                }
                frequencies.mapIndexed { index, freq ->
                    ParametricEQBand(
                        frequency = freq.toDouble(),
                        gain = gains.getOrElse(index) { 0f }.toDouble(),
                        q = EqMath.graphicPeakQ(frequencies.size),
                        filterType = FilterType.PK,
                        enabled = true,
                    )
                }
            }
        }
        return ParametricEQ(
            preamp = preampDb.toDouble(),
            bands = bands,
            metadata = mapOf("preset" to presetId),
            outputGain = outputGainDb.toDouble(),
            autoPreamp = autoPreamp,
            filterMode = filterMode,
        )
    }
}

fun AudioLabEqSettings.lowMidHighAverages(): Triple<Float, Float, Float> {
    val gains = when (mode) {
        EqMode.PARAMETRIC -> parametricBands
            .filter { it.enabled && it.frequency.isFinite() && it.gain.isFinite() }
            .sortedBy { it.frequency }
            .map { it.gain.toFloat() }
        EqMode.GRAPHIC -> when (graphicBandCount) {
            15 -> graphic15Db
            31 -> graphic31Db
            else -> bandGainsDb
        }
    }
    if (gains.isEmpty()) return Triple(0f, 0f, 0f)
    val lowCount = (gains.size / 3).coerceAtLeast(if (gains.size >= 3) 1 else 0)
    val highCount = lowCount
    val midStart = lowCount
    val midEnd = gains.size - highCount
    fun average(from: Int, until: Int): Float {
        if (until <= from) return 0f
        var sum = 0f
        for (i in from until until) sum += gains.getOrElse(i) { 0f }
        return (sum / (until - from) / 12f).coerceIn(-1f, 1f)
    }
    val lowAvg = average(0, lowCount)
    val midAvg = average(midStart, midEnd)
    val highAvg = average(midEnd, gains.size)
    return Triple(lowAvg, midAvg, highAvg)
}

data class AudioLabEqPreset(
    val id: String,
    val name: String,
    val gainsDb: List<Float>,
    val preampDb: Float = 0f,
    val mode: EqMode = EqMode.GRAPHIC,
    val graphicBandCount: Int = 10,
    val parametricBands: List<ParametricEQBand> = emptyList(),
)

object AudioLabEqPresets {
    val Flat = AudioLabEqPreset(
        id = "flat",
        name = "Flat",
        gainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        preampDb = 0f,
    )

    val BassBoost = AudioLabEqPreset(
        id = "bass_boost",
        name = "Bass Boost",
        gainsDb = listOf(5.5f, 4.8f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f),
        preampDb = -2f,
    )

    val Vocal = AudioLabEqPreset(
        id = "vocal",
        name = "Vocal",
        gainsDb = listOf(-1.5f, -1.0f, 0f, 1.5f, 3.0f, 3.5f, 2.0f, 0.5f, -0.5f, -1.0f),
        preampDb = 0f,
    )

    val TrebleBoost = AudioLabEqPreset(
        id = "treble_boost",
        name = "Treble Boost",
        gainsDb = listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3.0f, 4.5f, 5.5f, 6.0f),
        preampDb = -2f,
    )

    val Warm = AudioLabEqPreset(
        id = "warm",
        name = "Warm",
        gainsDb = listOf(3.0f, 2.5f, 2.0f, 1.0f, 0.5f, 0f, -0.5f, -1.5f, -2.5f, -3.0f),
        preampDb = 0f,
    )

    val Studio = AudioLabEqPreset(
        id = "studio",
        name = "Studio",
        gainsDb = listOf(1.0f, 0.5f, 0f, 0f, 0f, 0f, 0.5f, 1.0f, 1.5f, 1.5f),
        preampDb = 0f,
    )

    val Club = AudioLabEqPreset(
        id = "club",
        name = "Club",
        gainsDb = listOf(4.5f, 4.0f, 2.5f, 0f, 0f, 0f, 1.5f, 2.5f, 3.0f, 3.5f),
        preampDb = -1.5f,
    )

    val Acoustic = AudioLabEqPreset(
        id = "acoustic",
        name = "Acoustic",
        gainsDb = listOf(3.5f, 2.5f, 1.5f, 0.5f, 1.0f, 1.5f, 2.5f, 3.0f, 2.5f, 2.0f),
        preampDb = -1f,
    )

    val Rock = AudioLabEqPreset(
        id = "rock",
        name = "Rock",
        gainsDb = listOf(4.0f, 3.0f, 1.5f, 0.0f, -1.0f, 0.0f, 1.5f, 2.5f, 3.0f, 3.5f),
        preampDb = -1.5f,
    )

    val Pop = AudioLabEqPreset(
        id = "pop",
        name = "Pop",
        gainsDb = listOf(2.5f, 2.0f, 1.0f, 0.5f, -0.5f, 0.5f, 1.5f, 2.0f, 2.5f, 2.5f),
        preampDb = -1f,
    )

    val Electronic = AudioLabEqPreset(
        id = "electronic",
        name = "Electronic",
        gainsDb = listOf(5.0f, 4.0f, 2.0f, 0.0f, -1.0f, 0.5f, 1.5f, 2.5f, 3.5f, 4.0f),
        preampDb = -2f,
    )

    val Classical = AudioLabEqPreset(
        id = "classical",
        name = "Classical",
        gainsDb = listOf(2.0f, 1.5f, 0.5f, 0.0f, 0.0f, 0.0f, 0.5f, 1.0f, 1.5f, 2.0f),
        preampDb = 0f,
    )

    val Jazz = AudioLabEqPreset(
        id = "jazz",
        name = "Jazz",
        gainsDb = listOf(3.0f, 2.0f, 1.0f, 0.5f, -0.5f, 0.0f, 1.0f, 1.5f, 2.0f, 2.5f),
        preampDb = -1f,
    )

    val HipHop = AudioLabEqPreset(
        id = "hip_hop",
        name = "Hip-Hop",
        gainsDb = listOf(5.5f, 5.0f, 3.5f, 1.0f, -0.5f, 0.0f, 1.0f, 2.0f, 2.5f, 3.0f),
        preampDb = -2f,
    )

    val Podcast = AudioLabEqPreset(
        id = "podcast",
        name = "Podcast",
        gainsDb = listOf(-2.0f, -1.5f, 0.0f, 1.0f, 2.5f, 3.5f, 2.5f, 1.0f, 0.0f, -1.0f),
        preampDb = 0f,
    )

    val DeepBass = AudioLabEqPreset(
        id = "deep_bass",
        name = "Deep Bass",
        gainsDb = listOf(7.0f, 6.0f, 4.0f, 1.5f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f),
        preampDb = -3f,
    )

    val All: List<AudioLabEqPreset> = listOf(
        Flat,
        BassBoost,
        Vocal,
        TrebleBoost,
        Warm,
        Studio,
        Club,
        Acoustic,
        Rock,
        Pop,
        Electronic,
        Classical,
        Jazz,
        HipHop,
        Podcast,
        DeepBass,
    )

    fun byId(id: String): AudioLabEqPreset? = All.firstOrNull { it.id.equals(id, ignoreCase = true) }
}

data class AudioLabState(
    val customEqPresets: List<AudioLabEqPreset> = emptyList(),
    val eq: AudioLabEqSettings = AudioLabEqSettings(),
    val reverb: ReverbParams = ReverbParams(),
    val loudness: LoudnessParams = LoudnessParams(),
    val spatial: SpatialParams = SpatialParams(),
    val eightD: EightDParams = EightDParams(),
    val stage: StageSettings = StageSettings(),
    val tone: ToneParams = ToneParams(),
    val limiter: LimiterParams = LimiterParams(),
    val balance: Float = 0f,
    val stereoWidth: StereoWidthParams = StereoWidthParams(),
)

data class AudioLabSoundProfile(
    val id: String,
    val name: String,
)

object AudioLabSoundProfiles {
    val Pure = AudioLabSoundProfile("pure", "Pure")
    val Studio3D = AudioLabSoundProfile("studio_3d", "Studio 3D")
    val ConcertHall = AudioLabSoundProfile("concert_hall", "Concert Hall")
    val LateNight = AudioLabSoundProfile("late_night", "Late Night")
    val ClubBass = AudioLabSoundProfile("club_bass", "Club Bass")

    val All = listOf(Pure, Studio3D, ConcertHall, LateNight, ClubBass)

    fun apply(current: AudioLabState, profileId: String): AudioLabState {
        return when (profileId) {
            Pure.id -> current.copy(
                eq = current.eq.copy(enabled = false),
                stage = current.stage.copy(enabled = false),
                reverb = current.reverb.copy(enabled = false),
                loudness = current.loudness.copy(enabled = false),
                spatial = current.spatial.copy(enabled = false),
                eightD = current.eightD.copy(enabled = false),
            )
            Studio3D.id -> {
                val eqPreset = AudioLabEqPresets.Studio
                val stagePreset = StagePresets.Default
                current.copy(
                    eq = current.eq.copy(
                        enabled = true,
                        presetId = eqPreset.id,
                        preampDb = eqPreset.preampDb,
                        bandGainsDb = eqPreset.gainsDb,
                        mode = EqMode.GRAPHIC,
                        graphicBandCount = 10,
                    ),
                    stage = StagePresets.apply(current.stage, stagePreset).copy(enabled = true),
                    reverb = current.reverb.copy(enabled = false),
                    loudness = current.loudness.copy(enabled = false),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            ConcertHall.id -> {
                val hallPreset = StagePresets.All.firstOrNull { it.id == "hall" } ?: StagePresets.Default
                current.copy(
                    eq = current.eq.copy(enabled = false),
                    stage = StagePresets.apply(current.stage, hallPreset).copy(enabled = true),
                    reverb = current.reverb.copy(enabled = true),
                    loudness = current.loudness.copy(enabled = false),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            LateNight.id -> {
                val warmPreset = AudioLabEqPresets.Warm
                current.copy(
                    eq = current.eq.copy(
                        enabled = true,
                        presetId = warmPreset.id,
                        preampDb = warmPreset.preampDb,
                        bandGainsDb = warmPreset.gainsDb,
                        mode = EqMode.GRAPHIC,
                        graphicBandCount = 10,
                    ),
                    stage = current.stage.copy(enabled = false),
                    reverb = current.reverb.copy(enabled = false),
                    loudness = current.loudness.copy(enabled = true),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            ClubBass.id -> {
                val clubPreset = AudioLabEqPresets.Club
                current.copy(
                    eq = current.eq.copy(
                        enabled = true,
                        presetId = clubPreset.id,
                        preampDb = clubPreset.preampDb,
                        bandGainsDb = clubPreset.gainsDb,
                        mode = EqMode.GRAPHIC,
                        graphicBandCount = 10,
                    ),
                    stage = current.stage.copy(enabled = false),
                    reverb = current.reverb.copy(enabled = false),
                    loudness = current.loudness.copy(enabled = true),
                    spatial = current.spatial.copy(enabled = false),
                    eightD = current.eightD.copy(enabled = false),
                )
            }
            else -> current
        }
    }

    fun matchingProfileId(state: AudioLabState): String? {
        val allDisabled = !state.eq.enabled && !state.stage.enabled && !state.reverb.enabled &&
            !state.loudness.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (allDisabled) return Pure.id

        val studio3dMatch = state.eq.enabled && state.eq.presetId == AudioLabEqPresets.Studio.id &&
            state.stage.enabled && state.stage.presetId == StagePresets.DefaultId &&
            !state.reverb.enabled && !state.loudness.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (studio3dMatch) return Studio3D.id

        val concertHallMatch = state.stage.enabled && state.stage.presetId == "hall" &&
            state.reverb.enabled && !state.eq.enabled &&
            !state.loudness.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (concertHallMatch) return ConcertHall.id

        val lateNightMatch = state.eq.enabled && state.eq.presetId == AudioLabEqPresets.Warm.id &&
            state.loudness.enabled && !state.stage.enabled &&
            !state.reverb.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (lateNightMatch) return LateNight.id

        val clubBassMatch = state.eq.enabled &&
            (state.eq.presetId == AudioLabEqPresets.Club.id || state.eq.presetId == AudioLabEqPresets.BassBoost.id) &&
            state.loudness.enabled && !state.stage.enabled &&
            !state.reverb.enabled && !state.spatial.enabled && !state.eightD.enabled
        if (clubBassMatch) return ClubBass.id

        return null
    }
}
