// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.playback.crossfade

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import re.muwmix.yuma.audiodsp.AutomixPlan
import re.muwmix.yuma.audiodsp.CrossfadeConfig
import re.muwmix.yuma.audiodsp.CrossfadeTarget

internal class CrossfadeStateHolder {
    var crossfadeEnabled = false
    var automixEnabled = false
    var automixTransitionPreset = "auto"
    var activeAutomixPlan: AutomixPlan? = null
    var crossfadeDurationMs = 0L
    var crossfadeGapless = false
    var crossfadeTriggerJob: Job? = null
    var upcomingAnalysisDebounceJob: Job? = null
    var currentTrackAnalysisJob: Job? = null
    var activeCrossfadeScheduledKey: Pair<String, CrossfadeTarget>? = null
    var crossfadeJob: Job? = null
    var crossfadeConfig: CrossfadeConfig = CrossfadeConfig()
    var secondaryPreparationFailedMediaId: String? = null
    var hasPreparedSecondaryPlayer: Boolean = false
    private val isCrossfadingFlow = MutableStateFlow(false)
    var isCrossfading = false
        set(value) {
            field = value
            isCrossfadingFlow.value = value
        }
    var crossfadeHandoffInProgress = false
    var crossfadeBaseVolume = 1f
    var crossfadeIncomingBaseVolume = 1f
    var crossfadeProgress = 0f
    var crossfadePlaybackRequested = false
}
