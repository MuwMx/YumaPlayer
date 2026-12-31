/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.recovery

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.auth.YumaAuthLogger
import re.muwmix.yuma.innertube.PlaybackAuthState
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.network.AuthSessionStore
import re.muwmix.yuma.innertube.network.RotateOutcome
import re.muwmix.yuma.innertube.network.accountIdentityKey
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.utils.StreamClientUtils
import re.muwmix.yuma.utils.YTPlayerUtils
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

class StreamErrorRouter(
    private val scope: CoroutineScope,
    private val playerActions: PlaybackRecoveryEngine.PlayerActions,
    private val cacheOps: PlaybackRecoveryEngine.CacheOps,
    private val networkState: PlaybackRecoveryEngine.NetworkState,
    private val loginPrompt: PlaybackRecoveryEngine.LoginPrompt,
    private val networkStallReviver: NetworkStallReviver,
    private val classifiers: PlaybackErrorClassifiers = PlaybackErrorClassifiers,
    private val getConsecutivePlaybackErr: () -> Int = { 0 },
    private val setConsecutivePlaybackErr: (Int) -> Unit = {},
) {
    private var lastLoginRecoveryPrompt: Pair<String, Long>? = null
    private val loginRecoveryCheckInFlight = AtomicBoolean(false)
    private val skippedUnmatched = HashSet<String>()
    private var lastUnmatchedSkipAt = 0L

    fun onPlayerError(error: PlaybackException): RecoveryDecision {
        val currentMediaId = playerActions.currentMediaItem?.mediaId ?: return RecoveryDecision.None
        if (SpotifyPlaceholders.isKnownUnmatched(currentMediaId)) {
            val nextIndex = playerActions.nextMediaItemIndex
            Timber.tag(TAG).i("Skipping %s: no YouTube match", currentMediaId)
            val now = System.nanoTime()
            if (now - lastUnmatchedSkipAt > UNMATCHED_RUN_GAP_NS) skippedUnmatched.clear()
            lastUnmatchedSkipAt = now
            val isNewUnmatched = skippedUnmatched.add(currentMediaId)
            if (isNewUnmatched) {
                playerActions.showToast(R.string.track_skipped_no_match)
            }
            if (nextIndex == C.INDEX_UNSET || !isNewUnmatched) {
                playerActions.pause()
                return RecoveryDecision.Stop
            }
            playerActions.seekTo(nextIndex, C.TIME_UNSET)
            playerActions.prepare()
            playerActions.play()
            return RecoveryDecision.SkipNext
        }
        val isLocalMedia = currentMediaId.isLocalMediaId()
        val isFullyCachedMedia = cacheOps.isTrackFullyCached(currentMediaId)
        val hasAnyCachedData =
            classifiers.hasAnyCachedData(
                mediaId = currentMediaId,
                isFullyCached = isFullyCachedMedia,
                cacheOps.downloadCache,
                cacheOps.playerCache,
            )

        val isConnectionError =
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    classifiers.isStreamEofOrTruncated(error) ||
                    ((error.cause?.cause is PlaybackException) &&
                            (error.cause?.cause as PlaybackException).errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

        if (!isLocalMedia && !isFullyCachedMedia) {
            if (!networkState.isNetworkConnected()) {
                networkStallReviver.waitOnNetworkError()
                return RecoveryDecision.WaitForNetwork
            } else if (isConnectionError) {
                cacheOps.invalidatePlaybackUrlCache(currentMediaId)
                scope.launch(Dispatchers.IO) {
                    cacheOps.playerCache.removeResource(re.muwmix.yuma.playback.engine.ytStreamCacheKey(currentMediaId))
                }
                if (playerActions.registerRetryAttempt(currentMediaId) && networkStallReviver.forceRevivePlayback()) {
                    return RecoveryDecision.Retry
                }
            }
        }

        if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) {
            scope.launch(Dispatchers.IO) {
                cacheOps.handleStreamFailureRecovery(currentMediaId)
            }
        }

        val loginTarget = classifiers.findLoginRecoveryTarget(error)
        if (loginTarget != null) {
            promptLoginRecovery(currentMediaId, loginTarget)
            return RecoveryDecision.RequireLogin(currentMediaId, loginTarget)
        }

        if (classifiers.hasLoginRequiredException(error)) {
            if (re.muwmix.yuma.BuildConfig.DEBUG) {
                re.muwmix.yuma.playback.PlaybackTiming.log(
                    "LOGIN_REQUIRED_MEDIA3_HANDLER",
                    mediaId = currentMediaId,
                    extra = "code=${error.errorCode}",
                )
            }
            return RecoveryDecision.ShowToast(R.string.playback_requires_youtube_music_confirmation)
        }

        val retryableStreamFailure = classifiers.findRetryableStreamFailure(error)
        if (retryableStreamFailure != null) {
            cacheOps.invalidatePlaybackUrlCache(currentMediaId)
            if (retryPlaybackAfterStreamFailure(currentMediaId, isFullyCachedMedia, retryableStreamFailure)) {
                return RecoveryDecision.Retry
            }
        }

        if (!isLocalMedia && classifiers.isCacheCorruptionError(error, hasAnyCachedData)) {
            val mediaItemIndex = playerActions.currentMediaItemIndex
            val resumePosition = playerActions.currentPosition.coerceAtLeast(0L)

            Timber.tag(TAG).w(
                "Cache corruption / truncated stream for %s (fullyCached=%b); purging caches then retrying",
                currentMediaId,
                isFullyCachedMedia,
            )

            YTPlayerUtils.invalidateCachedStreamUrls(currentMediaId)

            scope.launch(Dispatchers.IO) {
                cacheOps.handleStreamFailureRecovery(currentMediaId)
                withContext(Dispatchers.Main) {
                    if (playerActions.registerRetryAttempt(currentMediaId)) {
                        playerActions.seekTo(mediaItemIndex, resumePosition)
                        playerActions.prepare()
                    } else {
                        if (playerActions.shouldAutoSkipOnError()) skipOnError() else stopOnError()
                    }
                }
            }
            return RecoveryDecision.Retry
        }

        if (!isLocalMedia && !isFullyCachedMedia && YTPlayerUtils.isBotDetectionException(error)) {
            cacheOps.invalidatePlaybackUrlCache(currentMediaId)
            cacheOps.removeExtractorPlaybackUrl(currentMediaId)
            YTPlayerUtils.invalidateCachedStreamUrls(currentMediaId)
            YTPlayerUtils.clearPlaybackAuthCaches()
            if (playerActions.registerRetryAttempt(currentMediaId)) {
                Timber.tag(TAG).i("Retrying playback for %s after bot-detection source error", currentMediaId)
                playerActions.prepare()
                return RecoveryDecision.Retry
            }
        }

        if (!isLocalMedia && !isFullyCachedMedia && YTPlayerUtils.isBadStreamPlayerResponseException(error)) {
            cacheOps.invalidatePlaybackUrlCache(currentMediaId)
            cacheOps.removeExtractorPlaybackUrl(currentMediaId)
            YTPlayerUtils.invalidateCachedStreamUrls(currentMediaId)
            if (playerActions.registerRetryAttempt(currentMediaId)) {
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        YTPlayerUtils.recoverFromBadStreamPlayerResponse(currentMediaId)
                    }.onFailure {
                        Timber.tag(TAG).w(
                            it,
                            "Failed to refresh stream session for %s after all stream clients failed",
                            currentMediaId,
                        )
                        reportException(it)
                    }
                    withContext(Dispatchers.Main) {
                        if (playerActions.currentMediaItem?.mediaId == currentMediaId) {
                            Timber.tag(TAG).i(
                                "Retrying playback for %s after refreshing stream session",
                                currentMediaId,
                            )
                            playerActions.prepare()
                        }
                    }
                }
                return RecoveryDecision.Retry
            }
        }

        if (!isLocalMedia && !isFullyCachedMedia && classifiers.isRetryableRemoteParserFailure(error)) {
            cacheOps.invalidatePlaybackUrlCache(currentMediaId)
            cacheOps.removeExtractorPlaybackUrl(currentMediaId)
            YTPlayerUtils.invalidateCachedStreamUrls(currentMediaId)
            if (playerActions.registerRetryAttempt(currentMediaId)) {
                Timber.tag(TAG).i(
                    "Retrying playback for %s after parser source error %d",
                    currentMediaId,
                    error.errorCode,
                )
                playerActions.prepare()
                return RecoveryDecision.Retry
            }
        }

        return if (playerActions.shouldAutoSkipOnError()) {
            skipOnError()
            RecoveryDecision.SkipNext
        } else {
            stopOnError()
            RecoveryDecision.Stop
        }
    }

    fun skipOnError() {
        val nextErr = getConsecutivePlaybackErr() + 2
        setConsecutivePlaybackErr(nextErr)
        val nextWindowIndex = playerActions.nextMediaItemIndex

        if (nextErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            playerActions.seekTo(nextWindowIndex, C.TIME_UNSET)
            playerActions.prepare()
            playerActions.play()
            return
        }

        playerActions.pause()
        setConsecutivePlaybackErr(0)
    }

    fun stopOnError() {
        playerActions.pause()
    }

    fun retryPlaybackAfterStreamFailure(
        mediaId: String,
        isFullyCachedMedia: Boolean,
        responseException: HttpDataSource.InvalidResponseCodeException,
    ): Boolean {
        if (isFullyCachedMedia) return false

        val failedUrl = responseException.dataSpec.uri.toString()
        val requestProfile = StreamClientUtils.resolveRequestProfile(failedUrl)
        val authFingerprint = YouTube.currentPlaybackAuthState().fingerprint
        val extractorAuthFingerprint = EXTRACTOR_CACHE_FINGERPRINT_PREFIX + authFingerprint
        val cachedFailedUrl = cacheOps.getCachedFailedPlaybackUrl(mediaId, failedUrl)
        val cachedExtractorFailedUrl = cacheOps.getCachedExtractorFailedPlaybackUrl(mediaId, failedUrl)
        val failedExpiredUrl =
            YTPlayerUtils.isExpiredOrNearExpiredStreamUrl(failedUrl) ||
                (
                    cachedFailedUrl?.let {
                        !it.isValidFor(
                            authFingerprint = authFingerprint,
                            minimumRemainingMs = YTPlayerUtils.STREAM_URL_EXPIRY_SAFETY_MS,
                        )
                    } == true
                ) ||
                (
                    cachedExtractorFailedUrl?.let {
                        !it.isValidFor(
                            authFingerprint = extractorAuthFingerprint,
                            minimumRemainingMs = 0L,
                        )
                    } == true
                )

        cacheOps.invalidatePlaybackUrlCache(mediaId)
        cacheOps.invalidateLosslessUrlCache(mediaId)
        cacheOps.removeExtractorPlaybackUrl(mediaId)
        YTPlayerUtils.invalidateCachedStreamUrls(mediaId)
        if (!failedExpiredUrl && cachedExtractorFailedUrl == null && requestProfile.clientKey.isNotEmpty()) {
            YTPlayerUtils.markStreamClientFailed(mediaId, requestProfile.clientKey, responseException.responseCode)
        }

        if (!playerActions.registerRetryAttempt(mediaId)) {
            return false
        }

        Timber.tag(TAG).i(
            "Retrying playback for %s after stream HTTP %d from %s failed",
            mediaId,
            responseException.responseCode,
            requestProfile.variantLabel,
        )
        playerActions.prepare()
        return true
    }

    fun promptLoginRecovery(
        mediaId: String,
        targetUrl: String,
    ) {
        if (!loginPrompt.isAppInForeground()) return

        val authState = YouTube.currentPlaybackAuthState()
        if (shouldPromptLoginImmediately(authState)) {
            if (!claimLoginRecoveryPrompt(mediaId)) return
            loginPrompt.openLogin(mediaId, targetUrl)
            return
        }

        if (!loginRecoveryCheckInFlight.compareAndSet(false, true)) return
        if (!claimLoginRecoveryPrompt(mediaId)) {
            loginRecoveryCheckInFlight.set(false)
            return
        }

        val requestTag = AuthSessionStore.cookieRotation.captureRequestTag(authState)
        val accountGeneration = requestTag.generation
        val accountKey = requestTag.accountKey
        scope.launch(Dispatchers.IO) {
            try {
                val rotateOutcome =
                    try {
                        AuthSessionStore.cookieRotation.rotateCookiesIfNeeded(
                            requestTag = requestTag,
                            triggerPath = "playback/recovery",
                            httpStatus = 401,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        RotateOutcome.FAILED_EXCEPTION
                    }

                val currentAfterRotate = YouTube.currentPlaybackAuthState()
                val sameAccountAfterRotate =
                    AuthSessionStore.cookieRotation.currentGeneration() == accountGeneration &&
                        currentAfterRotate.hasLoginCookie &&
                        accountIdentityKey(currentAfterRotate) == accountKey
                if (!sameAccountAfterRotate) {
                    logLoginRecoveryCheck(
                        outcome = "${rotateOutcome.name}:stale",
                        authState = currentAfterRotate,
                        isWarning = false,
                    )
                    return@launch
                }

                if (rotateOutcome == RotateOutcome.FAILED_EXCEPTION) {
                    logLoginRecoveryCheck(
                        outcome = "${rotateOutcome.name}:not_verified",
                        authState = currentAfterRotate,
                        isWarning = true,
                    )
                    return@launch
                }

                val accountResult = AuthSessionStore.accountInfo()
                val verifyFailure = accountResult.exceptionOrNull()
                if (verifyFailure is CancellationException) throw verifyFailure

                val verified =
                    when {
                        accountResult.isSuccess -> "verified"
                        isConfirmedAuthFailure(verifyFailure) -> "auth_failed"
                        else -> "verify_failed"
                    }
                val currentAfterVerify = YouTube.currentPlaybackAuthState()
                val sameAccountAfterVerify =
                    AuthSessionStore.cookieRotation.currentGeneration() == accountGeneration &&
                        currentAfterVerify.hasLoginCookie &&
                        accountIdentityKey(currentAfterVerify) == accountKey
                logLoginRecoveryCheck(
                    outcome = "${rotateOutcome.name}:$verified",
                    authState = currentAfterVerify,
                    isWarning = verified == "auth_failed",
                )
                if (verified != "auth_failed" || !sameAccountAfterVerify) return@launch

                withContext(Dispatchers.Main) {
                    val latestAuthState = YouTube.currentPlaybackAuthState()
                    val stillSameAccount =
                        AuthSessionStore.cookieRotation.currentGeneration() == accountGeneration &&
                            latestAuthState.hasLoginCookie &&
                            accountIdentityKey(latestAuthState) == accountKey
                    if (loginPrompt.isAppInForeground() && stillSameAccount) {
                        loginPrompt.openLogin(mediaId, targetUrl)
                    }
                }
            } finally {
                loginRecoveryCheckInFlight.set(false)
            }
        }
    }

    private fun claimLoginRecoveryPrompt(mediaId: String): Boolean {
        val now = System.currentTimeMillis()
        val lastPrompt = lastLoginRecoveryPrompt
        if (lastPrompt?.first == mediaId && now - lastPrompt.second < LOGIN_RECOVERY_DEBOUNCE_MS) return false
        lastLoginRecoveryPrompt = mediaId to now
        return true
    }

    private fun logLoginRecoveryCheck(
        outcome: String,
        authState: PlaybackAuthState,
        isWarning: Boolean,
    ) {
        YumaAuthLogger.log(
            isWarning,
            "event=login_recovery_check outcome=$outcome hasCookie=${authState.hasLoginCookie} " +
                "hasDataSyncId=${!authState.dataSyncId.isNullOrBlank()}",
        )
    }

    private companion object {
        const val TAG = "StreamErrorRouter"

        const val UNMATCHED_RUN_GAP_NS = 10_000_000_000L
        const val MAX_CONSECUTIVE_ERR = 5
        const val LOGIN_RECOVERY_DEBOUNCE_MS = 10_000L
        const val EXTRACTOR_CACHE_FINGERPRINT_PREFIX = "archivetune_extractor:"
    }
}

internal fun shouldPromptLoginImmediately(authState: PlaybackAuthState): Boolean =
    !authState.hasLoginCookie

internal fun isConfirmedAuthFailure(error: Throwable?): Boolean {
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 16) {
        if (current is ClientRequestException) {
            val status = current.response.status.value
            if (status == 401 || status == 403) return true
        }
        val message = current.message.orEmpty()
        if (
            message.contains("UNAUTHENTICATED", ignoreCase = true) ||
            message.contains("LOGIN_REQUIRED", ignoreCase = true)
        ) {
            return true
        }
        current = current.cause
        depth++
    }
    return false
}
