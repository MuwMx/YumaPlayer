/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.utils.reportException
import javax.inject.Inject

@HiltViewModel
class SpotifyAccountViewModel
    @Inject
    constructor(
        private val repository: SpotifyLibraryRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(SpotifyAccountUiState(isLoading = true))
        val uiState: StateFlow<SpotifyAccountUiState> = _uiState.asStateFlow()

        private var loginJob: Job? = null
        private var pendingOtpDeferred: CompletableDeferred<String>? = null

        init {
            restoreSession()
        }

        fun restoreSession() {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { repository.restoreSession() }
                    .onSuccess { session ->
                        _uiState.update {
                            it.copy(
                                isAuthenticated = session.isAuthenticated,
                                accountName = session.accountName,
                                accountAvatarUrl = session.accountAvatarUrl,
                                requiresRelogin = session.requiresRelogin,
                                isLoading = false,
                            )
                        }
                        if (session.isAuthenticated) reloadPlaylists()
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        reportException(error)
                        _uiState.update {
                            it.copy(
                                isAuthenticated = false,
                                isLoading = false,
                                errorMessage = error.message,
                            )
                        }
                    }
            }
        }

        fun loginWithEmail(email: String) {
            val trimmed = email.trim()
            if (trimmed.isBlank()) return
            startLoginFlow {
                repository.loginWithEmailCode(trimmed) { codeLength ->
                    awaitOtpCode(codeLength)
                }
            }
        }

        fun loginWithPassword(
            usernameOrEmail: String,
            password: String,
        ) {
            val trimmed = usernameOrEmail.trim()
            if (trimmed.isBlank() || password.isEmpty()) return
            startLoginFlow {
                repository.loginWithPassword(trimmed, password) { codeLength ->
                    awaitOtpCode(codeLength)
                }
            }
        }

        fun loginWithGoogle(
            authCode: String?,
            idToken: String?,
        ) {
            if (authCode.isNullOrBlank() && idToken.isNullOrBlank()) return
            startLoginFlow {
                repository.loginWithGoogle(authCode, idToken) { codeLength ->
                    awaitOtpCode(codeLength)
                }
            }
        }

        fun submitOtpCode(code: String) {
            pendingOtpDeferred?.complete(code.trim())
            pendingOtpDeferred = null
        }

        fun cancelLogin() {
            pendingOtpDeferred?.cancel()
            pendingOtpDeferred = null
            loginJob?.cancel()
            loginJob = null
            _uiState.update {
                it.copy(
                    isLoggingIn = false,
                    loginStep = SpotifyLoginStep.Credentials,
                )
            }
        }

        private fun startLoginFlow(block: suspend () -> SpotifyAccountSession) {
            pendingOtpDeferred?.cancel()
            pendingOtpDeferred = null
            loginJob?.cancel()
            loginJob =
                viewModelScope.launch(Dispatchers.IO) {
                    _uiState.update {
                        it.copy(
                            isLoggingIn = true,
                            loginStep = SpotifyLoginStep.Credentials,
                            errorMessage = null,
                        )
                    }
                    runCatching { block() }
                        .onSuccess { session ->
                            _uiState.update {
                                it.copy(
                                    isAuthenticated = true,
                                    accountName = session.accountName,
                                    accountAvatarUrl = session.accountAvatarUrl,
                                    requiresRelogin = false,
                                    isLoggingIn = false,
                                    loginStep = SpotifyLoginStep.Credentials,
                                    errorMessage = null,
                                )
                            }
                            reloadPlaylists()
                        }.onFailure { error ->
                            if (error is CancellationException) return@onFailure
                            reportException(error)
                            _uiState.update {
                                it.copy(
                                    isLoggingIn = false,
                                    loginStep = SpotifyLoginStep.Credentials,
                                    errorMessage = error.message,
                                )
                            }
                        }
                }
        }

        private suspend fun awaitOtpCode(codeLength: Int): String {
            val deferred = CompletableDeferred<String>()
            pendingOtpDeferred?.cancel()
            pendingOtpDeferred = deferred
            _uiState.update {
                it.copy(
                    isLoggingIn = true,
                    loginStep = SpotifyLoginStep.OtpChallenge(codeLength = codeLength),
                    errorMessage = null,
                )
            }
            return try {
                deferred.await()
            } finally {
                if (pendingOtpDeferred === deferred) {
                    pendingOtpDeferred = null
                }
            }
        }

        fun reloadPlaylists() {
            if (_uiState.value.isLoading) return
            viewModelScope.launch(Dispatchers.IO) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                val playlists = repository.refreshPlaylists()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        playlistCount = playlists.size,
                        errorMessage = repository.errorMessage.value,
                    )
                }
            }
        }

        fun logout() {
            if (_uiState.value.isLoading) return
            cancelLogin()
            viewModelScope.launch(Dispatchers.IO) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                runCatching { repository.logout() }
                    .onSuccess {
                        _uiState.value = SpotifyAccountUiState()
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        reportException(error)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = error.message,
                            )
                        }
                    }
            }
        }

        fun dismissError() {
            _uiState.update { it.copy(errorMessage = null) }
        }
    }

@Immutable
sealed interface SpotifyLoginStep {
    data object Credentials : SpotifyLoginStep

    @Immutable
    data class OtpChallenge(
        val codeLength: Int = 6,
    ) : SpotifyLoginStep
}

@Immutable
data class SpotifyAccountUiState(
    val isAuthenticated: Boolean = false,
    val accountName: String = "",
    val accountAvatarUrl: String? = null,
    val playlistCount: Int = 0,
    val isLoading: Boolean = false,
    val isLoggingIn: Boolean = false,
    val loginStep: SpotifyLoginStep = SpotifyLoginStep.Credentials,
    val requiresRelogin: Boolean = false,
    val errorMessage: String? = null,
)
