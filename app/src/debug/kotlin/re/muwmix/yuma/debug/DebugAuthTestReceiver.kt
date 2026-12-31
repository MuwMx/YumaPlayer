/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import re.muwmix.yuma.auth.YumaAuthLogger
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.network.mergeCookieStrings
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.toPlaybackAuthState

class DebugAuthTestReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        if (intent?.action != ACTION_DEBUG_AUTH_TEST) return
        val mode = intent.getStringExtra(EXTRA_MODE).orEmpty()
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(context.applicationContext, mode)
            } catch (e: Exception) {
                YumaAuthLogger.log(
                    true,
                    "event=debug_auth_test mode=${mode.take(24)} reason=exception:${e::class.simpleName}",
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handle(
        context: Context,
        mode: String,
    ) {
        when (mode) {
            "expire_short" -> {
                val current = currentCookie(context)
                if (backupCookie == null && !current.isNullOrBlank()) {
                    backupCookie = current
                }
                val merged =
                    mergeCookieStrings(
                        existing = current,
                        setCookieHeaders =
                            listOf(
                                "__Secure-1PSIDTS=INVALID_DEBUG_1PSIDTS; Path=/",
                                "__Secure-3PSIDTS=INVALID_DEBUG_3PSIDTS; Path=/",
                            ),
                        allowClear = false,
                    )
                applyCookie(context, merged.merged)
                YumaAuthLogger.log(
                    false,
                    "event=debug_auth_test mode=expire_short hasBackup=${backupCookie != null} " +
                        "updatedKeys=${merged.updatedKeys.joinToString(",")}",
                )
            }

            "expire_hard" -> {
                val current = currentCookie(context)
                if (backupCookie == null && !current.isNullOrBlank()) {
                    backupCookie = current
                }
                val merged =
                    mergeCookieStrings(
                        existing = current,
                        setCookieHeaders =
                            listOf(
                                "SAPISID=INVALID_DEBUG_SAPISID; Path=/",
                                "SID=INVALID_DEBUG_SID; Path=/",
                            ),
                        allowClear = false,
                    )
                AuthSessionStore.onAccountBoundaryChanged("debug_expire_hard")
                applyCookie(context, merged.merged)
                YumaAuthLogger.log(
                    false,
                    "event=debug_auth_test mode=expire_hard hasBackup=${backupCookie != null} " +
                        "updatedKeys=${merged.updatedKeys.joinToString(",")}",
                )
            }

            "restore" -> {
                val backup = backupCookie
                if (backup == null) {
                    YumaAuthLogger.log(true, "event=debug_auth_test mode=restore reason=no_backup")
                    return
                }
                AuthSessionStore.onAccountBoundaryChanged("debug_restore")
                applyCookie(context, backup)
                backupCookie = null
                YumaAuthLogger.log(false, "event=debug_auth_test mode=restore restored=true")
            }

            else -> YumaAuthLogger.log(true, "event=debug_auth_test mode=unknown")
        }
    }

    private suspend fun currentCookie(context: Context): String? {
        val inMemory = AuthSessionStore.authState.cookie?.trim()?.takeIf { it.isNotEmpty() }
        if (inMemory != null) return inMemory
        return context.dataStore.data.first()[InnerTubeCookieKey]?.trim()?.takeIf { it.isNotEmpty() }
    }

    private suspend fun applyCookie(
        context: Context,
        cookie: String,
    ) {
        val preferences = context.dataStore.data.first()
        val baseState =
            AuthSessionStore.authState.takeIf { !it.cookie.isNullOrBlank() }
                ?: preferences.toPlaybackAuthState()
        val updated = baseState.copy(cookie = cookie).normalized()
        AuthSessionStore.authState = updated
        val normalizedCookie = updated.cookie ?: cookie
        context.dataStore.edit { prefs ->
            prefs[InnerTubeCookieKey] = normalizedCookie
        }
    }

    private companion object {
        const val ACTION_DEBUG_AUTH_TEST = "re.muwmix.yuma.DEBUG_AUTH_TEST"
        const val EXTRA_MODE = "mode"

        @Volatile
        private var backupCookie: String? = null
    }
}
