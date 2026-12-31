/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.viewmodels

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.audiodsp.AudioLabEqPreset
import re.muwmix.yuma.audiodsp.AudioLabState
import re.muwmix.yuma.audiodsp.EightDParams
import re.muwmix.yuma.audiodsp.EqFilterMode
import re.muwmix.yuma.audiodsp.EqMode
import re.muwmix.yuma.audiodsp.LimiterParams
import re.muwmix.yuma.audiodsp.LoudnessParams
import re.muwmix.yuma.audiodsp.ParametricEQBand
import re.muwmix.yuma.audiodsp.ReverbParams
import re.muwmix.yuma.audiodsp.SpatialParams
import re.muwmix.yuma.audiodsp.StereoWidthParams
import re.muwmix.yuma.audiodsp.ToneParams
import re.muwmix.yuma.audiodsp.StageListener
import re.muwmix.yuma.audiodsp.StageObject
import re.muwmix.yuma.audiodsp.StagePreset
import re.muwmix.yuma.audiodsp.StageSettings
import re.muwmix.yuma.audiodsp.StageSource
import re.muwmix.yuma.audiodsp.StageSpeakers
import re.muwmix.yuma.playback.EqProfile
import re.muwmix.yuma.playback.audio.AudioFxService
import re.muwmix.yuma.playback.audio.AudioLabStore
import javax.inject.Inject

@HiltViewModel
class AudioLabViewModel @Inject constructor(
    private val store: AudioLabStore,
    private val audioFxService: AudioFxService,
) : ViewModel() {

    val state: StateFlow<AudioLabState> = store.state
    val bypassed: StateFlow<Boolean> = store.bypassed

    val stageLevels: FloatArray
        get() = audioFxService.stageLevels

    val loudnessReductionDb: Float
        get() = audioFxService.loudnessReductionDb

    val limiterReductionDb: Float
        get() = audioFxService.limiterReductionDb

    fun setEqEnabled(enabled: Boolean) {
        store.setEqEnabled(enabled)
    }

    fun applyEqPreset(preset: AudioLabEqPreset) {
        store.applyEqPreset(preset)
    }

    fun setEqMode(mode: EqMode) {
        store.setEqMode(mode)
    }

    fun setEqFilterMode(filterMode: EqFilterMode) {
        store.setEqFilterMode(filterMode)
    }

    fun isAnyDspActive(state: AudioLabState, bypassed: Boolean): Boolean =
        store.isAnyDspActive(state, bypassed)

    fun setGraphicBandCount(bandCount: Int) {
        store.setGraphicBandCount(bandCount)
    }

    fun setEqOutputGain(gainDb: Float) {
        store.setEqOutputGain(gainDb)
    }

    fun setEqAutoPreamp(enabled: Boolean) {
        store.setEqAutoPreamp(enabled)
    }

    fun setEqPreamp(preampDb: Float) {
        store.setEqPreamp(preampDb)
    }

    fun setEqBandGain(bandIndex: Int, gainDb: Float) {
        store.setEqBandGain(bandIndex, gainDb)
    }

    fun setParametricBands(bands: List<ParametricEQBand>) {
        store.setParametricBands(bands)
    }

    fun addParametricBand(band: ParametricEQBand): Boolean {
        return store.addParametricBand(band)
    }

    fun updateParametricBand(index: Int, band: ParametricEQBand): Boolean {
        return store.updateParametricBand(index, band)
    }

    fun removeParametricBand(index: Int): Boolean {
        return store.removeParametricBand(index)
    }

    fun resetEq() {
        store.resetEq()
    }

    fun saveCustomEqPreset(name: String): AudioLabEqPreset? {
        return store.saveCustomEqPreset(name)
    }

    fun deleteCustomEqPreset(id: String) {
        store.deleteCustomEqPreset(id)
    }

    fun applyCustomEqPreset(preset: AudioLabEqPreset) {
        store.applyCustomEqPreset(preset)
    }

    fun importEqPresets(profiles: List<EqProfile>): Int {
        return store.importEqPresets(profiles)
    }

    fun importAutoEqText(rawText: String, name: String): AudioLabEqPreset? {
        return store.importAutoEqText(rawText, name)
    }

    fun updateReverb(transform: (ReverbParams) -> ReverbParams) {
        store.updateReverb(transform)
    }

    fun updateLoudness(transform: (LoudnessParams) -> LoudnessParams) {
        store.updateLoudness(transform)
    }

    fun updateTone(tone: ToneParams) {
        store.updateTone(tone)
    }

    fun updateLimiter(limiter: LimiterParams) {
        store.updateLimiter(limiter)
    }

    fun setBalance(balance: Float) {
        store.setBalance(balance)
    }

    fun updateStereoWidth(stereoWidth: StereoWidthParams) {
        store.updateStereoWidth(stereoWidth)
    }

    fun updateSpatial(transform: (SpatialParams) -> SpatialParams) {
        store.updateSpatial(transform)
    }

    fun updateEightD(transform: (EightDParams) -> EightDParams) {
        store.updateEightD(transform)
    }

    fun updateStage(transform: (StageSettings) -> StageSettings) {
        store.updateStage(transform)
    }

    fun updateStageObject(id: Int, transform: (StageObject) -> StageObject) {
        store.updateStageObject(id, transform)
    }

    fun updateStageListener(transform: (StageListener) -> StageListener) {
        store.updateStageListener(transform)
    }

    fun addStageObject(source: StageSource): Boolean {
        return store.addStageObject(source)
    }

    fun removeStageObject(id: Int): Boolean {
        return store.removeStageObject(id)
    }

    fun applyStagePreset(preset: StagePreset) {
        store.applyStagePreset(preset)
    }

    fun setStageSpeakers(speakers: StageSpeakers) {
        store.setStageSpeakers(speakers)
    }

    fun resetAllFx() {
        store.resetAllFx()
    }

    fun toggleBypass() = store.toggleBypass()

    fun setBypassed(bypassed: Boolean) = store.setBypassed(bypassed)

    fun applySoundProfile(profileId: String) = store.applySoundProfile(profileId)
}
