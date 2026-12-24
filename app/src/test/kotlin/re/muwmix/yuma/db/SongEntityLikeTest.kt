/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.db

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.db.entities.SongEntity
import java.time.LocalDateTime

class SongEntityLikeTest {

    private fun song(
        liked: Boolean = false,
        likedYtm: Boolean = false,
        likedSpotify: Boolean = false,
        likedDate: LocalDateTime? = null,
        inLibrary: LocalDateTime? = null,
    ) = SongEntity(
        id = "track_1",
        title = "Track One",
        liked = liked,
        likedYtm = likedYtm,
        likedSpotify = likedSpotify,
        likedDate = likedDate,
        inLibrary = inLibrary,
    )

    @Test
    fun `unliked song toggle YTM sets only YTM`() {
        val result = song().localToggleLike(LikeSource.YTM)

        assertTrue(result.likedYtm)
        assertFalse(result.likedSpotify)
        assertTrue(result.liked)
        assertNotNull(result.likedDate)
        assertNotNull(result.inLibrary)
    }

    @Test
    fun `unliked song toggle Spotify sets only Spotify`() {
        val result = song().localToggleLike(LikeSource.SPOTIFY)

        assertFalse(result.likedYtm)
        assertTrue(result.likedSpotify)
        assertTrue(result.liked)
        assertNotNull(result.likedDate)
        assertNotNull(result.inLibrary)
    }

    @Test
    fun `unliked Spotify song toggle with mirroring off persists effective local like`() {
        val result = song().localToggleLike(LikeSource.SPOTIFY, syncSpotifyLikes = false)

        assertTrue(result.likedYtm)
        assertTrue(result.likedSpotify)
        assertTrue(result.liked)
        assertNotNull(result.likedDate)
        assertNotNull(result.inLibrary)
        assertTrue(result.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = false, source = LikeSource.SPOTIFY))
    }

    @Test
    fun `liked Spotify song toggle with mirroring off clears local like flags`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = true,
            likedSpotify = true,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.SPOTIFY, syncSpotifyLikes = false)

        assertFalse(result.likedYtm)
        assertFalse(result.likedSpotify)
        assertFalse(result.liked)
        assertNull(result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `liked only on YTM toggle YTM clears YTM and liked`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = true,
            likedSpotify = false,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.YTM)

        assertFalse(result.likedYtm)
        assertFalse(result.likedSpotify)
        assertFalse(result.liked)
        assertNull(result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `liked only on YTM toggle Spotify sets Spotify and leaves YTM true`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = true,
            likedSpotify = false,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.SPOTIFY)

        assertTrue(result.likedYtm)
        assertTrue(result.likedSpotify)
        assertTrue(result.liked)
        assertEquals(now, result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `liked only on Spotify toggle Spotify clears Spotify and liked`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = false,
            likedSpotify = true,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.SPOTIFY)

        assertFalse(result.likedYtm)
        assertFalse(result.likedSpotify)
        assertFalse(result.liked)
        assertNull(result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `liked only on Spotify toggle YTM sets YTM and leaves Spotify true`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = false,
            likedSpotify = true,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.YTM)

        assertTrue(result.likedYtm)
        assertTrue(result.likedSpotify)
        assertTrue(result.liked)
        assertEquals(now, result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `liked on both toggle YTM clears only YTM`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = true,
            likedSpotify = true,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.YTM)

        assertFalse(result.likedYtm)
        assertTrue(result.likedSpotify)
        assertTrue(result.liked)
        assertEquals(now, result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `liked on both toggle Spotify clears only Spotify`() {
        val now = LocalDateTime.now()
        val result = song(
            liked = true,
            likedYtm = true,
            likedSpotify = true,
            likedDate = now,
            inLibrary = now,
        ).localToggleLike(LikeSource.SPOTIFY)

        assertTrue(result.likedYtm)
        assertFalse(result.likedSpotify)
        assertTrue(result.liked)
        assertEquals(now, result.likedDate)
        assertEquals(now, result.inLibrary)
    }

    @Test
    fun `effectiveLiked returns likedSpotify only when both flags are true`() {
        val ytmOnly = song(liked = true, likedYtm = true, likedSpotify = false)
        val spotifyOnly = song(liked = true, likedYtm = false, likedSpotify = true)

        assertTrue(spotifyOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true))
        assertFalse(ytmOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true))

        assertTrue(ytmOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = false))
        assertFalse(spotifyOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = false))

        assertTrue(ytmOnly.effectiveLiked(useSpotifyHome = false, syncSpotifyLikes = true))
        assertFalse(spotifyOnly.effectiveLiked(useSpotifyHome = false, syncSpotifyLikes = true))

        assertTrue(ytmOnly.effectiveLiked(useSpotifyHome = false, syncSpotifyLikes = false))
        assertFalse(spotifyOnly.effectiveLiked(useSpotifyHome = false, syncSpotifyLikes = false))
    }

    @Test
    fun `effectiveLiked with LikeSource YTM returns likedYtm regardless of Spotify flags`() {
        val ytmOnly = song(liked = true, likedYtm = true, likedSpotify = false)
        val spotifyOnly = song(liked = true, likedYtm = false, likedSpotify = true)

        assertTrue(ytmOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true, source = LikeSource.YTM))
        assertFalse(spotifyOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true, source = LikeSource.YTM))
        assertTrue(ytmOnly.effectiveLiked(useSpotifyHome = false, syncSpotifyLikes = false, source = LikeSource.YTM))
    }

    @Test
    fun `effectiveLiked with LikeSource SPOTIFY respects Spotify flags and unliking both`() {
        val ytmOnly = song(liked = true, likedYtm = true, likedSpotify = false)
        val spotifyOnly = song(liked = true, likedYtm = false, likedSpotify = true)
        val both = song(liked = true, likedYtm = true, likedSpotify = true)

        assertTrue(spotifyOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true, source = LikeSource.SPOTIFY))
        assertFalse(ytmOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true, source = LikeSource.SPOTIFY))
        assertTrue(ytmOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = false, source = LikeSource.SPOTIFY))
        assertFalse(spotifyOnly.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = false, source = LikeSource.SPOTIFY))

        val afterSpotifyUnlike = both.localToggleLike(LikeSource.SPOTIFY)
        assertTrue(afterSpotifyUnlike.likedYtm)
        assertFalse(afterSpotifyUnlike.likedSpotify)
        assertFalse(afterSpotifyUnlike.effectiveLiked(useSpotifyHome = true, syncSpotifyLikes = true, source = LikeSource.SPOTIFY))
    }
}
