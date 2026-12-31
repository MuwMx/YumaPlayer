/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package re.muwmix.yuma.playback.audio

import re.muwmix.yuma.playback.EqCapabilities
import re.muwmix.yuma.playback.EqSettings
import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackConstants

import re.muwmix.yuma.playback.audio.AudioPolicyConstants

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import re.muwmix.yuma.audiodsp.FALL
import re.muwmix.yuma.audiodsp.RISE
import timber.log.Timber
import java.util.Locale
import kotlin.math.abs

internal inline fun <T> readAudioEffectValue(
    operation: String,
    block: () -> T,
): T? = runCatching(block).onFailure { error ->
    Timber.tag("MusicService").w(error, "Audio effect query failed: %s", operation)
}.getOrNull()

internal inline fun <T> MusicService.readAudioEffectValue(
    operation: String,
    block: () -> T,
): T? = re.muwmix.yuma.playback.audio.readAudioEffectValue(operation, block)

internal fun MusicService.updateEqCapabilitiesFromEffect(eq: Equalizer) {
    val bandCount = readAudioEffectValue("audioPolicyHolder.equalizer band count") { eq.numberOfBands.toInt().coerceAtLeast(0) } ?: 0
    val range = readAudioEffectValue("audioPolicyHolder.equalizer band range") { eq.bandLevelRange }
    val minMb = range?.getOrNull(0)?.toInt() ?: -1500
    val maxMb = range?.getOrNull(1)?.toInt() ?: 1500
    val center = (0 until bandCount).map { band ->
        (readAudioEffectValue("audioPolicyHolder.equalizer center frequency for band $band") { eq.getCenterFreq(band.toShort()) } ?: 0) / 1000
    }
    val presetCount = readAudioEffectValue("audioPolicyHolder.equalizer preset count") { eq.numberOfPresets.toInt().coerceAtLeast(0) } ?: 0
    val presets = (0 until presetCount).map { idx ->
        readAudioEffectValue("audioPolicyHolder.equalizer preset name for preset $idx") { eq.getPresetName(idx.toShort()).toString() } ?: "Preset ${idx + 1}"
    }
    eqCapabilities.value = EqCapabilities(
        bandCount = bandCount,
        minBandLevelMb = minMb,
        maxBandLevelMb = maxMb,
        centerFreqHz = center,
        systemPresets = presets,
    )
}

internal fun MusicService.releaseAudioEffectInstances() {
    audioPolicyHolder.audioEffectsSessionId = null
    try { audioPolicyHolder.equalizer?.release() } catch (_: Exception) {}
    try { audioPolicyHolder.bassBoost?.release() } catch (_: Exception) {}
    try { audioPolicyHolder.virtualizer?.release() } catch (_: Exception) {}
    try { audioPolicyHolder.loudnessEnhancer?.release() } catch (_: Exception) {}
    audioPolicyHolder.equalizer = null
    audioPolicyHolder.bassBoost = null
    audioPolicyHolder.virtualizer = null
    audioPolicyHolder.loudnessEnhancer = null
    eqCapabilities.value = null
}

internal fun MusicService.releaseAudioEffects() {
    audioPolicyHolder.audioEffectsInitializationJob?.cancel()
    audioPolicyHolder.audioEffectsInitializationJob = null
    releaseAudioEffectInstances()
    releaseEqualizerService()
}

internal fun MusicService.ensureAudioEffects(sessionId: Int) {
    if (sessionId <= 0) return
    val hasAnyEffect = audioPolicyHolder.equalizer != null || audioPolicyHolder.bassBoost != null || audioPolicyHolder.virtualizer != null || audioPolicyHolder.loudnessEnhancer != null
    if (audioPolicyHolder.audioEffectsSessionId == sessionId && (hasAnyEffect || audioPolicyHolder.audioEffectsInitializationJob?.isActive == true)) return
    audioPolicyHolder.audioEffectsInitializationJob?.cancel()
    audioPolicyHolder.audioEffectsInitializationJob = null
    if (initializeAudioEffects(sessionId)) return
    audioPolicyHolder.audioEffectsInitializationJob = scope.launch {
        repeat(AudioPolicyConstants.AUDIO_EFFECT_INITIALIZATION_MAX_ATTEMPTS - 1) {
            delay(AudioPolicyConstants.AUDIO_EFFECT_INITIALIZATION_RETRY_DELAY_MS)
            if (localPlayer.audioSessionId != sessionId || !shouldKeepAudioEffectSessionOpen()) return@launch
            if (initializeAudioEffects(sessionId)) return@launch
        }
    }
}

internal fun MusicService.initializeAudioEffects(sessionId: Int): Boolean {
    releaseAudioEffectInstances()
    audioPolicyHolder.audioEffectsSessionId = sessionId
    audioPolicyHolder.equalizer = createAudioEffect("Equalizer", sessionId) { Equalizer(0, sessionId) }
    audioPolicyHolder.bassBoost = createAudioEffect("BassBoost", sessionId) { BassBoost(0, sessionId) }
    audioPolicyHolder.virtualizer = createAudioEffect("Virtualizer", sessionId) { Virtualizer(0, sessionId) }
    audioPolicyHolder.loudnessEnhancer = createAudioEffect("LoudnessEnhancer", sessionId) { LoudnessEnhancer(sessionId) }
    audioPolicyHolder.equalizer?.let(::updateEqCapabilitiesFromEffect)
    applyEqSettingsToEffects(desiredEqSettings.value)
    return audioPolicyHolder.equalizer != null
}

internal inline fun <T> MusicService.createAudioEffect(
    name: String,
    sessionId: Int,
    factory: () -> T,
): T? = runCatching(factory).onFailure { error ->
    Timber.tag(PlaybackConstants.TAG).w(error, "%s initialization failed for audio session %d", name, sessionId)
}.getOrNull()

internal fun MusicService.applyEqSettingsToEffects(settings: EqSettings) {
    if (isEqualizerServiceActive || audioPass.engaged) {
        audioPolicyHolder.equalizer?.enabled = false
        audioPolicyHolder.bassBoost?.enabled = false
        audioPolicyHolder.virtualizer?.enabled = false
        audioPolicyHolder.loudnessEnhancer?.enabled = false
        return
    }
    val eq = audioPolicyHolder.equalizer ?: return
    val caps = eqCapabilities.value
    val bandCount = caps?.bandCount ?: readAudioEffectValue("audioPolicyHolder.equalizer band count") { eq.numberOfBands.toInt() } ?: 0
    val minMb = caps?.minBandLevelMb ?: readAudioEffectValue("audioPolicyHolder.equalizer minimum band level") { eq.bandLevelRange.getOrNull(0)?.toInt() } ?: -1500
    val maxMb = caps?.maxBandLevelMb ?: readAudioEffectValue("audioPolicyHolder.equalizer maximum band level") { eq.bandLevelRange.getOrNull(1)?.toInt() } ?: 1500
    val levels = resampleLevelsByIndex(settings.bandLevelsMb, bandCount)
    runCatching { eq.enabled = settings.enabled }
    for (band in 0 until bandCount) {
        val levelMb = levels.getOrNull(band)?.coerceIn(minMb, maxMb) ?: 0
        runCatching { eq.setBandLevel(band.toShort(), levelMb.toShort()) }
    }
    audioPolicyHolder.bassBoost?.let { bb ->
        runCatching { bb.enabled = settings.bassBoostEnabled }
        runCatching { bb.setStrength(settings.bassBoostStrength.toShort()) }
    }
    audioPolicyHolder.virtualizer?.let { v ->
        runCatching { v.enabled = settings.virtualizerEnabled }
        runCatching { v.setStrength(settings.virtualizerStrength.toShort()) }
    }
    audioPolicyHolder.loudnessEnhancer?.let { le ->
        val gainMb = if (settings.outputGainEnabled) settings.outputGainMb.coerceIn(-1500, 1500) else 0
        runCatching { le.setTargetGain(gainMb) }
        runCatching { le.enabled = settings.outputGainEnabled }
    }
}

internal fun MusicService.shouldKeepAudioEffectSessionOpen(): Boolean {
    val playbackState = localPlayer.playbackState
    return playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY
}

internal fun MusicService.reconcileAudioEffectSession(forceReopen: Boolean = false) {
    if (!shouldKeepAudioEffectSessionOpen()) {
        closeAudioEffectSession()
        return
    }
    val sessionId = localPlayer.audioSessionId
    if (sessionId > 0) rebindAudioEffectSession(sessionId, forceReopen)
}

internal fun MusicService.openAudioEffectSession() {
    if (audioPolicyHolder.isAudioEffectSessionOpened) return
    val sessionId = localPlayer.audioSessionId
    if (sessionId <= 0) return
    audioPolicyHolder.isAudioEffectSessionOpened = true
    audioPolicyHolder.openedAudioSessionId = sessionId
    audioLabStore.reapplyToDsp()
    ensureAudioEffects(sessionId)
    sendOpenAudioEffectSessionBroadcast(sessionId)
}

internal fun MusicService.closeAudioEffectSession() {
    if (!audioPolicyHolder.isAudioEffectSessionOpened) return
    audioPolicyHolder.isAudioEffectSessionOpened = false
    val sessionId = audioPolicyHolder.openedAudioSessionId ?: localPlayer.audioSessionId
    audioPolicyHolder.openedAudioSessionId = null
    releaseAudioEffects()
    if (sessionId <= 0) return
    sendCloseAudioEffectSessionBroadcast(sessionId)
}

internal enum class AudioEffectRebindAction { NoOp, Reopen, CloseAndOpen, Close }

internal fun resolveAudioEffectRebindAction(
    oldSessionId: Int?,
    newSessionId: Int?,
    forceReopen: Boolean,
): AudioEffectRebindAction {
    if (newSessionId == null || newSessionId == C.AUDIO_SESSION_ID_UNSET || newSessionId <= 0) {
        return if (oldSessionId != null) AudioEffectRebindAction.Close else AudioEffectRebindAction.NoOp
    }
    if (oldSessionId == newSessionId) {
        return if (forceReopen) AudioEffectRebindAction.Reopen else AudioEffectRebindAction.NoOp
    }
    return AudioEffectRebindAction.CloseAndOpen
}

internal fun MusicService.rebindAudioEffectSession(newSessionId: Int, forceReopen: Boolean = false) {
    if (newSessionId <= 0 || !shouldKeepAudioEffectSessionOpen()) return
    val oldSessionId = audioPolicyHolder.openedAudioSessionId
    if (!audioPolicyHolder.isAudioEffectSessionOpened) {
        Timber.tag(PlaybackConstants.TAG).i(
            "rebindAudioEffectSession: %s -> %d (opening session)",
            oldSessionId,
            newSessionId,
        )
        openAudioEffectSession()
        return
    }
    when (resolveAudioEffectRebindAction(oldSessionId, newSessionId, forceReopen)) {
        AudioEffectRebindAction.NoOp -> {
            Timber.tag(PlaybackConstants.TAG).d(
                "rebindAudioEffectSession: %s -> %d (no-op, already bound)",
                oldSessionId,
                newSessionId,
            )
            val ensureStart = System.nanoTime()
            ensureAudioEffects(newSessionId)
            val ensureMs = (System.nanoTime() - ensureStart) / 1_000_000.0
            Timber.tag("GlitchDiag").d(
                "rebind NoOp ensureAudioEffects ms=%s sessionId=%d oldSessionId=%s t=%d",
                "%.2f".format(Locale.US, ensureMs),
                newSessionId,
                oldSessionId,
                SystemClock.elapsedRealtime(),
            )
        }
        AudioEffectRebindAction.Reopen -> {
            Timber.tag(PlaybackConstants.TAG).i(
                "rebindAudioEffectSession: %s -> %d (force reopen after deck release)",
                oldSessionId,
                newSessionId,
            )
            val ensureStart = System.nanoTime()
            ensureAudioEffects(newSessionId)
            val ensureMs = (System.nanoTime() - ensureStart) / 1_000_000.0
            Timber.tag("GlitchDiag").d(
                "rebind Reopen ensureAudioEffects ms=%s sessionId=%d oldSessionId=%s t=%d",
                "%.2f".format(Locale.US, ensureMs),
                newSessionId,
                oldSessionId,
                SystemClock.elapsedRealtime(),
            )
            val openStart = System.nanoTime()
            val openBefore = SystemClock.elapsedRealtime()
            sendOpenAudioEffectSessionBroadcast(newSessionId)
            val openAfter = SystemClock.elapsedRealtime()
            val openMs = (System.nanoTime() - openStart) / 1_000_000.0
            Timber.tag("GlitchDiag").d(
                "rebind Reopen openBroadcast before=%d after=%d elapsedMs=%s sessionId=%d t=%d",
                openBefore,
                openAfter,
                "%.2f".format(Locale.US, openMs),
                newSessionId,
                SystemClock.elapsedRealtime(),
            )
        }
        AudioEffectRebindAction.CloseAndOpen -> {
            Timber.tag(PlaybackConstants.TAG).i(
                "rebindAudioEffectSession: %s -> %d (rebound)",
                oldSessionId,
                newSessionId,
            )
            if (oldSessionId != null && oldSessionId > 0) {
                val closeStart = System.nanoTime()
                val closeBefore = SystemClock.elapsedRealtime()
                sendCloseAudioEffectSessionBroadcast(oldSessionId)
                val closeAfter = SystemClock.elapsedRealtime()
                val closeMs = (System.nanoTime() - closeStart) / 1_000_000.0
                Timber.tag("GlitchDiag").d(
                    "rebind CloseAndOpen closeBroadcast before=%d after=%d elapsedMs=%s sessionId=%d oldSessionId=%d t=%d",
                    closeBefore,
                    closeAfter,
                    "%.2f".format(Locale.US, closeMs),
                    newSessionId,
                    oldSessionId,
                    SystemClock.elapsedRealtime(),
                )
            }
            audioPolicyHolder.openedAudioSessionId = newSessionId
            val ensureStart = System.nanoTime()
            ensureAudioEffects(newSessionId)
            val ensureMs = (System.nanoTime() - ensureStart) / 1_000_000.0
            Timber.tag("GlitchDiag").d(
                "rebind CloseAndOpen ensureAudioEffects ms=%s sessionId=%d oldSessionId=%s t=%d",
                "%.2f".format(Locale.US, ensureMs),
                newSessionId,
                oldSessionId,
                SystemClock.elapsedRealtime(),
            )
            val openStart = System.nanoTime()
            val openBefore = SystemClock.elapsedRealtime()
            sendOpenAudioEffectSessionBroadcast(newSessionId)
            val openAfter = SystemClock.elapsedRealtime()
            val openMs = (System.nanoTime() - openStart) / 1_000_000.0
            Timber.tag("GlitchDiag").d(
                "rebind CloseAndOpen openBroadcast before=%d after=%d elapsedMs=%s sessionId=%d t=%d",
                openBefore,
                openAfter,
                "%.2f".format(Locale.US, openMs),
                newSessionId,
                SystemClock.elapsedRealtime(),
            )
        }
        AudioEffectRebindAction.Close -> closeAudioEffectSession()
    }
}

internal fun MusicService.sendOpenAudioEffectSessionBroadcast(sessionId: Int) {
    sendBroadcast(
        android.content.Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        },
    )
}

internal fun MusicService.sendCloseAudioEffectSessionBroadcast(sessionId: Int) {
    sendBroadcast(
        android.content.Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
        },
    )
}

internal fun MusicService.currentEffectivePlayerVolume(): Float = calculateEffectivePlayerVolume(playerVolume.value, normalizeFactor.value, audioFocusVolumeFactor.value)

internal fun MusicService.currentEffectivePlayerVolumeForMediaId(mediaId: String): Float {
    val targetNormalizeFactor = if (audioNormalizationEnabled) audioPolicyHolder.audioNormalizationFactorCache[mediaId] ?: 1f else 1f
    return calculateEffectivePlayerVolume(playerVolume.value, targetNormalizeFactor, audioFocusVolumeFactor.value)
}

internal fun MusicService.updateEffectiveVolume(finalVolume: Float) {
    if (!isPlayerInitialized() || !shouldRampEffectiveVolume(finalVolume)) {
        applyEffectiveVolumeImmediately(finalVolume)
        return
    }
    val startVolume = player.volume.takeIf { it.isFinite() }?.coerceIn(0f, maxSafeGainFactor) ?: finalVolume
    val targetVolume = finalVolume.coerceIn(0f, maxSafeGainFactor)
    if (abs(targetVolume - startVolume) <= AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_MIN_DELTA) {
        applyEffectiveVolumeImmediately(targetVolume)
        return
    }
    audioPolicyHolder.effectiveVolumeRampJob?.cancel()
    audioPolicyHolder.effectiveVolumeRampJob = scope.launch {
        val durationMs = if (targetVolume > startVolume) AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_UP_MS else AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_DOWN_MS
        val startedAtMs = android.os.SystemClock.elapsedRealtime()
        while (isActive) {
            val elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAtMs
            val progress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val easedProgress = progress * progress * (3f - (2f * progress))
            val interpolatedVolume = startVolume + ((targetVolume - startVolume) * easedProgress)
            renderEffectiveVolume(interpolatedVolume)
            if (progress >= 1f) break
            delay(AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_FRAME_MS)
        }
        renderEffectiveVolume(targetVolume)
        audioPolicyHolder.effectiveVolumeRampJob = null
    }
}

internal fun MusicService.shouldRampEffectiveVolume(finalVolume: Float): Boolean {
    if (crossfadeState.isCrossfading || crossfadeState.crossfadeHandoffInProgress) return false
    if (!shouldKeepPlaybackAudible()) return false
    if (!finalVolume.isFinite()) return false
    if (player.volume <= AudioPolicyConstants.STUCK_MUTED_VOLUME_EPSILON) return false
    return true
}

internal fun MusicService.applyEffectiveVolumeImmediately(finalVolume: Float = currentEffectivePlayerVolume()) {
    audioPolicyHolder.effectiveVolumeRampJob?.cancel()
    audioPolicyHolder.effectiveVolumeRampJob = null
    val prevVol = localPlayer.volume
    val delta = finalVolume - prevVol
    if (abs(delta) > 0.05f) {
        Timber.tag("GlitchDiag").d(
            "applyEffectiveVolumeImmediately prevVol=%s finalVolume=%s delta=%s isCrossfading=%b crossfadeHandoffInProgress=%b t=%d",
            "%.3f".format(Locale.US, prevVol),
            "%.3f".format(Locale.US, finalVolume),
            "%.3f".format(Locale.US, delta),
            crossfadeState.isCrossfading,
            crossfadeState.crossfadeHandoffInProgress,
            SystemClock.elapsedRealtime(),
        )
    }
    renderEffectiveVolume(finalVolume)
}

internal fun MusicService.renderEffectiveVolume(finalVolume: Float = currentEffectivePlayerVolume()) {
    crossfadeState.crossfadeBaseVolume = finalVolume
    val incomingPlayer = secondaryCrossfadePlayer
    if (crossfadeState.isCrossfading && incomingPlayer != null) {
        val incomingBaseVolume = playerEngineHolder.secondaryCrossfadeTarget?.let { currentEffectivePlayerVolumeForMediaId(it.mediaId) } ?: finalVolume
        crossfadeState.crossfadeIncomingBaseVolume = incomingBaseVolume
        applyCrossfadeVolumes(crossfadeState.crossfadeProgress, finalVolume, incomingBaseVolume, localPlayer, incomingPlayer)
        return
    }
    if (isPlayerInitialized()) player.volume = finalVolume
    incomingPlayer?.volume = 0f
}

internal fun MusicService.applyCrossfadeVolumes(progress: Float, outgoingBaseVolume: Float, incomingBaseVolume: Float, outgoingPlayer: ExoPlayer, incomingPlayer: ExoPlayer) {
    outgoingPlayer.volume = (outgoingBaseVolume * FALL(progress)).coerceIn(0f, maxSafeGainFactor)
    incomingPlayer.volume = (incomingBaseVolume * RISE(progress)).coerceIn(0f, maxSafeGainFactor)
}
