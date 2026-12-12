/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.spotify

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import re.muwmix.yuma.spotify.parser.SpotifyHomeParser
import re.muwmix.yuma.spotify.parser.SpotifyPlaylistParser
import re.muwmix.yuma.spotify.parser.SpotifyTrackParser
import re.muwmix.yuma.spotify.models.SpotifyAlbum
import re.muwmix.yuma.spotify.models.SpotifyArtist
import re.muwmix.yuma.spotify.models.SpotifyHomeFeedItem
import re.muwmix.yuma.spotify.models.SpotifyHomeFeedSection
import re.muwmix.yuma.spotify.models.SpotifyImage
import re.muwmix.yuma.spotify.models.SpotifyLibraryFolder
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifySimpleAlbum
import re.muwmix.yuma.spotify.models.SpotifySimpleArtist
import re.muwmix.yuma.spotify.models.SpotifyTrack

internal object SpotifyParsers {
    fun parseGqlImage(source: JsonObject): SpotifyImage? = SpotifyTrackParser.parseGqlImage(source)

    fun parseGqlImages(sources: JsonArray?): List<SpotifyImage> = SpotifyTrackParser.parseGqlImages(sources)

    fun parseGqlSimpleArtist(artistObj: JsonObject): SpotifySimpleArtist? =
        SpotifyTrackParser.parseGqlSimpleArtist(artistObj)

    fun parseGqlTrack(
        trackData: JsonObject,
        albumOverride: SpotifySimpleAlbum? = null,
        uriOverride: String? = null,
    ): SpotifyTrack = SpotifyTrackParser.parseGqlTrack(trackData, albumOverride, uriOverride)

    fun parseGqlTrackDurationMs(trackData: JsonObject): Int =
        SpotifyTrackParser.parseGqlTrackDurationMs(trackData)

    fun parseGqlPlaylistImages(imagesObj: JsonObject?): List<SpotifyImage> =
        SpotifyPlaylistParser.parseGqlPlaylistImages(imagesObj)

    fun parsePlaylistWrapper(wrapper: JsonObject): SpotifyPlaylist? =
        SpotifyPlaylistParser.parsePlaylistWrapper(wrapper)

    fun parsePlaylistTrackCount(data: JsonObject): Int? =
        SpotifyPlaylistParser.parsePlaylistTrackCount(data)

    fun parseFolderWrapper(wrapper: JsonObject): SpotifyLibraryFolder? =
        SpotifyPlaylistParser.parseFolderWrapper(wrapper)

    fun parseGqlSearchAlbum(data: JsonObject): SpotifyAlbum =
        SpotifyHomeParser.parseGqlSearchAlbum(data)

    fun parseGqlSearchArtist(data: JsonObject): SpotifyArtist =
        SpotifyHomeParser.parseGqlSearchArtist(data)

    fun parseGqlSearchPlaylist(data: JsonObject): SpotifyPlaylist =
        SpotifyPlaylistParser.parseGqlSearchPlaylist(data)

    fun parseHomeSection(sectionObj: JsonObject): SpotifyHomeFeedSection? =
        SpotifyHomeParser.parseHomeSection(sectionObj)

    fun parseHomeItem(itemObj: JsonObject): SpotifyHomeFeedItem? =
        SpotifyHomeParser.parseHomeItem(itemObj)

    fun parseHomePlaylist(data: JsonObject): SpotifyHomeFeedItem.Playlist? =
        SpotifyHomeParser.parseHomePlaylist(data)

    fun parseHomeAlbum(data: JsonObject): SpotifyHomeFeedItem.Album? =
        SpotifyHomeParser.parseHomeAlbum(data)

    fun parseHomeArtist(data: JsonObject): SpotifyHomeFeedItem.Artist? =
        SpotifyHomeParser.parseHomeArtist(data)
}
