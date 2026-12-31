/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import re.muwmix.yuma.desktop.data.AccountSession
import re.muwmix.yuma.desktop.data.AccountsData
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.data.HistoryData
import re.muwmix.yuma.desktop.data.HistoryEntry
import re.muwmix.yuma.desktop.data.LibraryData
import re.muwmix.yuma.desktop.data.LocalPlaylist
import re.muwmix.yuma.desktop.data.SpotifySessionData
import re.muwmix.yuma.innertube.models.SongItem

enum class AppScreen(val title: String) {
    Home("Home"),
    Search("Search"),
    Library("Library"),
    Stats("Stats"),
    Settings("Settings"),
}

sealed interface DetailRoute {
    data class LocalPlaylistDetail(val id: String) : DetailRoute
    data class YouTubePlaylistDetail(val id: String, val title: String? = null) : DetailRoute
    data class AlbumDetail(val browseId: String, val playlistId: String? = null) : DetailRoute
    data class ArtistDetail(val id: String) : DetailRoute
    data class SpotifyPlaylistDetail(val id: String, val title: String? = null) : DetailRoute
}

/** Observable UI + domain state shared by all desktop screens. */
class AppState {
    var settings by mutableStateOf(DesktopSettings())
    var accounts by mutableStateOf(AccountsData())
    var library by mutableStateOf(LibraryData())
    var history by mutableStateOf(HistoryData())
    var spotify by mutableStateOf(SpotifySessionData())
    var currentAccount by mutableStateOf<AccountSession?>(null)

    val isLoggedIn: Boolean get() = currentAccount != null

    // Navigation
    var screen by mutableStateOf(AppScreen.Home)
    var detail by mutableStateOf<DetailRoute?>(null)
    var showLogin by mutableStateOf(false)
    var showPasteCookie by mutableStateOf(false)
    var showFullPlayer by mutableStateOf(false)
    var fullPlayerTab by mutableIntStateOf(0)
    var showAddToPlaylist by mutableStateOf<SongItem?>(null)
    var createPlaylistSong by mutableStateOf<SongItem?>(null)
    var showCreatePlaylist by mutableStateOf(false)
    var renamePlaylist by mutableStateOf<LocalPlaylist?>(null)
    var showSpotifyLogin by mutableStateOf(false)
    var showSpotifyImport by mutableStateOf(false)
    var showResetConfirm by mutableStateOf(false)
    var showSettingsEqualizer by mutableStateOf(false)
    var showSleepTimer by mutableStateOf(false)

    // Transient messages
    var snackbar by mutableStateOf<String?>(null)

    // Playback
    var queue by mutableStateOf<List<SongItem>>(emptyList())
    var queueIndex by mutableIntStateOf(-1)
    var currentSong by mutableStateOf<SongItem?>(null)
    var isPlaying by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var positionSec by mutableStateOf(0.0)
    var durationSec by mutableStateOf(0.0)
    var streamInfo by mutableStateOf<String?>(null)
    var playbackError by mutableStateOf<String?>(null)
    var shuffleOrder by mutableStateOf<List<Int>>(emptyList())
    var sleepRemainingSec by mutableIntStateOf(0)

    // Home/Search/Detail content
    var searchQuery by mutableStateOf("")
    var searchFilter by mutableStateOf("ALL")
    var searchResults by mutableStateOf<List<re.muwmix.yuma.innertube.models.YTItem>>(emptyList())
    var searchLoading by mutableStateOf(false)
    var searchError by mutableStateOf<String?>(null)
    var searchSuggestions by mutableStateOf<List<String>>(emptyList())
    var searchContinuation by mutableStateOf<String?>(null)
    var homeRefreshKey by mutableIntStateOf(0)

    // Home feed
    var homePage by mutableStateOf<re.muwmix.yuma.innertube.pages.HomePage?>(null)
    var homeLoading by mutableStateOf(false)
    var homeError by mutableStateOf<String?>(null)
    var homeChipTitle by mutableStateOf<String?>(null)

    // Login
    var loginBusy by mutableStateOf(false)
    var loginError by mutableStateOf<String?>(null)

    // Recently loaded thumbnails / detail
    var detailSongs by mutableStateOf<List<SongItem>>(emptyList())
    var detailLoading by mutableStateOf(false)
    var detailError by mutableStateOf<String?>(null)
    var detailTitle by mutableStateOf<String?>(null)
    var detailThumbnail by mutableStateOf<String?>(null)
    var detailSubtitle by mutableStateOf<String?>(null)
    var detailExtra by mutableStateOf<List<re.muwmix.yuma.innertube.models.YTItem>>(emptyList())

    // Lyrics
    var lyricsText by mutableStateOf<String?>(null)
    var lyricsLoading by mutableStateOf(false)
    var lyricsError by mutableStateOf<String?>(null)
    var lyricsProvider by mutableStateOf<String?>(null)

    // Spotify login wizard
    var spotifyLoginBusy by mutableStateOf(false)
    var spotifyCodePrompt by mutableStateOf<Int?>(null)
    var spotifyLoginError by mutableStateOf<String?>(null)
    var spotifyLoginEmail by mutableStateOf("")
    var spotifyImportBusy by mutableStateOf(false)
    var spotifyImportProgress by mutableStateOf<String?>(null)
    var spotifyPlaylists by mutableStateOf<List<re.muwmix.yuma.spotify.models.SpotifyPlaylist>>(emptyList())
    var spotifyPlaylistsLoading by mutableStateOf(false)

    // Library YouTube sync
    var librarySyncing by mutableStateOf(false)
    var youtubePlaylists by mutableStateOf<List<LocalPlaylist>>(emptyList())

    // Sync status
    var syncStatus by mutableStateOf("Idle")
    var syncBusy by mutableStateOf(false)

    // Derived helpers
    val likedSongs: List<SongItem> get() = library.likedSongs
    val likedIds: Set<String> get() = library.likedSongs.map { it.id }.toSet()
    fun isLiked(songId: String): Boolean = library.likedSongs.any { it.id == songId }
    fun playlist(id: String): LocalPlaylist? = library.playlists.firstOrNull { it.id == id }
    val localPlaylists: List<LocalPlaylist> get() = library.playlists.filter { !it.remote }
    val remotePlaylists: List<LocalPlaylist> get() = library.playlists.filter { it.remote }

    /** Total listening time in milliseconds, including the current session. */
    val totalListenedMs: Long get() = history.entries.sumOf { it.listenedMs }

    fun historyFor(songId: String): List<HistoryEntry> = history.entries.filter { it.videoId == songId }
}
