/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.audio

import org.json.JSONArray
import org.json.JSONObject
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.AudioLabState
import re.muwmix.yuma.audiodsp.EightDParams
import re.muwmix.yuma.audiodsp.EqChannel
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.FilterType
import re.muwmix.yuma.audiodsp.LimiterParams
import re.muwmix.yuma.audiodsp.LoudnessParams
import re.muwmix.yuma.audiodsp.ParametricEQ
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.ReverbParams
import re.muwmix.yuma.audiodsp.SpatialMode
import re.muwmix.yuma.audiodsp.SpatialParams
import re.muwmix.yuma.audiodsp.StageListener
import re.muwmix.yuma.audiodsp.StageObject
import re.muwmix.yuma.audiodsp.StagePresets
import re.muwmix.yuma.audiodsp.StageSettings
import re.muwmix.yuma.audiodsp.StageSource
import re.muwmix.yuma.audiodsp.StageSpeakers
import re.muwmix.yuma.audiodsp.StageWalls
import re.muwmix.yuma.audiodsp.StereoWidthParams
import re.muwmix.yuma.audiodsp.ToneParams
import timber.log.Timber

internal object AudioLabStateCodec {
    private const val SCHEMA_VERSION = 2
    private const val LEGACY_SCHEMA_VERSION = 1
    private val GRAPHIC_BAND_COUNTS = setOf(10, 15, 31)

    fun encode(state: AudioLabState): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)

        val eqObj = JSONObject()
        eqObj.put("enabled", state.eq.enabled)
        eqObj.put("presetId", state.eq.presetId)
        eqObj.put("preampDb", state.eq.preampDb.toDouble())
        eqObj.put("mode", state.eq.mode.name)
        eqObj.put("filterMode", state.eq.filterMode.name)
        eqObj.put("graphicBandCount", state.eq.graphicBandCount)
        eqObj.put("outputGainDb", state.eq.outputGainDb.toDouble())
        eqObj.put("autoPreamp", state.eq.autoPreamp)
        eqObj.put("bandGainsDb", floatArray(state.eq.bandGainsDb, 10))
        eqObj.put("graphic15Db", floatArray(state.eq.graphic15Db, 15))
        eqObj.put("graphic31Db", floatArray(state.eq.graphic31Db, 31))
        eqObj.put("parametricBands", encodeParametricBands(state.eq.parametricBands))
        root.put("eq", eqObj)

        val customEqArr = JSONArray()
        state.customEqPresets.forEach { preset ->
            val p = JSONObject()
            p.put("id", preset.id)
            p.put("name", preset.name)
            p.put("preampDb", preset.preampDb.toDouble())
            p.put("mode", preset.mode.name)
            val presetBandCount = normalizeBandCount(preset.graphicBandCount)
            p.put("graphicBandCount", presetBandCount)
            p.put("bandGainsDb", floatArray(preset.gainsDb, presetBandCount))
            p.put("parametricBands", encodeParametricBands(preset.parametricBands))
            customEqArr.put(p)
        }
        root.put("customEqPresets", customEqArr)

        val revObj = JSONObject()
        revObj.put("enabled", state.reverb.enabled)
        revObj.put("mix", state.reverb.mix.toDouble())
        revObj.put("roomSize", state.reverb.roomSize.toDouble())
        revObj.put("damping", state.reverb.damping.toDouble())
        revObj.put("wet", state.reverb.wet.toDouble())
        revObj.put("dry", state.reverb.dry.toDouble())
        revObj.put("width", state.reverb.width.toDouble())
        revObj.put("preDelayMs", state.reverb.preDelayMs.toDouble())
        revObj.put("lowCutHz", state.reverb.lowCutHz.toDouble())
        root.put("reverb", revObj)

        val loudObj = JSONObject()
        loudObj.put("enabled", state.loudness.enabled)
        loudObj.put("boostDb", state.loudness.boostDb.toDouble())
        loudObj.put("compression", state.loudness.compression.toDouble())
        loudObj.put("thresholdDb", state.loudness.thresholdDb.toDouble())
        loudObj.put("ratio", state.loudness.ratio.toDouble())
        loudObj.put("attackMs", state.loudness.attackMs.toDouble())
        loudObj.put("releaseMs", state.loudness.releaseMs.toDouble())
        loudObj.put("kneeDb", state.loudness.kneeDb.toDouble())
        loudObj.put("makeupDb", state.loudness.makeupDb.toDouble())
        loudObj.put("sidechainHz", state.loudness.sidechainHz.toDouble())
        root.put("loudness", loudObj)

        val spatObj = JSONObject()
        spatObj.put("enabled", state.spatial.enabled)
        spatObj.put("mode", state.spatial.mode.name)
        spatObj.put("cutoffHz", state.spatial.cutoffHz.toDouble())
        spatObj.put("feedDb", state.spatial.feedDb.toDouble())
        spatObj.put("speakerAngle", state.spatial.speakerAngle.toDouble())
        spatObj.put("amount", state.spatial.amount.toDouble())
        spatObj.put("surround", state.spatial.surround)
        spatObj.put("mono", state.spatial.mono)
        root.put("spatial", spatObj)

        val eightObj = JSONObject()
        eightObj.put("enabled", state.eightD.enabled)
        eightObj.put("rotationSpeedHz", state.eightD.rotationSpeedHz.toDouble())
        eightObj.put("depth", state.eightD.depth.toDouble())
        eightObj.put("reverbLevel", state.eightD.reverbLevel.toDouble())
        root.put("eightD", eightObj)

        val stageObj = JSONObject()
        stageObj.put("enabled", state.stage.enabled)
        if (state.stage.presetId != null) stageObj.put("presetId", state.stage.presetId)
        stageObj.put("roomSize", state.stage.roomSize.toDouble())
        stageObj.put("walls", state.stage.walls.name)
        stageObj.put("roomAmount", state.stage.roomAmount.toDouble())
        stageObj.put("levelDb", state.stage.levelDb.toDouble())
        stageObj.put("onSpeakers", state.stage.onSpeakers.name)

        val listenerObj = JSONObject()
        listenerObj.put("x", state.stage.listener.x.toDouble())
        listenerObj.put("y", state.stage.listener.y.toDouble())
        listenerObj.put("z", state.stage.listener.z.toDouble())
        listenerObj.put("yaw", state.stage.listener.yaw.toDouble())
        stageObj.put("listener", listenerObj)

        val objectsArr = JSONArray()
        state.stage.objects.forEach { obj ->
            val o = JSONObject()
            o.put("id", obj.id)
            o.put("source", obj.source.name)
            o.put("x", obj.x.toDouble())
            o.put("y", obj.y.toDouble())
            o.put("z", obj.z.toDouble())
            o.put("levelDb", obj.levelDb.toDouble())
            o.put("muted", obj.muted)
            o.put("solo", obj.solo)
            o.put("width", obj.width.toDouble())
            objectsArr.put(o)
        }
        stageObj.put("objects", objectsArr)
        root.put("stage", stageObj)

        val toneObj = JSONObject()
        toneObj.put("enabled", state.tone.enabled)
        toneObj.put("bassDb", state.tone.bassDb.toDouble())
        toneObj.put("bassHz", state.tone.bassHz.toDouble())
        toneObj.put("trebleDb", state.tone.trebleDb.toDouble())
        toneObj.put("trebleHz", state.tone.trebleHz.toDouble())
        root.put("tone", toneObj)

        val limiterObj = JSONObject()
        limiterObj.put("enabled", state.limiter.enabled)
        limiterObj.put("ceilingDb", state.limiter.ceilingDb.toDouble())
        limiterObj.put("releaseMs", state.limiter.releaseMs.toDouble())
        root.put("limiter", limiterObj)

        root.put("balance", state.balance.toDouble())

        val stereoWidthObj = JSONObject()
        stereoWidthObj.put("enabled", state.stereoWidth.enabled)
        stereoWidthObj.put("width", state.stereoWidth.width.toDouble())
        stereoWidthObj.put("crossoverHz", state.stereoWidth.crossoverHz.toDouble())
        root.put("stereoWidth", stereoWidthObj)

        return root.toString()
    }

    fun decode(json: String): AudioLabState {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            Timber.w(e, "Failed to decode AudioLabState root JSON")
            return AudioLabState()
        }

        val defaults = AudioLabState()
        val schemaVersion = runCatching { root.optInt("schemaVersion", LEGACY_SCHEMA_VERSION) }
            .getOrDefault(LEGACY_SCHEMA_VERSION)
        val isLegacy = schemaVersion < SCHEMA_VERSION

        val eq = decodeSection("eq", defaults.eq) {
            if (root.has("eq")) {
                val o = root.getJSONObject("eq")
                val mode = if (isLegacy) {
                    EqMode.GRAPHIC
                } else {
                    parseEnum(o.optString("mode"), EqMode.GRAPHIC)
                }
                val filterMode = if (isLegacy) {
                    EqFilterMode.RBJ
                } else {
                    parseEnum(o.optString("filterMode"), EqFilterMode.RBJ)
                }
                val graphicBandCount = if (isLegacy) {
                    10
                } else {
                    normalizeBandCount(o.optInt("graphicBandCount", 10))
                }
                AudioLabEqSettings(
                    enabled = o.optBoolean("enabled", false),
                    presetId = o.optString("presetId", "flat"),
                    preampDb = o.optDouble("preampDb", 0.0).toFloat(),
                    bandGainsDb = resizeFloats(readFloats(o.optJSONArray("bandGainsDb")), 10),
                    mode = mode,
                    filterMode = filterMode,
                    graphicBandCount = graphicBandCount,
                    graphic15Db = resizeFloats(readFloats(o.optJSONArray("graphic15Db")), 15),
                    graphic31Db = resizeFloats(readFloats(o.optJSONArray("graphic31Db")), 31),
                    parametricBands = decodeParametricBands(o.optJSONArray("parametricBands")),
                    outputGainDb = o.optDouble("outputGainDb", 0.0).toFloat(),
                    autoPreamp = o.optBoolean("autoPreamp", false),
                )
            } else {
                defaults.eq
            }
        }

        val reverb = decodeSection("reverb", defaults.reverb) {
            if (root.has("reverb")) {
                val o = root.getJSONObject("reverb")
                ReverbParams(
                    enabled = o.optBoolean("enabled", false),
                    mix = o.optDouble("mix", 0.5).toFloat(),
                    roomSize = o.optDouble("roomSize", 0.55).toFloat(),
                    damping = o.optDouble("damping", 0.45).toFloat(),
                    wet = o.optDouble("wet", 0.6).toFloat(),
                    dry = o.optDouble("dry", 1.0).toFloat(),
                    width = o.optDouble("width", 1.0).toFloat(),
                    preDelayMs = o.optDouble("preDelayMs", 12.0).toFloat(),
                    lowCutHz = o.optDouble("lowCutHz", 180.0).toFloat(),
                )
            } else {
                defaults.reverb
            }
        }

        val loudness = decodeSection("loudness", defaults.loudness) {
            if (root.has("loudness")) {
                val o = root.getJSONObject("loudness")
                LoudnessParams(
                    enabled = o.optBoolean("enabled", false),
                    boostDb = o.optDouble("boostDb", 4.0).toFloat(),
                    compression = o.optDouble("compression", 0.3).toFloat(),
                    thresholdDb = o.optDouble("thresholdDb", -16.0).toFloat(),
                    ratio = o.optDouble("ratio", 3.0).toFloat(),
                    attackMs = o.optDouble("attackMs", 8.0).toFloat(),
                    releaseMs = o.optDouble("releaseMs", 180.0).toFloat(),
                    kneeDb = o.optDouble("kneeDb", 4.0).toFloat(),
                    makeupDb = o.optDouble("makeupDb", 0.0).toFloat(),
                    sidechainHz = o.optDouble("sidechainHz", 120.0).toFloat(),
                )
            } else {
                defaults.loudness
            }
        }

        val spatial = decodeSection("spatial", defaults.spatial) {
            if (root.has("spatial")) {
                val o = root.getJSONObject("spatial")
                val mode = parseEnum(o.optString("mode"), SpatialMode.Crossfeed)
                SpatialParams(
                    enabled = o.optBoolean("enabled", false),
                    mode = mode,
                    cutoffHz = o.optDouble("cutoffHz", 700.0).toFloat(),
                    feedDb = o.optDouble("feedDb", 4.5).toFloat(),
                    speakerAngle = o.optDouble("speakerAngle", 30.0).toFloat(),
                    amount = o.optDouble("amount", 1.0).toFloat(),
                    surround = o.optBoolean("surround", false),
                    mono = o.optBoolean("mono", false),
                )
            } else {
                defaults.spatial
            }
        }

        val eightD = decodeSection("eightD", defaults.eightD) {
            if (root.has("eightD")) {
                val o = root.getJSONObject("eightD")
                EightDParams(
                    enabled = o.optBoolean("enabled", false),
                    rotationSpeedHz = o.optDouble("rotationSpeedHz", 0.15).toFloat(),
                    depth = o.optDouble("depth", 0.85).toFloat(),
                    reverbLevel = o.optDouble("reverbLevel", 0.4).toFloat(),
                )
            } else {
                defaults.eightD
            }
        }

        val stage = decodeSection("stage", defaults.stage) {
            if (root.has("stage")) {
                val o = root.getJSONObject("stage")
                val presetId = if (o.has("presetId")) o.optString("presetId") else null
                val walls = parseEnum(o.optString("walls"), StagePresets.Default.walls)
                val speakers = parseEnum(o.optString("onSpeakers"), StageSpeakers.Stereo)

                val listener = if (o.has("listener")) {
                    val l = o.getJSONObject("listener")
                    StageListener(
                        x = l.optDouble("x", 0.0).toFloat(),
                        y = l.optDouble("y", 0.4).toFloat(),
                        z = l.optDouble("z", 0.0).toFloat(),
                        yaw = l.optDouble("yaw", 0.0).toFloat(),
                    )
                } else {
                    StagePresets.Default.listener
                }

                val objects = mutableListOf<StageObject>()
                val arr = o.optJSONArray("objects")
                if (arr != null && arr.length() > 0) {
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val source = parseEnum(item.optString("source"), StageSource.Vocal)
                        objects.add(
                            StageObject(
                                id = item.optInt("id", i),
                                source = source,
                                x = item.optDouble("x", 0.0).toFloat(),
                                y = item.optDouble("y", 0.4).toFloat(),
                                z = item.optDouble("z", 0.0).toFloat(),
                                levelDb = item.optDouble("levelDb", 0.0).toFloat(),
                                muted = item.optBoolean("muted", false),
                                solo = item.optBoolean("solo", false),
                                width = item.optDouble("width", 0.6).toFloat(),
                            ),
                        )
                    }
                }
                StageSettings(
                    enabled = o.optBoolean("enabled", false),
                    presetId = presetId,
                    objects = if (objects.isNotEmpty()) objects else StagePresets.Default.objects,
                    listener = listener,
                    roomSize = o.optDouble("roomSize", StagePresets.Default.roomSize.toDouble()).toFloat(),
                    walls = walls,
                    roomAmount = o.optDouble("roomAmount", StagePresets.Default.roomAmount.toDouble()).toFloat(),
                    levelDb = o.optDouble("levelDb", 0.0).toFloat(),
                    onSpeakers = speakers,
                )
            } else {
                defaults.stage
            }
        }

        val tone = decodeSection("tone", defaults.tone) {
            if (root.has("tone")) {
                val o = root.getJSONObject("tone")
                ToneParams(
                    enabled = o.optBoolean("enabled", false),
                    bassDb = o.optDouble("bassDb", 0.0).toFloat(),
                    bassHz = o.optDouble("bassHz", 90.0).toFloat(),
                    trebleDb = o.optDouble("trebleDb", 0.0).toFloat(),
                    trebleHz = o.optDouble("trebleHz", 8000.0).toFloat(),
                )
            } else {
                defaults.tone
            }
        }

        val limiter = decodeSection("limiter", defaults.limiter) {
            if (root.has("limiter")) {
                val o = root.getJSONObject("limiter")
                LimiterParams(
                    enabled = o.optBoolean("enabled", true),
                    ceilingDb = o.optDouble("ceilingDb", -0.2).toFloat(),
                    releaseMs = o.optDouble("releaseMs", 115.0).toFloat(),
                )
            } else {
                defaults.limiter
            }
        }

        val balance = decodeSection("balance", defaults.balance) {
            if (root.has("balance")) root.getDouble("balance").toFloat() else defaults.balance
        }

        val stereoWidth = decodeSection("stereoWidth", defaults.stereoWidth) {
            if (root.has("stereoWidth")) {
                val o = root.getJSONObject("stereoWidth")
                StereoWidthParams(
                    enabled = o.optBoolean("enabled", false),
                    width = o.optDouble("width", 1.0).toFloat(),
                    crossoverHz = o.optDouble("crossoverHz", 150.0).toFloat(),
                )
            } else {
                defaults.stereoWidth
            }
        }

        val customEqPresets = decodeSection("customEqPresets", defaults.customEqPresets) {
            if (!root.has("customEqPresets")) {
                defaults.customEqPresets
            } else {
                val arr = root.getJSONArray("customEqPresets")
                val presets = mutableListOf<AudioLabEqPreset>()
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val preset = try {
                        decodePreset(p)
                    } catch (e: Exception) {
                        Timber.w(e, "Failed to decode AudioLab custom EQ preset at index %d", i)
                        null
                    }
                    if (preset != null) presets.add(preset)
                }
                presets
            }
        }

        return AudioLabState(
            customEqPresets = customEqPresets.distinctBy { it.id },
            eq = eq,
            reverb = reverb,
            loudness = loudness,
            spatial = spatial,
            eightD = eightD,
            stage = stage,
            tone = tone,
            limiter = limiter,
            balance = balance,
            stereoWidth = stereoWidth,
        )
    }

    private fun decodePreset(p: JSONObject): AudioLabEqPreset? {
        val presetId = p.optString("id").trim()
        if (presetId.isBlank()) return null
        val gainsRaw = readFloats(p.optJSONArray("bandGainsDb"))
        val explicitCount = if (p.has("graphicBandCount")) p.optInt("graphicBandCount", 10) else null
        val bandCount = normalizeBandCountOrNull(explicitCount)
            ?: normalizeBandCountOrNull(gainsRaw.size)
            ?: 10
        return AudioLabEqPreset(
            id = presetId,
            name = p.optString("name").trim().ifBlank { "Custom" },
            gainsDb = resizeFloats(gainsRaw, bandCount).map { it.coerceIn(-12f, 12f) },
            preampDb = p.optDouble("preampDb", 0.0).toFloat().coerceIn(-12f, 12f),
            mode = parseEnum(p.optString("mode"), EqMode.GRAPHIC),
            graphicBandCount = bandCount,
            parametricBands = decodeParametricBands(p.optJSONArray("parametricBands")),
        )
    }

    private inline fun <T> decodeSection(
        name: String,
        default: T,
        block: () -> T,
    ): T = try {
        block()
    } catch (e: Exception) {
        Timber.w(e, "Failed to decode AudioLabState section: %s", name)
        default
    }

    private fun floatArray(values: List<Float>, targetCount: Int): JSONArray {
        val arr = JSONArray()
        for (i in 0 until targetCount) {
            arr.put(values.getOrElse(i) { 0f }.toDouble())
        }
        return arr
    }

    private fun readFloats(arr: JSONArray?): List<Float> {
        if (arr == null) return emptyList()
        val result = ArrayList<Float>(arr.length())
        for (i in 0 until arr.length()) {
            val value = arr.optDouble(i, Double.NaN)
            result.add(if (value.isFinite()) value.toFloat() else 0f)
        }
        return result
    }

    private fun resizeFloats(values: List<Float>, targetCount: Int): List<Float> =
        List(targetCount) { index -> values.getOrElse(index) { 0f } }

    private fun encodeParametricBands(bands: List<ParametricEQBand>): JSONArray {
        val arr = JSONArray()
        bands.take(ParametricEQ.MAX_BANDS).forEach { band ->
            val o = JSONObject()
            o.put("frequency", band.frequency)
            o.put("gain", band.gain)
            o.put("q", band.q)
            o.put("filterType", band.filterType.name)
            o.put("enabled", band.enabled)
            o.put("channel", band.channel.name)
            arr.put(o)
        }
        return arr
    }

    private fun decodeParametricBands(arr: JSONArray?): List<ParametricEQBand> {
        if (arr == null) return emptyList()
        val bands = mutableListOf<ParametricEQBand>()
        val limit = minOf(arr.length(), ParametricEQ.MAX_BANDS)
        for (i in 0 until limit) {
            val o = arr.optJSONObject(i) ?: continue
            bands.add(
                ParametricEQBand(
                    frequency = o.optDouble("frequency", 1000.0),
                    gain = o.optDouble("gain", 0.0),
                    q = o.optDouble("q", 1.41),
                    filterType = parseEnum(o.optString("filterType"), FilterType.PK),
                    enabled = o.optBoolean("enabled", true),
                    channel = parseEnum(o.optString("channel"), EqChannel.STEREO),
                ),
            )
        }
        return bands
    }

    private fun normalizeBandCount(value: Int): Int = normalizeBandCountOrNull(value) ?: 10

    private fun normalizeBandCountOrNull(value: Int?): Int? =
        value?.takeIf { it in GRAPHIC_BAND_COUNTS }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
    }
}
