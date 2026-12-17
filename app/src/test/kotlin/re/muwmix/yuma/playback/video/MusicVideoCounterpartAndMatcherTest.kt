/*
 * YumaPlayer (2026) | Unit tests for Metrolist-adapted counterpart & video matcher
 */

package re.muwmix.yuma.playback.video

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import re.muwmix.yuma.innertube.models.Artist
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.innertube.musicvideo.CounterpartPositionMap
import re.muwmix.yuma.innertube.musicvideo.CounterpartSegment
import re.muwmix.yuma.innertube.musicvideo.parseMusicVideoCounterpart

class MusicVideoCounterpartAndMatcherTest {
    @Test
    fun `CounterpartPositionMap maps song timestamp to OMV timestamp and back`() {
        val map =
            CounterpartPositionMap(
                listOf(
                    CounterpartSegment(sourceStartMs = 0L, targetStartMs = 25_000L, durationMs = 200_000L),
                ),
            )
        assertEquals(65_000L, map.mapPosition(40_000L))
        assertEquals(40_000L, map.reversed().mapPosition(65_000L))
    }

    @Test
    fun `parseMusicVideoCounterpart extracts OMV id and segmentMap from next response`() {
        val raw =
            """
            {
              "contents": {
                "playlistPanelVideoWrapperRenderer": {
                  "primaryRenderer": {
                    "playlistPanelVideoRenderer": { "videoId": "ATV_SONG_1" }
                  },
                  "counterpart": [
                    {
                      "counterpartRenderer": {
                        "playlistPanelVideoRenderer": {
                          "videoId": "OMV_VID_2",
                          "navigationEndpoint": {
                            "watchEndpoint": {
                              "watchEndpointMusicSupportedConfigs": {
                                "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_OMV" }
                              }
                            }
                          }
                        }
                      },
                      "segmentMap": {
                        "segment": [
                          {
                            "primaryVideoStartTimeMilliseconds": "0",
                            "counterpartVideoStartTimeMilliseconds": "15000",
                            "durationMilliseconds": "180000"
                          }
                        ]
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        val parsed = parseMusicVideoCounterpart(Json.parseToJsonElement(raw).jsonObject, "ATV_SONG_1")
        assertNotNull(parsed)
        assertEquals("OMV_VID_2", parsed!!.targetVideoId)
        assertEquals("MUSIC_VIDEO_TYPE_OMV", parsed.targetMusicVideoType)
        assertEquals(45_000L, parsed.positionMap!!.mapPosition(30_000L))
    }

    private fun omvEndpoint(videoId: String, type: String = "MUSIC_VIDEO_TYPE_OMV"): WatchEndpoint =
        WatchEndpoint(
            videoId = videoId,
            watchEndpointMusicSupportedConfigs =
                WatchEndpoint.WatchEndpointMusicSupportedConfigs(
                    watchEndpointMusicConfig =
                        WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig(
                            musicVideoType = type,
                        ),
                ),
        )

    @Test
    fun `MusicVideoMatcher disqualifies covers remixes slowed and picks official video`() {
        val official =
            SongItem(
                id = "omv123",
                title = "Hai Rama (Official Music Video)",
                artists = listOf(Artist("A. R. Rahman", null)),
                duration = 407,
                thumbnail = "",
                endpoint = omvEndpoint("omv123", "MUSIC_VIDEO_TYPE_OMV"),
            )
        val remix =
            SongItem(
                id = "rmx999",
                title = "Hai Rama (Slowed + Reverb Remix)",
                artists = listOf(Artist("DJ Random", null)),
                duration = 420,
                thumbnail = "",
                endpoint = omvEndpoint("rmx999", "MUSIC_VIDEO_TYPE_UGC"),
            )
        val match =
            MusicVideoMatcher.findBestMatch(
                trackTitle = "Hai Rama",
                trackArtists = listOf("A. R. Rahman", "Hariharan"),
                trackDurationSec = 407,
                candidates = listOf(remix, official),
            )
        assertNotNull(match)
        assertEquals("omv123", match!!.id)
        assertTrue(MusicVideoMatcher.isDisqualifiedVariant("Hai Rama", "Hai Rama Piano Cover"))
        assertTrue(MusicVideoMatcher.isDisqualifiedVariant("Nasamajh", "Nasamajh Anime Edit"))
        assertFalse(MusicVideoMatcher.isDisqualifiedVariant("Hai Rama", "Hai Rama (Official Video)"))
    }

    @Test
    fun `MusicVideoMatcher rejects UGC fan uploads when requireOfficialMusicVideo is true`() {
        val ugcFanUpload =
            SongItem(
                id = "ugc777",
                title = "Nasamajh - Aditya Rikhari",
                artists = listOf(Artist("Aditya Rikhari", null)),
                duration = 210,
                thumbnail = "",
                endpoint = omvEndpoint("ugc777", "MUSIC_VIDEO_TYPE_UGC"),
            )
        val match =
            MusicVideoMatcher.findBestMatch(
                trackTitle = "Nasamajh",
                trackArtists = listOf("Aditya Rikhari"),
                trackDurationSec = 210,
                candidates = listOf(ugcFanUpload),
                requireOfficialMusicVideo = true,
            )
        assertNull(match)
    }

    @Test
    fun `MusicVideoMatcher returns null when only disqualified variants exist`() {
        val karaoke =
            SongItem(
                id = "kar1",
                title = "Hai Rama Karaoke Instrumental",
                artists = listOf(Artist("Karaoke Hub", null)),
                duration = 400,
                thumbnail = "",
            )
        val match =
            MusicVideoMatcher.findBestMatch(
                trackTitle = "Hai Rama",
                trackArtists = listOf("A. R. Rahman"),
                trackDurationSec = 407,
                candidates = listOf(karaoke),
            )
        assertNull(match)
    }

    @Test
    fun `CounterpartPositionMap maps gap between non-adjacent segments relative to preceding segment`() {
        val map =
            CounterpartPositionMap(
                listOf(
                    CounterpartSegment(sourceStartMs = 0L, targetStartMs = 10_000L, durationMs = 30_000L),
                    CounterpartSegment(sourceStartMs = 45_000L, targetStartMs = 60_000L, durationMs = 30_000L),
                ),
            )
        // 35_000ms falls in the gap after segment 0 (ends at 30_000ms) and before segment 1 (starts at 45_000ms)
        // Expected: 10_000 + 30_000 + (35_000 - 30_000) = 45_000ms
        assertEquals(45_000L, map.mapPosition(35_000L))
    }

    @Test
    fun `parseMusicVideoCounterpart returns self video for directly played UGC video`() {
        val raw =
            """
            {
              "contents": {
                "playlistPanelVideoRenderer": {
                  "videoId": "UGC_DIRECT_1",
                  "navigationEndpoint": {
                    "watchEndpoint": {
                      "watchEndpointMusicSupportedConfigs": {
                        "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_UGC" }
                      }
                    }
                  }
                }
              }
            }
            """.trimIndent()
        val parsed = parseMusicVideoCounterpart(Json.parseToJsonElement(raw).jsonObject, "UGC_DIRECT_1")
        assertNotNull(parsed)
        assertEquals("UGC_DIRECT_1", parsed!!.targetVideoId)
        assertEquals("MUSIC_VIDEO_TYPE_UGC", parsed.sourceMusicVideoType)
    }

    @Test
    fun `MusicVideoMatcher allows matching UGC video when source track itself is a remix`() {
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Nasamajh (Lo-Fi Remix)"))
        assertFalse(MusicVideoMatcher.isNonOriginalVariantTitle("Nasamajh"))

        val remixVideo =
            SongItem(
                id = "rmxVid1",
                title = "Nasamajh (Lo-Fi Remix)",
                artists = listOf(Artist("DJ Chill", null)),
                duration = 215,
                thumbnail = "",
                endpoint = omvEndpoint("rmxVid1", "MUSIC_VIDEO_TYPE_UGC"),
            )
        val staticAtv =
            SongItem(
                id = "atvOnly1",
                title = "Nasamajh (Lo-Fi Remix)",
                artists = listOf(Artist("DJ Chill", null)),
                duration = 215,
                thumbnail = "",
                endpoint = omvEndpoint("atvOnly1", "MUSIC_VIDEO_TYPE_ATV"),
            )
        val match =
            MusicVideoMatcher.findBestMatch(
                trackTitle = "Nasamajh (Lo-Fi Remix)",
                trackArtists = listOf("DJ Chill"),
                trackDurationSec = 215,
                candidates = listOf(staticAtv, remixVideo),
                requireOfficialMusicVideo = false,
            )
        assertNotNull(match)
        assertEquals("rmxVid1", match!!.id)
    }

    @Test
    fun `isNonOriginalVariantTitle detects remix and slowed variants but not original studio titles`() {
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Save Your Tears ((Remix) Bonus Track)"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Kesariya (Slowed + Reverb)"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Despacito (Remix)"))
        assertFalse(MusicVideoMatcher.isNonOriginalVariantTitle("Par Ab Jo Aayegi Tu"))
        assertFalse(MusicVideoMatcher.isNonOriginalVariantTitle("Blinding Lights"))
    }

    @Test
    fun `isNonOriginalVariantTitle distinguishes live and ai markers from song titles`() {
        assertFalse(MusicVideoMatcher.isNonOriginalVariantTitle("Ai no Uta"))
        assertFalse(MusicVideoMatcher.isNonOriginalVariantTitle("Live Forever"))
        assertFalse(MusicVideoMatcher.isNonOriginalVariantTitle("Live & Let Die"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Song (Live)"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Song - Live"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Song AI Cover"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Song (AI)"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Song live-performance"))
        assertTrue(MusicVideoMatcher.isNonOriginalVariantTitle("Song live session"))
    }
}
