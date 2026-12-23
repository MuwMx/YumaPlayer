/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package re.muwmix.yuma.playback.audio

import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackConstants
import re.muwmix.yuma.playback.crossfade.cancelCrossfade

import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

internal fun MusicService.setupAudioFocusRequest() {
    audioPolicyHolder.audioFocusRequest = AudioManager.AUDIOFOCUS_GAIN.let { _ ->
        AudioManager.AUDIOFOCUS_GAIN
        android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            ).setOnAudioFocusChangeListener { focusChange -> handleAudioFocusChange(focusChange) }
            .setWillPauseWhenDucked(true)
            .setAcceptsDelayedFocusGain(true).build()
    }
}

internal fun MusicService.shouldKeepPlaybackAudible(): Boolean {
    if (!isPlayerInitialized()) return false
    if (player.currentMediaItem == null || !player.playWhenReady) return false
    return player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
}

internal fun MusicService.restoreAudioFocusVolume() {
    audioFocusVolumeFactor.value = 1f
    audioPolicyHolder.hasAudioFocus = true
    audioPolicyHolder.lastAudioFocusState = AudioManager.AUDIOFOCUS_GAIN
}

internal fun MusicService.pauseForAudioFocusLoss(resumeWhenFocusReturns: Boolean) {
    audioFocusVolumeFactor.value = 1f
    audioPolicyHolder.wasPlayingBeforeAudioFocusLoss = resumeWhenFocusReturns && player.playWhenReady
    if (player.playWhenReady) player.pause()
}

internal fun MusicService.ensureAudioFocusForActivePlayback(): Boolean {
    if (!player.playWhenReady) return true
    if (requestAudioFocus()) return true
    pauseForAudioFocusLoss(resumeWhenFocusReturns = true)
    return false
}

internal fun MusicService.handleAudioFocusChange(focusChange: Int) {
    when (focusChange) {
        AudioManager.AUDIOFOCUS_GAIN -> {
            audioPolicyHolder.hasAudioFocus = true
            audioFocusVolumeFactor.value = 1f
            if (audioPolicyHolder.wasPlayingBeforeAudioFocusLoss) { player.play(); audioPolicyHolder.wasPlayingBeforeAudioFocusLoss = false }
            audioPolicyHolder.lastAudioFocusState = focusChange
        }
        AudioManager.AUDIOFOCUS_LOSS -> {
            audioPolicyHolder.hasAudioFocus = false
            pauseForAudioFocusLoss(resumeWhenFocusReturns = false)
            abandonAudioFocus()
            audioPolicyHolder.lastAudioFocusState = focusChange
        }
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
            audioPolicyHolder.hasAudioFocus = false
            pauseForAudioFocusLoss(resumeWhenFocusReturns = true)
            audioPolicyHolder.lastAudioFocusState = focusChange
        }
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
            // Keep playback running at full volume (paired with setWillPauseWhenDucked(true)
            // to opt out of Android's automatic VolumeShaper ducking on transient sounds
            // such as accessibility/navigation button click feedback).
            audioFocusVolumeFactor.value = 1f
            audioPolicyHolder.lastAudioFocusState = focusChange
        }
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> {
            audioPolicyHolder.hasAudioFocus = true
            audioFocusVolumeFactor.value = 1f
            if (audioPolicyHolder.wasPlayingBeforeAudioFocusLoss) { player.play(); audioPolicyHolder.wasPlayingBeforeAudioFocusLoss = false }
            audioPolicyHolder.lastAudioFocusState = focusChange
        }
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
            audioPolicyHolder.hasAudioFocus = true
            audioFocusVolumeFactor.value = 1f
            audioPolicyHolder.lastAudioFocusState = focusChange
        }
    }
}

internal fun MusicService.requestAudioFocus(): Boolean {
    if (audioPolicyHolder.hasAudioFocus) {
        if (audioFocusVolumeFactor.value != 1f || audioPolicyHolder.lastAudioFocusState == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) restoreAudioFocusVolume()
        return true
    }
    audioPolicyHolder.audioFocusRequest?.let { request ->
        val result = audioPolicyHolder.audioManager.requestAudioFocus(request)
        audioPolicyHolder.hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (audioPolicyHolder.hasAudioFocus) restoreAudioFocusVolume()
        return audioPolicyHolder.hasAudioFocus
    }
    return false
}

internal fun MusicService.abandonAudioFocus() {
    if (audioPolicyHolder.hasAudioFocus) {
        audioPolicyHolder.audioFocusRequest?.let { request ->
            audioPolicyHolder.audioManager.abandonAudioFocusRequest(request)
            audioPolicyHolder.hasAudioFocus = false
        }
    }
}

internal fun MusicService.isDeviceMutedNow(): Boolean {
    val streamVolume = runCatching { audioPolicyHolder.audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrElse { error ->
        reportException(error); return player.isDeviceMuted || player.deviceVolume <= 0
    }
    val isStreamMuted = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M &&
        runCatching { audioPolicyHolder.audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrElse { error -> reportException(error); false }
    return isStreamMuted || streamVolume <= 0
}

internal fun MusicService.registerMuteRecoveryObserver() {
    if (audioPolicyHolder.muteRecoveryObserver != null) return
    val observer = object : ContentObserver(Handler(mainLooper)) {
        override fun onChange(selfChange: Boolean) {
            if (audioPolicyHolder.audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0) handleDeviceMuteStateChanged()
        }
    }
    contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, observer)
    audioPolicyHolder.muteRecoveryObserver = observer
}

internal fun MusicService.unregisterMuteRecoveryObserver() {
    audioPolicyHolder.muteRecoveryObserver?.let { contentResolver.unregisterContentObserver(it) }
    audioPolicyHolder.muteRecoveryObserver = null
}

internal fun MusicService.handleDeviceMuteStateChanged(playbackRequestedWhileMuted: Boolean = false) {
    if (!pauseOnDeviceMuteEnabled || isTogetherGuestSession()) {
        wasAutoPausedByDeviceMute = false
        unregisterMuteRecoveryObserver()
        return
    }
    if (isDeviceMutedNow()) {
        if (playbackRequestedWhileMuted && restoreDeviceMusicVolumeForPlayback()) {
            wasAutoPausedByDeviceMute = false
            unregisterMuteRecoveryObserver()
            return
        }
        val canPauseNow = player.currentMediaItem != null && player.playWhenReady && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
        if (canPauseNow) {
            player.pause()
            wasAutoPausedByDeviceMute = true
            registerMuteRecoveryObserver()
            if (playbackRequestedWhileMuted) showDeviceMutePlaybackNotice()
        }
        return
    }
    unregisterMuteRecoveryObserver()
    if (!wasAutoPausedByDeviceMute) return
    wasAutoPausedByDeviceMute = false
    val canResumeNow = player.currentMediaItem != null && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
    if (canResumeNow) player.play()
}

internal fun MusicService.restoreDeviceMusicVolumeForPlayback(): Boolean {
    val recoveryPercent = deviceMutePlaybackRecoveryVolumePercent.coerceIn(0, 100)
    if (recoveryPercent <= 0) return false
    val maxVolume = audioPolicyHolder.audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (maxVolume <= 0) return false
    val targetVolume = kotlin.math.ceil(maxVolume * (recoveryPercent / 100.0)).toInt().coerceIn(1, maxVolume)
    return runCatching {
        audioPolicyHolder.audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
        audioPolicyHolder.audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }.getOrElse { reportException(it); false }
}

internal fun MusicService.showDeviceMutePlaybackNotice() {
    val now = android.os.SystemClock.elapsedRealtime()
    if (now - audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs < AudioPolicyConstants.DEVICE_MUTE_PLAYBACK_NOTICE_INTERVAL_MS) return
    audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs = now
    scope.launch(re.muwmix.yuma.extensions.SilentHandler) {
        android.widget.Toast.makeText(this@showDeviceMutePlaybackNotice, re.muwmix.yuma.R.string.device_volume_zero_playback_paused, android.widget.Toast.LENGTH_SHORT).show()
    }
}

internal fun MusicService.isTogetherGuestSession(): Boolean {
    val joined = togetherSessionState.value as? re.muwmix.yuma.together.TogetherSessionState.Joined
    return joined?.role is re.muwmix.yuma.together.TogetherRole.Guest
}

internal fun MusicService.ensureAudiblePlaybackVolume(reason: String) {
    if (!isPlayerInitialized()) return
    if (crossfadeState.isCrossfading || crossfadeState.crossfadeHandoffInProgress) return
    if (!shouldKeepPlaybackAudible()) return
    if (playerVolume.value <= 0f) return
    val expectedVolume = currentEffectivePlayerVolume()
    if (expectedVolume <= AudioPolicyConstants.MIN_AUDIBLE_EFFECTIVE_VOLUME) return
    if (player.volume > AudioPolicyConstants.STUCK_MUTED_VOLUME_EPSILON) return
    Timber.tag(PlaybackConstants.TAG).w("Restoring muted primary player volume during active playback: reason=%s expected=%s actual=%s", reason, expectedVolume, player.volume)
    applyEffectiveVolumeImmediately(expectedVolume)
}

internal fun MusicService.updateAudiblePlaybackRecovery() {
    if (!isPlayerInitialized() || !shouldKeepPlaybackAudible()) {
        audioPolicyHolder.audiblePlaybackRecoveryJob?.cancel()
        audioPolicyHolder.audiblePlaybackRecoveryJob = null
        return
    }
    if (audioPolicyHolder.audiblePlaybackRecoveryJob?.isActive == true) return
    audioPolicyHolder.audiblePlaybackRecoveryJob = scope.launch {
        while (isActive && shouldKeepPlaybackAudible()) {
            ensureAudiblePlaybackVolume("watchdog")
            delay(AudioPolicyConstants.AUDIBLE_PLAYBACK_VOLUME_CHECK_MS.milliseconds)
        }
        audioPolicyHolder.audiblePlaybackRecoveryJob = null
    }
}

internal fun MusicService.onAudioOutputDeviceChanged() {
    if (!isPlayerInitialized()) return
    val outputSignature = currentAudioOutputDeviceSignature()
    if (outputSignature == audioPolicyHolder.lastAudioOutputDeviceSignature) return
    audioPolicyHolder.lastAudioOutputDeviceSignature = outputSignature
    cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
    player.setAudioAttributes(playbackAudioAttributes(), false)
    audioPolicyHolder.audioRouteRecoveryJob?.cancel()
    audioPolicyHolder.audioRouteRecoveryJob = scope.launch {
        delay(AudioPolicyConstants.AUDIO_ROUTE_CHANGE_DEBOUNCE_MS.milliseconds)
        recoverAudioRouteAfterDeviceChange()
    }
}

internal suspend fun MusicService.recoverAudioRouteAfterDeviceChange() {
    if (!isPlayerInitialized()) return
    rebindAudioEffectsAfterRouteChange()
}

internal suspend fun MusicService.rebindAudioEffectsAfterRouteChange() {
    if (!audioPolicyHolder.isAudioEffectSessionOpened) return
    closeAudioEffectSession()
    if (!player.playWhenReady) return
    delay(AudioPolicyConstants.AUDIO_EFFECT_ROUTE_REBIND_DELAY_MS.milliseconds)
    openAudioEffectSession()
}


internal fun MusicService.currentAudioOutputDeviceSignature(): String = runCatching {
    audioPolicyHolder.audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).asSequence().filter { it.isSink }.sortedWith(
        compareBy<android.media.AudioDeviceInfo>({ it.type }, { it.id }, { it.productName?.toString().orEmpty() })
    ).joinToString(separator = "|") { device -> "${device.type}:${device.id}:${device.productName?.toString().orEmpty()}" }
}.getOrDefault("")

internal fun playbackAudioAttributes(): androidx.media3.common.AudioAttributes = androidx.media3.common.AudioAttributes.Builder()
    .setUsage(androidx.media3.common.C.USAGE_MEDIA).setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC)
    .setAllowedCapturePolicy(androidx.media3.common.C.ALLOW_CAPTURE_BY_ALL).build()

internal fun MusicService.isPlayerInitialized(): Boolean = try { player; true } catch (_: UninitializedPropertyAccessException) { false }
