// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.auth

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.DisplayMetrics
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.canvas.SpotifyCanvasProvider
import moe.rukamori.archivetune.constants.SpotifyAccessTokenExpiresAtKey
import moe.rukamori.archivetune.constants.SpotifyAccessTokenKey
import moe.rukamori.archivetune.constants.SpotifyAccountAvatarUrlKey
import moe.rukamori.archivetune.constants.SpotifyAccountNameKey
import moe.rukamori.archivetune.constants.SpotifyConnectedKey
import moe.rukamori.archivetune.constants.SpotifyLibraryPlaylistsCacheKey
import moe.rukamori.archivetune.constants.SpotifyLikedSongsCacheKey
import moe.rukamori.archivetune.constants.SpotifySpDcKey
import moe.rukamori.archivetune.constants.SpotifySpKeyKey
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.ui.screens.settings.SPOTIFY_GOOGLE_REDIRECT
import moe.rukamori.archivetune.utils.clearWebAuthSession
import moe.rukamori.archivetune.utils.dataStore
import timber.log.Timber

internal class SpotifyAuthManager private constructor(
    private val context: Context,
) {
    sealed interface RestoreOutcome {
        data object Authenticated : RestoreOutcome
        data object LegacySessionCleared : RestoreOutcome
        data object NotConnected : RestoreOutcome
    }

    private val authLock = Mutex()
    private val vault = SpotifySessionVault(context)
    private val platformInfo = buildPlatformInfo(context)
    private val deviceId = vault.deviceId()

    private val authLogger: (String, String, String) -> Unit = { level, stage, message ->
        val formatted = "stage=$stage $message"
        when (level) {
            "E" -> Timber.tag(TAG).e(formatted)
            "W" -> Timber.tag(TAG).w(formatted)
            "I" -> Timber.tag(TAG).i(formatted)
            else -> Timber.tag(TAG).d(formatted)
        }
    }

    private val clientTokenClient = SpotifyClientTokenClient(authLogger = authLogger)
    private val login5Client = SpotifyLogin5Client(authLogger = authLogger)

    @Volatile
    private var clientGrant: SpotifyClientTokenGrant? = null

    @Volatile
    private var loginGrant: SpotifyLoginGrant? = null

    init {
        configureClients()
    }

    private fun configureClients() {
        SpotifyGraphqlClient.androidUserAgent = platformInfo.userAgent
        SpotifyGraphqlClient.clientTokenProvider = { ensureClientTokenLockedOrCached() }
        Spotify.feedLogger = { level, message ->
            val (tag, msg) =
                if (message.startsWith("[SpotifySync] ")) {
                    "SpotifySync" to message.removePrefix("[SpotifySync] ")
                } else {
                    "SpotifyFeed" to message
                }
            when (level) {
                "E" -> Timber.tag(tag).e(msg)
                "W" -> Timber.tag(tag).w(msg)
                "I" -> Timber.tag(tag).i(msg)
                else -> Timber.tag(tag).d(msg)
            }
        }
        SpotifyCanvasProvider.configureAndroidClient(
            clientTokenProvider = { ensureClientTokenLockedOrCached() },
            userAgent = platformInfo.userAgent,
        )
    }

    suspend fun restoreSession(): RestoreOutcome =
        withContext(Dispatchers.IO) {
            authLock.withLock {
                configureClients()
                val prefs = context.dataStore.data.first()
                val hasLegacyCookie =
                    !prefs[SpotifySpDcKey].isNullOrBlank() || !prefs[SpotifySpKeyKey].isNullOrBlank()

                val stored = vault.loadCredential()
                if (stored == null) {
                    if (hasLegacyCookie) {
                        clearLegacySessionLocked()
                        return@withLock RestoreOutcome.LegacySessionCleared
                    }
                    if (prefs[SpotifyConnectedKey] == true) {
                        context.dataStore.edit { it[SpotifyConnectedKey] = false }
                    }
                    return@withLock RestoreOutcome.NotConnected
                }

                if (hasLegacyCookie) {
                    context.dataStore.edit { editPrefs ->
                        editPrefs.remove(SpotifySpDcKey)
                        editPrefs.remove(SpotifySpKeyKey)
                    }
                }

                restoreCachedGrantsLocked()
                val currentClient = clientGrant
                val currentLogin = loginGrant
                if (currentClient?.isValid() == true && currentLogin?.isValid() == true) {
                    applyTokens(currentLogin.accessToken, currentClient.token, stored.username)
                    context.dataStore.edit { it[SpotifyConnectedKey] = true }
                    Timber.tag(TAG).d("stage=refresh outcome=cache_hit")
                    return@withLock RestoreOutcome.Authenticated
                }

                try {
                    val refreshed = renewWithStoredLocked(stored)
                    applyTokens(refreshed.first.accessToken, refreshed.second.token, refreshed.first.credential?.username ?: stored.username)
                    context.dataStore.edit { it[SpotifyConnectedKey] = true }
                    RestoreOutcome.Authenticated
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Login5Exception) {
                    Timber.tag(TAG).w("stage=refresh outcome=login5_error status=%d errorCode=%s", e.statusCode, e.errorCode ?: -1)
                    if (e.statusCode == 401) {
                        clearAllSessionStateLocked()
                        return@withLock RestoreOutcome.LegacySessionCleared
                    }
                    RestoreOutcome.NotConnected
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "stage=refresh outcome=failed")
                    RestoreOutcome.NotConnected
                }
            }
        }

    suspend fun ensureAuthenticated(): Boolean =
        withContext(Dispatchers.IO) {
            authLock.withLock {
                configureClients()
                val prefs = context.dataStore.data.first()
                val stored = vault.loadCredential()
                if (stored == null) {
                    if (!prefs[SpotifySpDcKey].isNullOrBlank() || !prefs[SpotifySpKeyKey].isNullOrBlank()) {
                        clearLegacySessionLocked()
                    }
                    return@withLock false
                }

                restoreCachedGrantsLocked()
                val currentClient = clientGrant
                val currentLogin = loginGrant
                if (currentClient?.isValid() == true && currentLogin?.isValid() == true) {
                    applyTokens(currentLogin.accessToken, currentClient.token, stored.username)
                    return@withLock true
                }

                try {
                    val refreshed = renewWithStoredLocked(stored)
                    applyTokens(refreshed.first.accessToken, refreshed.second.token, refreshed.first.credential?.username ?: stored.username)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Login5Exception) {
                    Timber.tag(TAG).w("stage=refresh outcome=login5_error status=%d errorCode=%s", e.statusCode, e.errorCode ?: -1)
                    if (e.statusCode == 401) {
                        clearAllSessionStateLocked()
                    }
                    false
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "stage=refresh outcome=failed")
                    false
                }
            }
        }

    suspend fun refreshAccessToken(): Result<Unit> =
        withContext(Dispatchers.IO) {
            authLock.withLock {
                configureClients()
                val stored =
                    vault.loadCredential()
                        ?: run {
                            val prefs = context.dataStore.data.first()
                            if (!prefs[SpotifySpDcKey].isNullOrBlank() || !prefs[SpotifySpKeyKey].isNullOrBlank()) {
                                clearLegacySessionLocked()
                            }
                            return@withLock Result.failure(
                                Spotify.SpotifyException(401, "Spotify sign-in required"),
                            )
                        }

                try {
                    // Force fresh token on explicit 401 refresh.
                    loginGrant = null
                    val refreshed = renewWithStoredLocked(stored)
                    applyTokens(refreshed.first.accessToken, refreshed.second.token, refreshed.first.credential?.username ?: stored.username)
                    Result.success(Unit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Login5Exception) {
                    Timber.tag(TAG).w("stage=refresh outcome=login5_error status=%d errorCode=%s", e.statusCode, e.errorCode ?: -1)
                    if (e.statusCode == 401) {
                        clearAllSessionStateLocked()
                    }
                    Result.failure(Spotify.SpotifyException(e.statusCode, e.message, e.retryAfterSec))
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "stage=refresh outcome=failed")
                    Result.failure(e)
                }
            }
        }

    suspend fun loginWithEmailCode(
        email: String,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ) = withContext(Dispatchers.IO) {
        authLock.withLock {
            configureClients()
            val cToken = ensureClientTokenLocked()
            val grant =
                login5Client.loginWithEmailCode(
                    clientToken = cToken.token,
                    deviceId = deviceId,
                    userAgent = platformInfo.userAgent,
                    email = email,
                    onCodeChallenge = onCodeChallenge,
                )
            saveInteractiveGrantLocked(grant, cToken)
        }
    }

    suspend fun loginWithPassword(
        usernameOrEmail: String,
        password: String,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ) = withContext(Dispatchers.IO) {
        authLock.withLock {
            configureClients()
            val cToken = ensureClientTokenLocked()
            val grant =
                login5Client.loginWithPassword(
                    clientToken = cToken.token,
                    deviceId = deviceId,
                    userAgent = platformInfo.userAgent,
                    usernameOrEmail = usernameOrEmail,
                    password = password,
                    onCodeChallenge = onCodeChallenge,
                )
            saveInteractiveGrantLocked(grant, cToken)
        }
    }

    suspend fun loginWithGoogle(
        authCode: String?,
        idToken: String?,
        redirectUri: String = SPOTIFY_GOOGLE_REDIRECT,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ) = withContext(Dispatchers.IO) {
        authLock.withLock {
            configureClients()
            val cToken = ensureClientTokenLocked()
            val grant =
                login5Client.loginWithGoogle(
                    clientToken = cToken.token,
                    deviceId = deviceId,
                    userAgent = platformInfo.userAgent,
                    authCode = authCode,
                    idToken = idToken,
                    redirectUri = redirectUri,
                    onCodeChallenge = onCodeChallenge,
                )
            saveInteractiveGrantLocked(grant, cToken)
        }
    }

    suspend fun logout() =
        withContext(Dispatchers.IO) {
            authLock.withLock {
                clearAllSessionStateLocked()
                runCatching { clearWebAuthSession(context) }
                Timber.tag(TAG).i("stage=logout outcome=cleared")
            }
        }

    private suspend fun ensureClientTokenLockedOrCached(): String? =
        clientGrant?.takeIf { it.isValid() }?.token
            ?: authLock.withLock {
                runCatching { ensureClientTokenLocked().token }.getOrNull()
            }

    private suspend fun ensureClientTokenLocked(): SpotifyClientTokenGrant {
        val current = clientGrant
        if (current != null && current.isValid()) return current
        val acquired = clientTokenClient.acquire(deviceId = deviceId, platformInfo = platformInfo)
        clientGrant = acquired
        return acquired
    }

    private suspend fun renewWithStoredLocked(
        stored: SpotifyStoredCredential,
    ): Pair<SpotifyLoginGrant, SpotifyClientTokenGrant> {
        Timber.tag(TAG).d("stage=refresh action=renew_with_stored")
        val cToken = ensureClientTokenLocked()
        val grant =
            login5Client.restoreWithCredential(
                clientToken = cToken.token,
                deviceId = deviceId,
                userAgent = platformInfo.userAgent,
                saved = stored,
            )
        val rotatedCredential = grant.credential
        val activeCred = rotatedCredential ?: stored
        if (rotatedCredential != null) {
            vault.saveCredential(rotatedCredential)
        }
        loginGrant = grant
        vault.saveTokens(
            accessToken = grant.accessToken,
            accessUntilMs = grant.expiresAtMs,
            clientToken = cToken.token,
            clientUntilMs = cToken.validUntilMs,
            domains = cToken.domains,
        )
        Timber.tag(TAG).i("stage=refresh outcome=success rotatedCred=%s", activeCred !== stored)
        return grant to cToken
    }

    private suspend fun saveInteractiveGrantLocked(
        grant: SpotifyLoginGrant,
        cToken: SpotifyClientTokenGrant,
    ) {
        val cred = grant.credential
        if (cred != null) {
            vault.saveCredential(cred)
        }
        loginGrant = grant
        vault.saveTokens(
            accessToken = grant.accessToken,
            accessUntilMs = grant.expiresAtMs,
            clientToken = cToken.token,
            clientUntilMs = cToken.validUntilMs,
            domains = cToken.domains,
        )
        applyTokens(grant.accessToken, cToken.token, cred?.username ?: vault.loadCredential()?.username)
        context.dataStore.edit { prefs ->
            prefs.remove(SpotifySpDcKey)
            prefs.remove(SpotifySpKeyKey)
            prefs.remove(SpotifyAccessTokenKey)
            prefs.remove(SpotifyAccessTokenExpiresAtKey)
            prefs.remove(SpotifyLibraryPlaylistsCacheKey)
            prefs.remove(SpotifyLikedSongsCacheKey)
            prefs[SpotifyConnectedKey] = true
        }
    }

    private fun restoreCachedGrantsLocked() {
        if (clientGrant?.isValid() == true && loginGrant?.isValid() == true) return
        val cached = vault.loadTokens() ?: return
        loginGrant = SpotifyLoginGrant(cached.accessToken, cached.accessUntilMs, null)
        clientGrant = SpotifyClientTokenGrant(cached.clientToken, cached.clientUntilMs, cached.domains)
    }

    private fun applyTokens(
        accessToken: String,
        clientToken: String,
        username: String?,
    ) {
        Spotify.accessToken = accessToken
        Spotify.clientToken = clientToken
        if (!username.isNullOrBlank()) {
            Spotify.username = username
        }
    }

    private suspend fun clearLegacySessionLocked() {
        clearAllSessionStateLocked()
        Timber.tag(TAG).i("stage=refresh action=legacy_sp_dc_cleared reason=relogin_required")
    }

    private suspend fun clearAllSessionStateLocked() {
        vault.clear()
        clientGrant = null
        loginGrant = null
        Spotify.accessToken = null
        Spotify.clientToken = null
        Spotify.username = null
        context.dataStore.edit { prefs ->
            prefs.remove(SpotifySpDcKey)
            prefs.remove(SpotifySpKeyKey)
            prefs.remove(SpotifyAccessTokenKey)
            prefs.remove(SpotifyAccessTokenExpiresAtKey)
            prefs.remove(SpotifyAccountNameKey)
            prefs.remove(SpotifyAccountAvatarUrlKey)
            prefs.remove(SpotifyLibraryPlaylistsCacheKey)
            prefs.remove(SpotifyLikedSongsCacheKey)
            prefs[SpotifyConnectedKey] = false
        }
    }

    companion object {
        private const val TAG = "SpotifyAuth"

        @Volatile
        private var instance: SpotifyAuthManager? = null

        fun get(context: Context): SpotifyAuthManager =
            instance
                ?: synchronized(this) {
                    instance ?: SpotifyAuthManager(context.applicationContext).also { instance = it }
                }

        private fun buildPlatformInfo(context: Context): SpotifyAndroidIdentity.DevicePlatformInfo {
            val resources = context.resources
            val display = resources.displayMetrics
            val audio = context.getSystemService(AudioManager::class.java)
            val installer =
                runCatching {
                    if (Build.VERSION.SDK_INT >= 30) {
                        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getInstallerPackageName(context.packageName)
                    }
                }.getOrNull()
            return SpotifyAndroidIdentity.DevicePlatformInfo(
                widthPixels = display.widthPixels,
                heightPixels = display.heightPixels,
                smallestScreenWidthDp = resources.configuration.smallestScreenWidthDp,
                densityDpi = display.densityDpi,
                densityDeviceStable = DisplayMetrics.DENSITY_DEVICE_STABLE,
                osVersionRelease = Build.VERSION.RELEASE.orEmpty(),
                sdkInt = Build.VERSION.SDK_INT,
                device = Build.DEVICE.orEmpty(),
                model = Build.MODEL.orEmpty(),
                brand = Build.BRAND.orEmpty(),
                manufacturer = Build.MANUFACTURER.orEmpty(),
                maxMusicVolume = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15,
                installerPackage = installer,
            )
        }
    }
}
