// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.viewmodels

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import re.muwmix.yuma.constants.QobuzConnectedEmailKey
import re.muwmix.yuma.flaccore.qbdlx.QobuzAccountConnector
import re.muwmix.yuma.flaccore.qbdlx.QobuzLoginResult
import re.muwmix.yuma.utils.dataStore

enum class QobuzLoginError {
    INVALID_CREDENTIALS,
    FREE_ACCOUNT,
    GENERIC_ERROR,
}

@Immutable
data class QobuzAccountUiState(
    val connectedEmail: String = "",
    val isLoading: Boolean = false,
    val error: QobuzLoginError? = null,
)

@HiltViewModel
class QobuzAccountViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connector: QobuzAccountConnector,
) : ViewModel() {
    private val _uiState = MutableStateFlow(QobuzAccountUiState())
    val uiState: StateFlow<QobuzAccountUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            context.dataStore.data
                .map { prefs -> prefs[QobuzConnectedEmailKey].orEmpty() }
                .distinctUntilChanged()
                .collect { email ->
                    _uiState.update { it.copy(connectedEmail = email) }
                }
        }
        viewModelScope.launch {
            val storedEmail = connector.connectedEmail().orEmpty()
            if (storedEmail.isNotBlank()) {
                context.dataStore.edit { prefs ->
                    if (prefs[QobuzConnectedEmailKey].isNullOrBlank()) {
                        prefs[QobuzConnectedEmailKey] = storedEmail
                    }
                }
            }
        }
    }

    fun connect(email: String, password: String) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = connector.connect(email, password)) {
                is QobuzLoginResult.Success -> {
                    val resolvedEmail = result.email?.takeIf { it.isNotBlank() } ?: email.trim()
                    context.dataStore.edit { prefs ->
                        prefs[QobuzConnectedEmailKey] = resolvedEmail
                    }
                    _uiState.update {
                        it.copy(
                            connectedEmail = resolvedEmail,
                            isLoading = false,
                            error = null,
                        )
                    }
                }
                QobuzLoginResult.InvalidCredentials -> {
                    _uiState.update { it.copy(isLoading = false, error = QobuzLoginError.INVALID_CREDENTIALS) }
                }
                QobuzLoginResult.FreeAccount -> {
                    _uiState.update { it.copy(isLoading = false, error = QobuzLoginError.FREE_ACCOUNT) }
                }
                QobuzLoginResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = QobuzLoginError.GENERIC_ERROR) }
                }
            }
        }
    }

    fun disconnect() {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            connector.disconnect()
            context.dataStore.edit { prefs ->
                prefs.remove(QobuzConnectedEmailKey)
            }
            _uiState.update {
                it.copy(
                    connectedEmail = "",
                    isLoading = false,
                    error = null,
                )
            }
        }
    }

    fun clearError() {
        if (_uiState.value.error != null) {
            _uiState.update { it.copy(error = null) }
        }
    }
}
