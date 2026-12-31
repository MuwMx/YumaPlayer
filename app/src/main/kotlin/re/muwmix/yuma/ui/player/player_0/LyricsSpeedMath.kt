/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

internal fun effectivePlaybackSpeed(playerSpeed: Float, varispeedSpeed: Float = 1.0f): Float {
    val safePlayerSpeed = if (playerSpeed.isFinite() && playerSpeed > 0f) playerSpeed else 1.0f
    val safeVarispeedSpeed = if (varispeedSpeed.isFinite() && varispeedSpeed > 0f) varispeedSpeed else 1.0f
    return safePlayerSpeed * safeVarispeedSpeed
}

internal fun interpolateLyricsProgressMs(
    anchorMs: Long,
    elapsedNanos: Long,
    playbackSpeed: Float,
): Long {
    if (elapsedNanos !in 0L..1_000_000_000L) return anchorMs
    val safeSpeed = if (playbackSpeed.isFinite() && playbackSpeed > 0f) playbackSpeed else 1f
    return anchorMs + ((elapsedNanos / 1_000_000.0) * safeSpeed).toLong()
}
