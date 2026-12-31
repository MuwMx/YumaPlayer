/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.crossfade

import androidx.media3.common.PlaybackParameters
import re.muwmix.yuma.audiodsp.VarispeedEffect
import re.muwmix.yuma.audiodsp.VarispeedEffectsAudioProcessor
import re.muwmix.yuma.audiodsp.VarispeedEffectsState

internal fun beatmatchPlaybackParameters(
    userParams: PlaybackParameters,
    incomingTempoRatio: Float,
): PlaybackParameters {
    val userSpeed = userParams.speed.takeIf { it.isFinite() && it > 0f } ?: 1f
    val tempoRatio = incomingTempoRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    return PlaybackParameters((userSpeed * tempoRatio).coerceIn(0.25f, 4f), userParams.pitch)
}

internal fun effectiveDeckSpeed(playerSpeed: Float, varispeedSpeed: Float): Float {
    val player = playerSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
    val varispeed = varispeedSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
    val product = player * varispeed
    val safe = if (product.isFinite() && product > 0f) product else 1f
    return safe.coerceAtLeast(0.01f)
}

internal fun mediaToWallClockMs(mediaRemainingMs: Long, effectiveSpeed: Float): Long =
    (mediaRemainingMs.coerceAtLeast(0L) / effectiveDeckSpeed(effectiveSpeed, 1f)).toLong()

internal fun requiredBufferedMediaMs(minWallBufferedMs: Long, effectiveSpeed: Float): Long =
    (minWallBufferedMs.coerceAtLeast(0L) * effectiveDeckSpeed(effectiveSpeed, 1f)).toLong()

internal fun pinOutgoingVarispeedForTrackChange(
    outgoing: VarispeedEffectsAudioProcessor?,
    incoming: VarispeedEffectsAudioProcessor?,
    currentEffect: VarispeedEffect,
    nextMediaId: String?,
) {
    outgoing?.pinnedEffect = currentEffect
    incoming?.pinnedEffect = null
    VarispeedEffectsState.onTrackChanged(nextMediaId)
}
