package moe.rukamori.archivetune.ui.screens.settings.integrations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuma.domain.repository.SecureStorageRepository
import com.yuma.domain.repository.TidalAuthTokens
import com.yuma.network.tidal.TidalApi
import com.yuma.network.tidal.TidalProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.kmp.KmpModule
import moe.rukamori.archivetune.utils.showToast

class TidalSettingsViewModel : ViewModel() {

    private val kmp = KmpModule.getInstance(moe.rukamori.archivetune.App.instance!!)
    private val tidalApi = kmp.tidalApi
    private val secureRepo = kmp.secureRepo
    private val settingsRepo = kmp.settingsRepo

    private val _uiState = MutableStateFlow(TidalSettingsUiState())
    val uiState = _uiState.asStateFlow()

    init {
        loadState()
    }

    private fun loadState() {
        viewModelScope.launch(Dispatchers.IO) {
            val tokensResult = secureRepo.get("tidal_tokens")
            val qualityResult = settingsRepo.getInt("tidal_download_quality", com.yuma.domain.model.AudioQuality.HI_RES_LOSSLESS.ordinal)
            val folderResult = settingsRepo.getString("download_output_folder", "")
            val downgradeResult = settingsRepo.getBoolean("tidal_allow_downgrade", true)
            val concurrentResult = settingsRepo.getInt("tidal_max_concurrent", 3)

            tokensResult.onSuccess { json ->
                if (json.isNotBlank()) {
                    val tokens = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<TidalAuthTokens>(json)
                    _uiState.value = _uiState.value.copy(
                        isConnected = true,
                        tokens = tokens,
                        username = tokens.username,
                        countryCode = tokens.countryCode,
                    )
                }
            }

            qualityResult.onSuccess { ordinal ->
                _uiState.value = _uiState.value.copy(
                    selectedQuality = com.yuma.domain.model.AudioQuality.values()[ordinal.coerceIn(0, com.yuma.domain.model.AudioQuality.values().lastIndex)]
                )
            }

            folderResult.onSuccess { folder ->
                _uiState.value = _uiState.value.copy(outputFolder = folder.takeIf { it.isNotBlank() })
            }

            downgradeResult.onSuccess { allowed ->
                _uiState.value = _uiState.value.copy(allowDowngrade = allowed)
            }

            concurrentResult.onSuccess { count ->
                _uiState.value = _uiState.value.copy(maxConcurrentDownloads = count.coerceIn(1, 5))
            }
        }
    }

    fun connect() {
        _uiState.value = _uiState.value.copy(isConnecting = true)

        viewModelScope.launch {
            val result = tidalApi.startDeviceAuth(TidalProfile.LOSSLESS_PRIMARY)
            result.onSuccess { deviceAuth ->
                _uiState.value = _uiState.value.copy(
                    isConnecting = false,
                    pendingDeviceAuth = deviceAuth
                )
                startPolling(deviceAuth)
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(isConnecting = false)
                moe.rukamori.archivetune.App.instance?.showToast("Erro: ${error.message}")
            }
        }
    }

    private fun startPolling(deviceAuth: com.yuma.network.tidal.TidalApi.DeviceAuthResponse) {
        viewModelScope.launch {
            var attempts = 0
            val maxAttempts = deviceAuth.expiresIn / max(deviceAuth.interval, 2)

            while (attempts < maxAttempts) {
                kotlinx.coroutines.delay((deviceAuth.interval * 1000L).coerceAtLeast(2000L))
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
                            _uiState.value = _uiState.value.copy(
                                isConnected = true,
                                isConnecting = false,
                                pendingDeviceAuth = null,
                                tokens = tokens,
                                username = tokens.username,
                                countryCode = tokens.countryCode,
                            )
                            moe.rukamori.archivetune.App.instance?.showToast("TIDAL conectado com sucesso!")
                            return@launch
                        }
                        "pending" -> { /* continue */ }
                        "expired" -> {
                            _uiState.value = _uiState.value.copy(isConnecting = false, pendingDeviceAuth = null)
                            moe.rukamori.archivetune.App.instance?.showToast("Código expirado")
                            return@launch
                        }
                        "error" -> {
                            _uiState.value = _uiState.value.copy(isConnecting = false, pendingDeviceAuth = null)
                            moe.rukamori.archivetune.App.instance?.showToast("Erro: ${pollResponse.error}")
                            return@launch
                        }
                    }
                }.onFailure { error ->
                    _uiState.value = _uiState.value.copy(isConnecting = false, pendingDeviceAuth = null)
                    moe.rukamori.archivetune.App.instance?.showToast("Erro: ${error.message}")
                    return@launch
                }
            }
            _uiState.value = _uiState.value.copy(isConnecting = false, pendingDeviceAuth = null)
            moe.rukamori.archivetune.App.instance?.showToast("Tempo esgotado")
        }
    }

    private fun saveTokens(tokens: TidalAuthTokens) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.encodeToString(tokens)
            secureRepo.save("tidal_tokens", json)
        }
    }

    fun disconnect() {
        viewModelScope.launch(Dispatchers.IO) {
            secureRepo.delete("tidal_tokens")
            secureRepo.delete("tidal_hires_tokens")
            _uiState.value = _uiState.value.copy(
                isConnected = false,
                tokens = null,
                username = null,
                countryCode = null,
            )
        }
    }

    fun setQuality(quality: com.yuma.domain.model.AudioQuality) {
        _uiState.value = _uiState.value.copy(selectedQuality = quality)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setInt("tidal_download_quality", quality.ordinal)
        }
    }

    fun setAllowDowngrade(allowed: Boolean) {
        _uiState.value = _uiState.value.copy(allowDowngrade = allowed)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setBoolean("tidal_allow_downgrade", allowed)
        }
    }

    fun setMaxConcurrent(count: Int) {
        _uiState.value = _uiState.value.copy(maxConcurrentDownloads = count)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setInt("tidal_max_concurrent", count)
        }
    }

    fun pickFolder() {
        // TODO: Implement folder picker via ActivityResultContracts
    }

    fun cancelAuth() {
        _uiState.value = _uiState.value.copy(isConnecting = false, pendingDeviceAuth = null)
    }

    fun setQuality(quality: com.yuma.domain.model.AudioQuality) {
        _uiState.value = _uiState.value.copy(selectedQuality = quality)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setInt("tidal_download_quality", quality.ordinal)
        }
    }

    fun setAllowDowngrade(allowed: Boolean) {
        _uiState.value = _uiState.value.copy(allowDowngrade = allowed)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setBoolean("tidal_allow_downgrade", allowed)
        }
    }

    fun setMaxConcurrent(count: Int) {
        _uiState.value = _uiState.value.copy(maxConcurrentDownloads = count)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setInt("tidal_max_concurrent", count)
        }
    }

    fun pickFolder() {
        // TODO: Implement folder picker via ActivityResultContracts
    }
}

data class TidalSettingsUiState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val pendingDeviceAuth: com.yuma.network.tidal.TidalApi.DeviceAuthResponse? = null,
    val tokens: TidalAuthTokens? = null,
    val username: String? = null,
    val countryCode: String? = null,
    val selectedQuality: com.yuma.domain.model.AudioQuality = com.yuma.domain.model.AudioQuality.HI_RES_LOSSLESS,
    val allowDowngrade: Boolean = true,
    val outputFolder: String? = null,
    val maxConcurrentDownloads: Int = 3,
)