// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.spotify.api

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyGraphqlClient
import moe.rukamori.archivetune.spotify.SpotifyHashProvider
import moe.rukamori.archivetune.spotify.SpotifySearchApi
import moe.rukamori.archivetune.spotify.arr
import moe.rukamori.archivetune.spotify.auth.SpotifyProto
import moe.rukamori.archivetune.spotify.auth.SpotifyWebClientTokenResolver
import moe.rukamori.archivetune.spotify.auth.proto
import moe.rukamori.archivetune.spotify.bool
import moe.rukamori.archivetune.spotify.int
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedItem
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylistOwner
import moe.rukamori.archivetune.spotify.models.SpotifySimpleArtist
import moe.rukamori.archivetune.spotify.net.SpotifyGqlExecutor
import moe.rukamori.archivetune.spotify.net.SpotifyGqlPayloadBuilder
import moe.rukamori.archivetune.spotify.obj
import moe.rukamori.archivetune.spotify.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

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

        val deduped = SpotifyFeedApi.deduplicateAlbums(albums)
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

        val (madeForYou, userPlaylists) = SpotifyFeedApi.partitionHomePlaylists(playlists, limit = 10)
        assertEquals(listOf("mfy1", "mfy2", "mfy3", "mfy4", "mfy5"), madeForYou.map { it.id })
        assertEquals(listOf("mix1", "user1", "user2"), userPlaylists.map { it.id })
        assertTrue(SpotifyFeedApi.isTopMixPlaylist(playlists.first { it.id == "mix1" }))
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

        val deduped = SpotifyFeedApi.deduplicateStationUris(uris)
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
    fun `parseGqlHomeResponse decodes greeting and section types`() {
        val jsonText =
            """
            {
              "data": {
                "home": {
                  "greeting": { "transformedLabel": "Good evening" },
                  "sectionContainer": {
                    "sections": {
                      "items": [
                        {
                          "uri": "spotify:section:made_for_you",
                          "data": {
                            "__typename": "HomeGenericSectionData",
                            "title": { "transformedLabel": "Made For You" }
                          },
                          "sectionItems": {
                            "totalCount": 1,
                            "items": [
                              {
                                "content": {
                                  "__typename": "PlaylistResponseWrapper",
                                  "data": {
                                    "uri": "spotify:playlist:37i9dQZF1E35",
                                    "name": "Daily Mix 1",
                                    "description": "With M83",
                                    "ownerV2": { "data": { "name": "Spotify" } },
                                    "images": {
                                      "items": [
                                        {
                                          "sources": [{ "url": "https://i.scdn.co/image/dm1", "width": 300, "height": 300 }]
                                        }
                                      ]
                                    }
                                  }
                                }
                              }
                            ]
                          }
                        },
                        {
                          "uri": "spotify:section:stations",
                          "data": {
                            "__typename": "HomeGenericSectionData",
                            "title": { "transformedLabel": "Recommended Stations" }
                          },
                          "sectionItems": {
                            "totalCount": 2,
                            "items": [
                              {
                                "content": {
                                  "__typename": "AlbumResponseWrapper",
                                  "data": {
                                    "uri": "spotify:album:album123",
                                    "name": "Hurry Up",
                                    "type": "ALBUM",
                                    "artists": { "items": [{ "uri": "spotify:artist:m83", "profile": { "name": "M83" } }] },
                                    "coverArt": { "sources": [{ "url": "https://i.scdn.co/image/alb" }] }
                                  }
                                }
                              },
                              {
                                "content": {
                                  "__typename": "ArtistResponseWrapper",
                                  "data": {
                                    "uri": "spotify:artist:m83",
                                    "profile": { "name": "M83" },
                                    "visuals": { "avatarImage": { "sources": [{ "url": "https://i.scdn.co/image/art" }] } }
                                  }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        val root = SpotifyGqlExecutor.json.parseToJsonElement(jsonText).jsonObject
        val feed = SpotifyFeedApi.parseGqlHomeResponse(root)
        assertEquals("Good evening", feed.greeting)
        assertEquals(2, feed.sections.size)
        assertEquals("Made For You", feed.sections[0].title)
        val dm = feed.sections[0].items.single() as SpotifyHomeFeedItem.Playlist
        assertEquals("Daily Mix 1", dm.name)
        assertEquals("Spotify", dm.ownerName)
        assertEquals("Recommended Stations", feed.sections[1].title)
        assertEquals(2, feed.sections[1].items.size)
        val album = feed.sections[1].items[0] as SpotifyHomeFeedItem.Album
        assertEquals("Hurry Up", album.name)
        val artist = feed.sections[1].items[1] as SpotifyHomeFeedItem.Artist
        assertEquals("M83", artist.name)
    }

    @Test
    fun `parseWhatsNewFeedResponse decodes albums and paging`() {
        val jsonText =
            """
            {
              "data": {
                "whatsNewFeedItems": {
                  "totalCount": 42,
                  "pagingInfo": { "limit": 20, "offset": 0 },
                  "items": [
                    {
                      "content": {
                        "__typename": "AlbumResponseWrapper",
                        "data": {
                          "__typename": "Album",
                          "uri": "spotify:album:abc123",
                          "name": "New Album",
                          "albumType": "ALBUM",
                          "date": { "isoString": "2026-12-01T00:00:00Z" },
                          "artists": {
                            "items": [{ "uri": "spotify:artist:art1", "profile": { "name": "Artist One" } }]
                          },
                          "coverArt": {
                            "sources": [{ "url": "https://i.scdn.co/image/new1", "width": 640, "height": 640 }]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        val root = SpotifyGqlExecutor.json.parseToJsonElement(jsonText).jsonObject
        val res = SpotifyFeedApi.parseWhatsNewFeedResponse(root, limit = 20, offset = 0)
        val paging = res.albums!!
        assertEquals(42, paging.total)
        assertEquals(20, paging.limit)
        assertEquals(0, paging.offset)
        val album = paging.items.single()
        assertEquals("abc123", album.id)
        assertEquals("New Album", album.name)
        assertEquals("album", album.albumType)
        assertEquals("Artist One", album.artists.single().name)
        assertEquals("2026-12-01T00:00:00Z", album.releaseDate)
    }

    @Test
    fun `home GQL request JSON includes verified sha256Hash and variables`() {
        val vars = SpotifyFeedApi.buildHomeVariables(sectionItemsLimit = 10, timeZone = "Europe/Kiev")
        val hash = SpotifyHashProvider.hardcodedHash("home")
        assertEquals("e8cedfc1aa7cc8bad7a83a3f39456164fbca7eb92dd626640a5910991ec898c0", hash)

        val body = SpotifyGqlPayloadBuilder.buildGqlBody("home", hash!!, vars)
        assertEquals("home", body.str("operationName"))
        val pq = body.obj("extensions")?.obj("persistedQuery")!!
        assertEquals(1, pq.int("version"))
        assertEquals("e8cedfc1aa7cc8bad7a83a3f39456164fbca7eb92dd626640a5910991ec898c0", pq.str("sha256Hash"))

        val reqVars = body.obj("variables")!!
        assertEquals("", reqVars.str("facet"))
        assertEquals("INTEGRATION_WEB_PLAYER", reqVars.str("homeEndUserIntegration"))
        assertEquals(true, reqVars.bool("includeEpisodeContentRatingsV2"))
        assertEquals(false, reqVars.bool("includeHomeChapterVideoCards"))
        assertEquals(10, reqVars.int("sectionItemsLimit"))
        assertEquals("Europe/Kiev", reqVars.str("timeZone"))
        val spT = reqVars.str("sp_t")
        assertNotNull(spT)
        UUID.fromString(spT)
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
    fun `parseGqlHomeResponse decodes greeting HomeShortsSectionData and shelves`() {
        val jsonText =
            """
            {
              "data": {
                "home": {
                  "greeting": { "transformedLabel": "Good morning" },
                  "sectionContainer": {
                    "sections": {
                      "items": [
                        {
                          "uri": "spotify:section:shorts",
                          "data": {
                            "__typename": "HomeShortsSectionData"
                          },
                          "sectionItems": {
                            "totalCount": 1,
                            "items": [
                              {
                                "content": {
                                  "__typename": "PlaylistResponseWrapper",
                                  "data": {
                                    "uri": "spotify:playlist:37i9dQZF1Short",
                                    "name": "Liked Songs",
                                    "images": {
                                      "items": [
                                        {
                                          "sources": [{ "url": "https://i.scdn.co/image/short1", "width": 300, "height": 300 }]
                                        }
                                      ]
                                    }
                                  }
                                }
                              }
                            ]
                          }
                        },
                        {
                          "uri": "spotify:section:top_mixes",
                          "data": {
                            "__typename": "HomeGenericSectionData",
                            "title": { "transformedLabel": "Your top mixes" }
                          },
                          "sectionItems": {
                            "totalCount": 1,
                            "items": [
                              {
                                "content": {
                                  "__typename": "PlaylistResponseWrapper",
                                  "data": {
                                    "uri": "spotify:playlist:37i9dQZF1Mix",
                                    "name": "Indie Mix",
                                    "ownerV2": { "data": { "name": "Spotify" } },
                                    "images": {
                                      "items": [
                                        {
                                          "sources": [{ "url": "https://i.scdn.co/image/mix1", "width": 300, "height": 300 }]
                                        }
                                      ]
                                    }
                                  }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
            """.trimIndent()

        val root = SpotifyGqlExecutor.json.parseToJsonElement(jsonText).jsonObject
        val feed = SpotifyFeedApi.parseGqlHomeResponse(root)
        assertEquals("Good morning", feed.greeting)
        assertEquals(2, feed.sections.size)

        val shorts = feed.sections[0]
        assertEquals("HomeShortsSectionData", shorts.typename)
        assertNull(shorts.title)
        assertTrue(shorts.isShortsOrRecent)
        assertEquals("Liked Songs", (shorts.items.single() as SpotifyHomeFeedItem.Playlist).name)

        val shelf = feed.sections[1]
        assertEquals("HomeGenericSectionData", shelf.typename)
        assertEquals("Your top mixes", shelf.title)
        assertFalse(shelf.isShortsOrRecent)
        assertEquals("Indie Mix", (shelf.items.single() as SpotifyHomeFeedItem.Playlist).name)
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
            SpotifyFeedApi.assembleSpclientHomeFeed(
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
            SpotifyFeedApi.ArtistMoreLikeGroup(
                anchorArtist = anchorArtist,
                playlists = listOf(radioPl, mfy1), // mfy1 intentionally overlaps with Made For You
                relatedArtists = listOf(relatedArtist),
            )

        val favArtistUri = "spotify:artist:fav1"
        val favArtist = SpotifyArtist(id = "fav1", name = "M83", uri = favArtistUri)
        val savedAlbumUri = "spotify:album:2noRn2Aes5aoNVsU6iWThc"
        val savedAlbum = SpotifyAlbum(id = "2noRn2Aes5aoNVsU6iWThc", name = "Discovery", uri = savedAlbumUri)

        val feed =
            SpotifyFeedApi.assembleSpclientHomeFeed(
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
        assertEquals("Soundtrack your Monday morning", SpotifyFeedApi.contextualDayTimeTitle(dayOfWeek = 1, hourOfDay = 8))
        assertEquals("Soundtrack your Wednesday afternoon", SpotifyFeedApi.contextualDayTimeTitle(dayOfWeek = 3, hourOfDay = 14))
        assertEquals("Soundtrack your Friday evening", SpotifyFeedApi.contextualDayTimeTitle(dayOfWeek = 5, hourOfDay = 21))
        assertEquals("Soundtrack your Sunday evening", SpotifyFeedApi.contextualDayTimeTitle(dayOfWeek = 7, hourOfDay = 2))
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

        val sorted = SpotifyFeedApi.filterAndSortNewReleases(albums, currentYear = 2026)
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
}
