/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.playback.queue

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline

internal fun findNextNonDislikedIndex(
    timeline: Timeline,
    startIndex: Int,
    mediaItemCount: Int,
    repeatMode: Int,
    shuffleModeEnabled: Boolean,
    getMediaIdAt: (Int) -> String?,
    isDisliked: (String) -> Boolean,
    isSkippedAt: (Int) -> Boolean = { false },
): Int? {
    if (timeline.isEmpty || mediaItemCount <= 0) return null
    val effectiveRepeatMode = if (repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else repeatMode
    var candidateIndex =
        if (startIndex in 0 until mediaItemCount) {
            timeline.getNextWindowIndex(startIndex, effectiveRepeatMode, shuffleModeEnabled)
        } else {
            timeline.getFirstWindowIndex(shuffleModeEnabled)
        }
    val visited = HashSet<Int>(mediaItemCount)
    if (startIndex in 0 until mediaItemCount) {
        visited.add(startIndex)
    }
    var steps = 0
    while (candidateIndex != C.INDEX_UNSET &&
        candidateIndex in 0 until mediaItemCount &&
        steps < mediaItemCount &&
        visited.add(candidateIndex)
    ) {
        val candidateId = getMediaIdAt(candidateIndex)
        if (candidateId != null && !isDisliked(candidateId) && !isSkippedAt(candidateIndex)) {
            return candidateIndex
        }
        candidateIndex = timeline.getNextWindowIndex(candidateIndex, effectiveRepeatMode, shuffleModeEnabled)
        steps++
    }
    return null
}
