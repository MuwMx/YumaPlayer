package moe.rukamori.archivetune.ui.screens.tidal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuma.domain.repository.SecureStorageRepository
import com.yuma.domain.repository.TidalAuthTokens
import com.yuma.network.tidal.TidalApi
import com.yuma.network.tidal.TidalProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import kotlinx.coroutines.delay

class TidalAuthViewModel : ViewModel() {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val tidalApi = kmp.tidalApi
    private val secureRepo = kmp.secureRepo

    private val _uiState = MutableStateFlow(TidalAuthUiState())
    val uiState = _uiState.asStateFlow()

    private var pollJob: kotlinx.coroutines.Job? = null

    fun startAuth() {
        _uiState.value = _uiState.value.copy(status = TidalAuthStatus.WAITING_FOR_CODE)

        viewModelScope.launch {
            val result = tidalApi.startDeviceAuth(TidalProfile.LOSSLESS_PRIMARY)
            result.onSuccess { deviceAuth ->
                _uiState.value = _uiState.value.copy(
                    status = TidalAuthStatus.WAITING_FOR_CODE,
                    deviceAuth = deviceAuth
                )
                startPolling(deviceAuth)
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    status = TidalAuthStatus.ERROR,
                    errorMessage = error.message ?: "Falha ao iniciar autenticação"
                )
            }
        }
    }

    private fun startPolling(deviceAuth: TidalApi.DeviceAuthResponse) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            var attempts = 0
            val maxAttempts = deviceAuth.expiresIn / max(deviceAuth.interval, 2)

            while (attempts < maxAttempts) {
                delay((deviceAuth.interval * 1000L).coerceAtLeast(2000L))
                attempts++

                val result = tidalApi.pollDeviceAuth(deviceAuth.deviceCode, TidalProfile.LOSSLESS_PRIMARY)
                result.onSuccess { pollResponse ->
                    when (pollResponse.status) {
                        "authorized" -> {
                            val tokens = TidalAuthTokens(
                                accessToken = pollResponse.accessToken!!,
                                refreshToken = pollResponse.refreshToken,
                                expiresAt = pollResponse.expiresAt,
                                hiresAccessToken = null,
                                hiresRefreshToken = null,
                                hiresExpiresAt = 0,
                                userId = pollResponse.userId,
                                countryCode = pollResponse.countryCode,
                                username = pollResponse.username,
                            )
                            saveTokens(tokens)
                            _uiState.value = _uiState.value.copy(status = TidalAuthStatus.COMPLETED)
                            return@launch
                        }
                        "pending" -> { /* continue polling */ }
                        "expired" -> {
                            _uiState.value = _uiState.value.copy(
                                status = TidalAuthStatus.ERROR,
                                errorMessage = pollResponse.error ?: "Código expirado"
                            )
                            return@launch
                        }
                        "error" -> {
                            _uiState.value = _uiState.value.copy(
                                status = TidalAuthStatus.ERROR,
                                errorMessage = pollResponse.error ?: "Erro na autenticação"
                            )
                            return@launch
                        }
                    }
                }.onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        status = TidalAuthStatus.ERROR,
                        errorMessage = error.message ?: "Erro ao verificar autorização"
                    )
                    return@launch
                }
            }
            _uiState.value = _uiState.value.copy(
                status = TidalAuthStatus.ERROR,
                errorMessage = "Tempo esgotado. O código expirou."
            )
        }
    }

    private fun saveTokens(tokens: TidalAuthTokens) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.encodeToString(tokens)
            secureRepo.save("tidal_tokens", json)
        }
    }

    fun cancelAuth() {
        pollJob?.cancel()
        _uiState.value = TidalAuthUiState()
    }

    fun reset() {
        _uiState.value = TidalAuthUiState()
    }
}

data class TidalAuthUiState(
    val status: TidalAuthStatus = TidalAuthStatus.IDLE,
    val deviceAuth: TidalApi.DeviceAuthResponse? = null,
    val errorMessage: String? = null,
)

enum class TidalAuthStatus {
    IDLE, WAITING_FOR_CODE, COMPLETED, ERROR
}