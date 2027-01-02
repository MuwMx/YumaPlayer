/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.app.init

import android.content.Intent
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import re.muwmix.yuma.App
import re.muwmix.yuma.DebugActivity
import re.muwmix.yuma.auth.YumaAuthLogger
import re.muwmix.yuma.constants.*
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.network.accountIdentityKey
import re.muwmix.yuma.innertube.network.extractCookieKeyNames
import re.muwmix.yuma.lyrics.SharedLyricsEngine
import re.muwmix.yuma.scrobbling.LastFmServiceConfig
import re.muwmix.yuma.ui.theme.ThemeSeedPalette
import re.muwmix.yuma.ui.theme.ThemeSeedPaletteCodec
import re.muwmix.yuma.utils.ProxyUtils
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.reportException
import re.muwmix.yuma.utils.toPlaybackAuthState
import okhttp3.Dns
import timber.log.Timber
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.Proxy
import kotlin.system.exitProcess

internal fun App.initializeDeferredAsync() {
    AuthSessionStore.cookieRotation.onPersistCookie = { cookie, expectedAccountKey ->
        dataStore.edit { preferences ->
            val current = preferences.toPlaybackAuthState()
            if (accountIdentityKey(current) != expectedAccountKey) return@edit
            preferences[InnerTubeCookieKey] = cookie
        }
    }
    AuthSessionStore.cookieRotation.onPersistVisitorData = { visitorData ->
        dataStore.edit { preferences ->
            preferences[VisitorDataKey] = visitorData
        }
    }

    applicationScope.launch(Dispatchers.IO) {
        runCatching {
            val legacy = File(noBackupFilesDir, "mori_cipher")
            if (legacy.exists()) legacy.deleteRecursively()
        }
    }

    applicationScope.launch(Dispatchers.IO) {
        try {
            SplashGate.awaitSplashDone(5000L)
            delay(1500L)
            syncUtils.get().trySpotifyAutoSync()
        } catch (e: Exception) {
            Timber.e(e, "Error restoring Spotify auto-sync on app startup")
        }
    }

    applicationScope.launch(Dispatchers.IO) {
        try {
            deviceGraphicsClassifier.applyDefaultPresetIfFirstRun()
            val prefs = dataStore.data.first()

            prefs[ContentCountryKey]?.takeIf { it != SYSTEM_DEFAULT }?.let { country ->
                YouTube.locale = YouTube.locale.copy(gl = country)
            }
            prefs[ContentLanguageKey]?.takeIf { it != SYSTEM_DEFAULT }?.let { lang ->
                YouTube.locale = YouTube.locale.copy(hl = lang)
            }

            LastFmServiceConfig.fromPreferences(prefs).apply(prefs[LastFMSessionKey])

            ProxyUtils.applyYouTubeProxy(
                enabled = prefs[ProxyEnabledKey] == true,
                type = prefs[ProxyTypeKey].toEnum(defaultValue = Proxy.Type.HTTP),
                host = prefs[ProxyHostKey],
                port = prefs[ProxyPortKey],
                username = prefs[ProxyUsernameKey],
                password = prefs[ProxyPasswordKey],
            )
            YouTube.streamBypassProxy = YouTube.proxy != null && prefs[StreamBypassProxyKey] == true

            if (prefs[IpRotationEnabledKey] == true) {
                try {
                    YouTube.enableIpRotation()
                } catch (e: Exception) {
                    reportException(e)
                }
            }

            SharedLyricsEngine.update()

            if (prefs[UseLoginForBrowse] != false) {
                YouTube.useLoginForBrowse = true
            }

            if (prefs[RandomThemeOnStartupKey] == true) {
                val randomPalette = ThemeSeedPaletteCodec.ThemePalettes.generateRandomPalette()
                val seedPalette =
                    ThemeSeedPalette(
                        primary = randomPalette.primary,
                        secondary = randomPalette.secondary,
                        tertiary = randomPalette.tertiary,
                        neutral = randomPalette.neutral,
                    )
                val encodedPalette = ThemeSeedPaletteCodec.encodeForPreference(seedPalette, "Random")
                dataStore.edit { settings ->
                    settings[CustomThemeColorKey] = encodedPalette
                }
            }

            isInitialized = true
        } catch (e: Exception) {
            Timber.e(e, "Error during deferred initialization")
            reportException(e)
        }
    }

    applicationScope.launch(Dispatchers.IO) {
        var isInitialDnsEmission = true
        dataStore.data
            .map {
                Triple(
                    it[EnableDnsOverHttpsKey] ?: false,
                    it[DnsOverHttpsProviderKey] ?: "Cloudflare",
                    it[stringPreferencesKey("customDnsUrl")] ?: "https://",
                )
            }.distinctUntilChanged()
            .collect { (enabled, provider, customUrl) ->
                if (enabled) {
                    val dnsProviderUrls =
                        mapOf(
                            "Google" to "https://dns.google/dns-query",
                            "Cloudflare" to "https://cloudflare-dns.com/dns-query",
                            "AdGuard" to "https://dns.adguard.com/dns-query",
                            "Quad9" to "https://dns.quad9.net/dns-query",
                        )
                    val url = if (provider == "Custom") customUrl else dnsProviderUrls[provider]
                    if (!url.isNullOrBlank() && url.startsWith("https://")) {
                        runCatching {
                            YouTube.dns = YouTube.createDnsOverHttps(url)
                        }
                    } else {
                        YouTube.dns = Dns.SYSTEM
                    }
                } else {
                    YouTube.dns = Dns.SYSTEM
                }
                if (isInitialDnsEmission) {
                    isInitialDnsEmission = false
                } else {
                    SharedLyricsEngine.update()
                }
            }
    }

    applicationScope.launch(Dispatchers.IO) {
        var hasEmitted = false
        var previousAuthState = PlaybackAuthState.EMPTY
        dataStore.data
            .map { it.toPlaybackAuthState() }
            .distinctUntilChanged()
            .collect { incomingAuthState ->
                val currentAuthState = YouTube.currentPlaybackAuthState()
                val staleCookie =
                    AuthSessionStore.cookieRotation.shouldIgnoreStaleDataStoreCookie(incomingAuthState)
                val authState =
                    if (staleCookie) {
                        incomingAuthState.copy(cookie = currentAuthState.cookie).normalized()
                    } else {
                        incomingAuthState
                    }
                val accountChanged =
                    accountIdentityKey(previousAuthState) != accountIdentityKey(authState)
                val nonCookieChanged = previousAuthState.copy(cookie = authState.cookie) != authState
                YouTube.authState = authState
                if (hasEmitted && (accountChanged || nonCookieChanged)) {
                    YTPlayerUtils.clearPlaybackAuthCaches()
                }
                if (authState.hasLoginCookie && authState.dataSyncId.isNullOrBlank()) {
                    YumaAuthLogger.log(
                        false,
                        "event=auth_state_loaded hasCookie=true hasDataSyncId=false " +
                            "cookieKeys=${extractCookieKeyNames(authState.cookie).joinToString(",")}",
                    )
                }
                previousAuthState = authState
                hasEmitted = true
            }
    }

    applicationScope.launch(Dispatchers.IO) {
        dataStore.data
            .map { it.toPlaybackAuthState().visitorData }
            .distinctUntilChanged()
            .collect { visitorData ->
                if (!visitorData.isNullOrBlank()) return@collect
                YouTube
                    .visitorData()
                    .onFailure {
                        reportException(it)
                    }.getOrNull()
                    ?.also { newVisitorData ->
                        dataStore.edit { settings ->
                            settings[VisitorDataKey] = newVisitorData
                        }
                    }
            }
    }

    try {
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            try {
                val sw = StringWriter()
                val pw = PrintWriter(sw)
                throwable.printStackTrace(pw)
                val rawStack = sw.toString()

                val maxPayloadChars = 65_536
                val safeStack = if (rawStack.length > maxPayloadChars) {
                    rawStack.take(maxPayloadChars) + "\n\n... [TRUNCATED DUE TO BINDER IPC LIMIT]"
                } else {
                    rawStack
                }

                val intent =
                    Intent(this@initializeDeferredAsync, DebugActivity::class.java).apply {
                        putExtra(DebugActivity.EXTRA_STACK_TRACE, safeStack)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                startActivity(intent)
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                }
            } catch (e: Exception) {
                reportException(e)
            } finally {
                android.os.Process.killProcess(android.os.Process.myPid())
                exitProcess(2)
            }
        }
    } catch (e: Exception) {
        reportException(e)
    }

    applicationScope.launch(Dispatchers.IO) {
        dataStore.data
            .map { prefs ->
                LastFmServiceConfig.fromPreferences(prefs) to prefs[LastFMSessionKey]
            }.distinctUntilChanged()
            .collect { (serviceConfig, sessionKey) ->
                serviceConfig.apply(sessionKey)
            }
    }
}
