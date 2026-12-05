package moe.rukamori.archivetune.ui.screens.settings.integrations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuma.domain.repository.SecureStorageRepository
import com.yuma.domain.repository.SpotifyAuthToken
import com.yuma.network.spotify.SpotifyApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.utils.showToast

class SpotifySettingsViewModel : ViewModel() {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val spotifyApi = kmp.spotifyApi
    private val secureRepo = kmp.secureRepo

    private val _uiState = MutableStateFlow(SpotifySettingsUiState())
    val uiState = _uiState.asStateFlow()

    var spDcInput = ""
        private set

    init {
        loadState()
    }

    private fun loadState() {
        viewModelScope.launch(Dispatchers.IO) {
            val tokenResult = secureRepo.get("spotify_token")
            tokenResult.onSuccess { json ->
                if (json.isNotBlank()) {
                    val token = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<SpotifyAuthToken>(json)
                    _uiState.value = _uiState.value.copy(
                        isConnected = true,
                        token = token,
                    )
                    fetchUserProfile(token)
                }
            }
        }
    }

    private fun fetchUserProfile(token: SpotifyAuthToken) {
        viewModelScope.launch {
            val result = spotifyApi.getUserProfile(token.accessToken)
            result.onSuccess { profile ->
                _uiState.value = _uiState.value.copy(
                    displayName = profile.displayName,
                    tier = if (profile.product == "premium") "Premium" else "Free"
                )
            }
        }
    }

    fun onSpDcChange(input: String) {
        spDcInput = input
    }

    fun verifyCredential() {
        _uiState.value = _uiState.value.copy(isConnecting = true, errorMessage = null)

        viewModelScope.launch {
            val credential = spDcInput.trim()
            if (credential.isBlank()) {
                _uiState.value = _uiState.value.copy(isConnecting = false, errorMessage = "Cole o cookie sp_dc")
                return@launch
            }

            val result = spotifyApi.getSpotifyTokenFromCookie(credential)
            result.onSuccess { tokenData ->
                val token = SpotifyAuthToken(
                    accessToken = tokenData.accessToken,
                    refreshToken = null,
                    expiresAt = tokenData.expiresAt,
                    spDcCookie = credential,
                    clientId = tokenData.clientId,
                )
                saveToken(token)
                _uiState.value = _uiState.value.copy(
                    isConnected = true,
                    isConnecting = false,
                    spDcInput = "",
                    errorMessage = null,
                    token = token,
                )
                fetchUserProfile(token)
                moe.rukamori.archivetune.App.instance?.showToast("Spotify conectado com sucesso!")
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isConnecting = false,
                    errorMessage = "Credencial inválida: ${error.message}"
                )
            }
        }
    }

    private fun saveToken(token: SpotifyAuthToken) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.encodeToString(token)
            secureRepo.save("spotify_token", json)
        }
    }

    fun disconnect() {
        viewModelScope.launch(Dispatchers.IO) {
            secureRepo.delete("spotify_token")
            _uiState.value = _uiState.value.copy(
                isConnected = false,
                token = null,
                displayName = null,
                tier = null,
            )
        }
    }

    fun showCredentialDialog() {
        // The credential input is already shown when not connected
    }

    fun setAuthMode(mode: AuthMode) {
        _uiState.value = _uiState.value.copy(authMode = mode)
    }
}

data class SpotifySettingsUiState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val token: SpotifyAuthToken? = null,
    val displayName: String? = null,
    val tier: String? = null,
    val spDcInput: String = "",
    val errorMessage: String? = null,
    val authMode: AuthMode = AuthMode.SP_DC_COOKIE,
)

enum class AuthMode {
    SP_DC_COOKIE, BEARER_TOKEN
}