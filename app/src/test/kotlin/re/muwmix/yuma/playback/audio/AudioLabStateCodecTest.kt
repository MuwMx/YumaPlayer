/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.audio

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.AudioLabState
import re.muwmix.yuma.audiodsp.EqChannel
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.FilterType
import re.muwmix.yuma.audiodsp.LimiterParams
import re.muwmix.yuma.audiodsp.LoudnessParams
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.ReverbParams
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import re.muwmix.yuma.audiodsp.StereoWidthParams
import re.muwmix.yuma.audiodsp.ToneParams
import re.muwmix.yuma.playback.EqualizerJson
import re.muwmix.yuma.playback.EqProfile
import re.muwmix.yuma.playback.resampleLevelsByIndex
import re.muwmix.yuma.playback.toAudioLabEqSettings

class AudioLabStateCodecTest {

    @Test
    fun v1JsonWithoutSchemaVersionMigratesToV2() {
        val v1Json = """
            {
              "eq": {
                "enabled": true,
                "presetId": "warm",
                "preampDb": -1.5,
                "bandGainsDb": [3.0, 2.5, 2.0, 1.0, 0.5, 0.0, -0.5, -1.5, -2.5, -3.0]
              },
              "customEqPresets": [
                {
                  "id": "legacy",
                  "name": "Legacy",
                  "preampDb": -1.0,
                  "bandGainsDb": [1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -1.0]
                }
              ],
              "reverb": {"enabled": true, "mix": 0.25},
              "loudness": {"enabled": true, "boostDb": 5.0, "compression": 0.4},
              "spatial": {"enabled": true, "mode": "Speakers", "cutoffHz": 800.0},
              "eightD": {"enabled": true, "rotationSpeedHz": 0.2},
              "stage": {"enabled": false}
            }
        """.trimIndent()

        val decoded = AudioLabStateCodec.decode(v1Json)

        assertEquals(true, decoded.eq.enabled)
        assertEquals("warm", decoded.eq.presetId)
        assertEquals(-1.5f, decoded.eq.preampDb, 0.0001f)
        assertEquals(
            listOf(3f, 2.5f, 2f, 1f, 0.5f, 0f, -0.5f, -1.5f, -2.5f, -3f),
            decoded.eq.bandGainsDb,
        )
        assertEquals(EqMode.GRAPHIC, decoded.eq.mode)
        assertEquals(EqFilterMode.RBJ, decoded.eq.filterMode)
        assertEquals(10, decoded.eq.graphicBandCount)
        assertEquals(List(15) { 0f }, decoded.eq.graphic15Db)
        assertEquals(List(31) { 0f }, decoded.eq.graphic31Db)
        assertTrue(decoded.eq.parametricBands.isEmpty())
        assertEquals(0f, decoded.eq.outputGainDb, 0.0001f)
        assertFalse(decoded.eq.autoPreamp)

        val legacyPreset = decoded.customEqPresets.single()
        assertEquals("legacy", legacyPreset.id)
        assertEquals(EqMode.GRAPHIC, legacyPreset.mode)
        assertEquals(10, legacyPreset.graphicBandCount)
        assertTrue(legacyPreset.parametricBands.isEmpty())
        assertEquals(
            listOf(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, -1f),
            legacyPreset.gainsDb,
        )

        assertEquals(ToneParams(), decoded.tone)
        assertEquals(LimiterParams(), decoded.limiter)
        assertEquals(0f, decoded.balance, 0.0001f)
        assertEquals(StereoWidthParams(), decoded.stereoWidth)

        assertEquals(true, decoded.loudness.enabled)
        assertEquals(5f, decoded.loudness.boostDb, 0.0001f)
        assertEquals(0.4f, decoded.loudness.compression, 0.0001f)
        assertEquals(-16f, decoded.loudness.thresholdDb, 0.0001f)
        assertEquals(3f, decoded.loudness.ratio, 0.0001f)
        assertEquals(8f, decoded.loudness.attackMs, 0.0001f)
        assertEquals(180f, decoded.loudness.releaseMs, 0.0001f)
        assertEquals(4f, decoded.loudness.kneeDb, 0.0001f)
        assertEquals(0f, decoded.loudness.makeupDb, 0.0001f)
        assertEquals(120f, decoded.loudness.sidechainHz, 0.0001f)

        val encodedRoot = JSONObject(AudioLabStateCodec.encode(decoded))
        assertEquals(2, encodedRoot.getInt("schemaVersion"))
        val encodedEq = encodedRoot.getJSONObject("eq")
        assertEquals("GRAPHIC", encodedEq.getString("mode"))
        assertEquals("RBJ", encodedEq.getString("filterMode"))
        assertEquals(10, encodedEq.getInt("graphicBandCount"))
        assertEquals(10, encodedEq.getJSONArray("bandGainsDb").length())
        assertEquals(15, encodedEq.getJSONArray("graphic15Db").length())
        assertEquals(31, encodedEq.getJSONArray("graphic31Db").length())
        assertEquals(0, encodedEq.getJSONArray("parametricBands").length())
        assertTrue(encodedRoot.has("tone"))
        assertTrue(encodedRoot.has("limiter"))
        assertTrue(encodedRoot.has("balance"))
        assertTrue(encodedRoot.has("stereoWidth"))
        assertEquals(-16.0, encodedRoot.getJSONObject("loudness").getDouble("thresholdDb"), 0.0001)
        val encodedPreset = encodedRoot.getJSONArray("customEqPresets").getJSONObject(0)
        assertEquals("GRAPHIC", encodedPreset.getString("mode"))
        assertEquals(10, encodedPreset.getInt("graphicBandCount"))
    }

    @Test
    fun v2FullStateRoundTrips() {
        val filterTypes = listOf(
            FilterType.PK,
            FilterType.LSC,
            FilterType.HSC,
            FilterType.LPQ,
            FilterType.HPQ,
            FilterType.BP,
        )
        val channels = listOf(EqChannel.STEREO, EqChannel.LEFT, EqChannel.RIGHT)
        val parametricBands = List(20) { i ->
            ParametricEQBand(
                frequency = 40.0 + i * 700.0,
                gain = -6.0 + i * 0.6,
                q = 0.7 + i * 0.1,
                filterType = filterTypes[i % filterTypes.size],
                enabled = i % 5 != 0,
                channel = channels[i % channels.size],
            )
        }
        val state = AudioLabState(
            eq = AudioLabEqSettings(
                enabled = true,
                presetId = "custom_v2",
                preampDb = -2.5f,
                bandGainsDb = List(10) { it * 0.5f - 2.25f },
                mode = EqMode.PARAMETRIC,
                filterMode = EqFilterMode.MATCHED_VICANEK,
                graphicBandCount = 31,
                graphic15Db = List(15) { -3.5f + it * 0.5f },
                graphic31Db = List(31) { -6f + it * 0.4f },
                parametricBands = parametricBands,
                outputGainDb = -1.25f,
                autoPreamp = true,
            ),
            loudness = LoudnessParams(
                enabled = true,
                boostDb = 3.5f,
                compression = 0.6f,
                thresholdDb = -18.5f,
                ratio = 4.5f,
                attackMs = 12f,
                releaseMs = 240f,
                kneeDb = 6f,
                makeupDb = 1.5f,
                sidechainHz = 140f,
            ),
            tone = ToneParams(
                enabled = true,
                bassDb = 4.5f,
                bassHz = 100f,
                trebleDb = -3f,
                trebleHz = 7500f,
            ),
            limiter = LimiterParams(
                enabled = false,
                ceilingDb = -1f,
                releaseMs = 80f,
            ),
            balance = -0.35f,
            stereoWidth = StereoWidthParams(
                enabled = true,
                width = 1.4f,
                crossoverHz = 220f,
            ),
            customEqPresets = listOf(
                AudioLabEqPreset(
                    id = "parametric_preset",
                    name = "Parametric Preset",
                    gainsDb = List(15) { it * 0.1f - 0.7f },
                    preampDb = -1.5f,
                    mode = EqMode.PARAMETRIC,
                    graphicBandCount = 15,
                    parametricBands = parametricBands.take(3),
                ),
            ),
        )

        val decoded = AudioLabStateCodec.decode(AudioLabStateCodec.encode(state))

        assertEquals(state, decoded)
        assertEquals(20, decoded.eq.parametricBands.size)
        assertTrue(decoded.eq.parametricBands.any { it.filterType == FilterType.BP })
        assertTrue(decoded.eq.parametricBands.any { it.channel == EqChannel.LEFT })
        assertTrue(decoded.eq.parametricBands.any { it.channel == EqChannel.RIGHT })
    }

    @Test
    fun corruptSectionsDoNotWipeValidSections() {
        val json = """
            {
              "schemaVersion": 2,
              "eq": {
                "enabled": true,
                "presetId": "keep",
                "preampDb": 1.5,
                "mode": "GRAPHIC",
                "bandGainsDb": [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]
              },
              "customEqPresets": [
                {
                  "id": "keep-preset",
                  "name": "Keep",
                  "preampDb": 0.0,
                  "bandGainsDb": [1, 0, 0, 0, 0, 0, 0, 0, 0, 0]
                }
              ],
              "reverb": "not-an-object",
              "tone": [1, 2, 3],
              "loudness": {"enabled": true, "boostDb": 6.0},
              "balance": "not-a-number"
            }
        """.trimIndent()

        val decoded = AudioLabStateCodec.decode(json)

        assertEquals(true, decoded.eq.enabled)
        assertEquals("keep", decoded.eq.presetId)
        assertEquals(1.5f, decoded.eq.preampDb, 0.0001f)
        assertEquals(
            listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f),
            decoded.eq.bandGainsDb,
        )
        assertEquals("keep-preset", decoded.customEqPresets.single().id)
        assertEquals(ReverbParams(), decoded.reverb)
        assertEquals(ToneParams(), decoded.tone)
        assertEquals(0f, decoded.balance, 0.0001f)
        assertEquals(true, decoded.loudness.enabled)
        assertEquals(6f, decoded.loudness.boostDb, 0.0001f)

        assertEquals(AudioLabState(), AudioLabStateCodec.decode("{not valid json"))
    }

    @Test
    fun customEqPresetsSupportLegacyV1AndV2Parametric() {
        val v1Json = """
            {
              "customEqPresets": [
                {
                  "id": "legacy10",
                  "name": "Legacy 10",
                  "preampDb": -1.5,
                  "bandGainsDb": [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]
                }
              ]
            }
        """.trimIndent()
        val legacy = AudioLabStateCodec.decode(v1Json).customEqPresets.single()
        assertEquals("legacy10", legacy.id)
        assertEquals(EqMode.GRAPHIC, legacy.mode)
        assertEquals(10, legacy.graphicBandCount)
        assertTrue(legacy.parametricBands.isEmpty())
        assertEquals(listOf(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f), legacy.gainsDb)

        val v2Json = """
            {
              "schemaVersion": 2,
              "customEqPresets": [
                {
                  "id": "parametric",
                  "name": "Parametric",
                  "preampDb": -2.0,
                  "mode": "PARAMETRIC",
                  "graphicBandCount": 15,
                  "bandGainsDb": [0.0, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1.0, 1.1, 1.2, 1.3, 1.4],
                  "parametricBands": [
                    {
                      "frequency": 80.0,
                      "gain": 3.0,
                      "q": 0.8,
                      "filterType": "BP",
                      "enabled": true,
                      "channel": "LEFT"
                    },
                    {
                      "frequency": 4000.0,
                      "gain": -2.0,
                      "q": 2.0,
                      "filterType": "HSC",
                      "enabled": false,
                      "channel": "RIGHT"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val decoded = AudioLabStateCodec.decode(v2Json)
        val preset = decoded.customEqPresets.single()
        assertEquals("parametric", preset.id)
        assertEquals(EqMode.PARAMETRIC, preset.mode)
        assertEquals(15, preset.graphicBandCount)
        assertEquals(15, preset.gainsDb.size)
        assertEquals(-2f, preset.preampDb, 0.0001f)
        assertEquals(2, preset.parametricBands.size)
        assertEquals(FilterType.BP, preset.parametricBands[0].filterType)
        assertEquals(EqChannel.LEFT, preset.parametricBands[0].channel)
        assertTrue(preset.parametricBands[0].enabled)
        assertEquals(FilterType.HSC, preset.parametricBands[1].filterType)
        assertEquals(EqChannel.RIGHT, preset.parametricBands[1].channel)
        assertFalse(preset.parametricBands[1].enabled)

        val encodedPreset = JSONObject(AudioLabStateCodec.encode(decoded))
            .getJSONArray("customEqPresets")
            .getJSONObject(0)
        assertEquals("PARAMETRIC", encodedPreset.getString("mode"))
        assertEquals(15, encodedPreset.getInt("graphicBandCount"))
        assertEquals(2, encodedPreset.getJSONArray("parametricBands").length())
    }

    @Test
    fun eqProfileRemapsGainsByLogFrequencyAndIgnoresUnknownKeys() {
        val json = """
            {
              "id": "profile",
              "name": "Five Band",
              "bandCenterFreqHz": [31, 250, 1000, 4000, 16000],
              "bandLevelsMb": [1200, 600, 0, -600, -1200],
              "outputGainMb": -150,
              "preampDb": -1.0,
              "bassBoostStrength": 2,
              "virtualizerStrength": 1,
              "schemaVersion": 2,
              "mode": "PARAMETRIC",
              "filterMode": "RBJ",
              "parametricBands": [
                {
                  "frequency": 1000.0,
                  "gain": 2.5,
                  "q": 1.2,
                  "filterType": "BP",
                  "enabled": true,
                  "channel": "LEFT"
                }
              ],
              "legacyUnknownField": {"foo": "bar"}
            }
        """.trimIndent()

        val profile = EqualizerJson.json.decodeFromString<EqProfile>(json)
        assertEquals(2, profile.schemaVersion)
        assertEquals("PARAMETRIC", profile.mode)
        assertEquals("RBJ", profile.filterMode)
        assertEquals(1, profile.parametricBands?.size)
        assertEquals("BP", profile.parametricBands?.single()?.filterType)
        assertEquals("LEFT", profile.parametricBands?.single()?.channel)
        assertTrue(profile.bandCenterFreqHz.size != StandardEqFrequencies.size)

        val settings = profile.toAudioLabEqSettings()
        assertEquals(
            listOf(12f, 10.01f, 7.99f, 6f, 3f, 0f, -3f, -6f, -9f, -12f),
            settings.bandGainsDb,
        )
    }

    @Test
    fun eqProfileFallsBackToIndexResamplingWhenFrequenciesAreInvalid() {
        val levels = List(15) { it * 10 }
        val expectedLevels = resampleLevelsByIndex(levels, StandardEqFrequencies.size)
            .map { (it / 100f).coerceIn(-12f, 12f) }

        val mismatched = EqProfile(
            id = "mismatched",
            name = "Mismatched",
            bandCenterFreqHz = listOf(31, 62, 125),
            bandLevelsMb = levels,
        )
        assertEquals(expectedLevels, mismatched.toAudioLabEqSettings().bandGainsDb)

        val nonPositive = EqProfile(
            id = "non-positive",
            name = "Non Positive",
            bandCenterFreqHz = listOf(-31, 125, 1000),
            bandLevelsMb = listOf(1200, 600, 0),
        )
        val nonPositiveExpected = resampleLevelsByIndex(listOf(1200, 600, 0), StandardEqFrequencies.size)
            .map { (it / 100f).coerceIn(-12f, 12f) }
        assertEquals(nonPositiveExpected, nonPositive.toAudioLabEqSettings().bandGainsDb)
    }
}
