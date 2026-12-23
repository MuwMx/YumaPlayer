// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack

class SpotifyRecommendationEngineTest {

    @Test
    fun `selects fresh, weekly top, and forgotten seeds`() {
        val now = 100L * DAY_MS
        val records =
            listOf(
                listen("fresh-1", now - 1_000L, playTimeMs = 200_000L, hour = 10),
                listen("fresh-2", now - 2_000L, playTimeMs = 200_000L, hour = 10),
                listen("fresh-3", now - 3_000L, playTimeMs = 200_000L, hour = 10),
                listen("fresh-4", now - 4_000L, playTimeMs = 200_000L, hour = 10),
                listen("weekly", now - 2 * DAY_MS, playTimeMs = 900_000L, hour = 10),
                listen("weekly", now - 2 * DAY_MS + 1L, playTimeMs = 900_000L, hour = 10),
                listen("old", now - 40 * DAY_MS, playTimeMs = 200_000L, hour = 10),
            )
        val liked = listOf("liked-old", "fresh-1")

        val seeds =
            selectRecommendationSeeds(
                records = records,
                likedSpotifyIds = liked,
                nowMs = now,
                currentHour = 10,
                randomSeed = 42L,
            )

        assertEquals(listOf("fresh-1", "fresh-2", "fresh-3"), seeds.freshSeedIds)
        assertEquals("weekly", seeds.weeklyTopSeedId)
        assertTrue(seeds.forgottenSeedId in setOf("liked-old", "old"))
        assertEquals(TimeOfDayBucket.MORNING, seeds.timeOfDayBucket)
    }

    @Test
    fun `forgotten seed excludes tracks played within last 30 days`() {
        val now = 100L * DAY_MS
        val records =
            listOf(
                listen("recent-liked", now - 1 * DAY_MS, playTimeMs = 200_000L, hour = 10),
            )

        val seeds =
            selectRecommendationSeeds(
                records = records,
                likedSpotifyIds = listOf("recent-liked"),
                nowMs = now,
                currentHour = 10,
                randomSeed = 1L,
            )

        assertNull(seeds.forgottenSeedId)
    }

    @Test
    fun `incomplete listens are excluded from seeds`() {
        val now = 100L * DAY_MS
        val records =
            listOf(
                listen("short-1", now - 1_000L, playTimeMs = 100_000L, hour = 10, durationSec = 200),
                listen("short-2", now - 2_000L, playTimeMs = 59_000L, hour = 10, durationSec = 0),
                listen("complete", now - 3_000L, playTimeMs = 120_000L, hour = 10, durationSec = 200),
            )

        val seeds =
            selectRecommendationSeeds(
                records = records,
                likedSpotifyIds = emptyList(),
                nowMs = now,
                currentHour = 10,
                randomSeed = 1L,
            )

        assertEquals(listOf("complete"), seeds.freshSeedIds)
        assertEquals("complete", seeds.weeklyTopSeedId)
    }

    @Test
    fun `time of day bucket maps hours and selects top track in bucket`() {
        assertEquals(TimeOfDayBucket.MORNING, timeOfDayBucketForHour(5))
        assertEquals(TimeOfDayBucket.MORNING, timeOfDayBucketForHour(11))
        assertEquals(TimeOfDayBucket.DAY, timeOfDayBucketForHour(12))
        assertEquals(TimeOfDayBucket.DAY, timeOfDayBucketForHour(16))
        assertEquals(TimeOfDayBucket.EVENING, timeOfDayBucketForHour(17))
        assertEquals(TimeOfDayBucket.EVENING, timeOfDayBucketForHour(22))
        assertEquals(TimeOfDayBucket.NIGHT, timeOfDayBucketForHour(23))
        assertEquals(TimeOfDayBucket.NIGHT, timeOfDayBucketForHour(4))

        val now = 100L * DAY_MS
        val records =
            listOf(
                listen("night-long", now - 1_000L, playTimeMs = 800_000L, hour = 23),
                listen("evening-short", now - 2_000L, playTimeMs = 200_000L, hour = 19),
                listen("evening-top", now - 3_000L, playTimeMs = 500_000L, hour = 19),
            )

        val seeds =
            selectRecommendationSeeds(
                records = records,
                likedSpotifyIds = emptyList(),
                nowMs = now,
                currentHour = 20,
                randomSeed = 1L,
            )

        assertEquals(TimeOfDayBucket.EVENING, seeds.timeOfDayBucket)
        assertEquals("evening-top", seeds.timeOfDaySeedId)
    }

    @Test
    fun `deduplicates by id, normalized title-artist, and honors exclusions`() {
        val candidates =
            listOf(
                track("id-1", "Song One", "Artist A"),
                track("id-1", "Song One", "Artist A"),
                track("id-2", "  song one! ", "Artist A"),
                track("id-3", "Blocked", "Artist B"),
                track("id-4", "Normalized Block", "Artist C"),
                track("id-5", "Different", "Artist D"),
                track("id-6", "Extra", "Artist E"),
            )

        val result =
            deduplicateRecommendationTracks(
                candidates = candidates,
                excludedIds = setOf("id-3"),
                excludedNormalizedKeys = setOf("normalized block|artist c"),
                limit = 3,
            )

        assertEquals(listOf("id-1", "id-5", "id-6"), result.map { it.id })
    }

    @Test
    fun `refresh policy triggers on missing cache, ttl, or completed listens`() {
        val now = 10 * MIX_CACHE_TTL_MS

        assertTrue(shouldRefreshInspiredMix(cachedAtMs = 0L, nowMs = now, completedCountSinceCache = 0))
        assertTrue(
            shouldRefreshInspiredMix(
                cachedAtMs = now - MIX_CACHE_TTL_MS,
                nowMs = now,
                completedCountSinceCache = 0,
            ),
        )
        assertTrue(
            shouldRefreshInspiredMix(
                cachedAtMs = now - 1_000L,
                nowMs = now,
                completedCountSinceCache = 3,
            ),
        )
        assertFalse(
            shouldRefreshInspiredMix(
                cachedAtMs = now - 1_000L,
                nowMs = now,
                completedCountSinceCache = 2,
            ),
        )
    }

    private fun listen(
        id: String,
        timestampMs: Long,
        playTimeMs: Long,
        hour: Int,
        durationSec: Int = 200,
    ) = LocalListenRecord(
        songId = "song-$id",
        spotifyTrackId = id,
        timestampMs = timestampMs,
        playTimeMs = playTimeMs,
        durationSec = durationSec,
        hourOfDay = hour,
    )

    private fun track(id: String, name: String, artist: String) =
        SpotifyTrack(
            id = id,
            name = name,
            artists = listOf(SpotifySimpleArtist(name = artist)),
        )

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
