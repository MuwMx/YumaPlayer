/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.audio

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabEqSettings
import re.muwmix.yuma.audiodsp.AudioLabSoundProfiles
import re.muwmix.yuma.audiodsp.AudioLabState
import re.muwmix.yuma.audiodsp.EightDParams
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.LimiterParams
import re.muwmix.yuma.audiodsp.LoudnessParams
import re.muwmix.yuma.audiodsp.ParametricEQ
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.ParametricEQParser
import re.muwmix.yuma.audiodsp.ReverbParams
import re.muwmix.yuma.audiodsp.SpatialParams
import re.muwmix.yuma.audiodsp.StereoWidthParams
import re.muwmix.yuma.audiodsp.ToneParams
import re.muwmix.yuma.audiodsp.StageListener
import re.muwmix.yuma.audiodsp.StageNativeConstants
import re.muwmix.yuma.audiodsp.StageObject
import re.muwmix.yuma.audiodsp.StageParams
import re.muwmix.yuma.audiodsp.StagePreset
import re.muwmix.yuma.audiodsp.StagePresets
import re.muwmix.yuma.audiodsp.StageSettings
import re.muwmix.yuma.audiodsp.StageSource
import re.muwmix.yuma.audiodsp.StageSpeakers
import re.muwmix.yuma.audiodsp.StandardEqFrequencies
import re.muwmix.yuma.playback.EqProfile
import re.muwmix.yuma.playback.toAudioLabEqPreset
import re.muwmix.yuma.constants.AudioLabStateJsonKey
import re.muwmix.yuma.utils.reportException
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(FlowPreview::class)
@Singleton
class AudioLabStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val equalizerService: EqualizerService,
    private val audioFxService: AudioFxService,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _state = MutableStateFlow(AudioLabState())
    val state: StateFlow<AudioLabState> = _state.asStateFlow()

    private val _bypassed = MutableStateFlow(false)
    val bypassed: StateFlow<Boolean> = _bypassed.asStateFlow()

    val isDspEqActive: StateFlow<Boolean> = equalizerService.isActiveFlow

    val isAnyDspActive: Boolean
        get() = isAnyDspActive(_state.value, _bypassed.value)

    fun isAnyDspActive(s: AudioLabState, bypassed: Boolean): Boolean {
        if (bypassed) return false
        return equalizerService.isEnabled() ||
            s.eq.enabled ||
            s.reverb.enabled ||
            s.loudness.enabled ||
            s.spatial.enabled ||
            s.spatial.mono ||
            s.eightD.enabled ||
            s.stage.enabled ||
            s.tone.enabled ||
            abs(s.balance) > 0.001f ||
            s.stereoWidth.enabled
    }

    init {
        scope.launch {
            val initialJson = dataStore.data.firstOrNull()?.get(AudioLabStateJsonKey)
            val initialState = initialJson?.let { AudioLabStateCodec.decode(it) } ?: AudioLabState()
            _state.value = initialState
            pushToDsp(initialState)

            _state
                .drop(1)
                .debounce(350L)
                .collect { currentState ->
                    try {
                        val encoded = AudioLabStateCodec.encode(currentState)
                        dataStore.edit { prefs ->
                            prefs[AudioLabStateJsonKey] = encoded
                        }
                    } catch (e: Exception) {
                        reportException(e)
                    }
                }
        }
    }

    fun pushToDsp(state: AudioLabState) {
        if (_bypassed.value) {
            equalizerService.disable()
            audioFxService.reverb = ReverbParams(enabled = false)
            audioFxService.loudness = LoudnessParams(enabled = false)
            audioFxService.spatial = SpatialParams(enabled = false)
            audioFxService.eightD = EightDParams(enabled = false)
            audioFxService.stage = StageParams.Off
            audioFxService.limiter = state.limiter.copy(enabled = false)
            audioFxService.limiterReductionDb = 0f
            audioFxService.loudnessReductionDb = 0f
            audioFxService.tone = ToneParams(enabled = false)
            audioFxService.balance = 0f
            audioFxService.stereoWidth = StereoWidthParams(enabled = false)
            audioFxService.eqFilterMode = state.eq.filterMode
            return
        }
        if (state.eq.enabled) {
            equalizerService.apply(state.eq.toParametricEq())
        } else {
            equalizerService.disable()
        }
        audioFxService.reverb = state.reverb
        audioFxService.loudness = state.loudness
        audioFxService.spatial = state.spatial
        audioFxService.eightD = state.eightD
        audioFxService.stage = state.stage.toParams(speaker = false)
        audioFxService.limiter = state.limiter
        audioFxService.tone = state.tone
        audioFxService.balance = state.balance
        audioFxService.stereoWidth = state.stereoWidth
        audioFxService.eqFilterMode = state.eq.filterMode
    }

    fun reapplyToDsp() {
        pushToDsp(_state.value)
    }

    fun setBypassed(bypassed: Boolean) {
        _bypassed.value = bypassed
        pushToDsp(_state.value)
    }

    fun toggleBypass() {
        setBypassed(!_bypassed.value)
    }

    fun applySoundProfile(profileId: String) {
        _bypassed.value = false
        _state.update { current ->
            AudioLabSoundProfiles.apply(current, profileId)
        }
        pushToDsp(_state.value)
    }

    fun setEqEnabled(enabled: Boolean) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(enabled = enabled))
        }
        pushToDsp(_state.value)
    }

    fun applyEqPreset(preset: AudioLabEqPreset) {
        _state.update { current ->
            current.copy(eq = current.eq.withPreset(preset))
        }
        pushToDsp(_state.value)
    }

    fun setEqMode(mode: EqMode) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(mode = mode, presetId = "custom"))
        }
        pushToDsp(_state.value)
    }

    fun setEqFilterMode(filterMode: EqFilterMode) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(filterMode = filterMode))
        }
        pushToDsp(_state.value)
    }

    fun setGraphicBandCount(bandCount: Int) {
        val resolved = if (bandCount == 15 || bandCount == 31) bandCount else 10
        _state.update { current ->
            current.copy(eq = current.eq.copy(graphicBandCount = resolved, presetId = "custom"))
        }
        pushToDsp(_state.value)
    }

    fun setEqOutputGain(gainDb: Float) {
        val resolved = if (gainDb.isFinite()) gainDb.coerceIn(-12f, 12f) else 0f
        _state.update { current ->
            current.copy(eq = current.eq.copy(outputGainDb = resolved, presetId = "custom"))
        }
        pushToDsp(_state.value)
    }

    fun setEqAutoPreamp(enabled: Boolean) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(autoPreamp = enabled))
        }
        pushToDsp(_state.value)
    }

    fun setEqPreamp(preampDb: Float) {
        _state.update { current ->
            current.copy(eq = current.eq.copy(preampDb = preampDb, presetId = "custom"))
        }
        pushToDsp(_state.value)
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        if (!gainDb.isFinite()) return
        _state.update { current ->
            val eq = current.eq
            val nextEq = if (eq.mode == EqMode.PARAMETRIC) {
                if (bandIndex !in eq.parametricBands.indices) return@update current
                val bands = eq.parametricBands.toMutableList()
                bands[bandIndex] = bands[bandIndex].copy(gain = gainDb.toDouble())
                eq.copy(parametricBands = bands, presetId = "custom")
            } else {
                val count = resolvedGraphicBandCount(eq)
                if (bandIndex !in 0 until count) return@update current
                when (count) {
                    15 -> {
                        val bands = eq.graphic15Db.toMutableList()
                        bands[bandIndex] = gainDb
                        eq.copy(graphic15Db = bands, presetId = "custom")
                    }
                    31 -> {
                        val bands = eq.graphic31Db.toMutableList()
                        bands[bandIndex] = gainDb
                        eq.copy(graphic31Db = bands, presetId = "custom")
                    }
                    else -> {
                        val bands = eq.bandGainsDb.toMutableList()
                        bands[bandIndex] = gainDb
                        eq.copy(bandGainsDb = bands, presetId = "custom")
                    }
                }
            }
            current.copy(eq = nextEq)
        }
        pushToDsp(_state.value)
    }

    fun setParametricBands(bands: List<ParametricEQBand>) {
        _state.update { current ->
            current.copy(
                eq = current.eq.copy(
                    mode = EqMode.PARAMETRIC,
                    parametricBands = bands.take(ParametricEQ.MAX_BANDS),
                    presetId = "custom",
                ),
            )
        }
        pushToDsp(_state.value)
    }

    fun addParametricBand(band: ParametricEQBand): Boolean {
        var added = false
        _state.update { current ->
            if (current.eq.parametricBands.size >= ParametricEQ.MAX_BANDS) return@update current
            added = true
            current.copy(
                eq = current.eq.copy(
                    mode = EqMode.PARAMETRIC,
                    parametricBands = current.eq.parametricBands + band,
                    presetId = "custom",
                ),
            )
        }
        if (added) pushToDsp(_state.value)
        return added
    }

    fun updateParametricBand(index: Int, band: ParametricEQBand): Boolean {
        var updated = false
        _state.update { current ->
            if (index !in current.eq.parametricBands.indices) return@update current
            updated = true
            val bands = current.eq.parametricBands.toMutableList()
            bands[index] = band
            current.copy(
                eq = current.eq.copy(
                    mode = EqMode.PARAMETRIC,
                    parametricBands = bands,
                    presetId = "custom",
                ),
            )
        }
        if (updated) pushToDsp(_state.value)
        return updated
    }

    fun removeParametricBand(index: Int): Boolean {
        var removed = false
        _state.update { current ->
            if (index !in current.eq.parametricBands.indices) return@update current
            removed = true
            val bands = current.eq.parametricBands.toMutableList()
            bands.removeAt(index)
            current.copy(
                eq = current.eq.copy(
                    mode = EqMode.PARAMETRIC,
                    parametricBands = bands,
                    presetId = "custom",
                ),
            )
        }
        if (removed) pushToDsp(_state.value)
        return removed
    }

    fun saveCustomEqPreset(name: String): AudioLabEqPreset? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        val eq = _state.value.eq
        val preset = if (eq.mode == EqMode.PARAMETRIC) {
            AudioLabEqPreset(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                gainsDb = normalizeBandGainsDb(eq.bandGainsDb),
                preampDb = eq.preampDb.coerceIn(-12f, 12f),
                mode = EqMode.PARAMETRIC,
                graphicBandCount = eq.graphicBandCount,
                parametricBands = eq.parametricBands.take(ParametricEQ.MAX_BANDS),
            )
        } else {
            val count = resolvedGraphicBandCount(eq)
            AudioLabEqPreset(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                gainsDb = normalizeBandGainsDb(eq.activeBandGains, count),
                preampDb = eq.preampDb.coerceIn(-12f, 12f),
                mode = EqMode.GRAPHIC,
                graphicBandCount = count,
            )
        }
        _state.update { current ->
            current.copy(
                customEqPresets = (current.customEqPresets.filterNot { it.id == preset.id } + preset)
                    .distinctBy { it.id }
                    .sortedBy { it.name.lowercase() },
                eq = current.eq.withPreset(preset).copy(enabled = true),
            )
        }
        pushToDsp(_state.value)
        return preset
    }

    fun deleteCustomEqPreset(id: String) {
        var removed = false
        _state.update { current ->
            if (current.customEqPresets.none { it.id == id }) return@update current
            removed = true
            current.copy(
                customEqPresets = current.customEqPresets.filterNot { it.id == id },
                eq = if (current.eq.presetId == id) {
                    current.eq.copy(presetId = "custom")
                } else {
                    current.eq
                },
            )
        }
        if (removed) pushToDsp(_state.value)
    }

    fun applyCustomEqPreset(preset: AudioLabEqPreset) {
        val normalized = preset.normalized()
        _state.update { current ->
            val known = current.customEqPresets.firstOrNull { it.id == normalized.id } ?: normalized
            current.copy(
                customEqPresets = if (current.customEqPresets.any { it.id == known.id }) {
                    current.customEqPresets
                } else {
                    (current.customEqPresets + known).sortedBy { it.name.lowercase() }
                },
                eq = current.eq.withPreset(known).copy(enabled = true),
            )
        }
        pushToDsp(_state.value)
    }

    fun importEqPresets(profiles: List<EqProfile>): Int {
        if (profiles.isEmpty()) return 0
        val existingIds = _state.value.customEqPresets.map { it.id }.toMutableSet()
        val imported = mutableListOf<AudioLabEqPreset>()
        profiles.forEach { profile ->
            val converted = profile.toAudioLabEqPreset().normalized()
            val finalId = if (converted.id.isBlank() || !existingIds.add(converted.id)) {
                generateSequence { UUID.randomUUID().toString() }.first { existingIds.add(it) }
            } else {
                converted.id
            }
            imported.add(converted.copy(id = finalId))
        }
        if (imported.isEmpty()) return 0
        val first = imported.first()
        _state.update { current ->
            current.copy(
                customEqPresets = (current.customEqPresets + imported)
                    .distinctBy { it.id }
                    .sortedBy { it.name.lowercase() },
                eq = current.eq.withPreset(first).copy(enabled = true),
            )
        }
        pushToDsp(_state.value)
        return imported.size
    }

    fun importAutoEqText(rawText: String, name: String): AudioLabEqPreset? {
        val parsed = ParametricEQParser.parseText(rawText) ?: return null
        val trimmed = name.trim().ifBlank { "AutoEQ" }
        val clamped = clampAutoEqToEditorBounds(parsed.preamp, parsed.bands)
        if (clamped.preampClamped || clamped.clampedBandValueCount > 0) {
            Timber.tag("AudioLab").w(
                "AutoEQ '%s' clamped to editor bounds: preampClamped=%b, bands=%d, values=%d",
                trimmed,
                clamped.preampClamped,
                clamped.clampedBandCount,
                clamped.clampedBandValueCount,
            )
        }
        val preset = AudioLabEqPreset(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            gainsDb = List(StandardEqFrequencies.size) { 0f },
            preampDb = clamped.preampDb,
            mode = EqMode.PARAMETRIC,
            graphicBandCount = 10,
            parametricBands = clamped.bands,
        ).normalized()
        _state.update { current ->
            current.copy(
                customEqPresets = (current.customEqPresets.filterNot { it.id == preset.id } + preset)
                    .distinctBy { it.id }
                    .sortedBy { it.name.lowercase() },
                eq = current.eq.withPreset(preset).copy(enabled = true),
            )
        }
        pushToDsp(_state.value)
        return preset
    }

    fun resetEq() {
        _state.update { current ->
            current.copy(eq = AudioLabEqSettings())
        }
        pushToDsp(_state.value)
    }

    fun updateReverb(transform: (ReverbParams) -> ReverbParams) {
        _state.update { current ->
            current.copy(reverb = transform(current.reverb))
        }
        pushToDsp(_state.value)
    }

    fun updateLoudness(transform: (LoudnessParams) -> LoudnessParams) {
        _state.update { current ->
            current.copy(loudness = transform(current.loudness))
        }
        pushToDsp(_state.value)
    }

    fun updateTone(tone: ToneParams) {
        _state.update { current ->
            current.copy(tone = tone)
        }
        pushToDsp(_state.value)
    }

    fun updateLimiter(limiter: LimiterParams) {
        _state.update { current ->
            current.copy(limiter = limiter)
        }
        pushToDsp(_state.value)
    }

    fun setBalance(balance: Float) {
        val resolved = if (balance.isFinite()) balance.coerceIn(-1f, 1f) else 0f
        _state.update { current ->
            current.copy(balance = resolved)
        }
        pushToDsp(_state.value)
    }

    fun updateStereoWidth(stereoWidth: StereoWidthParams) {
        _state.update { current ->
            current.copy(stereoWidth = stereoWidth)
        }
        pushToDsp(_state.value)
    }

    fun updateSpatial(transform: (SpatialParams) -> SpatialParams) {
        _state.update { current ->
            current.copy(spatial = transform(current.spatial))
        }
        pushToDsp(_state.value)
    }

    fun updateEightD(transform: (EightDParams) -> EightDParams) {
        _state.update { current ->
            current.copy(eightD = transform(current.eightD))
        }
        pushToDsp(_state.value)
    }

    fun updateStage(transform: (StageSettings) -> StageSettings) {
        _state.update { current ->
            current.copy(stage = transform(current.stage))
        }
        pushToDsp(_state.value)
    }

    fun updateStageObject(id: Int, transform: (StageObject) -> StageObject) {
        _state.update { current ->
            val updated = current.stage.objects.map { obj ->
                if (obj.id == id) transform(obj) else obj
            }
            current.copy(stage = current.stage.copy(presetId = null, objects = updated))
        }
        pushToDsp(_state.value)
    }

    fun updateStageListener(transform: (StageListener) -> StageListener) {
        _state.update { current ->
            current.copy(stage = current.stage.copy(presetId = null, listener = transform(current.stage.listener)))
        }
        pushToDsp(_state.value)
    }

    fun addStageObject(source: StageSource): Boolean {
        var added = false
        _state.update { current ->
            val existing = current.stage.objects.filter { it.source == source }
            if (existing.size >= StageNativeConstants.Copies) {
                return@update current
            }
            val nextId = (current.stage.objects.maxOfOrNull { it.id } ?: -1) + 1
            val reference = existing.firstOrNull()
                ?: StagePresets.Default.objects.firstOrNull { it.source == source }
                ?: StageObject(nextId, source, 0f, 0.4f, 0.5f)
            val offset = (existing.size * 0.15f)
            val newObj = reference.copy(
                id = nextId,
                x = (reference.x + offset).coerceIn(-1f, 1f),
                z = (reference.z - offset).coerceIn(-1f, 1f),
                muted = false,
                solo = false,
            )
            added = true
            current.copy(
                stage = current.stage.copy(
                    presetId = null,
                    objects = current.stage.objects + newObj,
                ),
            )
        }
        if (added) pushToDsp(_state.value)
        return added
    }

    fun removeStageObject(id: Int): Boolean {
        var removed = false
        _state.update { current ->
            val target = current.stage.objects.firstOrNull { it.id == id } ?: return@update current
            val sameSourceCount = current.stage.objects.count { it.source == target.source }
            if (sameSourceCount <= 1) {
                return@update current
            }
            removed = true
            current.copy(
                stage = current.stage.copy(
                    presetId = null,
                    objects = current.stage.objects.filterNot { it.id == id },
                ),
            )
        }
        if (removed) pushToDsp(_state.value)
        return removed
    }

    fun applyStagePreset(preset: StagePreset) {
        _state.update { current ->
            current.copy(stage = StagePresets.apply(current.stage, preset))
        }
        pushToDsp(_state.value)
    }

    fun setStageSpeakers(speakers: StageSpeakers) {
        _state.update { current ->
            current.copy(stage = current.stage.copy(onSpeakers = speakers))
        }
        pushToDsp(_state.value)
    }

    fun resetAllFx() {
        _state.value = AudioLabState()
        pushToDsp(_state.value)
    }

    private fun normalizeBandGainsDb(
        gainsDb: List<Float>,
        targetCount: Int = StandardEqFrequencies.size,
    ): List<Float> {
        val clamped = gainsDb.map { it.coerceIn(-12f, 12f) }
        val ownCount = clamped.size.takeIf { it == 10 || it == 15 || it == 31 }
        val resolvedCount = if (targetCount == StandardEqFrequencies.size && ownCount != null) {
            ownCount
        } else {
            targetCount
        }
        if (clamped.size == resolvedCount) return clamped
        val levelsMb = clamped.map { (it * 100f).roundToInt() }
        return re.muwmix.yuma.playback.resampleLevelsByIndex(levelsMb, resolvedCount)
            .map { (it / 100f).coerceIn(-12f, 12f) }
    }

    private fun resolvedGraphicBandCount(eq: AudioLabEqSettings): Int =
        when (eq.graphicBandCount) {
            15, 31 -> eq.graphicBandCount
            else -> 10
        }

    private fun resolvedGraphicBandCount(preset: AudioLabEqPreset): Int {
        val explicit = preset.graphicBandCount.takeIf { it == 10 || it == 15 || it == 31 }
        if (explicit != null && explicit != 10) return explicit
        val fromGains = preset.gainsDb.size.takeIf { it == 10 || it == 15 || it == 31 }
        return fromGains ?: explicit ?: 10
    }

    private fun AudioLabEqSettings.withPreset(preset: AudioLabEqPreset): AudioLabEqSettings {
        return when (preset.mode) {
            EqMode.PARAMETRIC -> copy(
                presetId = preset.id,
                preampDb = preset.preampDb,
                mode = EqMode.PARAMETRIC,
                parametricBands = preset.parametricBands.take(ParametricEQ.MAX_BANDS),
            )
            EqMode.GRAPHIC -> {
                val count = resolvedGraphicBandCount(preset)
                val gains = normalizeBandGainsDb(preset.gainsDb, count)
                copy(
                    presetId = preset.id,
                    preampDb = preset.preampDb,
                    mode = EqMode.GRAPHIC,
                    graphicBandCount = count,
                    bandGainsDb = if (count == 10) gains else bandGainsDb,
                    graphic15Db = if (count == 15) gains else graphic15Db,
                    graphic31Db = if (count == 31) gains else graphic31Db,
                )
            }
        }
    }

    private fun AudioLabEqPreset.normalized(): AudioLabEqPreset = copy(
        name = name.trim().ifBlank { "Custom" },
        gainsDb = normalizeBandGainsDb(gainsDb, resolvedGraphicBandCount(this)),
        preampDb = preampDb.coerceIn(-12f, 12f),
    )
}

internal data class ClampedAutoEq(
    val preampDb: Float,
    val bands: List<ParametricEQBand>,
    val clampedBandValueCount: Int,
    val clampedBandCount: Int,
    val preampClamped: Boolean,
)

internal fun clampAutoEqToEditorBounds(
    preampDb: Double,
    bands: List<ParametricEQBand>,
): ClampedAutoEq {
    val rawPreamp = preampDb.toFloat()
    val clampedPreamp = if (rawPreamp.isFinite()) {
        rawPreamp.coerceIn(
            ParametricEQ.EDITOR_MIN_GAIN_DB.toFloat(),
            ParametricEQ.EDITOR_MAX_GAIN_DB.toFloat(),
        )
    } else {
        0f
    }
    val preampClamped = !rawPreamp.isFinite() || clampedPreamp != rawPreamp

    var clampedBandValueCount = 0
    var clampedBandCount = 0
    val clampedBands = bands.take(ParametricEQ.MAX_BANDS).map { band ->
        val rawFrequency = band.frequency
        val rawGain = band.gain
        val rawQ = band.q
        val frequency = if (rawFrequency.isFinite()) {
            rawFrequency.coerceIn(
                ParametricEQ.EDITOR_MIN_FREQUENCY_HZ,
                ParametricEQ.EDITOR_MAX_FREQUENCY_HZ,
            )
        } else {
            ParametricEQ.EDITOR_MIN_FREQUENCY_HZ
        }
        val gain = if (rawGain.isFinite()) {
            rawGain.coerceIn(
                ParametricEQ.EDITOR_MIN_GAIN_DB,
                ParametricEQ.EDITOR_MAX_GAIN_DB,
            )
        } else {
            0.0
        }
        val q = if (rawQ.isFinite()) {
            rawQ.coerceIn(ParametricEQ.EDITOR_MIN_Q, ParametricEQ.EDITOR_MAX_Q)
        } else {
            ParametricEQ.EDITOR_MIN_Q
        }
        val clampedValues = listOf(
            frequency != rawFrequency,
            gain != rawGain,
            q != rawQ,
        ).count { it }
        if (clampedValues > 0) {
            clampedBandValueCount += clampedValues
            clampedBandCount++
        }
        band.copy(frequency = frequency, gain = gain, q = q)
    }
    return ClampedAutoEq(
        preampDb = clampedPreamp,
        bands = clampedBands,
        clampedBandValueCount = clampedBandValueCount,
        clampedBandCount = clampedBandCount,
        preampClamped = preampClamped,
    )
}
