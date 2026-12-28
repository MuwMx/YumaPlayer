// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.spotify.api

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.SpotifyGraphqlClient
import re.muwmix.yuma.spotify.SpotifySearchApi
import re.muwmix.yuma.spotify.arr
import re.muwmix.yuma.spotify.auth.SpotifyLogin5Client
import re.muwmix.yuma.spotify.auth.SpotifyProto
import re.muwmix.yuma.spotify.auth.SpotifyWebClientTokenResolver
import re.muwmix.yuma.spotify.auth.proto
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyHomeFeedItem
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyPlaylistOwner
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.net.SpotifyGqlExecutor
import re.muwmix.yuma.spotify.obj
import re.muwmix.yuma.spotify.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifySpclientReadTest {
    @Test
    fun `sint32 decodes ZigZag varints accurately`() {
        val bytes =
            proto {
                writeInt32(1, 0)
                writeInt32(2, 1)
                writeInt32(3, 2)
                writeInt32(4, 3)
                writeInt32(5, 420000) // ZigZag for 210000
                writeInt32(6, 419999) // ZigZag for -210000
            }
        val decoded = SpotifyProto(bytes)
        assertEquals(0, decoded.sint32(1))
        assertEquals(-1, decoded.sint32(2))
        assertEquals(1, decoded.sint32(3))
        assertEquals(-2, decoded.sint32(4))
        assertEquals(210000, decoded.sint32(5))
        assertEquals(-210000, decoded.sint32(6))
    }

    @Test
    fun `gidUri converts 16-byte gid to canonical base62 uri`() {
        val gid = ByteArray(16) { index -> (index + 1).toByte() }
        val uri = SpotifySpclientMetadata.gidUri("track", gid)
        assertNotNull(uri)
        assertEquals(true, uri!!.startsWith("spotify:track:"))
        assertEquals(22, uri.substringAfterLast(':').length)
        assertNull(SpotifySpclientMetadata.gidUri("track", ByteArray(8)))
    }

    @Test
    fun `canonicalMusicUri normalizes user playlist and validates length`() {
        val id = "0123456789abcdefghijkl"
        assertEquals("spotify:playlist:$id", SpotifySpclientMetadata.canonicalMusicUri("spotify:user:alice:playlist:$id"))
        assertEquals("spotify:track:$id", SpotifySpclientMetadata.canonicalMusicUri("spotify:track:$id"))
        assertNull(SpotifySpclientMetadata.canonicalMusicUri("spotify:track:short"))
        assertNull(SpotifySpclientMetadata.canonicalMusicUri("spotify:episode:$id"))
    }

    @Test
    fun `decodeMetadataTrack decodes name artists album and zigzag duration`() {
        val trackGid = ByteArray(16) { 0x11 }
        val albumGid = ByteArray(16) { 0x22 }
        val artistGid = ByteArray(16) { 0x33 }
        val imageFileId = ByteArray(20) { 0xAB.toByte() }
        val trackBytes =
            proto {
                writeBytes(1, trackGid)
                writeString(2, "Midnight City")
                writeBytes(
                    3,
                    proto {
                        writeBytes(1, albumGid)
                        writeString(2, "Hurry Up, We're Dreaming")
                        writeBytes(
                            6,
                            proto {
                                writeInt32(1, 2011 shl 1) // ZigZag 2011
                            },
                        )
                        writeBytes(
                            9,
                            proto {
                                writeBytes(1, imageFileId)
                                writeInt32(3, 640 shl 1)
                            },
                        )
                    },
                )
                writeBytes(
                    4,
                    proto {
                        writeBytes(1, artistGid)
                        writeString(2, "M83")
                    },
                )
                writeInt32(5, 3 shl 1) // trackNumber 3
                writeInt32(7, 243000 shl 1) // durationMs 243000
                writeBool(9, true)
            }
        val track = SpotifySpclientMetadata.decodeMetadataTrack(SpotifyProto(trackBytes))
        assertNotNull(track)
        assertEquals("Midnight City", track!!.name)
        assertEquals(243000, track.durationMs)
        assertEquals(3, track.trackNumber)
        assertEquals(true, track.explicit)
        assertEquals("M83", track.artists.single().name)
        assertEquals("Hurry Up, We're Dreaming", track.album?.name)
        assertEquals("2011", track.album?.releaseDate)
        assertEquals(
            "https://i.scdn.co/image/${"ab".repeat(20)}",
            track.album?.images?.single()?.url,
        )
    }

    @Test
    fun `decodeSearch parses entities and filters video tracks`() {
        val trackId = "4uLU6hMCjMI75M1A2tKUQC"
        val videoTrackId = "1uLU6hMCjMI75M1A2tKUQC"
        val artistId = "0TnOYISbd1XYRBk9myaseg"
        val responseBytes =
            proto {
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:track:$trackId")
                        writeString(2, "Never Gonna Give You Up")
                        writeString(3, "spotify:image:${"ab67616d00004851" + "0".repeat(24)}")
                        writeBytes(
                            5,
                            proto {
                                writeBytes(4, proto { writeString(2, "Rick Astley") })
                                writeInt32(14, 0)
                                writeBytes(18, proto { writeInt32(1, 213) })
                            },
                        )
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:track:$videoTrackId")
                        writeString(2, "Video Only")
                        writeBytes(5, proto { writeInt32(14, 3) })
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:artist:$artistId")
                        writeString(2, "Rick Astley")
                    },
                )
            }
        val result = SpotifySearchApi.decodeSearch(responseBytes, listOf("track", "artist"), limit = 20, offset = 0)
        assertEquals(1, result.tracks?.items?.size)
        val track = result.tracks!!.items.single()
        assertEquals(trackId, track.id)
        assertEquals(213_000, track.durationMs)
        assertEquals(
            "https://i.scdn.co/image/ab67616d0000b273${"0".repeat(24)}",
            track.album?.images?.single()?.url,
        )
        assertEquals(1, result.artists?.items?.size)
        assertEquals("Rick Astley", result.artists!!.items.single().name)
    }

    @Test
    fun `resolveClientToken prefers provider over cached static token`() =
        runBlocking {
            val prevToken = SpotifyGraphqlClient.clientToken
            val prevProvider = SpotifyGraphqlClient.clientTokenProvider
            try {
                SpotifyGraphqlClient.clientToken = "stale-static-token"
                SpotifyGraphqlClient.clientTokenProvider = { "fresh-provider-token" }
                assertEquals("fresh-provider-token", SpotifyGqlExecutor.resolveClientToken())

                SpotifyGraphqlClient.clientTokenProvider = null
                assertEquals("stale-static-token", SpotifyGqlExecutor.resolveClientToken())
            } finally {
                SpotifyGraphqlClient.clientToken = prevToken
                SpotifyGraphqlClient.clientTokenProvider = prevProvider
            }
        }

    @Test
    fun `parseRecentlyPlayedContexts parses playContexts and normalizes uris`() {
        val playlistId = "0123456789abcdefghijkl"
        val trackId = "4uLU6hMCjMI75M1A2tKUQC"
        val albumId = "2noRn2Aes5aoNVsU6iWThc"
        val trackId2 = "1uLU6hMCjMI75M1A2tKUQC"
        val json =
            """
            {
              "playContexts": [
                {
                  "uri": "spotify:user:alice:playlist:$playlistId",
                  "lastPlayedTrackUri": "spotify:track:$trackId",
                  "lastPlayedTime": 1700000000000
                },
                {
                  "uri": "spotify:album:$albumId",
                  "lastPlayedTrackUri": "spotify:track:$trackId2",
                  "lastPlayedTime": "2025-01-01T00:00:00Z"
                },
                {
                  "uri": "",
                  "lastPlayedTrackUri": "spotify:track:$trackId"
                }
              ]
            }
            """.trimIndent()

        val contexts = SpotifyLibraryQueryApi.parseRecentlyPlayedContexts(json)
        assertEquals(2, contexts.size)
        assertEquals("spotify:playlist:$playlistId", contexts[0].uri)
        assertEquals("spotify:track:$trackId", contexts[0].lastPlayedTrackUri)
        assertEquals("2023-11-14T22:13:20Z", contexts[0].lastPlayedTime)
        assertEquals("spotify:album:$albumId", contexts[1].uri)
        assertEquals("spotify:track:$trackId2", contexts[1].lastPlayedTrackUri)
        assertEquals("2025-01-01T00:00:00Z", contexts[1].lastPlayedTime)
    }

    @Test
    fun `deduplicateAlbums removes duplicate canonical ids and normalized name plus artist`() {
        val albums =
            listOf(
                SpotifyAlbum(
                    id = "album1",
                    name = "  Dark   Side of the Moon ",
                    artists = listOf(SpotifySimpleArtist(name = "Pink  Floyd")),
                ),
                SpotifyAlbum(
                    id = "album1",
                    name = "Duplicate ID",
                    artists = listOf(SpotifySimpleArtist(name = "Other Artist")),
                ),
                SpotifyAlbum(
                    id = "album2",
                    name = "dark side of the moon",
                    artists = listOf(SpotifySimpleArtist(name = "pink floyd")),
                ),
                SpotifyAlbum(
                    id = "album3",
                    name = "Dark Side of the Moon",
                    artists = listOf(SpotifySimpleArtist(name = "Flaming Lips")),
                ),
            )

        val deduped = SpotifyNewReleasesApi.deduplicateAlbums(albums)
        assertEquals(listOf("album1", "album3"), deduped.map { it.id })
    }

    @Test
    fun `partitionHomePlaylists separates Made For You from user playlists without overlap`() {
        val playlists =
            listOf(
                SpotifyPlaylist(id = "mfy1", name = "Daily Mix 1", owner = SpotifyPlaylistOwner(id = "spotify")),
                SpotifyPlaylist(id = "mfy2", name = "Discover Weekly", owner = SpotifyPlaylistOwner(id = "spotify")),
                SpotifyPlaylist(id = "mfy3", name = "Release Radar", owner = SpotifyPlaylistOwner(id = "spotify")),
                SpotifyPlaylist(id = "mfy4", name = "daylist", owner = SpotifyPlaylistOwner(id = "spotify")),
                SpotifyPlaylist(id = "mfy5", name = "On Repeat", owner = SpotifyPlaylistOwner(id = "spotify")),
                SpotifyPlaylist(id = "mix1", name = "Chill Mix", owner = SpotifyPlaylistOwner(id = "spotify")),
                SpotifyPlaylist(id = "user1", name = "Workout Mix", owner = SpotifyPlaylistOwner(id = "alice")),
                SpotifyPlaylist(id = "user2", name = "Late Night", owner = SpotifyPlaylistOwner(id = "alice")),
            )

        val (madeForYou, userPlaylists) = SpotifyHomeShelfAssembler.partitionHomePlaylists(playlists, limit = 10)
        assertEquals(listOf("mfy1", "mfy2", "mfy3", "mfy4", "mfy5"), madeForYou.map { it.id })
        assertEquals(listOf("mix1", "user1", "user2"), userPlaylists.map { it.id })
        assertTrue(SpotifyHomeShelfAssembler.isTopMixPlaylist(playlists.first { it.id == "mix1" }))
    }

    @Test
    fun `isSpotifyOwnedPlaylist accepts official id prefixes even when owner is null`() {
        assertTrue(
            SpotifyHomeShelfAssembler.isSpotifyOwnedPlaylist(
                SpotifyPlaylist(id = "37i9dQZF1DXcBWIGoYBM5M", name = "Today's Top Hits", owner = null),
            ),
        )
        assertTrue(
            SpotifyHomeShelfAssembler.isSpotifyOwnedPlaylist(
                SpotifyPlaylist(id = "37i9dQZEVXcJZyENOWUFo7", name = "Discover Weekly", owner = null),
            ),
        )
        assertFalse(
            SpotifyHomeShelfAssembler.isSpotifyOwnedPlaylist(
                SpotifyPlaylist(id = "4uLU6hMCjMI75M1A2tKUQC", name = "User Mix", owner = null),
            ),
        )
    }

    @Test
    fun `deduplicateStationUris normalizes and deduplicates station playlist uris`() {
        val id1 = "0123456789abcdefghijkl"
        val id2 = "abcdefghij0123456789ab"
        val uris =
            listOf(
                "spotify:user:spotify:playlist:$id1",
                null,
                "spotify:playlist:$id1",
                "spotify:playlist:$id2",
                "spotify:track:$id1",
            )

        val deduped = SpotifyHomeShelfAssembler.deduplicateStationUris(uris)
        assertEquals(listOf("spotify:playlist:$id1", "spotify:playlist:$id2"), deduped)
    }

    @Test
    fun `web client token payload and response parsing use webplayer client_id`() {
        val payload = SpotifyWebClientTokenResolver.buildRequestPayload(deviceId = "test-device-123")
        val payloadJson = SpotifyGqlExecutor.json.parseToJsonElement(payload).jsonObject
        val clientData = payloadJson.obj("client_data")!!
        assertEquals(SpotifyWebClientTokenResolver.WEB_CLIENT_ID, clientData.str("client_id"))
        assertEquals("test-device-123", clientData.obj("js_sdk_data")?.str("device_id"))
        assertEquals("computer", clientData.obj("js_sdk_data")?.str("device_type"))

        val responseJson =
            """
            {
              "response_type": "RESPONSE_TYPE_GRANTED_TOKEN_RESPONSE",
              "granted_token": {
                "token": "web-token-abc",
                "expires_after_seconds": 1200,
                "refresh_after_seconds": 900,
                "domains": [
                  { "domain": "api-partner.spotify.com" }
                ]
              }
            }
            """.trimIndent()
        val nowMs = 1_000_000L
        val grant = SpotifyWebClientTokenResolver.parseClientTokenResponse(responseJson, nowMs = nowMs)
        assertEquals("web-token-abc", grant.token)
        assertEquals(true, grant.coversHost("api-partner.spotify.com"))
        assertEquals(true, grant.isValid(nowMs + 800_000L))
        assertEquals(false, grant.isValid(nowMs + 900_000L))
    }

    @Test
    fun `pathfinder WebPlayer headers include required values and omit Android X-Client-Id`() {
        val headers = SpotifyGqlExecutor.buildPathfinderHeaders(token = "user-access-123", webClientToken = "web-ct-456")
        assertEquals("application/json", headers["Accept"])
        assertEquals("application/json;charset=UTF-8", SpotifyGqlExecutor.PATHFINDER_CONTENT_TYPE)
        assertEquals("WebPlayer", headers["app-platform"])
        assertEquals("1.3.14.779.g4bab4af7ca2a", headers["spotify-app-version"])
        assertEquals("https://open.spotify.com", headers["Origin"])
        assertEquals("https://open.spotify.com/", headers["Referer"])
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64; rv:161.0) Gecko/20100101 Firefox/161.0",
            headers["User-Agent"],
        )
        assertEquals("Bearer user-access-123", headers["Authorization"])
        assertEquals("web-ct-456", headers["client-token"])
        assertFalse(headers.containsKey("X-Client-Id"))
        assertFalse(headers.containsKey("App-Platform"))
    }

    @Test
    fun `home uses spclient directly without Pathfinder and logs SpotifySync`() =
        runBlocking {
            val prevUsername = SpotifyGraphqlClient.username
            val prevToken = SpotifyGraphqlClient.accessToken
            val prevProvider = SpotifyGraphqlClient.clientTokenProvider
            val prevFeedLogger = SpotifyFeedApi.logger
            val logs = mutableListOf<String>()
            try {
                SpotifyGraphqlClient.username = null
                SpotifyGraphqlClient.accessToken = null
                SpotifyGraphqlClient.clientTokenProvider = {
                    error("Pathfinder clientTokenProvider must not be invoked by home()")
                }
                SpotifyFeedApi.logger = { level, message -> logs += "$level:$message" }

                val result = SpotifyFeedApi.home()
                assertTrue(result.isFailure)
                val ex = result.exceptionOrNull() as? Spotify.SpotifyException
                assertNotNull(ex)
                assertEquals(401, ex!!.statusCode)
                assertTrue(logs.any { it.contains("[SpotifySync] home spclient failed:") })
                assertTrue(logs.none { it.contains("SpotifyHomeDiag") })
            } finally {
                SpotifyGraphqlClient.username = prevUsername
                SpotifyGraphqlClient.accessToken = prevToken
                SpotifyGraphqlClient.clientTokenProvider = prevProvider
                SpotifyFeedApi.logger = prevFeedLogger
            }
        }

    @Test
    fun `assembleSpclientHomeFeed preserves Saved Albums Made For You Stations and Your Favorite Artists`() {
        val mfy = SpotifyPlaylist(id = "mfy1", name = "Daily Mix 1", owner = SpotifyPlaylistOwner(id = "spotify"))
        val userPl = SpotifyPlaylist(id = "user1", name = "Road Trip", owner = SpotifyPlaylistOwner(id = "alice"))
        val recentPl = SpotifyPlaylist(id = "rec1", name = "Recently Played Mix", owner = SpotifyPlaylistOwner(id = "alice"))
        val station = SpotifyPlaylist(id = "st1", name = "M83 Radio", owner = SpotifyPlaylistOwner(id = "spotify"))
        val albumUri = "spotify:album:2noRn2Aes5aoNVsU6iWThc"
        val artistUri = "spotify:artist:0TnOYISbd1XYRBk9myaseg"
        val album = SpotifyAlbum(id = "2noRn2Aes5aoNVsU6iWThc", name = "Discovery", uri = albumUri)
        val artist = SpotifyArtist(id = "0TnOYISbd1XYRBk9myaseg", name = "Daft Punk", uri = artistUri)

        val feed =
            SpotifyHomeShelfAssembler.assembleSpclientHomeFeed(
                recentTargetContexts = listOf(RecentlyPlayedContext(uri = "spotify:playlist:rec1", lastPlayedTrackUri = null, lastPlayedTime = null)),
                allKnownPlaylists = mapOf("spotify:playlist:rec1" to recentPl, "spotify:playlist:mfy1" to mfy, "spotify:playlist:user1" to userPl),
                hydratedAlbums = mapOf(albumUri to album),
                hydratedArtists = mapOf(artistUri to artist),
                madeForYouPlaylists = listOf(mfy),
                userPlaylists = listOf(userPl),
                stationPlaylists = listOf(station),
                savedAlbumUris = listOf(albumUri),
                topArtistsUris = listOf(artistUri),
            )

        val titles = feed.sections.map { it.title }
        assertEquals(
            listOf(null, "Made For You", "Recommended Stations", "Your Playlists", "Your Favorite Artists", "Saved Albums"),
            titles,
        )
        assertTrue(feed.sections.first().isShortsOrRecent)
        val savedAlbums = feed.sections.last()
        assertEquals("Saved Albums", savedAlbums.title)
        assertEquals("Discovery", (savedAlbums.items.single() as SpotifyHomeFeedItem.Album).name)
    }

    @Test
    fun `assembleSpclientHomeFeed places stations before more_like and caps more_like at 2`() {
        val station = SpotifyPlaylist(id = "st1", name = "M83 Radio", owner = SpotifyPlaylistOwner(id = "spotify"))
        val groups =
            (1..3).map { idx ->
                val artist = SpotifyArtist(id = "anchor$idx", name = "Artist $idx", uri = "spotify:artist:anchor$idx")
                val related = SpotifyArtist(id = "rel$idx", name = "Related $idx", uri = "spotify:artist:rel$idx")
                val pl = SpotifyPlaylist(id = "mix$idx", name = "Artist $idx Mix", owner = SpotifyPlaylistOwner(id = "spotify"))
                SpotifyHomeShelfAssembler.ArtistMoreLikeGroup(
                    anchorArtist = artist,
                    playlists = listOf(pl),
                    relatedArtists = listOf(related),
                )
            }

        val feed =
            SpotifyHomeShelfAssembler.assembleSpclientHomeFeed(
                recentTargetContexts = emptyList(),
                allKnownPlaylists = emptyMap(),
                hydratedAlbums = emptyMap(),
                hydratedArtists = emptyMap(),
                madeForYouPlaylists = emptyList(),
                userPlaylists = emptyList(),
                stationPlaylists = listOf(station),
                savedAlbumUris = emptyList(),
                topArtistsUris = emptyList(),
                moreLikeGroups = groups,
            )

        val sectionUris = feed.sections.map { it.sectionUri }
        val stationsIndex = sectionUris.indexOf("spotify:section:stations")
        val firstMoreLikeIndex = sectionUris.indexOfFirst { it.startsWith("spotify:section:more_like_") }
        assertTrue(stationsIndex >= 0)
        assertTrue(firstMoreLikeIndex > stationsIndex)
        assertEquals(2, sectionUris.count { it.startsWith("spotify:section:more_like_") })
    }

    @Test
    fun `assembleSpclientHomeFeed produces full native shelves without duplicate URIs`() {
        val recentContexts =
            (1..10).map { idx ->
                RecentlyPlayedContext(uri = "spotify:playlist:recent_$idx", lastPlayedTrackUri = null, lastPlayedTime = null)
            }
        val recentPlaylists =
            (1..10).associate { idx ->
                "spotify:playlist:recent_$idx" to
                    SpotifyPlaylist(id = "recent_$idx", name = "Recent Mix $idx", owner = SpotifyPlaylistOwner(id = "alice"))
            }

        val mfy1 = SpotifyPlaylist(id = "dw1", name = "Discover Weekly", owner = SpotifyPlaylistOwner(id = "spotify"))
        val mfy2 = SpotifyPlaylist(id = "dm1", name = "Daily Mix 1", owner = SpotifyPlaylistOwner(id = "spotify"))
        val topMix = SpotifyPlaylist(id = "chill1", name = "Chill Mix", owner = SpotifyPlaylistOwner(id = "spotify"))
        val bestOf = SpotifyPlaylist(id = "thisis1", name = "This Is Daft Punk", owner = SpotifyPlaylistOwner(id = "spotify"))
        val contextualPl = SpotifyPlaylist(id = "ctx1", name = "Morning Coffee", owner = SpotifyPlaylistOwner(id = "spotify"))

        val anchorArtist = SpotifyArtist(id = "anchor1", name = "Daft Punk", uri = "spotify:artist:anchor1")
        val relatedArtist = SpotifyArtist(id = "rel1", name = "Justice", uri = "spotify:artist:rel1")
        val radioPl = SpotifyPlaylist(id = "radio1", name = "Daft Punk Radio", owner = SpotifyPlaylistOwner(id = "spotify"))
        val moreLikeGroup =
            SpotifyHomeShelfAssembler.ArtistMoreLikeGroup(
                anchorArtist = anchorArtist,
                playlists = listOf(radioPl, mfy1), // mfy1 intentionally overlaps with Made For You
                relatedArtists = listOf(relatedArtist),
            )

        val favArtistUri = "spotify:artist:fav1"
        val favArtist = SpotifyArtist(id = "fav1", name = "M83", uri = favArtistUri)
        val savedAlbumUri = "spotify:album:2noRn2Aes5aoNVsU6iWThc"
        val savedAlbum = SpotifyAlbum(id = "2noRn2Aes5aoNVsU6iWThc", name = "Discovery", uri = savedAlbumUri)

        val feed =
            SpotifyHomeShelfAssembler.assembleSpclientHomeFeed(
                recentTargetContexts = recentContexts,
                allKnownPlaylists = recentPlaylists,
                hydratedAlbums = mapOf(savedAlbumUri to savedAlbum),
                hydratedArtists = mapOf(favArtistUri to favArtist),
                madeForYouPlaylists = listOf(mfy1, mfy2),
                userPlaylists = emptyList(),
                stationPlaylists = emptyList(),
                savedAlbumUris = listOf(savedAlbumUri),
                topArtistsUris = listOf(favArtistUri),
                topMixPlaylists = listOf(topMix, mfy2), // mfy2 intentionally overlaps
                bestOfArtistsPlaylists = listOf(bestOf),
                moreLikeGroups = listOf(moreLikeGroup),
                contextualPlaylists = listOf(contextualPl),
                dayOfWeek = 1,
                hourOfDay = 9,
            )

        val shorts = feed.sections.first()
        assertEquals("HomeShortsSectionData", shorts.typename)
        assertTrue(shorts.items.size <= 8)
        assertEquals(8, shorts.items.size)

        val titles = feed.sections.map { it.title }
        assertEquals(
            listOf(
                null,
                "Made For You",
                "Your Top Mixes",
                "Soundtrack your Monday morning",
                "Best of Artists",
                "More Like Daft Punk",
                "Your Favorite Artists",
                "Saved Albums",
            ),
            titles,
        )

        val allUris = feed.sections.flatMap { section -> section.items.map { it.uri } }
        assertEquals(allUris.size, allUris.distinct().size)

        val moreLikeItems = feed.sections.first { it.title == "More Like Daft Punk" }.items
        assertEquals(2, moreLikeItems.size) // mfy1 was deduplicated, radioPl + relatedArtist remain
        assertTrue(moreLikeItems.any { it is SpotifyHomeFeedItem.Playlist && it.name == "Daft Punk Radio" })
        assertTrue(moreLikeItems.any { it is SpotifyHomeFeedItem.Artist && it.name == "Justice" })
    }

    @Test
    fun `contextualDayTimeTitle returns expected morning afternoon and evening titles`() {
        assertEquals("Soundtrack your Monday morning", SpotifyHomeShelfAssembler.contextualDayTimeTitle(dayOfWeek = 1, hourOfDay = 8))
        assertEquals("Soundtrack your Wednesday afternoon", SpotifyHomeShelfAssembler.contextualDayTimeTitle(dayOfWeek = 3, hourOfDay = 14))
        assertEquals("Soundtrack your Friday evening", SpotifyHomeShelfAssembler.contextualDayTimeTitle(dayOfWeek = 5, hourOfDay = 21))
        assertEquals("Soundtrack your Sunday evening", SpotifyHomeShelfAssembler.contextualDayTimeTitle(dayOfWeek = 7, hourOfDay = 2))
    }

    @Test
    fun `filterAndSortNewReleases removes undated or stale items and sorts strictly descending`() {
        val albums =
            listOf(
                SpotifyAlbum(id = "undated1", name = "No Date", releaseDate = null),
                SpotifyAlbum(id = "undated2", name = "Blank Date", releaseDate = "   "),
                SpotifyAlbum(id = "stale1", name = "Old Classic", releaseDate = "2020-05-01"),
                SpotifyAlbum(id = "stale2", name = "Older Album", releaseDate = "2024-11-15"),
                SpotifyAlbum(id = "recent1", name = "Last Year", releaseDate = "2025-12-20"),
                SpotifyAlbum(id = "recent2", name = "Spring Release", releaseDate = "2026-03-01"),
                SpotifyAlbum(id = "recent3", name = "Month Only", releaseDate = "2026-11"),
                SpotifyAlbum(id = "recent4", name = "Brand New", releaseDate = "2026-12-05"),
            )

        val sorted = SpotifyNewReleasesApi.filterAndSortNewReleases(albums, currentYear = 2026)
        assertEquals(
            listOf("2026-12-05", "2026-11", "2026-03-01", "2025-12-20"),
            sorted.map { it.releaseDate },
        )
    }

    @Test
    fun `decodeSearch parses categorized tracks albums artists and playlists`() {
        val trackId = "4uLU6hMCjMI75M1A2tKUQC"
        val albumId = "2noRn2Aes5aoNVsU6iWThc"
        val artistId = "0TnOYISbd1XYRBk9myaseg"
        val playlistId = "37i9dQZF1DXcBWIGoYBM5M"
        val responseBytes =
            proto {
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:track:$trackId")
                        writeString(2, "One More Time")
                        writeBytes(
                            5,
                            proto {
                                writeBytes(4, proto { writeString(2, "Daft Punk") })
                                writeBytes(18, proto { writeInt32(1, 320) })
                            },
                        )
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:album:$albumId")
                        writeString(2, "Discovery")
                        writeBytes(6, proto { writeString(1, "Daft Punk") })
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:artist:$artistId")
                        writeString(2, "Daft Punk")
                    },
                )
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:playlist:$playlistId")
                        writeString(2, "Today's Top Hits")
                        writeBytes(7, proto { writeString(5, "Spotify") })
                    },
                )
            }

        val all =
            SpotifySearchApi.decodeSearch(
                responseBytes,
                types = listOf("track", "album", "artist", "playlist"),
                limit = 20,
                offset = 0,
            )
        assertEquals("One More Time", all.tracks?.items?.single()?.name)
        assertEquals("Discovery", all.albums?.items?.single()?.name)
        assertEquals("Daft Punk", all.albums?.items?.single()?.artists?.single()?.name)
        assertEquals("Daft Punk", all.artists?.items?.single()?.name)
        assertEquals("Today's Top Hits", all.playlists?.items?.single()?.name)
        assertEquals("Spotify", all.playlists?.items?.single()?.owner?.displayName)

        val albumsOnly = SpotifySearchApi.decodeSearch(responseBytes, types = listOf("album"), limit = 20, offset = 0)
        assertEquals(1, albumsOnly.albums?.items?.size)
        assertNull(albumsOnly.tracks)
        assertNull(albumsOnly.artists)
        assertNull(albumsOnly.playlists)
    }

    @Test
    fun `decodeSearch resolves artwork from primary uri and nested fallback fields`() {
        val albumId = "2noRn2Aes5aoNVsU6iWThc"
        val playlistId = "37i9dQZF1DXcBWIGoYBM5M"
        val albumHex = "ab67616d00004851" + "1".repeat(24)
        val playlistHex = "ab67706f00000002" + "2".repeat(24)
        val rawImageBytes = ByteArray(20) { 0xCD.toByte() }
        val artistId = "0TnOYISbd1XYRBk9myaseg"

        val responseBytes =
            proto {
                // Album with empty primary field 3, fallback in nested album submessage (field 6 -> field 9 image)
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:album:$albumId")
                        writeString(2, "Discovery")
                        writeString(3, "")
                        writeBytes(
                            6,
                            proto {
                                writeString(1, "Daft Punk")
                                writeBytes(
                                    9,
                                    proto {
                                        writeString(2, "spotify:image:$albumHex")
                                        writeInt32(3, 640 shl 1)
                                    },
                                )
                            },
                        )
                    },
                )
                // Playlist with no primary field 3, fallback in nested playlist submessage (field 7 -> field 13 sized image)
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:playlist:$playlistId")
                        writeString(2, "Today's Top Hits")
                        writeBytes(
                            7,
                            proto {
                                writeString(5, "Spotify")
                                writeBytes(
                                    13,
                                    proto {
                                        writeString(2, "spotify:image:$playlistHex")
                                        writeInt32(3, 300 shl 1)
                                    },
                                )
                            },
                        )
                    },
                )
                // Artist with 20-byte raw image hash inside nested submessage (field 8 -> field 1)
                writeBytes(
                    1,
                    proto {
                        writeString(1, "spotify:artist:$artistId")
                        writeString(2, "Daft Punk")
                        writeBytes(
                            8,
                            proto {
                                writeBytes(1, rawImageBytes)
                            },
                        )
                    },
                )
            }

        val result =
            SpotifySearchApi.decodeSearch(
                responseBytes,
                types = listOf("album", "playlist", "artist"),
                limit = 20,
                offset = 0,
            )

        assertEquals(
            "https://i.scdn.co/image/ab67616d0000b273${"1".repeat(24)}",
            result.albums?.items?.single()?.images?.singleOrNull()?.url,
        )
        assertEquals(
            "https://i.scdn.co/image/$playlistHex",
            result.playlists?.items?.single()?.images?.singleOrNull()?.url,
        )
        assertEquals(
            "https://i.scdn.co/image/${"cd".repeat(20)}",
            result.artists?.items?.single()?.images?.singleOrNull()?.url,
        )

        val directEntity = SpotifyProto(proto { writeString(3, "spotify:image:$albumHex") })
        assertEquals(
            "https://i.scdn.co/image/ab67616d0000b273${"1".repeat(24)}",
            SpotifySearchApi.resolveSearchArtworkUrl(directEntity),
        )
    }

    @Test
    fun `resolveSearchArtworkUrl upgrades small scdn sizes and preserves non-cdn urls`() {
        val hash = "a".repeat(24)
        val mediumAlbumEntity = SpotifyProto(proto { writeString(3, "spotify:image:ab67616d00001e02$hash") })
        assertEquals(
            "https://i.scdn.co/image/ab67616d0000b273$hash",
            SpotifySearchApi.resolveSearchArtworkUrl(mediumAlbumEntity),
        )

        val smallAlbumEntity = SpotifyProto(proto { writeString(3, "https://i.scdn.co/image/ab67616d00004851$hash") })
        assertEquals(
            "https://i.scdn.co/image/ab67616d0000b273$hash",
            SpotifySearchApi.resolveSearchArtworkUrl(smallAlbumEntity),
        )

        val nonCdnUrl = "https://example.com/images/ab67616d00004851$hash.jpg"
        val nonCdnEntity = SpotifyProto(proto { writeString(3, nonCdnUrl) })
        assertEquals(nonCdnUrl, SpotifySearchApi.resolveSearchArtworkUrl(nonCdnEntity))
    }

    @Test
    fun `sanitizeLogMessage redacts bearer tokens client-token headers and long token strings`() {
        val raw =
            "HTTP 403 Authorization: Bearer BQD1234567890abcdefghijklmnopqrstuvwxyz " +
                "client-token: AABBCcDdEeFfGgHhIiJjKkLlMmNnOoPpQqRrSsTt " +
                "access_token=eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjMifQ.abc123def456 " +
                "endpoint=searchview/v3/search"

        val sanitized = SpotifyGqlExecutor.sanitizeLogMessage(raw)
        assertFalse(sanitized.contains("BQD123456"))
        assertFalse(sanitized.contains("AABBCcDdEe"))
        assertFalse(sanitized.contains("eyJhbGci"))
        assertTrue(sanitized.contains("Bearer [REDACTED]"))
        assertTrue(sanitized.contains("client-token=[REDACTED]"))
        assertTrue(sanitized.contains("access_token=[REDACTED]"))
        assertTrue(sanitized.contains("endpoint=searchview/v3/search"))
    }

    @Test
    fun `buildGoogleSignInCredentialBytes encodes authCode redirectUri and idToken fields`() {
        val client = SpotifyLogin5Client()

        val idTokenOnly =
            SpotifyProto(
                client.buildGoogleSignInCredentialBytes(
                    authCode = null,
                    idToken = "  google-id-token-123  ",
                    redirectUri = "   ",
                ),
            )
        assertNull(idTokenOnly.text(1))
        assertNull(idTokenOnly.text(2))
        assertEquals("google-id-token-123", idTokenOnly.text(3))

        val authCodeOnly =
            SpotifyProto(
                client.buildGoogleSignInCredentialBytes(
                    authCode = "4/0AeanS0-code",
                    idToken = "",
                    redirectUri = "com.spotify.music://callback",
                ),
            )
        assertEquals("4/0AeanS0-code", authCodeOnly.text(1))
        assertEquals("com.spotify.music://callback", authCodeOnly.text(2))
        assertNull(authCodeOnly.text(3))

        val allFields =
            SpotifyProto(
                client.buildGoogleSignInCredentialBytes(
                    authCode = "code-abc",
                    idToken = "id-xyz",
                    redirectUri = "https://accounts.spotify.com/callback",
                ),
            )
        assertEquals("code-abc", allFields.text(1))
        assertEquals("https://accounts.spotify.com/callback", allFields.text(2))
        assertEquals("id-xyz", allFields.text(3))
    }

    @Test
    fun `write op error sanitization redacts bearer tokens and credentials`() {
        val raw =
            "[SpotifySync] like_track count=2 outcome=error status=401 " +
                "err=Authorization: Bearer BQD_secret_bearer_token_9876543210 " +
                "sp_dc=AQB_secret_cookie_value_123456 " +
                "client-token: CT_secret_client_token_abcdef " +
                "refresh_token=RT_secret_refresh_token_xyz"

        val sanitized = SpotifyGqlExecutor.sanitizeLogMessage(raw)
        assertFalse(sanitized.contains("BQD_secret_bearer_token"))
        assertFalse(sanitized.contains("AQB_secret_cookie_value"))
        assertFalse(sanitized.contains("CT_secret_client_token"))
        assertFalse(sanitized.contains("RT_secret_refresh_token"))
        assertTrue(sanitized.contains("like_track"))
        assertTrue(sanitized.contains("Bearer [REDACTED]"))
        assertTrue(sanitized.contains("sp_dc=[REDACTED]"))
        assertTrue(sanitized.contains("client-token=[REDACTED]"))
        assertTrue(sanitized.contains("refresh_token=[REDACTED]"))
    }
}
