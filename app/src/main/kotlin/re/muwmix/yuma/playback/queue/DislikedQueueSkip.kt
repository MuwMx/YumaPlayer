/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.queue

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
): Int? =
    findNonDislikedIndex(
        timeline = timeline,
        startIndex = startIndex,
        mediaItemCount = mediaItemCount,
        repeatMode = repeatMode,
        shuffleModeEnabled = shuffleModeEnabled,
        getMediaIdAt = getMediaIdAt,
        isDisliked = isDisliked,
        isSkippedAt = isSkippedAt,
        stepFrom = { index, effectiveRepeatMode ->
            timeline.getNextWindowIndex(index, effectiveRepeatMode, shuffleModeEnabled)
        },
        fallbackIndex = { timeline.getFirstWindowIndex(shuffleModeEnabled) },
    )

internal fun findPreviousNonDislikedIndex(
    timeline: Timeline,
    startIndex: Int,
    mediaItemCount: Int,
    repeatMode: Int,
    shuffleModeEnabled: Boolean,
    getMediaIdAt: (Int) -> String?,
    isDisliked: (String) -> Boolean,
    isSkippedAt: (Int) -> Boolean = { false },
): Int? =
    findNonDislikedIndex(
        timeline = timeline,
        startIndex = startIndex,
        mediaItemCount = mediaItemCount,
        repeatMode = repeatMode,
        shuffleModeEnabled = shuffleModeEnabled,
        getMediaIdAt = getMediaIdAt,
        isDisliked = isDisliked,
        isSkippedAt = isSkippedAt,
        stepFrom = { index, effectiveRepeatMode ->
            timeline.getPreviousWindowIndex(index, effectiveRepeatMode, shuffleModeEnabled)
        },
        fallbackIndex = { timeline.getLastWindowIndex(shuffleModeEnabled) },
    )

private fun findNonDislikedIndex(
    timeline: Timeline,
    startIndex: Int,
    mediaItemCount: Int,
    repeatMode: Int,
    shuffleModeEnabled: Boolean,
    getMediaIdAt: (Int) -> String?,
    isDisliked: (String) -> Boolean,
    isSkippedAt: (Int) -> Boolean,
    stepFrom: (index: Int, effectiveRepeatMode: Int) -> Int,
    fallbackIndex: () -> Int,
): Int? {
    if (timeline.isEmpty || mediaItemCount <= 0) return null
    val effectiveRepeatMode = if (repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else repeatMode
    var candidateIndex =
        if (startIndex in 0 until mediaItemCount) {
            stepFrom(startIndex, effectiveRepeatMode)
        } else {
            fallbackIndex()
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
        candidateIndex = stepFrom(candidateIndex, effectiveRepeatMode)
        steps++
    }
    return null
}
