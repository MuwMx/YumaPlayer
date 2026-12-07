/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.spotify

import kotlinx.coroutines.runBlocking
import moe.rukamori.archivetune.models.MediaMetadata
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SpotifyPlaceholdersRecoveryTest {
    private val placeholderId = "spotify:1CrBs9cviVrhY042pJfxJd"
    private val cleanSpotifyId = "1CrBs9cviVrhY042pJfxJd"

    @Before
    fun setUp() {
        SpotifyPlaceholders.clearMetadataForTesting(placeholderId)
    }

    @After
    fun tearDown() {
        SpotifyPlaceholders.resetRemoteMetadataFetcher()
        SpotifyPlaceholders.clearMetadataForTesting(placeholderId)
    }

    @Test
    fun recoversMissingPlaceholderMetadataFromRemoteAndCachesIt() =
        runBlocking {
            val expected =
                MediaMetadata(
                    id = placeholderId,
                    title = "Recovered Track",
                    artists = listOf(MediaMetadata.Artist(id = "spotify:artist:1", name = "Artist")),
                    duration = 210,
                )
            var fetchCalls = 0
            var receivedId: String? = null
            SpotifyPlaceholders.remoteMetadataFetcher = { id ->
                fetchCalls++
                receivedId = id
                expected
            }

            val first = SpotifyPlaceholders.lookupOrRecoverMetadata(placeholderId, database = null)
            val second = SpotifyPlaceholders.lookupOrRecoverMetadata(placeholderId, database = null)

            assertEquals(expected, first)
            assertEquals(expected, second)
            assertEquals(cleanSpotifyId, receivedId)
            assertEquals(1, fetchCalls)
        }
}
