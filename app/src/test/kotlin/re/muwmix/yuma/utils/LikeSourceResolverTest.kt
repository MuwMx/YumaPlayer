// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LikeSourceResolverTest {
    @Test
    fun isSpotifyIdRejectsYoutubeAndLocalIds() {
        assertFalse(LikeSourceResolver.isSpotifyId("dQw4w9WgXcQ"))
        assertFalse(LikeSourceResolver.isSpotifyId("local-abc123"))
        assertFalse(LikeSourceResolver.isSpotifyId("4iV5W9uYEdYUVa79Axb7Rh", isLocal = true))
        assertFalse(LikeSourceResolver.isSpotifyId(null))
        assertFalse(LikeSourceResolver.isSpotifyId(""))
    }

    @Test
    fun isSpotifyIdAcceptsSpotifyTrackIdsAndUris() {
        assertTrue(LikeSourceResolver.isSpotifyId("4iV5W9uYEdYUVa79Axb7Rh"))
        assertTrue(LikeSourceResolver.isSpotifyId("spotify:track:4iV5W9uYEdYUVa79Axb7Rh"))
    }
}
