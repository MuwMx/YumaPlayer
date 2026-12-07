/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.spotify.library

import android.content.Context
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.SpotifyAccountAvatarUrlKey
import moe.rukamori.archivetune.constants.SpotifyAccountNameKey
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyAccountSession
import moe.rukamori.archivetune.spotify.SpotifyProfileCache
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.utils.dataStore
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifySessionRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val profileCache: SpotifyProfileCache,
    ) {
        private val authManager = SpotifyAuthManager.get(context)

        suspend fun restoreSession(): SpotifyAccountSession =
            withContext(Dispatchers.IO) {
                when (authManager.restoreSession()) {
                    SpotifyAuthManager.RestoreOutcome.Authenticated -> {
                        refreshProfile()
                        val updated = context.dataStore.data.first()
                        SpotifyAccountSession(
                            isAuthenticated = true,
                            accountName = updated[SpotifyAccountNameKey].orEmpty(),
                            accountAvatarUrl = updated[SpotifyAccountAvatarUrlKey],
                        )
                    }
                    SpotifyAuthManager.RestoreOutcome.LegacySessionCleared -> {
                        profileCache.clearCache()
                        SpotifyAccountSession(isAuthenticated = false, requiresRelogin = true)
                    }
                    SpotifyAuthManager.RestoreOutcome.NotConnected -> {
                        SpotifyAccountSession(isAuthenticated = false)
                    }
                }
            }

        suspend fun loginWithEmailCode(
            email: String,
            onCodeChallenge: suspend (codeLength: Int) -> String,
        ): SpotifyAccountSession =
            withContext(Dispatchers.IO) {
                profileCache.clearCache()
                authManager.loginWithEmailCode(email = email, onCodeChallenge = onCodeChallenge)
                refreshProfile()
                val prefs = context.dataStore.data.first()
                SpotifyAccountSession(
                    isAuthenticated = true,
                    accountName = prefs[SpotifyAccountNameKey].orEmpty(),
                    accountAvatarUrl = prefs[SpotifyAccountAvatarUrlKey],
                )
            }

        suspend fun loginWithPassword(
            usernameOrEmail: String,
            password: String,
            onCodeChallenge: suspend (codeLength: Int) -> String,
        ): SpotifyAccountSession =
            withContext(Dispatchers.IO) {
                profileCache.clearCache()
                authManager.loginWithPassword(
                    usernameOrEmail = usernameOrEmail,
                    password = password,
                    onCodeChallenge = onCodeChallenge,
                )
                refreshProfile()
                val prefs = context.dataStore.data.first()
                SpotifyAccountSession(
                    isAuthenticated = true,
                    accountName = prefs[SpotifyAccountNameKey].orEmpty(),
                    accountAvatarUrl = prefs[SpotifyAccountAvatarUrlKey],
                )
            }

        suspend fun loginWithGoogle(
            authCode: String?,
            idToken: String?,
            onCodeChallenge: suspend (codeLength: Int) -> String,
        ): SpotifyAccountSession =
            withContext(Dispatchers.IO) {
                profileCache.clearCache()
                authManager.loginWithGoogle(
                    authCode = authCode,
                    idToken = idToken,
                    onCodeChallenge = onCodeChallenge,
                )
                refreshProfile()
                val prefs = context.dataStore.data.first()
                SpotifyAccountSession(
                    isAuthenticated = true,
                    accountName = prefs[SpotifyAccountNameKey].orEmpty(),
                    accountAvatarUrl = prefs[SpotifyAccountAvatarUrlKey],
                )
            }

        suspend fun logout() {
            withContext(Dispatchers.IO) {
                profileCache.clearCache()
                authManager.logout()
            }
        }

        internal suspend fun ensureAuthenticated() {
            if (!authManager.ensureAuthenticated()) {
                throw IllegalStateException(context.getString(R.string.spotify_not_connected))
            }
        }

        internal suspend fun refreshProfile() {
            Spotify
                .me()
                .onSuccess { user ->
                    context.dataStore.edit { prefs ->
                        prefs[SpotifyAccountNameKey] = user.displayName.orEmpty()
                        val bestAvatarUrl =
                            user.images
                                .maxByOrNull { (it.width ?: 0) * (it.height ?: 0) }
                                ?.url
                                ?: user.images.firstOrNull()?.url
                        bestAvatarUrl
                            ?.let { prefs[SpotifyAccountAvatarUrlKey] = it }
                            ?: prefs.remove(SpotifyAccountAvatarUrlKey)
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

        internal suspend fun <T> spotifyCallWithTokenRetry(block: suspend () -> T): T =
            runCatching { block() }
                .getOrElse { error ->
                    if ((error as? Spotify.SpotifyException)?.statusCode != 401) throw error
                    authManager.refreshAccessToken().getOrThrow()
                    block()
                }
    }
