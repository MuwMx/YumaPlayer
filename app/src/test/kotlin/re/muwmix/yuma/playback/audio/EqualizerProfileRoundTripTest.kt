/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.EqChannel
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.FilterType
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.ParametricEQParser
import re.muwmix.yuma.audiodsp.StandardEq15Frequencies
import re.muwmix.yuma.audiodsp.StandardEq31Frequencies
import re.muwmix.yuma.playback.EqualizerJson
import re.muwmix.yuma.playback.EqProfile
import re.muwmix.yuma.playback.toAudioLabEqPreset
import re.muwmix.yuma.playback.toAudioLabEqSettings
import re.muwmix.yuma.playback.toEqProfile

class EqualizerProfileRoundTripTest {

    @Test
    fun graphic15RoundTripPreservesModeFilterOutputGainAndAutoPreamp() {
        val settings = AudioLabEqSettings(
            enabled = true,
            presetId = "graphic15",
            preampDb = -2.5f,
            bandGainsDb = List(10) { -2.5f + it * 0.5f },
            mode = EqMode.GRAPHIC,
            filterMode = EqFilterMode.MATCHED_VICANEK,
            graphicBandCount = 15,
            graphic15Db = List(15) { -5f + it * 0.5f },
            graphic31Db = List(31) { -7.5f + it * 0.5f },
            outputGainDb = 1.25f,
            autoPreamp = true,
        )

        val profile = settings.toEqProfile(id = "graphic15", name = "Graphic 15")
        val encoded = EqualizerJson.json.encodeToString(profile)
        val decoded = EqualizerJson.json.decodeFromString<EqProfile>(encoded)

        assertEquals(2, decoded.schemaVersion)
        assertEquals("GRAPHIC", decoded.mode)
        assertEquals("MATCHED_VICANEK", decoded.filterMode)
        assertEquals(15, decoded.graphicBandCount)
        assertEquals(1.25f, decoded.outputGainDb ?: 0f, 0.0001f)
        assertEquals(true, decoded.autoPreamp)
        assertEquals(StandardEq15Frequencies.toList(), decoded.bandCenterFreqHz)

        val restored = decoded.toAudioLabEqSettings()
        assertEquals(EqMode.GRAPHIC, restored.mode)
        assertEquals(EqFilterMode.MATCHED_VICANEK, restored.filterMode)
        assertEquals(15, restored.graphicBandCount)
        assertEquals(settings.graphic15Db, restored.graphic15Db)
        assertEquals(1.25f, restored.outputGainDb, 0.0001f)
        assertTrue(restored.autoPreamp)

        val preset = decoded.toAudioLabEqPreset()
        assertEquals("graphic15", preset.id)
        assertEquals("Graphic 15", preset.name)
        assertEquals(15, preset.graphicBandCount)
        assertEquals(settings.graphic15Db, preset.gainsDb)
        assertEquals(-2.5f, preset.preampDb, 0.0001f)
    }

    @Test
    fun graphic31RoundTripPreservesModeFilterOutputGainAndAutoPreamp() {
        val settings = AudioLabEqSettings(
            enabled = true,
            presetId = "graphic31",
            preampDb = -3.5f,
            bandGainsDb = List(10) { -2.5f + it * 0.5f },
            mode = EqMode.GRAPHIC,
            filterMode = EqFilterMode.MATCHED_VICANEK,
            graphicBandCount = 31,
            graphic15Db = List(15) { -5f + it * 0.5f },
            graphic31Db = List(31) { -7.5f + it * 0.5f },
            outputGainDb = -0.75f,
            autoPreamp = true,
        )

        val profile = settings.toEqProfile(id = "graphic31", name = "Graphic 31")
        val encoded = EqualizerJson.json.encodeToString(profile)
        val decoded = EqualizerJson.json.decodeFromString<EqProfile>(encoded)

        assertEquals(2, decoded.schemaVersion)
        assertEquals(31, decoded.graphicBandCount)
        assertEquals(StandardEq31Frequencies.toList(), decoded.bandCenterFreqHz)
        assertEquals(-0.75f, decoded.outputGainDb ?: 0f, 0.0001f)
        assertEquals(true, decoded.autoPreamp)

        val restored = decoded.toAudioLabEqSettings()
        assertEquals(EqMode.GRAPHIC, restored.mode)
        assertEquals(EqFilterMode.MATCHED_VICANEK, restored.filterMode)
        assertEquals(31, restored.graphicBandCount)
        assertEquals(settings.graphic31Db, restored.graphic31Db)
        assertEquals(-0.75f, restored.outputGainDb, 0.0001f)
        assertTrue(restored.autoPreamp)

        val preset = decoded.toAudioLabEqPreset()
        assertEquals(31, preset.graphicBandCount)
        assertEquals(settings.graphic31Db, preset.gainsDb)
        assertEquals(-3.5f, preset.preampDb, 0.0001f)
    }

    @Test
    fun parametric20BandsRoundTripPreservesEverything() {
        val filterTypes = listOf(
            FilterType.PK,
            FilterType.LSC,
            FilterType.HSC,
            FilterType.LPQ,
            FilterType.HPQ,
            FilterType.BP,
        )
        val channels = listOf(EqChannel.STEREO, EqChannel.LEFT, EqChannel.RIGHT)
        val bands = List(20) { index ->
            ParametricEQBand(
                frequency = 40.0 + index * 700.0,
                gain = -6.0 + index * 0.6,
                q = 0.7 + index * 0.1,
                filterType = filterTypes[index % filterTypes.size],
                enabled = index % 5 != 0,
                channel = channels[index % channels.size],
            )
        }
        val settings = AudioLabEqSettings(
            enabled = true,
            presetId = "parametric20",
            preampDb = -1.5f,
            mode = EqMode.PARAMETRIC,
            filterMode = EqFilterMode.MATCHED_VICANEK,
            graphicBandCount = 10,
            bandGainsDb = List(10) { -2.5f + it * 0.5f },
            parametricBands = bands,
            outputGainDb = 0.9f,
            autoPreamp = true,
        )

        val profile = settings.toEqProfile(id = "parametric20", name = "Parametric 20")
        val encoded = EqualizerJson.json.encodeToString(profile)
        val decoded = EqualizerJson.json.decodeFromString<EqProfile>(encoded)

        assertEquals(2, decoded.schemaVersion)
        assertEquals("PARAMETRIC", decoded.mode)
        assertEquals("MATCHED_VICANEK", decoded.filterMode)
        assertEquals(20, decoded.parametricBands?.size)
        assertTrue(decoded.parametricBands.orEmpty().any { it.filterType == "BP" })
        assertTrue(decoded.parametricBands.orEmpty().any { it.channel == "LEFT" })
        assertTrue(decoded.parametricBands.orEmpty().any { it.channel == "RIGHT" })

        val restored = decoded.toAudioLabEqSettings()
        assertEquals(EqMode.PARAMETRIC, restored.mode)
        assertEquals(EqFilterMode.MATCHED_VICANEK, restored.filterMode)
        assertEquals(20, restored.parametricBands.size)
        assertEquals(bands, restored.parametricBands)
        assertEquals(0.9f, restored.outputGainDb, 0.0001f)
        assertTrue(restored.autoPreamp)

        val preset = decoded.toAudioLabEqPreset()
        assertEquals("parametric20", preset.id)
        assertEquals(EqMode.PARAMETRIC, preset.mode)
        assertEquals(20, preset.parametricBands.size)
        assertEquals(bands, preset.parametricBands)
        assertEquals(settings.bandGainsDb, preset.gainsDb)
    }

    @Test
    fun legacyV1ProfileFallsBackToTenBandGraphicWithLogRemapping() {
        val json = """
            {
              "id": "legacy",
              "name": "  Legacy  ",
              "bandCenterFreqHz": [31, 250, 1000, 4000, 16000],
              "bandLevelsMb": [1200, 600, 0, -600, -1200],
              "outputGainMb": -150
            }
        """.trimIndent()

        val profile = EqualizerJson.json.decodeFromString<EqProfile>(json)
        val restored = profile.toAudioLabEqSettings()

        assertEquals(EqMode.GRAPHIC, restored.mode)
        assertEquals(EqFilterMode.RBJ, restored.filterMode)
        assertEquals(10, restored.graphicBandCount)
        assertEquals(0f, restored.outputGainDb, 0.0001f)
        assertFalse(restored.autoPreamp)
        assertEquals(-1.5f, restored.preampDb, 0.0001f)
        assertEquals(
            listOf(12f, 10.01f, 7.99f, 6f, 3f, 0f, -3f, -6f, -9f, -12f),
            restored.bandGainsDb,
        )

        val preset = profile.toAudioLabEqPreset()
        assertEquals("legacy", preset.id)
        assertEquals("Legacy", preset.name)
        assertEquals(10, preset.graphicBandCount)
        assertEquals(restored.bandGainsDb, preset.gainsDb)
        assertTrue(preset.parametricBands.isEmpty())
    }

    @Test
    fun autoEqClampHelperClampsImportedValuesToEditorBounds() {
        val raw = """
            Preamp: 25.0 dB
            Filter 1: ON PK Fc 1000 Hz Gain 18.0 dB Q 19.0
            Filter 2: ON PK Fc 10 Hz Gain -18.0 dB Q 0.01
        """.trimIndent()
        val parsed = ParametricEQParser.parseText(raw)
        assertTrue(parsed != null)
        val eq = parsed ?: return

        val clamped = clampAutoEqToEditorBounds(eq.preamp, eq.bands)

        assertEquals(12f, clamped.preampDb, 0.0001f)
        assertTrue(clamped.preampClamped)
        assertEquals(2, clamped.bands.size)
        assertEquals(12.0, clamped.bands[0].gain, 0.0)
        assertEquals(15.0, clamped.bands[0].q, 0.0)
        assertEquals(1000.0, clamped.bands[0].frequency, 0.0)
        assertEquals(20.0, clamped.bands[1].frequency, 0.0)
        assertEquals(-12.0, clamped.bands[1].gain, 0.0)
        assertEquals(0.1, clamped.bands[1].q, 0.0)
        assertEquals(5, clamped.clampedBandValueCount)
        assertEquals(2, clamped.clampedBandCount)
    }

    @Test
    fun autoEqClampHelperCapsBandCountAndSkipsCleanValues() {
        val bands = List(25) { index ->
            ParametricEQBand(
                frequency = 200.0 + index * 100.0,
                gain = (index % 2).toDouble(),
                q = 1.0,
            )
        }
        val clamped = clampAutoEqToEditorBounds(0.0, bands)

        assertEquals(20, clamped.bands.size)
        assertFalse(clamped.preampClamped)
        assertEquals(0, clamped.clampedBandValueCount)
        assertEquals(0, clamped.clampedBandCount)
    }
}