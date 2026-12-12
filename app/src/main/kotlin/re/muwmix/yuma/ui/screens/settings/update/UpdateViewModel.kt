/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.settings.update

import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import re.muwmix.yuma.App
import re.muwmix.yuma.constants.DismissedUpdateVersionKey
import re.muwmix.yuma.constants.UpdateChannel
import re.muwmix.yuma.domain.repository.UpdateRepository
import re.muwmix.yuma.models.AppUpdateInfo
import re.muwmix.yuma.ui.state.UpdateState
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updateRepository: UpdateRepository
) : ViewModel() {

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.NoUpdate)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private suspend fun mapToUpdateState(info: AppUpdateInfo?): UpdateState {
        if (info == null) return UpdateState.NoUpdate
        val dismissedVersion = App.instance.dataStore.getAsync(DismissedUpdateVersionKey)
        val isDismissed = info.versionName == dismissedVersion
        return if (info.isCritical) {
            UpdateState.CriticalUpdate(
                versionName = info.versionName,
                updateUrl = info.updateUrl,
                changelog = info.changelog,
                imageUrl = info.imageUrl,
                isOverlayDismissed = isDismissed,
            )
        } else {
            UpdateState.SoftUpdate(
                versionName = info.versionName,
                updateUrl = info.updateUrl,
                changelog = info.changelog,
                imageUrl = info.imageUrl,
                isOverlayDismissed = isDismissed,
            )
        }
    }

    fun checkUpdates(channel: UpdateChannel) {
        updateRepository.checkForUpdates(channel)
            .onEach { info ->
                _updateState.value = mapToUpdateState(info)
            }
            .launchIn(viewModelScope)
    }

    fun forceCheck(channel: UpdateChannel) {
        updateRepository.forceCheckForUpdates(channel)
            .onEach { info ->
                _updateState.value = mapToUpdateState(info)
            }
            .launchIn(viewModelScope)
    }

    fun dismissUpdate() {
        val currentState = _updateState.value
        val dismissedVersion = when (currentState) {
            is UpdateState.SoftUpdate -> currentState.versionName
            is UpdateState.CriticalUpdate -> currentState.versionName
            else -> null
        }
        if (dismissedVersion != null) {
            viewModelScope.launch {
                App.instance.dataStore.edit { prefs ->
                    prefs[DismissedUpdateVersionKey] = dismissedVersion
                }
            }
        }
        _updateState.value = when (currentState) {
            is UpdateState.SoftUpdate -> currentState.copy(isOverlayDismissed = true)
            is UpdateState.CriticalUpdate -> currentState.copy(isOverlayDismissed = true)
            else -> currentState
        }
    }
}