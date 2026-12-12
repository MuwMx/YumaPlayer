/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.innertube

import re.muwmix.yuma.innertube.browse.BrowseAlbumOps
import re.muwmix.yuma.innertube.browse.BrowseArtistOps
import re.muwmix.yuma.innertube.browse.BrowseChartItemConverter
import re.muwmix.yuma.innertube.browse.BrowseChartsOps
import re.muwmix.yuma.innertube.browse.BrowseFeedOps
import re.muwmix.yuma.innertube.browse.BrowseGenericOps
import re.muwmix.yuma.innertube.browse.BrowseLibraryOps
import re.muwmix.yuma.innertube.browse.BrowsePlaylistOps
import re.muwmix.yuma.innertube.browse.BrowseTwoRowItemConverter
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.BrowseEndpoint
import re.muwmix.yuma.innertube.models.MusicResponsiveListItemRenderer
import re.muwmix.yuma.innertube.models.MusicTwoRowItemRenderer
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.innertube.pages.AlbumPage
import re.muwmix.yuma.innertube.pages.ArtistItemsContinuationPage
import re.muwmix.yuma.innertube.pages.ArtistItemsPage
import re.muwmix.yuma.innertube.pages.ArtistPage
import re.muwmix.yuma.innertube.pages.BrowseResult
import re.muwmix.yuma.innertube.pages.ChartsPage
import re.muwmix.yuma.innertube.pages.ExplorePage
import re.muwmix.yuma.innertube.pages.HistoryPage
import re.muwmix.yuma.innertube.pages.HomePage
import re.muwmix.yuma.innertube.pages.LibraryContinuationPage
import re.muwmix.yuma.innertube.pages.LibraryPage
import re.muwmix.yuma.innertube.pages.MoodAndGenres
import re.muwmix.yuma.innertube.pages.PlaylistContinuationPage
import re.muwmix.yuma.innertube.pages.PlaylistPage

object BrowseClient {
    var traceLogger: ((String) -> Unit)? = null

    suspend fun album(browseId: String, withSongs: Boolean = true): Result<AlbumPage> =
        BrowseAlbumOps.album(browseId, withSongs)

    suspend fun albumSongs(playlistId: String, album: AlbumItem? = null): Result<List<SongItem>> =
        BrowseAlbumOps.albumSongs(playlistId, album)

    suspend fun artist(browseId: String): Result<ArtistPage> =
        BrowseArtistOps.artist(browseId)

    suspend fun artistItems(endpoint: BrowseEndpoint): Result<ArtistItemsPage> =
        BrowseArtistOps.artistItems(endpoint)

    suspend fun artistItemsContinuation(continuation: String): Result<ArtistItemsContinuationPage> =
        BrowseArtistOps.artistItemsContinuation(continuation)

    suspend fun playlist(playlistId: String): Result<PlaylistPage> =
        BrowsePlaylistOps.playlist(playlistId)

    suspend fun playlistContinuation(continuation: String, playlistId: String? = null): Result<PlaylistContinuationPage> =
        BrowsePlaylistOps.playlistContinuation(continuation, playlistId)

    suspend fun home(continuation: String? = null, params: String? = null): Result<HomePage> =
        BrowseFeedOps.home(continuation, params)

    suspend fun explore(): Result<ExplorePage> = BrowseFeedOps.explore()

    suspend fun newReleaseAlbums(): Result<List<AlbumItem>> = BrowseFeedOps.newReleaseAlbums()

    suspend fun moodAndGenres(): Result<List<MoodAndGenres>> = BrowseFeedOps.moodAndGenres()

    suspend fun browse(browseId: String, params: String? = null): Result<BrowseResult> =
        BrowseGenericOps.browse(browseId, params)

    suspend fun library(browseId: String, tabIndex: Int = 0): Result<LibraryPage> =
        BrowseLibraryOps.library(browseId, tabIndex)

    suspend fun libraryContinuation(continuation: String): Result<LibraryContinuationPage> =
        BrowseLibraryOps.libraryContinuation(continuation)

    suspend fun libraryRecentActivity(): Result<LibraryPage> =
        BrowseLibraryOps.libraryRecentActivity()

    suspend fun getChartsPage(continuation: String? = null): Result<ChartsPage> =
        BrowseChartsOps.getChartsPage(continuation)

    suspend fun musicHistory(): Result<HistoryPage> = BrowseLibraryOps.musicHistory()

    internal fun convertToChartItem(renderer: MusicResponsiveListItemRenderer): YTItem? =
        BrowseChartItemConverter.convertToChartItem(renderer)

    internal fun convertMusicTwoRowItem(renderer: MusicTwoRowItemRenderer): YTItem? =
        BrowseTwoRowItemConverter.convertMusicTwoRowItem(renderer)
}
