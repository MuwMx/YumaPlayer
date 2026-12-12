/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.queue

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DislikedQueueSkipTest {
    private fun linearTimeline(windowCount: Int): Timeline {
        val timeline = mockk<Timeline>()
        every { timeline.isEmpty } returns (windowCount <= 0)
        every { timeline.windowCount } returns windowCount
        every { timeline.getFirstWindowIndex(false) } returns if (windowCount > 0) 0 else C.INDEX_UNSET
        every { timeline.getLastWindowIndex(false) } returns if (windowCount > 0) windowCount - 1 else C.INDEX_UNSET
        every { timeline.getPreviousWindowIndex(any(), Player.REPEAT_MODE_OFF, false) } answers {
            val idx = firstArg<Int>()
            if (idx > 0) idx - 1 else C.INDEX_UNSET
        }
        every { timeline.getPreviousWindowIndex(any(), Player.REPEAT_MODE_ALL, false) } answers {
            val idx = firstArg<Int>()
            if (windowCount <= 0) C.INDEX_UNSET else if (idx > 0) idx - 1 else windowCount - 1
        }
        return timeline
    }

    @Test
    fun `findPreviousNonDislikedIndex skips disliked and ai-skipped tracks to earlier valid track`() {
        val mediaIds = listOf("a", "b_disliked", "c_ai", "d_disliked", "e")
        val disliked = setOf("b_disliked", "d_disliked")
        val aiSkipped = setOf(2)

        val result =
            findPreviousNonDislikedIndex(
                timeline = linearTimeline(mediaIds.size),
                startIndex = 3,
                mediaItemCount = mediaIds.size,
                repeatMode = Player.REPEAT_MODE_OFF,
                shuffleModeEnabled = false,
                getMediaIdAt = { idx -> mediaIds.getOrNull(idx) },
                isDisliked = { id -> id in disliked },
                isSkippedAt = { idx -> idx in aiSkipped },
            )

        assertEquals(0, result)
    }

    @Test
    fun `findPreviousNonDislikedIndex returns null with REPEAT_MODE_OFF when no earlier valid track exists`() {
        val mediaIds = listOf("a_disliked", "b_ai", "c_valid")
        val disliked = setOf("a_disliked")
        val aiSkipped = setOf(1)

        val result =
            findPreviousNonDislikedIndex(
                timeline = linearTimeline(mediaIds.size),
                startIndex = 1,
                mediaItemCount = mediaIds.size,
                repeatMode = Player.REPEAT_MODE_OFF,
                shuffleModeEnabled = false,
                getMediaIdAt = { idx -> mediaIds.getOrNull(idx) },
                isDisliked = { id -> id in disliked },
                isSkippedAt = { idx -> idx in aiSkipped },
            )

        assertNull(result)
    }

    @Test
    fun `findPreviousNonDislikedIndex wraps around with REPEAT_MODE_ALL`() {
        val mediaIds = listOf("a_disliked", "b_disliked", "c_valid", "d_disliked")
        val disliked = setOf("a_disliked", "b_disliked", "d_disliked")

        val result =
            findPreviousNonDislikedIndex(
                timeline = linearTimeline(mediaIds.size),
                startIndex = 1,
                mediaItemCount = mediaIds.size,
                repeatMode = Player.REPEAT_MODE_ALL,
                shuffleModeEnabled = false,
                getMediaIdAt = { idx -> mediaIds.getOrNull(idx) },
                isDisliked = { id -> id in disliked },
            )

        assertEquals(2, result)
    }
}
