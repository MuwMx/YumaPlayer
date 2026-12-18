/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.playback.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint

class MusicVideoMatcherTest {
    private fun videoEndpoint(
        videoId: String,
        musicVideoType: String = WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.MUSIC_VIDEO_TYPE_UGC,
    ): WatchEndpoint =
        WatchEndpoint(
            videoId = videoId,
            watchEndpointMusicSupportedConfigs =
                WatchEndpoint.WatchEndpointMusicSupportedConfigs(
                    watchEndpointMusicConfig =
                        WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig(
                            musicVideoType = musicVideoType,
                        ),
                ),
        )

    private fun candidateVideo(
        id: String,
        title: String,
        artist: String = "bxkq",
        duration: Int = 140,
        musicVideoType: String = WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.MUSIC_VIDEO_TYPE_UGC,
    ): SongItem =
        SongItem(
            id = id,
            title = title,
            artists = listOf(Artist(artist, null)),
            duration = duration,
            thumbnail = "",
            endpoint = videoEndpoint(id, musicVideoType),
        )

    @Test
    fun `TE PIENSO (Super Slowed) does not match TE PERDI (Super Slowed) by same artist`() {
        val falsePositiveCandidate =
            candidateVideo(
                id = "vid_te_perdi",
                title = "TE PERDI (Super Slowed)",
                artist = "bxkq",
            )
        val prefixedCandidate =
            candidateVideo(
                id = "vid_te_perdi_prefixed",
                title = "bxkq - TE PERDI (Super Slowed)",
                artist = "bxkq",
            )

        val match =
            MusicVideoMatcher.findBestMatch(
                trackTitle = "TE PIENSO (Super Slowed)",
                trackArtists = listOf("bxkq"),
                trackDurationSec = 140,
                candidates = listOf(falsePositiveCandidate, prefixedCandidate),
                requireOfficialMusicVideo = false,
            )

        assertNull(match)
    }

    @Test
    fun `TE PIENSO (Super Slowed) matches TE PIENSO (Super Slowed) by same artist`() {
        val wrongSong =
            candidateVideo(
                id = "vid_te_perdi",
                title = "TE PERDI (Super Slowed)",
                artist = "bxkq",
            )
        val exactSong =
            candidateVideo(
                id = "vid_te_pienso",
                title = "TE PIENSO (Super Slowed)",
                artist = "bxkq",
            )

        val match =
            MusicVideoMatcher.findBestMatch(
                trackTitle = "TE PIENSO (Super Slowed)",
                trackArtists = listOf("bxkq"),
                trackDurationSec = 140,
                candidates = listOf(wrongSong, exactSong),
                requireOfficialMusicVideo = false,
            )

        assertNotNull(match)
        assertEquals("vid_te_pienso", match!!.id)
    }

    @Test
    fun `cleanBaseVariantTitle strips bracketed and unbracketed variant modifiers`() {
        assertEquals("te pienso", MusicVideoMatcher.cleanBaseVariantTitle("TE PIENSO (Super Slowed)"))
        assertEquals("te perdi", MusicVideoMatcher.cleanBaseVariantTitle("TE PERDI (Super Slowed)"))
        assertEquals("kesariya", MusicVideoMatcher.cleanBaseVariantTitle("Kesariya (Slowed + Reverb)"))
        assertEquals("night dancer", MusicVideoMatcher.cleanBaseVariantTitle("Night Dancer [Sped Up]"))
    }
}
