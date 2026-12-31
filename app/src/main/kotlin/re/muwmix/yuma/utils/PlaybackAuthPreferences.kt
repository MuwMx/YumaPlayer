/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.utils

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import re.muwmix.yuma.auth.YumaAuthLogger
import re.muwmix.yuma.constants.AccountChannelHandleKey
import re.muwmix.yuma.constants.AccountEmailKey
import re.muwmix.yuma.constants.AccountNameKey
import re.muwmix.yuma.constants.DataSyncIdKey
import re.muwmix.yuma.constants.InnerTubeCookieKey
import re.muwmix.yuma.constants.PoTokenGvsKey
import re.muwmix.yuma.constants.PoTokenKey
import re.muwmix.yuma.constants.PoTokenPlayerKey
import re.muwmix.yuma.constants.PoTokenSourceUrlKey
import re.muwmix.yuma.constants.VisitorDataKey
import re.muwmix.yuma.constants.WebClientPoTokenEnabledKey
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.network.accountIdentityKey

private val scopedLoginContextMutex = Mutex()

fun Preferences.toPlaybackAuthState(): PlaybackAuthState =
    PlaybackAuthState(
        cookie = this[InnerTubeCookieKey],
        visitorData = this[VisitorDataKey],
        dataSyncId = this[DataSyncIdKey],
        poToken = this[PoTokenKey],
        poTokenGvs = this[PoTokenGvsKey],
        poTokenPlayer = this[PoTokenPlayerKey],
        webClientPoTokenEnabled = this[WebClientPoTokenEnabledKey] ?: false,
    ).normalized()

fun MutablePreferences.clearPlaybackAuthSession(clearAccountIdentity: Boolean = true) {
    remove(InnerTubeCookieKey)
    remove(VisitorDataKey)
    remove(DataSyncIdKey)
    remove(PoTokenKey)
    remove(PoTokenGvsKey)
    remove(PoTokenPlayerKey)
    remove(PoTokenSourceUrlKey)
    if (clearAccountIdentity) {
        remove(AccountNameKey)
        remove(AccountEmailKey)
        remove(AccountChannelHandleKey)
    }
}

fun MutablePreferences.clearPlaybackLoginContext() {
    remove(DataSyncIdKey)
}

fun PlaybackAuthState.withoutPlaybackLoginContext(): PlaybackAuthState = copy(dataSyncId = null).normalized()

fun MutablePreferences.putLegacyPoToken(value: String?) {
    val normalized = value?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    if (normalized == null) {
        remove(PoTokenKey)
    } else {
        this[PoTokenKey] = normalized
    }
    remove(PoTokenGvsKey)
    remove(PoTokenPlayerKey)
}

suspend fun Context.resetPlaybackLoginContext(): PlaybackAuthState {
    dataStore.edit { preferences ->
        preferences.clearPlaybackLoginContext()
    }
    val authState = dataStore.data.first().toPlaybackAuthState()
    YouTube.authState = authState
    YTPlayerUtils.clearPlaybackAuthCaches()
    return authState
}

suspend fun <T> Context.retryWithoutPlaybackLoginContext(block: suspend () -> Result<T>): Result<T> {
    val initialAuthState = YouTube.currentPlaybackAuthState()
    val initialResult = block()
    if (initialResult.isSuccess) {
        persistPlaybackAuthRepair(
            initialAuthState = initialAuthState,
            repairedAuthState = YouTube.currentPlaybackAuthState(),
        )
        return initialResult
    }
    val failure = initialResult.exceptionOrNull()

    val preLockAuthState = YouTube.currentPlaybackAuthState()
    if (!shouldRetryWithoutPlaybackLoginContext(initialAuthState, preLockAuthState, failure)) {
        return initialResult
    }

    return scopedLoginContextMutex.withLock {
        val currentAuthState = YouTube.currentPlaybackAuthState()
        if (!shouldRetryWithoutPlaybackLoginContext(initialAuthState, currentAuthState, failure)) {
            return@withLock initialResult
        }
        val accountKey = accountIdentityKey(currentAuthState)
        val accountGeneration = AuthSessionStore.cookieRotation.currentGeneration()
        YumaAuthLogger.log(
            false,
            "event=datasyncid_retry_scoped hasDataSyncId=${!currentAuthState.dataSyncId.isNullOrBlank()}",
        )
        val bypassToken =
            AuthSessionStore.cookieRotation.enterScopedDelegatedSessionBypass(
                currentAuthState.delegatedSessionId,
            )
        YouTube.authState = currentAuthState.withoutPlaybackLoginContext()
        YTPlayerUtils.clearPlaybackAuthCaches()

        val retryResult =
            try {
                block()
            } finally {
                try {
                    val latest = YouTube.currentPlaybackAuthState()
                    val restoredDataSyncId =
                        latest.dataSyncId?.takeIf { it.isNotBlank() } ?: currentAuthState.dataSyncId
                    val restored = latest.copy(dataSyncId = restoredDataSyncId).normalized()
                    val sameAccount =
                        AuthSessionStore.cookieRotation.currentGeneration() == accountGeneration &&
                            accountIdentityKey(restored) == accountKey
                    if (sameAccount && restored != latest) {
                        YouTube.authState = restored
                        YTPlayerUtils.clearPlaybackAuthCaches()
                    }
                } finally {
                    AuthSessionStore.cookieRotation.exitScopedDelegatedSessionBypass(bypassToken)
                }
            }
        if (retryResult.isSuccess) {
            persistPlaybackAuthRepair(
                initialAuthState = currentAuthState,
                repairedAuthState = YouTube.currentPlaybackAuthState(),
            )
            scheduleDataSyncIdRefresh(
                expectedGeneration = accountGeneration,
                expectedAccountKey = accountKey,
            )
        }
        retryResult
    }
}

private suspend fun Context.persistPlaybackAuthRepair(
    initialAuthState: PlaybackAuthState,
    repairedAuthState: PlaybackAuthState,
) {
    if (initialAuthState.cookie != repairedAuthState.cookie) return
    if (initialAuthState.fingerprint == repairedAuthState.fingerprint) return

    dataStore.edit { preferences ->
        repairedAuthState.visitorData
            ?.takeIf { it.isNotBlank() && it != initialAuthState.visitorData }
            ?.let { preferences[VisitorDataKey] = it }
        repairedAuthState.dataSyncId
            ?.takeIf { it.isNotBlank() && it != initialAuthState.dataSyncId }
            ?.let { preferences[DataSyncIdKey] = it }
    }
}

private fun Context.scheduleDataSyncIdRefresh(
    expectedGeneration: Long,
    expectedAccountKey: String,
) {
    if (!AuthSessionStore.cookieRotation.canAttemptDataSyncIdRefresh()) return
    val current = YouTube.currentPlaybackAuthState()
    if (
        !current.hasLoginCookie ||
        AuthSessionStore.cookieRotation.currentGeneration() != expectedGeneration ||
        accountIdentityKey(current) != expectedAccountKey
    ) {
        return
    }
    AuthSessionStore.cookieRotation.runDataSyncIdRefreshSingleFlight {
        AuthSessionStore.cookieRotation.markDataSyncIdRefreshAttempt()
        val refreshResult = YouTube.accountDataSyncId()
        val failure = refreshResult.exceptionOrNull()
        if (failure is CancellationException) throw failure
        if (failure != null) {
            val latest = YouTube.currentPlaybackAuthState()
            YumaAuthLogger.log(
                true,
                "event=datasyncid_refresh_fail hasDataSyncId=${!latest.dataSyncId.isNullOrBlank()} reason=${failure::class.simpleName ?: "unknown"}",
            )
            return@runDataSyncIdRefreshSingleFlight
        }
        val refreshed = refreshResult.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
        if (refreshed == null) {
            val latest = YouTube.currentPlaybackAuthState()
            YumaAuthLogger.log(
                true,
                "event=datasyncid_refresh_fail hasDataSyncId=${!latest.dataSyncId.isNullOrBlank()} reason=empty",
            )
            return@runDataSyncIdRefreshSingleFlight
        }

        val latestBeforeWrite = YouTube.currentPlaybackAuthState()
        val sameAccount =
            AuthSessionStore.cookieRotation.currentGeneration() == expectedGeneration &&
                latestBeforeWrite.hasLoginCookie &&
                accountIdentityKey(latestBeforeWrite) == expectedAccountKey
        if (!sameAccount) {
            YumaAuthLogger.log(
                true,
                "event=datasyncid_refresh_fail hasDataSyncId=${!latestBeforeWrite.dataSyncId.isNullOrBlank()} reason=stale",
            )
            return@runDataSyncIdRefreshSingleFlight
        }
        if (refreshed == latestBeforeWrite.dataSyncId) {
            YumaAuthLogger.log(false, "event=datasyncid_refresh_ok hasDataSyncId=true unchanged=true")
            return@runDataSyncIdRefreshSingleFlight
        }

        dataStore.edit { preferences ->
            val persisted = preferences.toPlaybackAuthState()
            if (accountIdentityKey(persisted) != expectedAccountKey) return@edit
            preferences[DataSyncIdKey] = refreshed
        }

        val latestAfterWrite = YouTube.currentPlaybackAuthState()
        if (
            AuthSessionStore.cookieRotation.currentGeneration() == expectedGeneration &&
            accountIdentityKey(latestAfterWrite) == expectedAccountKey
        ) {
            AuthSessionStore.authState =
                latestAfterWrite.copy(dataSyncId = refreshed).normalized()
            YTPlayerUtils.clearPlaybackAuthCaches()
        }
        YumaAuthLogger.log(false, "event=datasyncid_refresh_ok hasDataSyncId=true")
    }
}

internal fun shouldRetryWithoutPlaybackLoginContext(
    initialAuthState: PlaybackAuthState,
    currentAuthState: PlaybackAuthState,
    failure: Throwable?,
): Boolean {
    if (failure !is YTPlayerUtils.InvalidPlaybackLoginContextException) return false
    if (!initialAuthState.hasPlaybackLoginContext) return false
    if (!currentAuthState.hasPlaybackLoginContext) return false
    if (currentAuthState.cookie != initialAuthState.cookie) return false
    if (currentAuthState.dataSyncId != initialAuthState.dataSyncId) return false
    return true
}
