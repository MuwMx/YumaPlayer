/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import androidx.media3.common.PlaybackException

internal object AdaptiveVideoCap {
    const val SMALLEST_STEP_DOWN = 360
    const val DROPPED_FRAMES_TO_STEP_DOWN = 20
    const val DROPPED_WINDOW_MS = 8_000L

    @Volatile
    var maxLines: Int = Int.MAX_VALUE

    fun shouldStepDownForDrops(droppedFrames: Int, elapsedMs: Long): Boolean =
        droppedFrames >= DROPPED_FRAMES_TO_STEP_DOWN && elapsedMs in 1..DROPPED_WINDOW_MS

    fun nextSmallerSize(sizes: List<Int>, currentLines: Int): Int? =
        sizes.filter { it in SMALLEST_STEP_DOWN until currentLines }.maxOrNull()

    fun isDecoderError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
}
