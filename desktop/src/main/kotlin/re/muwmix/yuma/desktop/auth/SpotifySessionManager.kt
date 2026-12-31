/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.desktop.data.SpotifySessionData
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyGraphqlClient
import re.muwmix.yuma.spotify.auth.SpotifyAndroidIdentity
import re.muwmix.yuma.spotify.auth.SpotifyClientTokenClient
import re.muwmix.yuma.spotify.auth.SpotifyClientTokenGrant
import re.muwmix.yuma.spotify.auth.SpotifyLogin5Client
import re.muwmix.yuma.spotify.auth.SpotifyLoginGrant
import re.muwmix.yuma.spotify.auth.SpotifyStoredCredential
import java.util.Base64

/**
 * Desktop equivalent of Android's SpotifyAuthManager + SpotifySessionVault.
 *
 * Desktop has no Android Keystore, so the Login5 stored credential is kept in
 * `~/.config/yuma-desktop/spotify.json` (base64). The pure-JVM Login5/client-token
 * clients are reused untouched, using the Android platform identity expected by
 * Spotify's client-token endpoint.
 */
class SpotifySessionManager(
    private val sessionProvider: () -> SpotifySessionData,
    private val sessionSaver: (SpotifySessionData) -> Unit,
    private val deviceIdProvider: () -> String,
    private val logger: (String) -> Unit = {},
) {
    private val authLock = Mutex()
    private val platformInfo = SpotifyAndroidIdentity.DevicePlatformInfo()

    private val clientTokenClient = SpotifyClientTokenClient(
        authLogger = { level, stage, message -> logger("[$level] $stage $message") },
    )
    private val login5Client = SpotifyLogin5Client(
        authLogger = { level, stage, message -> logger("[$level] $stage $message") },
    )

    @Volatile private var clientGrant: SpotifyClientTokenGrant? = null
    @Volatile private var loginGrant: SpotifyLoginGrant? = null

    init {
        configureClients()
    }

    private fun configureClients() {
        SpotifyGraphqlClient.androidUserAgent = platformInfo.userAgent
        SpotifyGraphqlClient.clientTokenProvider = { ensureClientTokenOrCached() }
        Spotify.logger = { level, message -> logger("[$level] $message") }
        Spotify.onHashExpired = { op -> logger("Spotify GQL hash expired for $op") }
    }

    private fun save(session: SpotifySessionData) {
        runCatching { sessionSaver(session) }
    }

    private suspend fun ensureClientTokenLocked(): SpotifyClientTokenGrant {
        val current = clientGrant
        if (current != null && current.isValid()) return current
        val stored = sessionProvider()
        if (!stored.clientToken.isNullOrBlank() && stored.clientTokenValidUntilMs > System.currentTimeMillis() + 30_000) {
            val grant = SpotifyClientTokenGrant(
                token = stored.clientToken!!,
                validUntilMs = stored.clientTokenValidUntilMs,
                domains = stored.clientDomains.toSet(),
            )
            clientGrant = grant
            return grant
        }
        val acquired = clientTokenClient.acquire(deviceId = deviceIdProvider(), platformInfo = platformInfo)
        clientGrant = acquired
        val session = sessionProvider()
        save(
            session.copy(
                clientToken = acquired.token,
                clientTokenValidUntilMs = acquired.validUntilMs,
                clientDomains = acquired.domains.toList(),
            ),
        )
        return acquired
    }

    private suspend fun ensureClientTokenOrCached(): String? =
        clientGrant?.takeIf { it.isValid() }?.token
            ?: runCatching { authLock.withLock { ensureClientTokenLocked().token } }.getOrNull()

    private fun applyTokens(accessToken: String, clientToken: String, username: String?) {
        Spotify.accessToken = accessToken
        Spotify.clientToken = clientToken
        if (!username.isNullOrBlank()) Spotify.username = username
    }

    private fun decodeStoredCredential(session: SpotifySessionData): SpotifyStoredCredential? {
        val raw = session.credentialBase64?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val bytes = Base64.getDecoder().decode(raw)
            if (bytes.isEmpty() || session.username.isBlank()) null
            else SpotifyStoredCredential(session.username, bytes)
        }.getOrNull()
    }

    private fun encodeStoredCredential(credential: SpotifyStoredCredential): String =
        Base64.getEncoder().encodeToString(credential.bytes)

    private fun restoreCachedGrants(session: SpotifySessionData) {
        val now = System.currentTimeMillis()
        if (clientGrant?.isValid(now) != true && !session.clientToken.isNullOrBlank() && session.clientTokenValidUntilMs > now) {
            clientGrant = SpotifyClientTokenGrant(
                token = session.clientToken!!,
                validUntilMs = session.clientTokenValidUntilMs,
                domains = session.clientDomains.toSet(),
            )
        }
        if (loginGrant?.isValid(now) != true && !session.accessToken.isNullOrBlank() && session.accessTokenExpiresAtMs > now) {
            loginGrant = SpotifyLoginGrant(
                accessToken = session.accessToken!!,
                expiresAtMs = session.accessTokenExpiresAtMs,
                credential = null,
            )
        }
    }

    private suspend fun renewWithStoredLocked(stored: SpotifyStoredCredential): Pair<SpotifyLoginGrant, SpotifyClientTokenGrant> {
        val cToken = ensureClientTokenLocked()
        val grant = login5Client.restoreWithCredential(
            clientToken = cToken.token,
            deviceId = deviceIdProvider(),
            userAgent = platformInfo.userAgent,
            saved = stored,
        )
        loginGrant = grant
        val activeCred = grant.credential ?: stored
        val session = sessionProvider()
        save(
            session.copy(
                connected = true,
                username = activeCred.username,
                credentialBase64 = encodeStoredCredential(activeCred),
                accessToken = grant.accessToken,
                accessTokenExpiresAtMs = grant.expiresAtMs,
                clientToken = cToken.token,
                clientTokenValidUntilMs = cToken.validUntilMs,
                clientDomains = cToken.domains.toList(),
            ),
        )
        applyTokens(grant.accessToken, cToken.token, activeCred.username)
        logger("Spotify session refreshed")
        return grant to cToken
    }

    /** Restores a saved Spotify session at startup. Returns true if authenticated. */
    suspend fun restoreSession(): Boolean = withContext(Dispatchers.IO) {
        authLock.withLock {
            configureClients()
            val session = sessionProvider()
            if (!session.connected) return@withLock false
            val stored = decodeStoredCredential(session)
            if (stored == null) {
                save(session.copy(connected = false, accessToken = null, credentialBase64 = null))
                return@withLock false
            }
            restoreCachedGrants(session)
            val now = System.currentTimeMillis()
            val c = clientGrant
            val l = loginGrant
            if (c?.isValid(now) == true && l?.isValid(now) == true) {
                applyTokens(l.accessToken, c.token, stored.username)
                return@withLock true
            }
            try {
                renewWithStoredLocked(stored)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logger("Spotify restore failed: ${e.message}")
                if (e is re.muwmix.yuma.spotify.auth.Login5Exception && e.statusCode == 401) {
                    save(sessionProvider().copy(connected = false, accessToken = null, credentialBase64 = null))
                }
                false
            }
        }
    }

    /** Interactive email-code login (desktop equivalent of the Android login dialog). */
    suspend fun loginWithEmailCode(
        email: String,
        onCodeChallenge: suspend (codeLength: Int) -> String,
    ): Result<SpotifySessionData> = withContext(Dispatchers.IO) {
        runCatching {
            authLock.withLock {
                configureClients()
                val cToken = ensureClientTokenLocked()
                val grant = login5Client.loginWithEmailCode(
                    clientToken = cToken.token,
                    deviceId = deviceIdProvider(),
                    userAgent = platformInfo.userAgent,
                    email = email.trim(),
                    onCodeChallenge = onCodeChallenge,
                )
                loginGrant = grant
                val stored = grant.credential
                val session = sessionProvider()
                var updated = session.copy(
                    connected = true,
                    username = stored?.username ?: session.username,
                    displayName = session.displayName.ifBlank { stored?.username.orEmpty() },
                    credentialBase64 = stored?.let(::encodeStoredCredential) ?: session.credentialBase64,
                    accessToken = grant.accessToken,
                    accessTokenExpiresAtMs = grant.expiresAtMs,
                    clientToken = cToken.token,
                    clientTokenValidUntilMs = cToken.validUntilMs,
                    clientDomains = cToken.domains.toList(),
                )
                applyTokens(grant.accessToken, cToken.token, stored?.username ?: session.username)
                // Best-effort profile enrichment.
                runCatching {
                    val me = Spotify.me().getOrThrow()
                    updated = updated.copy(
                        displayName = me.displayName.orEmpty().ifBlank { updated.displayName },
                        avatarUrl = me.images.firstOrNull()?.url ?: updated.avatarUrl,
                        username = updated.username.ifBlank { me.id },
                    )
                }
                save(updated)
                logger("Spotify login success for ${updated.username}")
                updated
            }
        }
    }

    /** Ensures the current login grant is valid; used by the import feature. */
    suspend fun ensureAuthenticated(): Boolean = withContext(Dispatchers.IO) {
        authLock.withLock {
            val session = sessionProvider()
            if (!session.connected) return@withLock false
            val stored = decodeStoredCredential(session) ?: return@withLock false
            restoreCachedGrants(session)
            val now = System.currentTimeMillis()
            val c = clientGrant
            val l = loginGrant
            if (c?.isValid(now) == true && l?.isValid(now) == true) {
                applyTokens(l.accessToken, c.token, stored.username)
                return@withLock true
            }
            try {
                renewWithStoredLocked(stored)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logger("Spotify ensureAuthenticated failed: ${e.message}")
                false
            }
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        authLock.withLock {
            clientGrant = null
            loginGrant = null
            Spotify.accessToken = null
            Spotify.clientToken = null
            Spotify.username = null
            val session = sessionProvider()
            save(
                session.copy(
                    connected = false,
                    displayName = "",
                    avatarUrl = null,
                    credentialBase64 = null,
                    accessToken = null,
                    accessTokenExpiresAtMs = 0L,
                    username = "",
                ),
            )
        }
    }

    fun userAgent(): String = platformInfo.userAgent
}
