// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.playback.audio

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import re.muwmix.yuma.constants.AudioOffload
import re.muwmix.yuma.constants.AudioPassFixedVolumeKey
import re.muwmix.yuma.constants.AudioPassMode
import re.muwmix.yuma.constants.AudioPassModeKey
import re.muwmix.yuma.constants.AudioPassRestoreKey
import re.muwmix.yuma.constants.CrossfadeEnabledKey
import re.muwmix.yuma.constants.HiFiResamplerKey
import re.muwmix.yuma.constants.PreferUsbDacKey
import re.muwmix.yuma.constants.SkipSilenceKey
import re.muwmix.yuma.constants.TransitionModeKey
import re.muwmix.yuma.constants.UsbPassthroughKey
import re.muwmix.yuma.extensions.collect
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.playback.audio.pass.AudioPass
import re.muwmix.yuma.playback.audio.pass.LabSound
import re.muwmix.yuma.playback.audio.pass.PassBlocker
import re.muwmix.yuma.playback.audio.pass.PassBlockersBefore
import re.muwmix.yuma.playback.audio.pass.clearPassBlockers
import re.muwmix.yuma.playback.audio.pass.passBlockersOf
import re.muwmix.yuma.playback.audio.pass.restorePassBlockers
import re.muwmix.yuma.playback.isOffloadBlockedByTransition
import re.muwmix.yuma.playback.parseTransitionMode
import re.muwmix.yuma.utils.get

internal class MusicServiceAudioPass(
    private val scope: CoroutineScope,
    private val dataStore: DataStore<Preferences>,
    private val audioLabStore: AudioLabStore,
    private val audioOutputs: AudioOutputs,
    private val audioPass: AudioPass,
    private val playerVolume: MutableStateFlow<Float>,
    private val onUpdateAudioOffload: (Boolean) -> Unit,
    private val onReapplyEq: () -> Unit,
) {
    private val _passBlockers = MutableStateFlow<Set<PassBlocker>>(emptySet())
    val passBlockers: StateFlow<Set<PassBlocker>> = _passBlockers.asStateFlow()

    val canRestorePassBlockers: Flow<Boolean> by lazy {
        dataStore.data.map { it[AudioPassRestoreKey] != null }.distinctUntilChanged()
    }

    fun clearPassBlockers() {
        val lab = audioLabStore
        val volume = playerVolume.value
        scope.launch {
            dataStore.edit { prefs ->
                prefs[AudioPassRestoreKey] = passJson.encodeToString(PassBlockersBefore.of(prefs, lab, volume))
                prefs.clearPassBlockers()
            }
        }
        audioLabStore.clearPassBlockers()
        playerVolume.value = 1f
    }

    fun restorePassBlockers() {
        scope.launch {
            var before: PassBlockersBefore? = null
            dataStore.edit { prefs ->
                before = prefs[AudioPassRestoreKey]?.let { runCatching { passJson.decodeFromString<PassBlockersBefore>(it) }.getOrNull() }
                before?.let(prefs::restorePassBlockers)
                prefs.remove(AudioPassRestoreKey)
            }
            before?.let {
                audioLabStore.restorePassBlockers(it)
                playerVolume.value = it.playerVolume
            }
        }
    }

    fun observeAudioPassSettings() {
        val labSound = audioLabStore.state.map { LabSound.of(it) }
        combine(dataStore.data, labSound, playerVolume) { prefs, lab, volume ->
            passBlockersOf(prefs, lab, volume)
        }.distinctUntilChanged()
            .collect(scope) { blockers ->
                _passBlockers.value = blockers
                audioOutputs.floatAllowed = PassBlocker.EQUALIZER !in blockers && PassBlocker.AUDIO_FX !in blockers
            }

        combine(dataStore.data, passBlockers) { prefs, blockers ->
            PassSettings(
                enabled = prefs[UsbPassthroughKey] ?: false,
                mode = prefs[AudioPassModeKey].toEnum(AudioPassMode.Default),
                blocked = blockers.isNotEmpty(),
                fixedVolume = prefs[AudioPassFixedVolumeKey] ?: false,
            )
        }.distinctUntilChanged().collect(scope) {
            audioPass.update(it.enabled, it.mode, it.blocked, it.fixedVolume)
            refreshAudioOffload()
            onReapplyEq()
        }

        scope.launch {
            combine(
                audioLabStore.state,
                audioLabStore.bypassed,
                audioLabStore.isDspEqActive,
            ) { _, _, _ -> audioLabStore.isAnyDspActive }
                .distinctUntilChanged()
                .collect(scope) { refreshAudioOffload() }
        }

        scope.launch {
            dataStore.data.map { it[PreferUsbDacKey] ?: false }.distinctUntilChanged().collect {
                audioOutputs.preferUsb = it
            }
        }
        scope.launch {
            dataStore.data.map { it[UsbPassthroughKey] ?: false }.distinctUntilChanged().collect {
                audioOutputs.passthrough = it
            }
        }
        scope.launch {
            dataStore.data.map { it[HiFiResamplerKey] ?: false }.distinctUntilChanged().collect {
                audioOutputs.resampler = it
            }
        }
    }

    private suspend fun refreshAudioOffload() {
        val offloadEnabled = dataStore.get(AudioOffload, false)
        val skipSilenceEnabled = dataStore.get(SkipSilenceKey, false)
        val transitionMode = parseTransitionMode(dataStore.get(TransitionModeKey))
        val crossfadeEnabled = dataStore.get(CrossfadeEnabledKey, false)
        val transitionBlocked = isOffloadBlockedByTransition(transitionMode, crossfadeEnabled)
        onUpdateAudioOffload(offloadEnabled && !skipSilenceEnabled && !transitionBlocked)
    }
}

private data class PassSettings(val enabled: Boolean, val mode: AudioPassMode, val blocked: Boolean, val fixedVolume: Boolean)
private val passJson = Json { ignoreUnknownKeys = true }
