// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.spotify.models.SpotifyTrack

class SpotifyLikedCachePolicyTest {
    private val ttlMs = 30L * 60L * 1000L
    private val nowMs = 1_000_000_000L
    private val freshAtMs = nowMs - ttlMs + 1_000L
    private val tracks = listOf(track("track-1"), track("track-2"))

    @Test
    fun emptyCacheForcesRefresh() {
        assertTrue(shouldRefreshLikedSongs(emptyList(), freshAtMs, nowMs, 0, null, ttlMs))
    }

    @Test
    fun missingTimestampForcesRefresh() {
        assertTrue(shouldRefreshLikedSongs(tracks, 0L, nowMs, 2, "track-1", ttlMs))
    }

    @Test
    fun expiredTtlForcesRefresh() {
        assertTrue(shouldRefreshLikedSongs(tracks, nowMs - ttlMs, nowMs, 2, "track-1", ttlMs))
        assertTrue(shouldRefreshLikedSongs(tracks, nowMs - ttlMs - 1L, nowMs, 2, "track-1", ttlMs))
    }

    @Test
    fun serverTotalMismatchForcesRefresh() {
        assertTrue(shouldRefreshLikedSongs(tracks, freshAtMs, nowMs, 3, "track-1", ttlMs))
        assertTrue(shouldRefreshLikedSongs(tracks, freshAtMs, nowMs, 0, "track-1", ttlMs))
    }

    @Test
    fun serverHeadMismatchForcesRefresh() {
        assertTrue(shouldRefreshLikedSongs(tracks, freshAtMs, nowMs, 2, "track-9", ttlMs))
    }

    @Test
    fun matchingFreshCacheSkipsRefresh() {
        assertFalse(shouldRefreshLikedSongs(tracks, freshAtMs, nowMs, 2, "track-1", ttlMs))
    }

    @Test
    fun unavailableServerSignalsDoNotForceRefresh() {
        assertFalse(shouldRefreshLikedSongs(tracks, freshAtMs, nowMs, null, null, ttlMs))
    }

    private fun track(id: String) = SpotifyTrack(id = id, name = "Song $id", durationMs = 180_000)
}
