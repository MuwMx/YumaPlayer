/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.state

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import re.muwmix.yuma.desktop.auth.SpotifySessionManager
import re.muwmix.yuma.desktop.auth.YouTubeWebLogin
import re.muwmix.yuma.desktop.data.AccountSession
import re.muwmix.yuma.desktop.data.AccountsData
import re.muwmix.yuma.desktop.data.DesktopPaths
import re.muwmix.yuma.desktop.data.DesktopSettings
import re.muwmix.yuma.desktop.data.DesktopStore
import re.muwmix.yuma.desktop.data.EqualizerSettings
import re.muwmix.yuma.desktop.data.HistoryEntry
import re.muwmix.yuma.desktop.data.LibraryData
import re.muwmix.yuma.desktop.data.LocalPlaylist
import re.muwmix.yuma.desktop.data.SpotifySessionData
import re.muwmix.yuma.desktop.data.SyncPayload
import re.muwmix.yuma.desktop.data.SyncSettings
import re.muwmix.yuma.desktop.player.MpvPlayer
import re.muwmix.yuma.desktop.player.buildAudioFilter
import re.muwmix.yuma.desktop.playback.StreamResolver
import re.muwmix.yuma.desktop.platform.DesktopPlatform
import re.muwmix.yuma.desktop.sync.AndroidBackupImporter
import re.muwmix.yuma.desktop.sync.SyncManager
import re.muwmix.yuma.desktop.util.ImageLoader
import re.muwmix.yuma.innertube.SearchFilter
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.innertube.network.PlaybackAuthState
import re.muwmix.yuma.innertube.pages.AlbumPage
import re.muwmix.yuma.innertube.pages.ArtistPage
import re.muwmix.yuma.innertube.utils.completed
import re.muwmix.yuma.innertube.utils.hasYouTubeLoginCookie
import re.muwmix.yuma.spotify.Spotify
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.spotify.models.SpotifyPlaylistTrack
import re.muwmix.yuma.spotify.models.SpotifyTrack
import java.io.File
import java.util.Locale
import java.util.UUID
import javax.swing.JFileChooser
import kotlin.math.abs

/**
 * Central desktop controller: equivalent of Android's ViewModels + repositories + MusicService.
 * All public functions are safe to call from Compose UI (Main / Swing EDT).
 */
class AppController {
    val store = DesktopStore()
    val state = AppState()
    val player = MpvPlayer()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val persistDispatcher = Dispatchers.IO.limitedParallelism(1)

    val spotifyAuth: SpotifySessionManager = SpotifySessionManager(
        sessionProvider = { state.spotify },
        sessionSaver = { session -> persistSpotify(session) },
        deviceIdProvider = { store.deviceId() },
        logger = { message -> runCatching { System.err.println("[Spotify] $message") } },
    )

    private lateinit var syncManager: SyncManager
    private var syncStarted = false

    private var playRequestId = 0
    private var loadedSongId: String? = null
    private var activeHistoryId: String? = null
    private var lastHistoryTickNs: Long = 0L

    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private var searchRequestId = 0
    private var spotifyCodeDeferred: CompletableDeferred<String>? = null
    private var sleepJob: Job? = null

    init {
        // Load local state synchronously (tiny JSON files) so the first frame is complete.
        state.settings = store.loadSettings()
        state.accounts = store.loadAccounts()
        state.library = store.loadLibrary()
        state.history = store.loadHistory()
        state.spotify = store.loadSpotify()
        state.currentAccount = state.accounts.accounts.firstOrNull { it.id == state.accounts.selectedId }
            ?: state.accounts.accounts.firstOrNull()
        state.queue = state.library.queue
        state.queueIndex = state.library.queueIndex.coerceIn(-1, state.queue.lastIndex.coerceAtLeast(-1))
        state.shuffleOrder = state.library.shuffleOrder
        state.currentSong = state.queue.getOrNull(state.queueIndex)
        if (state.currentSong != null) {
            state.durationSec = (state.currentSong?.duration ?: 0).toDouble()
        }

        DesktopPlatform.init(store, state.settings)
        StreamResolver.diagnostic = { message ->
            runCatching { System.err.println("[Stream] $message") }
        }
        ImageLoader.configure(headers = { emptyMap() }, proxy = { DesktopPlatform.parseProxy(state.settings) })
        applyAccountAuth()
        if (state.settings.onboardingCompleted && !state.currentAccount?.cookie.isNullOrBlank()) {
            refreshCurrentAccountDataSyncId()
        }
        setupPlayerCallbacks()
        setupSyncManager()
        startHistoryTicker()

        if (state.settings.onboardingCompleted) {
            startSync()
            scope.launch {
                runCatching { player.setVolume(state.settings.volume) }
                applyEqualizerNow()
            }
        }
        restoreSpotifySession()
    }

    // ── Persistence helpers ──────────────────────────────────────────────

    private fun persistSettings(settings: DesktopSettings = state.settings) {
        scope.launch(persistDispatcher) { runCatching { store.saveSettings(settings) } }
    }

    private fun persistAccounts(accounts: AccountsData = state.accounts) {
        scope.launch(persistDispatcher) { runCatching { store.saveAccounts(accounts) } }
    }

    private fun persistLibrary() {
        val snapshot = state.library.copy(
            queue = state.queue,
            queueIndex = state.queueIndex,
            shuffleOrder = state.shuffleOrder,
        )
        state.library = snapshot
        scope.launch(persistDispatcher) { runCatching { store.saveLibrary(snapshot) } }
    }

    private fun persistHistory() {
        val snapshot = state.history
        scope.launch(persistDispatcher) { runCatching { store.saveHistory(snapshot) } }
    }

    private fun persistSpotify(session: SpotifySessionData) {
        state.spotify = session
        scope.launch(persistDispatcher) { runCatching { store.saveSpotify(session) } }
    }

    // ── Player callbacks ─────────────────────────────────────────────────

    private var lastPositionUpdateNs = 0L

    private fun setupPlayerCallbacks() {
        player.onTimePos = { pos ->
            val now = System.nanoTime()
            if (now - lastPositionUpdateNs > 120_000_000L || pos <= 0.05) {
                lastPositionUpdateNs = now
                scope.launch(Dispatchers.Main) { state.positionSec = pos }
            }
        }
        player.onDuration = { dur ->
            scope.launch(Dispatchers.Main) {
                if (dur > 0) state.durationSec = dur
            }
        }
        player.onPauseChanged = { paused ->
            scope.launch(Dispatchers.Main) {
                if (state.isPlaying == paused && loadedSongId != null) {
                    state.isPlaying = !paused
                    if (paused) pauseHistoryClock() else resumeHistoryClock()
                }
            }
        }
        player.onPlayingChanged = { playing ->
            if (playing) scope.launch(Dispatchers.Main) { state.playbackError = null }
        }
        player.onEnded = {
            scope.launch(Dispatchers.Main) { onTrackEnded() }
        }
        player.onError = { message ->
            scope.launch(Dispatchers.Main) {
                state.playbackError = message
                if (state.isLoading) {
                    state.isLoading = false
                    state.isPlaying = false
                }
                snackbar(message)
            }
        }
    }

    private fun setupSyncManager() {
        syncManager = SyncManager(
            scope = scope,
            deviceId = store.deviceId(),
            getSettings = { state.settings },
            buildPayload = { buildSyncPayload() },
            pullApply = { payload, applyPreferences -> applySyncPayload(payload, applyPreferences) },
            importBackup = { file -> importBackupFile(file) },
            onStatus = { status -> scope.launch(Dispatchers.Main) { state.syncStatus = status } },
            onSynced = { timestamp ->
                scope.launch(Dispatchers.Main) {
                    if (state.settings.lastSyncAt != timestamp) {
                        state.settings = state.settings.copy(lastSyncAt = timestamp)
                        persistSettings(state.settings)
                    }
                }
            },
        )
    }

    private fun startSync() {
        if (syncStarted) return
        syncStarted = true
        runCatching { syncManager.start() }
    }

    // ── Settings ─────────────────────────────────────────────────────────

    fun updateSettings(transform: (DesktopSettings) -> DesktopSettings) {
        val previous = state.settings
        val updated = transform(previous)
        if (updated == previous) return
        state.settings = updated
        persistSettings(updated)
        applyRuntimeSettings(previous, updated)
        if (updated.onboardingCompleted) startSync()
        if (syncStarted) syncManager.requestSync()
    }

    private fun applyRuntimeSettings(previous: DesktopSettings, settings: DesktopSettings) {
        runCatching { DesktopPlatform.applySettings(settings) }
        runCatching {
            ImageLoader.configure(headers = { emptyMap() }, proxy = { DesktopPlatform.parseProxy(settings) })
        }
        if (previous.volume != settings.volume || previous.equalizer != settings.equalizer) {
            scope.launch(Dispatchers.IO) {
                if (previous.volume != settings.volume) runCatching { player.setVolume(settings.volume) }
                if (previous.equalizer != settings.equalizer) {
                    runCatching { player.setAudioFilter(buildAudioFilter(settings.equalizer)) }
                }
            }
        }
    }

    private suspend fun applyEqualizerNow() {
        val af = buildAudioFilter(state.settings.equalizer)
        withContext(Dispatchers.IO) { runCatching { player.setAudioFilter(af) } }
    }

    private var equalizerDebounceJob: Job? = null

    fun updateEqualizer(eq: EqualizerSettings) {
        if (eq == state.settings.equalizer) return
        state.settings = state.settings.copy(equalizer = eq)
        equalizerDebounceJob?.cancel()
        equalizerDebounceJob = scope.launch {
            delay(100)
            val snapshot = state.settings
            persistSettings(snapshot)
            withContext(Dispatchers.IO) { runCatching { player.setAudioFilter(buildAudioFilter(snapshot.equalizer)) } }
            if (syncStarted) runCatching { syncManager.requestSync() }
        }
    }

    fun reapplyEqualizer() {
        scope.launch(Dispatchers.IO) { runCatching { player.setAudioFilter(buildAudioFilter(state.settings.equalizer)) } }
    }

    fun completeOnboarding() {
        updateSettings { it.copy(onboardingCompleted = true) }
        persistSettings()
        if (!state.isLoggedIn) state.showLogin = true
    }

    fun dismissLogin() {
        state.showLogin = false
        state.loginError = null
    }

    // ── Snackbar ─────────────────────────────────────────────────────────

    private var snackbarJob: Job? = null
    fun snackbar(message: String) {
        state.snackbar = message
        snackbarJob?.cancel()
        snackbarJob = scope.launch {
            delay(3800)
            if (state.snackbar == message) state.snackbar = null
        }
    }

    fun dismissSnackbar() {
        state.snackbar = null
    }

    // ── Navigation ───────────────────────────────────────────────────────

    fun openScreen(screen: AppScreen) {
        state.detail = null
        state.screen = screen
        when (screen) {
            AppScreen.Home -> if (state.homePage == null || state.homeError != null) loadHome()
            AppScreen.Library -> if (state.settings.onboardingCompleted && state.isLoggedIn) {
                if (state.library.playlists.none { it.remote }) syncYouTubeLibrary(silent = true)
            }
            AppScreen.Settings -> Unit
            else -> Unit
        }
    }

    fun openDetail(route: DetailRoute) {
        state.detail = route
        loadDetail(route)
    }

    fun backFromDetail() {
        state.detail = null
    }

    // ── YouTube account / login ──────────────────────────────────────────

    private fun applyAccountAuth() {
        val account = state.currentAccount
        YouTube.authState = if (account != null) {
            DesktopPlatform.authStateFromSession(account.cookie, account.visitorData, account.dataSyncId).sanitizedDataSyncId()
        } else {
            PlaybackAuthState.EMPTY
        }
    }

    /**
     * Resolves a fresh YouTube dataSyncId for [cookie] through the account switcher endpoint.
     * The stored value can be stale (older backups contain legacy channel-scoped IDs that the
     * API now rejects with HTTP 400 when sent as onBehalfOfUser). Resolving always starts from
     * an auth state without dataSyncId so a stale stored value cannot poison the request.
     */
    private suspend fun resolveDataSyncId(cookie: String, visitorData: String?): String? {
        val base = DesktopPlatform.authStateFromSession(cookie, visitorData, null)
        if (!base.hasLoginCookie) return null
        val previous = YouTube.authState
        return try {
            YouTube.authState = base
            withContext(Dispatchers.IO) {
                runCatching {
                    withTimeout(12_000L) { YouTube.accountDataSyncId().getOrThrow() }
                }.getOrNull()
            }?.takeIf { it.isNotBlank() }
        } finally {
            YouTube.authState = previous
        }
    }

    private fun refreshCurrentAccountDataSyncId() {
        val account = state.currentAccount ?: return
        if (account.cookie.isBlank()) return
        scope.launch {
            val resolved = resolveDataSyncId(account.cookie, account.visitorData) ?: return@launch
            val latest = state.accounts.accounts.firstOrNull { it.id == account.id } ?: return@launch
            if (latest.dataSyncId == resolved) return@launch
            val updatedAccount = latest.copy(dataSyncId = resolved)
            state.accounts = state.accounts.copy(
                accounts = state.accounts.accounts.map { if (it.id == account.id) updatedAccount else it },
            )
            if (state.accounts.selectedId == account.id) {
                state.currentAccount = updatedAccount
                applyAccountAuth()
                if (state.homeError != null) loadHome()
            }
            persistAccounts()
        }
    }

    fun startYouTubeWebLogin() {
        runCatching {
            YouTubeWebLogin.open(
                onResult = { cookie, visitor, dataSync, poToken ->
                    scope.launch(Dispatchers.Main) {
                        completeYouTubeLogin(cookie, visitor, dataSync, poToken)
                    }
                },
                onError = { message ->
                    scope.launch(Dispatchers.Main) { snackbar(message) }
                },
            )
            snackbar("Finish signing in in the browser window — Yuma captures your session automatically.")
        }.onFailure { snackbar("Could not open login window: ${it.message}") }
    }

    fun loginWithCookies(cookie: String, visitorData: String? = null, dataSyncId: String? = null) {
        val cleaned = cookie.trim().removePrefix("Cookie:").trim()
        if (cleaned.isBlank()) {
            state.loginError = "Paste your YouTube Music cookies first."
            return
        }
        scope.launch(Dispatchers.Main) {
            completeYouTubeLogin(cleaned, visitorData, dataSyncId, null)
        }
    }

    fun completeYouTubeLogin(
        cookie: String,
        visitorData: String?,
        dataSyncId: String?,
        poToken: String?,
    ) {
        scope.launch(Dispatchers.Main) {
            state.loginBusy = true
            state.loginError = null
            try {
                if (!hasYouTubeLoginCookie(cookie)) {
                    throw IllegalStateException(
                        "Those cookies don't contain a YouTube login (SAPISID / __Secure-3PAPISID / SID missing).",
                    )
                }
                var auth = PlaybackAuthState(
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId,
                    poToken = poToken,
                ).normalized().sanitizedDataSyncId()
                YouTube.authState = auth
                if (auth.dataSyncId.isNullOrBlank()) {
                    val resolved = resolveDataSyncId(auth.cookie.orEmpty(), auth.visitorData)
                    if (!resolved.isNullOrBlank()) {
                        auth = auth.copy(dataSyncId = resolved).normalized().sanitizedDataSyncId()
                        YouTube.authState = auth
                    }
                }
                val info = withContext(Dispatchers.IO) {
                    runCatching { YouTube.accountInfo().getOrThrow() }.getOrNull()
                }
                val fallbackName = info?.name?.takeIf { it.isNotBlank() }
                    ?: info?.email?.takeIf { it.isNotBlank() }
                    ?: "YouTube Music Account"
                val id = auth.dataSyncId?.takeIf { it.isNotBlank() }?.let { "yt-$it" }
                    ?: info?.email?.takeIf { it.isNotBlank() }?.let { "email-$it" }
                    ?: "yt-" + UUID.randomUUID()
                val existing = state.accounts.accounts.firstOrNull { acc ->
                    acc.id == id ||
                        (auth.dataSyncId != null && acc.dataSyncId == auth.dataSyncId) ||
                        (info?.email != null && acc.email.equals(info.email, ignoreCase = true))
                }
                val session = AccountSession(
                    id = existing?.id ?: id,
                    name = info?.name?.takeIf { it.isNotBlank() } ?: existing?.name ?: fallbackName,
                    email = info?.email ?: existing?.email.orEmpty(),
                    channelHandle = info?.channelHandle ?: existing?.channelHandle.orEmpty(),
                    thumbnailUrl = info?.thumbnailUrl ?: existing?.thumbnailUrl,
                    cookie = auth.cookie ?: cookie,
                    visitorData = auth.visitorData,
                    dataSyncId = auth.dataSyncId,
                    savedAt = System.currentTimeMillis(),
                    ytmSync = existing?.ytmSync ?: true,
                )
                val updatedAccounts = state.accounts.accounts.filterNot { it.id == session.id } + session
                state.accounts = AccountsData(accounts = updatedAccounts, selectedId = session.id)
                persistAccounts()
                state.currentAccount = session
                applyAccountAuth()
                if (!state.settings.onboardingCompleted) {
                    updateSettings { it.copy(onboardingCompleted = true) }
                }
                state.showLogin = false
                state.showPasteCookie = false
                state.loginError = null
                snackbar("Logged in successfully")
                startSync()
                syncYouTubeLibrary(silent = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.loginError = e.message ?: "YouTube login failed"
                snackbar(state.loginError ?: "YouTube login failed")
            } finally {
                state.loginBusy = false
            }
        }
    }

    fun switchAccount(accountId: String) {
        val account = state.accounts.accounts.firstOrNull { it.id == accountId } ?: return
        state.accounts = state.accounts.copy(selectedId = account.id)
        persistAccounts()
        state.currentAccount = account
        applyAccountAuth()
        refreshCurrentAccountDataSyncId()
        snackbar("Switched to ${account.label}")
        state.homePage = null
        if (state.screen == AppScreen.Home) loadHome()
        syncYouTubeLibrary(silent = true)
    }

    fun removeAccount(accountId: String) {
        val remaining = state.accounts.accounts.filterNot { it.id == accountId }
        val selected = state.accounts.selectedId.takeIf { id -> remaining.any { it.id == id } }
            ?: remaining.firstOrNull()?.id
        state.accounts = AccountsData(accounts = remaining, selectedId = selected)
        persistAccounts()
        state.currentAccount = remaining.firstOrNull { it.id == selected }
        applyAccountAuth()
        state.homePage = null
        state.homeError = null
        if (state.screen == AppScreen.Home) loadHome()
        snackbar("Account removed")
    }

    fun logoutCurrent() {
        val id = state.currentAccount?.id ?: return
        val updated = state.accounts.accounts.map { if (it.id == id) it.copy(cookie = "") else it }
        state.accounts = state.accounts.copy(accounts = updated)
        persistAccounts()
        state.currentAccount = null
        state.accounts = state.accounts.copy(selectedId = null)
        persistAccounts()
        applyAccountAuth()
        state.homePage = null
        state.homeError = null
        if (state.screen == AppScreen.Home) loadHome()
        snackbar("Logged out")
    }

    // ── Home ─────────────────────────────────────────────────────────────

    fun loadHome() {
        if (state.homeLoading) return
        scope.launch(Dispatchers.Main) {
            state.homeLoading = true
            state.homeError = null
            try {
                val page = withContext(Dispatchers.IO) { YouTube.home().getOrThrow() }
                state.homePage = page
                state.homeError = null
                state.homeChipTitle = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.homeError = e.message ?: "Could not load home feed"
            } finally {
                state.homeLoading = false
            }
        }
    }

    fun selectHomeChip(title: String?) {
        if (state.homeLoading) return
        scope.launch(Dispatchers.Main) {
            state.homeChipTitle = title
            state.homeLoading = true
            state.homeError = null
            try {
                val page = withContext(Dispatchers.IO) {
                    val chip = state.homePage?.chips?.firstOrNull { it.title == title }
                    YouTube.home(params = chip?.endpoint?.params).getOrThrow()
                }
                state.homePage = page
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.homeError = e.message ?: "Could not load feed"
            } finally {
                state.homeLoading = false
            }
        }
    }

    // ── Search ───────────────────────────────────────────────────────────

    fun onSearchQueryChanged(query: String) {
        state.searchQuery = query
        searchJob?.cancel()
        suggestionJob?.cancel()
        val requestId = ++searchRequestId
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            state.searchSuggestions = emptyList()
            state.searchResults = emptyList()
            state.searchError = null
            state.searchContinuation = null
            state.searchLoading = false
            return
        }
        // Live search-as-you-type: clear stale results and show progress immediately.
        state.searchSuggestions = emptyList()
        state.searchError = null
        state.searchResults = emptyList()
        state.searchContinuation = null
        state.searchLoading = true
        val filterName = state.searchFilter.ifBlank { "ALL" }
        suggestionJob = scope.launch {
            delay(140)
            val suggestions = withContext(Dispatchers.IO) {
                runCatching { YouTube.searchSuggestions(trimmed).getOrNull() }.getOrNull()
            }
            if (requestId == searchRequestId && state.searchQuery.trim() == trimmed) {
                state.searchSuggestions = suggestions?.queries.orEmpty().take(10)
            }
        }
        searchJob = scope.launch(Dispatchers.Main) {
            delay(320)
            executeSearch(trimmed, filterName, requestId)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        suggestionJob?.cancel()
        searchRequestId++
        state.searchQuery = ""
        state.searchSuggestions = emptyList()
        state.searchResults = emptyList()
        state.searchError = null
        state.searchContinuation = null
        state.searchLoading = false
    }

    private suspend fun executeSearch(q: String, filterName: String, requestId: Int) {
        try {
            val filter = filterFor(filterName)
            val result = withContext(Dispatchers.IO) {
                YouTube.search(q, filter = filter).getOrThrow()
            }
            if (requestId != searchRequestId) return
            state.searchResults = applyContentFilters(result.items)
            state.searchContinuation = result.continuation
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (requestId != searchRequestId) return
            state.searchError = e.message ?: "Search failed"
            state.searchResults = emptyList()
            state.searchContinuation = null
        } finally {
            if (requestId == searchRequestId) state.searchLoading = false
        }
    }

    private fun launchSearch(q: String, filterName: String, delayMs: Long, recordRecent: Boolean) {
        searchJob?.cancel()
        val requestId = ++searchRequestId
        state.searchError = null
        state.searchResults = emptyList()
        state.searchContinuation = null
        state.searchLoading = true
        if (recordRecent) addRecentSearch(q)
        searchJob = scope.launch(Dispatchers.Main) {
            if (delayMs > 0) delay(delayMs)
            executeSearch(q, filterName, requestId)
        }
    }

    private fun filterFor(name: String): SearchFilter? = when (name.uppercase(Locale.ROOT)) {
        "SONGS" -> SearchFilter.FILTER_SONG
        "VIDEOS" -> SearchFilter.FILTER_VIDEO
        "ALBUMS" -> SearchFilter.FILTER_ALBUM
        "ARTISTS" -> SearchFilter.FILTER_ARTIST
        "PLAYLISTS" -> SearchFilter.FILTER_FEATURED_PLAYLIST
        else -> null
    }

    private fun applyContentFilters(items: List<YTItem>): List<YTItem> {
        var result: List<YTItem> = items
        if (state.settings.explicitFilter) {
            result = result.filter { !it.explicit }
        }
        if (state.settings.videoFilter) {
            result = result.filter { item ->
                when (item) {
                    is SongItem -> {
                        val type = item.endpoint?.watchEndpointMusicSupportedConfigs
                            ?.watchEndpointMusicConfig?.musicVideoType
                        type != "MUSIC_VIDEO_TYPE_OMV" && type != "MUSIC_VIDEO_TYPE_UGC"
                    }
                    else -> true
                }
            }
        }
        return result
    }

    fun submitSearch(query: String = state.searchQuery) {
        val q = query.trim()
        if (q.isBlank()) return
        suggestionJob?.cancel()
        state.searchQuery = q
        state.searchSuggestions = emptyList()
        state.searchFilter = state.searchFilter.ifBlank { "ALL" }
        launchSearch(q, state.searchFilter, delayMs = 0, recordRecent = true)
    }

    fun setSearchFilter(filter: String) {
        state.searchFilter = filter
        if (state.searchQuery.isNotBlank()) {
            suggestionJob?.cancel()
            state.searchSuggestions = emptyList()
            launchSearch(state.searchQuery.trim(), filter, delayMs = 0, recordRecent = false)
        }
    }

    fun loadMoreSearch() {
        val continuation = state.searchContinuation ?: return
        if (state.searchLoading) return
        val requestId = searchRequestId
        scope.launch(Dispatchers.Main) {
            state.searchLoading = true
            try {
                val result = withContext(Dispatchers.IO) {
                    YouTube.searchContinuation(continuation).getOrThrow()
                }
                if (requestId != searchRequestId) return@launch
                state.searchResults = state.searchResults + applyContentFilters(result.items)
                state.searchContinuation = result.continuation
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (requestId == searchRequestId) snackbar("Could not load more: ${e.message}")
            } finally {
                if (requestId == searchRequestId) state.searchLoading = false
            }
        }
    }

    private fun addRecentSearch(query: String) {
        val existing = state.library.recentSearches.filterNot { it.equals(query, ignoreCase = true) }
        state.library = state.library.copy(recentSearches = (listOf(query) + existing).take(12))
        persistLibrary()
    }

    fun removeRecentSearch(query: String) {
        state.library = state.library.copy(recentSearches = state.library.recentSearches.filterNot { it == query })
        persistLibrary()
    }

    // ── Library & playlists ──────────────────────────────────────────────

    fun toggleLike(song: SongItem) {
        val currentlyLiked = state.isLiked(song.id)
        val newLiked = !currentlyLiked
        val old = state.library.likedSongs
        state.library = if (newLiked) {
            state.library.copy(likedSongs = listOf(song) + old.filterNot { it.id == song.id })
        } else {
            state.library.copy(likedSongs = old.filterNot { it.id == song.id })
        }
        persistLibrary()
        if (newLiked) snackbar("Added \"${song.title}\" to liked songs") else snackbar("Removed from liked songs")
        if (state.isLoggedIn) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { YouTube.likeVideo(song.id, newLiked) }.getOrNull()
                }
                if (result == null || result.isFailure) {
                    // Keep local state but surface the remote issue.
                    snackbar("Saved locally — YouTube Music sync failed")
                }
                syncManager.requestSync()
            }
        }
    }

    fun toggleDislike(song: SongItem) {
        scope.launch {
            if (state.isLoggedIn) {
                withContext(Dispatchers.IO) { runCatching { YouTube.dislikeVideo(song.id) } }
            }
            if (state.isLiked(song.id)) {
                state.library = state.library.copy(likedSongs = state.library.likedSongs.filterNot { it.id == song.id })
                persistLibrary()
            }
            snackbar("Noted — Yuma will play fewer songs like this")
        }
    }

    private fun isYouTubeVideoId(id: String): Boolean = Regex("^[A-Za-z0-9_-]{11}$").matches(id)

    fun createPlaylist(title: String, songs: List<SongItem> = emptyList(), onCreated: ((LocalPlaylist) -> Unit)? = null) {
        val cleanTitle = title.trim().ifBlank { "New playlist" }
        scope.launch {
            var ytId: String? = null
            var remoteWarning: String? = null
            if (state.isLoggedIn) {
                val createdId = withContext(Dispatchers.IO) {
                    runCatching {
                        YouTube.createPlaylist(cleanTitle).getOrThrow().removePrefix("VL")
                    }.getOrNull()
                }
                ytId = createdId
                if (createdId == null) {
                    remoteWarning = "Saved locally — YouTube Music sync failed"
                } else {
                    val videoIds = songs.map { it.id }.filter { isYouTubeVideoId(it) }.distinct()
                    if (videoIds.isNotEmpty()) {
                        val added = withContext(Dispatchers.IO) {
                            runCatching { YouTube.addSongsToPlaylist(createdId, videoIds).getOrThrow() }
                        }
                        if (added.isFailure) {
                            remoteWarning = "Playlist created, but some songs couldn't be added to YouTube Music"
                        }
                    }
                }
            }
            val now = System.currentTimeMillis()
            val playlist = LocalPlaylist(
                id = "local-" + UUID.randomUUID(),
                title = cleanTitle,
                thumbnail = songs.firstOrNull()?.thumbnail,
                songs = songs,
                remote = false,
                youtubeId = ytId,
                createdAt = now,
                updatedAt = now,
            )
            state.library = state.library.copy(playlists = state.library.playlists + playlist)
            persistLibrary()
            state.showCreatePlaylist = false
            snackbar(remoteWarning ?: "Playlist \"$cleanTitle\" created")
            onCreated?.invoke(playlist)
            if (syncStarted) syncManager.requestSync()
        }
    }

    fun renamePlaylist(playlistId: String, newTitle: String) {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isBlank()) return
        val playlist = state.playlist(playlistId) ?: return
        scope.launch {
            if (state.isLoggedIn && playlist.youtubeId != null) {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { YouTube.renamePlaylist(playlist.youtubeId, cleanTitle).isSuccess }.getOrDefault(false)
                }
                if (!ok) {
                    snackbar("Couldn't rename on YouTube Music")
                    return@launch
                }
            }
            updatePlaylist(playlistId) { it.copy(title = cleanTitle, updatedAt = System.currentTimeMillis()) }
            state.renamePlaylist = null
            snackbar("Playlist renamed")
            if (syncStarted) syncManager.requestSync()
        }
    }

    fun deletePlaylist(playlistId: String) {
        val playlist = state.playlist(playlistId) ?: return
        scope.launch {
            var remoteWarning: String? = null
            if (state.isLoggedIn && playlist.youtubeId != null && (playlist.remote || playlist.syncToAccount)) {
                val deleted = withContext(Dispatchers.IO) {
                    runCatching { YouTube.deletePlaylist(playlist.youtubeId.removePrefix("VL")).isSuccess }.getOrDefault(false)
                }
                if (!deleted) remoteWarning = "Deleted locally — couldn't delete on YouTube Music"
            }
            state.library = state.library.copy(playlists = state.library.playlists.filterNot { it.id == playlistId })
            persistLibrary()
            if ((state.detail as? DetailRoute.LocalPlaylistDetail)?.id == playlistId ||
                (state.detail as? DetailRoute.YouTubePlaylistDetail)?.id == playlist.youtubeId
            ) {
                state.detail = null
            }
            snackbar(remoteWarning ?: "Playlist \"${playlist.title}\" deleted")
            if (syncStarted) syncManager.requestSync()
        }
    }

    fun addToPlaylist(playlistId: String, song: SongItem) {
        val playlist = state.playlist(playlistId) ?: return
        if (playlist.songs.any { it.id == song.id }) {
            snackbar("Already in ${playlist.title}")
            return
        }
        scope.launch {
            val ytId = playlist.youtubeId
            if (state.isLoggedIn && ytId != null && (playlist.remote || playlist.syncToAccount) && isYouTubeVideoId(song.id)) {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { YouTube.addToPlaylist(ytId.removePrefix("VL"), song.id).isSuccess }.getOrDefault(false)
                }
                if (!ok) {
                    snackbar("Couldn't add to \"${playlist.title}\" on YouTube Music")
                    return@launch
                }
            }
            updatePlaylist(playlistId) {
                it.copy(
                    songs = it.songs + song,
                    thumbnail = it.thumbnail ?: song.thumbnail,
                    updatedAt = System.currentTimeMillis(),
                )
            }
            state.showAddToPlaylist = null
            snackbar("Added \"${song.title}\" to ${playlist.title}")
            if (syncStarted) syncManager.requestSync()
        }
    }

    fun removeFromPlaylist(playlistId: String, song: SongItem) {
        val playlist = state.playlist(playlistId) ?: return
        scope.launch {
            val ytId = playlist.youtubeId
            if (state.isLoggedIn && ytId != null && (playlist.remote || playlist.syncToAccount)) {
                val setVideoId = song.setVideoId ?: withContext(Dispatchers.IO) {
                    runCatching {
                        YouTube.playlist(cleanPlaylistBrowseId(ytId)).getOrNull()
                            ?.songs?.firstOrNull { it.id == song.id }?.setVideoId
                    }.getOrNull()
                }
                if (setVideoId != null) {
                    val removed = withContext(Dispatchers.IO) {
                        runCatching { YouTube.removeFromPlaylist(ytId.removePrefix("VL"), song.id, setVideoId).isSuccess }.getOrDefault(false)
                    }
                    if (!removed) {
                        snackbar("Couldn't remove from YouTube Music — try again")
                        return@launch
                    }
                } else {
                    snackbar("Couldn't remove from YouTube Music (missing playlist entry id)")
                    return@launch
                }
            }
            updatePlaylist(playlistId) {
                it.copy(
                    songs = it.songs.filterNot { s -> s.id == song.id },
                    updatedAt = System.currentTimeMillis(),
                )
            }
            snackbar("Removed \"${song.title}\" from ${playlist.title}")
            if (syncStarted) syncManager.requestSync()
        }
    }

    private fun updatePlaylist(playlistId: String, transform: (LocalPlaylist) -> LocalPlaylist) {
        state.library = state.library.copy(
            playlists = state.library.playlists.map { if (it.id == playlistId) transform(it) else it },
        )
        persistLibrary()
        if ((state.detail as? DetailRoute.LocalPlaylistDetail)?.id == playlistId) {
            val updated = state.playlist(playlistId)
            if (updated != null) {
                state.detailSongs = updated.songs
                state.detailTitle = updated.title
                state.detailThumbnail = updated.thumbnail
                state.detailSubtitle = "${updated.songs.size} songs"
            }
        }
    }

    fun createPlaylistAndAdd(song: SongItem, title: String) {
        createPlaylist(title, listOf(song))
    }

    // ── YouTube library sync ─────────────────────────────────────────────

    /**
     * Pushes local playlists that were created offline (or whose remote creation failed)
     * to the signed-in YouTube Music account. Returns the number pushed.
     */
    private suspend fun pushUnsyncedPlaylistsToYouTube(): Int {
        if (!state.isLoggedIn) return 0
        val candidates = state.library.playlists.filter { p ->
            !p.remote && p.youtubeId == null && p.syncToAccount &&
                (p.songs.isEmpty() || p.songs.any { isYouTubeVideoId(it.id) })
        }
        var pushed = 0
        for (p in candidates) {
            val videoIds = p.songs.map { it.id }.filter { isYouTubeVideoId(it) }.distinct()
            val ytId = withContext(Dispatchers.IO) {
                runCatching {
                    val created = YouTube.createPlaylist(p.title).getOrThrow().removePrefix("VL")
                    if (videoIds.isNotEmpty()) {
                        // Keep the created playlist id even if adding a batch fails so the next
                        // sync reuses it instead of creating a duplicate playlist.
                        runCatching { YouTube.addSongsToPlaylist(created, videoIds).getOrThrow() }
                    }
                    created
                }.getOrNull()
            }
            if (!ytId.isNullOrBlank()) {
                updatePlaylist(p.id) { it.copy(youtubeId = ytId, updatedAt = System.currentTimeMillis()) }
                pushed++
            }
        }
        return pushed
    }

    fun syncYouTubeLibrary(silent: Boolean = false) {
        if (!state.isLoggedIn || state.librarySyncing) return
        scope.launch(Dispatchers.Main) {
            state.librarySyncing = true
            try {
                if (state.settings.syncEnabled) syncManager.requestSync()
                val settingsSnapshot = state.settings
                val pushedCount = runCatching { pushUnsyncedPlaylistsToYouTube() }.getOrDefault(0)
                val likedPage = withContext(Dispatchers.IO) {
                    YouTube.library("FEmusic_liked_videos").completed().getOrThrow()
                }
                var remoteSongs = likedPage.items.filterIsInstance<SongItem>().reversed()
                if (settingsSnapshot.explicitFilter) remoteSongs = remoteSongs.filterNot { it.explicit }

                val playlistsPage = withContext(Dispatchers.IO) {
                    runCatching { YouTube.library("FEmusic_liked_playlists").completed().getOrNull() }.getOrNull()
                }
                val remoteItems = playlistsPage?.items
                    ?.filterIsInstance<PlaylistItem>()
                    ?.filterNot { it.id == "LM" || it.id == "SE" }
                    ?.reversed()
                    .orEmpty()

                val now = System.currentTimeMillis()
                val existing = state.library.playlists
                val remoteIds = remoteItems.map { it.id.removePrefix("VL") }.toSet()
                val previousByYtId = existing.mapNotNull { p ->
                    val yt = p.youtubeId?.removePrefix("VL")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    yt to p
                }.toMap()
                val mergedRemote = remoteItems.map { p ->
                    val pid = p.id.removePrefix("VL")
                    val prev = previousByYtId[pid]
                    LocalPlaylist(
                        id = prev?.id ?: "yt-$pid",
                        title = p.title,
                        description = p.description.orEmpty(),
                        thumbnail = p.thumbnail ?: prev?.thumbnail,
                        songs = prev?.songs.orEmpty(),
                        remote = true,
                        youtubeId = pid,
                        author = p.author?.name ?: prev?.author,
                        createdAt = prev?.createdAt ?: now,
                        updatedAt = now,
                        syncToAccount = prev?.syncToAccount ?: true,
                    )
                }
                // Keep local playlists that aren't in the remote feed yet (offline creations, newly
                // created playlists whose library entry is delayed) instead of dropping them.
                val localOnly = existing.filter { p ->
                    !p.remote && (p.youtubeId == null || p.youtubeId.removePrefix("VL") !in remoteIds)
                }
                val mergedPlaylists = if (playlistsPage == null) existing else localOnly + mergedRemote
                val mergedLiked = if (remoteSongs.isNotEmpty() || likedPage.isComplete) remoteSongs else state.library.likedSongs
                state.library = state.library.copy(
                    likedSongs = mergedLiked,
                    playlists = mergedPlaylists,
                    lastSyncedAt = now,
                )
                persistLibrary()
                state.youtubePlaylists = mergedRemote
                if (!silent) snackbar(
                    "YouTube Music library synced (${mergedLiked.size} liked songs, ${mergedRemote.size} playlists" +
                        (if (pushedCount > 0) ", $pushedCount uploaded" else "") + ")",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!silent) snackbar("Library sync failed: ${e.message ?: "network error"}")
            } finally {
                state.librarySyncing = false
            }
        }
    }

    private fun cleanPlaylistBrowseId(id: String): String = if (id.startsWith("VL")) id else "VL$id"

    private fun loadRemotePlaylistSongs(playlistId: String, browseId: String, silent: Boolean = false) {
        if (state.detailLoading) return
        scope.launch(Dispatchers.Main) {
            state.detailLoading = true
            state.detailError = null
            try {
                val page = withContext(Dispatchers.IO) {
                    YouTube.playlist(cleanPlaylistBrowseId(browseId)).completed().getOrThrow()
                }
                var songs = page.songs
                if (state.settings.explicitFilter) songs = songs.filterNot { it.explicit }
                state.detailSongs = songs
                state.detailTitle = page.playlist.title
                state.detailThumbnail = page.playlist.thumbnail
                state.detailSubtitle = buildString {
                    append(page.playlist.author?.name ?: "YouTube Music")
                    append(" • ")
                    append("${songs.size} songs")
                }
                state.detailExtra = emptyList()
                val currentPlaylist = state.playlist(playlistId)
                if (currentPlaylist != null) {
                    updatePlaylist(playlistId) {
                        it.copy(
                            songs = songs,
                            title = page.playlist.title,
                            description = page.playlist.description ?: it.description,
                            thumbnail = page.playlist.thumbnail ?: it.thumbnail,
                            updatedAt = System.currentTimeMillis(),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.detailError = e.message ?: "Could not load playlist"
                if (!silent) snackbar("Could not load playlist: ${e.message}")
            } finally {
                state.detailLoading = false
            }
        }
    }

    // ── Detail loading ───────────────────────────────────────────────────

    fun loadDetail(route: DetailRoute) {
        state.detailError = null
        state.detailExtra = emptyList()
        when (route) {
            is DetailRoute.LocalPlaylistDetail -> {
                val playlist = state.playlist(route.id)
                if (playlist == null) {
                    state.detailSongs = emptyList()
                    state.detailTitle = "Playlist"
                    return
                }
                state.detailTitle = playlist.title
                state.detailThumbnail = playlist.thumbnail
                state.detailSubtitle = buildString {
                    append(playlist.author ?: if (playlist.remote) "YouTube Music" else "Yuma Player")
                    append(" • ")
                    append("${playlist.songs.size} songs")
                }
                state.detailSongs = playlist.songs
                if (playlist.remote && playlist.youtubeId != null && playlist.songs.isEmpty()) {
                    loadRemotePlaylistSongs(playlist.id, playlist.youtubeId)
                }
            }
            is DetailRoute.YouTubePlaylistDetail -> {
                state.detailSongs = emptyList()
                state.detailTitle = route.title ?: "Playlist"
                state.detailThumbnail = null
                state.detailSubtitle = "Loading…"
                loadRemotePlaylistSongs(playlistId = "yt-${route.id}", browseId = route.id, silent = true)
            }
            is DetailRoute.AlbumDetail -> loadAlbumDetail(route)
            is DetailRoute.ArtistDetail -> loadArtistDetail(route)
            is DetailRoute.SpotifyPlaylistDetail -> loadSpotifyDetail(route)
        }
    }

    private fun loadAlbumDetail(route: DetailRoute.AlbumDetail) {
        scope.launch(Dispatchers.Main) {
            state.detailLoading = true
            state.detailSongs = emptyList()
            state.detailError = null
            try {
                val page: AlbumPage = withContext(Dispatchers.IO) { YouTube.album(route.browseId).getOrThrow() }
                var songs = page.songs
                if (state.settings.explicitFilter) songs = songs.filterNot { it.explicit }
                state.detailSongs = songs
                state.detailTitle = page.album.title
                state.detailThumbnail = page.album.thumbnail
                state.detailSubtitle = buildString {
                    append(page.album.artists?.joinToString(", ") { it.name } ?: "Album")
                    page.album.year?.let { append(" • $it") }
                    append(" • ${songs.size} songs")
                }
                state.detailExtra = page.otherVersions
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.detailError = e.message ?: "Could not load album"
            } finally {
                state.detailLoading = false
            }
        }
    }

    private fun loadArtistDetail(route: DetailRoute.ArtistDetail) {
        scope.launch(Dispatchers.Main) {
            state.detailLoading = true
            state.detailSongs = emptyList()
            state.detailExtra = emptyList()
            state.detailError = null
            try {
                val page: ArtistPage = withContext(Dispatchers.IO) { YouTube.artist(route.id).getOrThrow() }
                val songs = page.sections.flatMap { sec -> sec.items.filterIsInstance<SongItem>() }
                    .let { list -> if (state.settings.explicitFilter) list.filterNot { it.explicit } else list }
                    .distinctBy { it.id }
                val others = page.sections.flatMap { sec -> sec.items.filter { it !is SongItem } }.distinctBy { it.id }
                state.detailSongs = songs
                state.detailExtra = others
                state.detailTitle = page.artist.title
                state.detailThumbnail = page.artist.thumbnail
                state.detailSubtitle = buildString {
                    append(page.artist.subscriberCountText ?: page.artist.monthlyListenerCountText ?: "Artist")
                    append(" • ${songs.size} songs")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.detailError = e.message ?: "Could not load artist"
            } finally {
                state.detailLoading = false
            }
        }
    }

    private fun loadSpotifyDetail(route: DetailRoute.SpotifyPlaylistDetail) {
        scope.launch(Dispatchers.Main) {
            state.detailLoading = true
            state.detailSongs = emptyList()
            state.detailTitle = route.title ?: "Spotify playlist"
            state.detailSubtitle = "Loading…"
            state.detailError = null
            try {
                if (!spotifyAuth.ensureAuthenticated()) throw IllegalStateException("Connect Spotify in Settings first")
                val tracks = withContext(Dispatchers.IO) { fetchSpotifyTracks(route.id) }
                val matched = mutableListOf<SongItem>()
                val seen = mutableSetOf<String>()
                tracks.forEachIndexed { index, item ->
                    val t = item.track ?: return@forEachIndexed
                    state.detailSubtitle = "Matching ${index + 1}/${tracks.size}…"
                    val match = matchSpotifyTrack(t)
                    if (match != null && seen.add(match.id)) matched += match
                }
                state.detailSongs = matched
                state.detailSubtitle = "Spotify • ${matched.size} matched songs"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.detailError = e.message ?: "Could not load Spotify playlist"
            } finally {
                state.detailLoading = false
            }
        }
    }

    // ── Playback ─────────────────────────────────────────────────────────

    fun playSongs(songs: List<SongItem>, startIndex: Int = 0, shuffle: Boolean = false) {
        val playable = songs.filter { it.id.isNotBlank() }
        if (playable.isEmpty()) {
            snackbar("Nothing to play")
            return
        }
        val start = startIndex.coerceIn(0, playable.lastIndex)
        state.queue = playable
        state.queueIndex = start
        state.shuffleOrder = if (shuffle || state.settings.shuffle) makeShuffleOrder(playable.size, start) else emptyList()
        persistLibrary()
        playQueueIndex(start)
    }

    fun playSong(song: SongItem) = playSongs(listOf(song), 0)

    fun playYouTubePlaylist(playlistId: String, shuffle: Boolean = false) {
        if (playlistId.isBlank()) return
        scope.launch {
            try {
                snackbar("Loading playlist…")
                val page = withContext(Dispatchers.IO) {
                    YouTube.playlist(cleanPlaylistBrowseId(playlistId)).getOrThrow()
                }
                var songs = page.songs
                if (state.settings.explicitFilter) songs = songs.filterNot { it.explicit }
                if (songs.isEmpty()) {
                    snackbar("This playlist is empty")
                    return@launch
                }
                if (shuffle) playAllShuffled(songs) else playSongs(songs, 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                snackbar("Could not play playlist: ${e.message ?: "network error"}")
            }
        }
    }

    fun playAllShuffled(songs: List<SongItem>) {
        if (songs.isEmpty()) return
        val shuffled = songs.shuffled()
        pickAndPlayQueue(shuffled, 0, shuffleMode = true)
    }

    private fun pickAndPlayQueue(songs: List<SongItem>, start: Int, shuffleMode: Boolean) {
        state.queue = songs
        state.queueIndex = start
        state.shuffleOrder = if (shuffleMode || state.settings.shuffle) makeShuffleOrder(songs.size, start) else emptyList()
        persistLibrary()
        playQueueIndex(start)
    }

    fun playNext(song: SongItem) {
        val queue = state.queue.toMutableList()
        val insertAt = (state.queueIndex + 1).coerceIn(0, queue.size)
        queue.add(insertAt, song)
        state.queue = queue
        if (state.queueIndex < 0) {
            state.queueIndex = 0
        } else if (insertAt <= state.queueIndex) {
            state.queueIndex++
        }
        state.shuffleOrder = if (state.settings.shuffle) makeShuffleOrder(queue.size, state.queueIndex) else emptyList()
        persistLibrary()
        snackbar("Playing \"${song.title}\" next")
    }

    fun addToQueue(song: SongItem) {
        if (state.queue.any { it.id == song.id }) {
            snackbar("Already in queue")
            return
        }
        state.queue = state.queue + song
        if (state.queueIndex < 0) state.queueIndex = 0
        if (state.settings.shuffle) state.shuffleOrder = makeShuffleOrder(state.queue.size, state.queueIndex)
        persistLibrary()
        snackbar("Added \"${song.title}\" to queue")
    }

    fun removeFromQueue(index: Int) {
        val queue = state.queue.toMutableList()
        if (index !in queue.indices) return
        val wasCurrent = index == state.queueIndex
        queue.removeAt(index)
        state.queue = queue
        state.queueIndex = when {
            queue.isEmpty() -> -1
            wasCurrent -> index.coerceAtMost(queue.lastIndex)
            index < state.queueIndex -> state.queueIndex - 1
            else -> state.queueIndex
        }
        if (state.settings.shuffle) state.shuffleOrder = makeShuffleOrder(queue.size, state.queueIndex)
        persistLibrary()
        if (wasCurrent) {
            if (queue.isEmpty()) {
                scope.launch { player.stop(); loadedSongId = null; state.currentSong = null; state.isPlaying = false }
            } else {
                playQueueIndex(state.queueIndex)
            }
        }
    }

    fun clearQueue() {
        scope.launch {
            runCatching { player.stop() }
            loadedSongId = null
            finalizeHistory()
            state.queue = emptyList()
            state.queueIndex = -1
            state.shuffleOrder = emptyList()
            state.currentSong = null
            state.isPlaying = false
            state.positionSec = 0.0
            state.durationSec = 0.0
            persistLibrary()
        }
    }

    private fun makeShuffleOrder(size: Int, currentIndex: Int): List<Int> {
        if (size <= 0) return emptyList()
        val rest = (0 until size).filter { it != currentIndex }.shuffled()
        return listOf(currentIndex.coerceIn(0, size - 1)) + rest
    }

    fun playQueueIndex(index: Int) {
        val song = state.queue.getOrNull(index) ?: return
        if (index !in state.queue.indices) return
        state.queueIndex = index
        state.currentSong = song
        state.playbackError = null
        state.isLoading = true
        state.positionSec = 0.0
        state.durationSec = (song.duration ?: 0).toDouble()
        state.isPlaying = false
        finalizeHistory()
        loadedSongId = null
        persistLibrary()
        val requestId = ++playRequestId
        val settings = state.settings
        scope.launch(Dispatchers.Main) {
            try {
                val stream = withContext(Dispatchers.IO) {
                    StreamResolver.resolve(song, settings).getOrThrow()
                }
                if (requestId != playRequestId) return@launch
                state.streamInfo = listOfNotNull(
                    stream.origin,
                    stream.qualityLabel?.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                val loaded = withContext(Dispatchers.IO) {
                    player.setVolume(settings.volume)
                    player.setAudioFilter(buildAudioFilter(settings.equalizer))
                    player.load(stream.url, stream.headers)
                }
                if (loaded.isFailure) throw loaded.exceptionOrNull() ?: IllegalStateException("mpv failed to load stream")
                if (requestId != playRequestId) return@launch
                loadedSongId = song.id
                withContext(Dispatchers.IO) { player.play() }
                state.isPlaying = true
                state.isLoading = false
                startHistory(song)
                updateMediaSession(song)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (requestId != playRequestId) return@launch
                state.isLoading = false
                state.isPlaying = false
                state.playbackError = e.message ?: "Playback failed"
                snackbar(state.playbackError ?: "Playback failed")
            }
        }
    }

    private fun updateMediaSession(song: SongItem) {
        // Desktop integration hook (notifications/tray can read state.currentSong).
        println("Now playing: ${song.title} — ${song.artists.joinToString(", ") { it.name }}")
    }

    fun togglePlayPause() {
        scope.launch {
            if (state.isLoading) return@launch
            val song = state.currentSong
            if (state.isPlaying) {
                runCatching { player.pause() }
                state.isPlaying = false
                pauseHistoryClock()
            } else {
                if (song != null && loadedSongId != song.id) {
                    if (state.queue.isNotEmpty()) {
                        playQueueIndex(state.queueIndex.coerceAtLeast(0))
                    } else {
                        playQueueIndex(0)
                    }
                } else if (song != null) {
                    runCatching { player.play() }
                    state.isPlaying = true
                    resumeHistoryClock()
                } else if (state.queue.isNotEmpty()) {
                    playQueueIndex(state.queueIndex.coerceAtLeast(0))
                }
            }
        }
    }

    fun seekTo(seconds: Double) {
        scope.launch(Dispatchers.IO) {
            runCatching { player.seekTo(seconds.coerceAtLeast(0.0)) }
            withContext(Dispatchers.Main) { state.positionSec = seconds.coerceAtLeast(0.0) }
        }
    }

    fun seekBy(deltaSeconds: Double) {
        seekTo((state.positionSec + deltaSeconds).coerceIn(0.0, state.durationSec.takeIf { it > 0 } ?: Double.MAX_VALUE))
    }

    private var volumeDebounceJob: Job? = null

    fun setVolume(percent: Int) {
        val v = percent.coerceIn(0, 130)
        if (v == state.settings.volume) return
        state.settings = state.settings.copy(volume = v)
        volumeDebounceJob?.cancel()
        volumeDebounceJob = scope.launch {
            delay(60)
            val snapshot = state.settings
            persistSettings(snapshot)
            withContext(Dispatchers.IO) { runCatching { player.setVolume(snapshot.volume) } }
            if (syncStarted) runCatching { syncManager.requestSync() }
        }
    }

    fun toggleMute() {
        setVolume(if (state.settings.volume > 0) 0 else 100)
    }

    fun cycleRepeat() {
        val next = when (state.settings.repeatMode) {
            "off" -> "all"
            "all" -> "one"
            else -> "off"
        }
        updateSettings { it.copy(repeatMode = next) }
    }

    fun toggleShuffle() {
        val newValue = !state.settings.shuffle
        updateSettings { it.copy(shuffle = newValue) }
        state.shuffleOrder = if (newValue) makeShuffleOrder(state.queue.size, state.queueIndex.coerceAtLeast(0))
        else emptyList()
        persistLibrary()
    }

    private fun nextIndex(auto: Boolean): Int? {
        val queue = state.queue
        if (queue.isEmpty()) return null
        val current = state.queueIndex.coerceIn(0, queue.lastIndex)
        val repeat = state.settings.repeatMode
        if (auto && repeat == "one") return current
        if (state.settings.shuffle && state.shuffleOrder.size == queue.size) {
            val order = state.shuffleOrder
            val pos = order.indexOf(current)
            val nextPos = pos + 1
            if (pos >= 0 && nextPos < order.size) return order[nextPos]
            return if (auto && repeat != "all") null else order.firstOrNull()
        }
        val next = current + 1
        if (next < queue.size) return next
        return if (auto && repeat != "all") null else 0
    }

    private fun previousIndex(): Int? {
        val queue = state.queue
        if (queue.isEmpty()) return null
        val current = state.queueIndex.coerceIn(0, queue.lastIndex)
        if (state.settings.shuffle && state.shuffleOrder.size == queue.size) {
            val order = state.shuffleOrder
            val pos = order.indexOf(current)
            val prevPos = if (pos > 0) pos - 1 else order.lastIndex
            return order.getOrNull(prevPos)
        }
        return if (current > 0) current - 1 else if (state.settings.repeatMode == "all") queue.lastIndex else 0
    }

    fun next() {
        scope.launch {
            val next = nextIndex(auto = false)
            if (next == null) {
                runCatching { player.stop() }
                loadedSongId = null
                state.isPlaying = false
                finalizeHistory()
            } else {
                playQueueIndex(next)
            }
        }
    }

    fun previous() {
        scope.launch {
            if (state.positionSec > 3.0) {
                seekTo(0.0)
            } else {
                previousIndex()?.let { playQueueIndex(it) }
            }
        }
    }

    fun onTrackEnded() {
        if (activeHistoryId == null) return
        state.isPlaying = false
        finalizeHistory()
        val nextIndex = nextIndex(auto = true)
        if (nextIndex != null) {
            playQueueIndex(nextIndex)
        } else {
            loadedSongId = null
            state.positionSec = 0.0
            scope.launch(Dispatchers.IO) { runCatching { player.stop() } }
        }
    }

    fun jumpToQueueItem(index: Int) {
        if (index in state.queue.indices) playQueueIndex(index)
    }

    // ── Listening history / stats ────────────────────────────────────────

    private fun startHistory(song: SongItem) {
        val entry = HistoryEntry(
            id = UUID.randomUUID().toString(),
            videoId = song.id,
            title = song.title,
            artist = song.artists.joinToString(", ") { it.name },
            album = song.album?.name,
            thumbnail = song.thumbnail,
            playedAtMs = System.currentTimeMillis(),
            listenedMs = 0L,
            durationMs = ((song.duration ?: 0).coerceAtLeast(0)).toLong() * 1000L,
            completed = false,
            source = "desktop",
        )
        state.history = state.history.copy(entries = (listOf(entry) + state.history.entries).take(20_000))
        activeHistoryId = entry.id
        lastHistoryTickNs = System.nanoTime()
        persistHistory()
    }

    private fun accumulateListen(deltaMs: Long) {
        val id = activeHistoryId ?: return
        if (deltaMs <= 0) return
        val entries = state.history.entries
        val idx = entries.indexOfFirst { it.id == id }
        if (idx < 0) return
        val old = entries[idx]
        val listened = old.listenedMs + deltaMs
        val completed = old.completed || (old.durationMs > 0 && listened >= (old.durationMs * 0.8).toLong())
        val updated = old.copy(listenedMs = listened, completed = completed)
        state.history = state.history.copy(entries = entries.toMutableList().also { it[idx] = updated })
    }

    private fun pauseHistoryClock() {
        if (activeHistoryId == null) return
        if (lastHistoryTickNs > 0) {
            accumulateListen(((System.nanoTime() - lastHistoryTickNs) / 1_000_000L).coerceAtLeast(0))
        }
        lastHistoryTickNs = 0L
        persistHistory()
    }

    private fun resumeHistoryClock() {
        if (activeHistoryId != null && lastHistoryTickNs == 0L) {
            lastHistoryTickNs = System.nanoTime()
        }
    }

    private fun finalizeHistory() {
        val id = activeHistoryId ?: return
        if (lastHistoryTickNs > 0 && state.isPlaying) {
            accumulateListen(((System.nanoTime() - lastHistoryTickNs) / 1_000_000L).coerceAtLeast(0))
        }
        lastHistoryTickNs = 0L
        activeHistoryId = null
        persistHistory()
    }

    private fun startHistoryTicker() {
        scope.launch {
            var ticks = 0
            while (isActive) {
                delay(1000)
                if (state.isPlaying && activeHistoryId != null) {
                    val now = System.nanoTime()
                    val last = lastHistoryTickNs
                    if (last > 0) {
                        accumulateListen((now - last) / 1_000_000L)
                        lastHistoryTickNs = now
                    }
                    ticks++
                    if (ticks >= 5) {
                        ticks = 0
                        persistHistory()
                    }
                }
            }
        }
    }

    fun clearHistory() {
        state.history = state.history.copy(entries = emptyList())
        activeHistoryId = null
        persistHistory()
        scope.launch { syncManager.requestSync() }
        snackbar("Listening history cleared")
    }

    // ── Sleep timer ──────────────────────────────────────────────────────

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            state.sleepRemainingSec = 0
            return
        }
        state.sleepRemainingSec = minutes * 60
        sleepJob = scope.launch {
            while (state.sleepRemainingSec > 0) {
                delay(1000)
                state.sleepRemainingSec -= 1
            }
            if (state.isPlaying) togglePlayPause()
            state.showSleepTimer = false
            snackbar("Sleep timer ended — playback paused")
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        state.sleepRemainingSec = 0
    }

    // ── Lyrics ───────────────────────────────────────────────────────────

    fun loadLyrics(song: SongItem) {
        state.lyricsText = null
        state.lyricsError = null
        state.lyricsLoading = true
        state.lyricsProvider = null
        scope.launch {
            try {
                val artist = song.artists.joinToString(", ") { it.name }
                val result = withContext(Dispatchers.IO) {
                    re.muwmix.yuma.betterlyrics.BetterLyrics.getLyrics(
                        title = song.title,
                        artist = artist,
                        album = song.album?.name,
                        durationSeconds = song.duration ?: -1,
                    )
                }
                result.onSuccess { ttml ->
                    val plain = parseLyricsText(ttml)
                    state.lyricsText = plain.ifBlank { null }
                    if (state.lyricsText == null) state.lyricsError = "Lyrics are instrumental or unavailable"
                }.onFailure { e ->
                    state.lyricsError = e.message ?: "Lyrics not available"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.lyricsError = e.message ?: "Lyrics not available"
            } finally {
                state.lyricsLoading = false
            }
        }
    }

    private fun parseLyricsText(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("<")) return trimmed
        return runCatching {
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance()
                .apply { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                .newDocumentBuilder()
                .parse(trimmed.byteInputStream())
            val paragraphs = doc.getElementsByTagName("p")
            buildString {
                for (i in 0 until paragraphs.length) {
                    val text = paragraphs.item(i).textContent?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        if (isNotEmpty()) append("\n")
                        append(text)
                    }
                }
            }.ifBlank { trimmed.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim() }
        }.getOrElse { trimmed }
    }

    fun clearLyrics() {
        state.lyricsText = null
        state.lyricsError = null
        state.lyricsLoading = false
    }

    // ── Sync ─────────────────────────────────────────────────────────────

    private fun buildSyncPayload(): SyncPayload = SyncPayload(
        deviceId = store.deviceId(),
        updatedAt = System.currentTimeMillis(),
        likedSongs = state.library.likedSongs,
        playlists = state.library.playlists,
        history = state.history.entries.take(20_000),
        equalizer = state.settings.equalizer,
        settings = SyncSettings(
            explicitFilter = state.settings.explicitFilter,
            videoFilter = state.settings.videoFilter,
            audioQuality = state.settings.audioQuality,
            useLossless = state.settings.useLossless,
            flacQuality = state.settings.flacQuality,
            providerOrder = state.settings.providerOrder,
            themeMode = state.settings.themeMode,
            showLyrics = state.settings.showLyrics,
            gridView = state.settings.gridView,
        ),
    )

    private suspend fun applySyncPayload(payload: SyncPayload, applyPreferences: Boolean) {
        withContext(Dispatchers.Main) {
            if (payload.likedSongs.isNotEmpty()) {
                val byId = LinkedHashMap<String, SongItem>()
                payload.likedSongs.forEach { byId[it.id] = it }
                state.library.likedSongs.forEach { byId.putIfAbsent(it.id, it) }
                state.library = state.library.copy(likedSongs = byId.values.toList())
            }
            if (payload.playlists.isNotEmpty()) {
                val byId = LinkedHashMap<String, LocalPlaylist>()
                state.library.playlists.forEach { byId[it.id] = it }
                payload.playlists.forEach { incoming ->
                    val existing = byId[incoming.id]
                    if (existing == null) {
                        byId[incoming.id] = incoming
                    } else if (incoming.updatedAt >= existing.updatedAt) {
                        byId[incoming.id] = incoming
                    } else if (incoming.songs.size > existing.songs.size) {
                        byId[incoming.id] = existing.copy(songs = incoming.songs.distinctBy { it.id }, updatedAt = incoming.updatedAt)
                    }
                }
                state.library = state.library.copy(playlists = byId.values.toList())
            }
            if (payload.history.isNotEmpty()) {
                val byId = LinkedHashMap<String, HistoryEntry>()
                (state.history.entries + payload.history).forEach { entry ->
                    val existing = byId[entry.id]
                    if (existing == null || entry.listenedMs > existing.listenedMs) byId[entry.id] = entry
                }
                state.history = state.history.copy(
                    entries = byId.values.sortedByDescending { it.playedAtMs }.take(20_000),
                )
            }
            if (applyPreferences) {
                payload.equalizer?.let { eq ->
                    if (eq != state.settings.equalizer) updateSettings { it.copy(equalizer = eq) }
                }
                payload.settings?.let { remote ->
                    updateSettings { current ->
                        current.copy(
                            explicitFilter = remote.explicitFilter ?: current.explicitFilter,
                            videoFilter = remote.videoFilter ?: current.videoFilter,
                            audioQuality = remote.audioQuality ?: current.audioQuality,
                            useLossless = remote.useLossless ?: current.useLossless,
                            flacQuality = remote.flacQuality ?: current.flacQuality,
                            providerOrder = remote.providerOrder ?: current.providerOrder,
                            themeMode = remote.themeMode ?: current.themeMode,
                            showLyrics = remote.showLyrics ?: current.showLyrics,
                            gridView = remote.gridView ?: current.gridView,
                        )
                    }
                }
            }
            state.library = state.library.copy(lastSyncedAt = System.currentTimeMillis())
            persistLibrary()
            persistHistory()
            persistSettings()
            if ((state.detail as? DetailRoute.LocalPlaylistDetail)?.let { state.playlist(it.id) } != null) {
                val route = state.detail as DetailRoute.LocalPlaylistDetail
                val playlist = state.playlist(route.id)
                if (playlist != null) {
                    state.detailSongs = playlist.songs
                    state.detailTitle = playlist.title
                }
            }
        }
    }

    fun syncNow() {
        startSync()
        scope.launch {
            state.syncBusy = true
            runCatching { syncManager.syncNow(forcePush = true) }
            state.syncBusy = false
        }
    }

    private suspend fun importBackupFile(file: File): Result<String> {
        val imported = withContext(Dispatchers.IO) { AndroidBackupImporter.import(file) }
        return imported.mapCatching { data ->
            if (data.isEmpty) throw IllegalStateException("Backup contains no importable data")
            applyImportedData(data)
        }
    }

    private suspend fun applyImportedData(data: AndroidBackupImporter.ImportData): String =
        withContext(Dispatchers.Main) {
            var likedCount = 0
            if (data.likedSongs.isNotEmpty()) {
                val byId = LinkedHashMap<String, SongItem>()
                data.likedSongs.forEach { byId[it.id] = it }
                state.library.likedSongs.forEach { byId.putIfAbsent(it.id, it) }
                state.library = state.library.copy(likedSongs = byId.values.toList())
                likedCount = data.likedSongs.size
            }
            var playlistCount = 0
            if (data.playlists.isNotEmpty()) {
                val byId = LinkedHashMap<String, LocalPlaylist>()
                state.library.playlists.forEach { byId[it.id] = it }
                data.playlists.forEach { incoming ->
                    val existing = byId[incoming.id]
                    byId[incoming.id] = if (existing == null) incoming else incoming.copy(
                        songs = (incoming.songs + existing.songs).distinctBy { it.id },
                        updatedAt = maxOf(incoming.updatedAt, existing.updatedAt),
                    )
                }
                state.library = state.library.copy(playlists = byId.values.toList())
                playlistCount = data.playlists.size
            }
            var historyCount = 0
            if (data.history.isNotEmpty()) {
                val byId = LinkedHashMap<String, HistoryEntry>()
                (state.history.entries + data.history).forEach { entry ->
                    val existing = byId[entry.id]
                    if (existing == null || entry.listenedMs > existing.listenedMs) byId[entry.id] = entry
                }
                state.history = state.history.copy(
                    entries = byId.values.sortedByDescending { it.playedAtMs }.take(20_000),
                )
                historyCount = data.history.size
            }
            data.settingsPatch?.let { patch ->
                updateSettings { patch.applyTo(it) }
            }
            data.equalizer?.let { eq ->
                updateSettings { it.copy(equalizer = eq) }
            }
            data.syncPayload?.let { payload ->
                applySyncPayload(payload, applyPreferences = true)
            }
            if (!data.spotifyCredentialBase64.isNullOrBlank() && !data.spotifyUsername.isNullOrBlank()) {
                persistSpotify(
                    state.spotify.copy(
                        connected = true,
                        username = data.spotifyUsername,
                        displayName = data.spotifyAccountName?.takeIf { it.isNotBlank() }
                            ?: state.spotify.displayName.ifBlank { data.spotifyUsername },
                        credentialBase64 = data.spotifyCredentialBase64,
                        accessToken = null,
                        accessTokenExpiresAtMs = 0L,
                    ),
                )
                scope.launch { restoreSpotifySession() }
            }
            var accountImported = false
            if (!data.youtubeCookie.isNullOrBlank()) {
                val resolvedDs = resolveDataSyncId(data.youtubeCookie, data.youtubeVisitorData)
                val rawDs = data.youtubeDataSyncId?.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                val auth = DesktopPlatform.authStateFromSession(
                    data.youtubeCookie,
                    data.youtubeVisitorData,
                    resolvedDs ?: rawDs,
                )
                val name = data.youtubeAccountName?.takeIf { it.isNotBlank() }
                    ?: data.youtubeAccountEmail?.takeIf { it.isNotBlank() }
                    ?: "YouTube Music Account"
                val id = auth.dataSyncId?.takeIf { it.isNotBlank() }?.let { "yt-$it" }
                    ?: "yt-import-" + UUID.randomUUID()
                val existing = state.accounts.accounts.firstOrNull { acc ->
                    acc.id == id ||
                        (auth.dataSyncId != null && acc.dataSyncId == auth.dataSyncId) ||
                        (auth.cookie != null && acc.cookie == auth.cookie)
                }
                val session = AccountSession(
                    id = existing?.id ?: id,
                    name = name,
                    email = data.youtubeAccountEmail?.takeIf { it.isNotBlank() } ?: existing?.email.orEmpty(),
                    channelHandle = data.youtubeChannelHandle?.takeIf { it.isNotBlank() } ?: existing?.channelHandle.orEmpty(),
                    thumbnailUrl = existing?.thumbnailUrl,
                    cookie = auth.cookie ?: data.youtubeCookie,
                    visitorData = auth.visitorData,
                    dataSyncId = auth.dataSyncId,
                    savedAt = System.currentTimeMillis(),
                    ytmSync = existing?.ytmSync ?: true,
                )
                val updatedAccounts = state.accounts.accounts.filterNot { it.id == session.id } + session
                state.accounts = AccountsData(accounts = updatedAccounts, selectedId = session.id)
                state.currentAccount = session
                accountImported = true
            }
            if (!state.settings.onboardingCompleted) {
                state.settings = state.settings.copy(onboardingCompleted = true)
            }
            persistAccounts()
            applyAccountAuth()
            persistLibrary()
            persistHistory()
            persistSettings()
            state.showLogin = false
            state.showPasteCookie = false
            state.loginError = null
            startSync()
            if (accountImported) syncYouTubeLibrary(silent = true)
            buildString {
                append("Imported")
                if (likedCount > 0) append(" $likedCount liked songs")
                if (playlistCount > 0) append(" $playlistCount playlists")
                if (historyCount > 0) append(" $historyCount history plays")
                if (data.equalizer != null) append(" + equalizer")
                if (!data.spotifyCredentialBase64.isNullOrBlank()) append(" + Spotify session")
                if (accountImported) append(" + YouTube account")
            }
        }

    fun pickAndImportBackup() {
        val chooser = JFileChooser()
        chooser.dialogTitle = "Select YumaPlayer / ArchiveTune backup"
        chooser.fileSelectionMode = JFileChooser.FILES_ONLY
        val result = chooser.showOpenDialog(null)
        if (result == JFileChooser.APPROVE_OPTION) {
            importBackupFromPath(chooser.selectedFile.absolutePath)
        }
    }

    fun importBackupFromPath(path: String) {
        scope.launch {
            state.syncBusy = true
            state.syncStatus = "Importing backup…"
            val result = importBackupFile(File(path))
            state.syncBusy = false
            result.onSuccess { message ->
                state.syncStatus = message
                snackbar(message)
                syncManager.requestSync()
            }.onFailure { error ->
                state.syncStatus = "Import failed"
                snackbar("Import failed: ${error.message ?: "unsupported backup"}")
            }
        }
    }

    // ── Spotify ──────────────────────────────────────────────────────────

    private fun restoreSpotifySession() {
        if (!state.spotify.connected) return
        scope.launch {
            val ok = spotifyAuth.restoreSession()
            state.spotify = store.loadSpotify()
            if (ok) loadSpotifyPlaylists()
        }
    }


    fun openSpotifyDialog() {
        state.spotifyLoginError = null
        state.spotifyImportProgress = null
        state.showSpotifyImport = true
        if (state.spotify.connected) loadSpotifyPlaylists()
    }

    fun closeSpotifyDialog() {
        spotifyCodeDeferred?.complete("")
        spotifyCodeDeferred = null
        state.spotifyCodePrompt = null
        state.spotifyLoginBusy = false
        state.showSpotifyLogin = false
        state.showSpotifyImport = false
        state.spotifyLoginError = null
    }

    fun startSpotifyLogin(email: String) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            state.spotifyLoginError = "Enter your Spotify account email."
            return
        }
        state.spotifyLoginEmail = cleanEmail
        state.showSpotifyLogin = true
        state.spotifyLoginError = null
        state.spotifyCodePrompt = null
        state.spotifyLoginBusy = true
        scope.launch {
            try {
                val result = spotifyAuth.loginWithEmailCode(cleanEmail) { codeLength ->
                    val deferred = CompletableDeferred<String>()
                    spotifyCodeDeferred = deferred
                    withContext(Dispatchers.Main) { state.spotifyCodePrompt = codeLength }
                    val code = try {
                        deferred.await()
                    } finally {
                        withContext(Dispatchers.Main) {
                            state.spotifyCodePrompt = null
                            spotifyCodeDeferred = null
                        }
                    }
                    code
                }
                result.onSuccess { session ->
                    state.spotify = session
                    state.spotifyLoginBusy = false
                    state.showSpotifyLogin = false
                    snackbar("Spotify connected as ${session.displayName.ifBlank { session.username }}")
                    loadSpotifyPlaylists()
                }.onFailure { error ->
                    state.spotifyLoginBusy = false
                    state.spotifyLoginError = error.message ?: "Spotify login failed"
                }
            } catch (e: CancellationException) {
                state.spotifyLoginBusy = false
                state.spotifyCodePrompt = null
                throw e
            } catch (e: Throwable) {
                state.spotifyLoginBusy = false
                state.spotifyCodePrompt = null
                state.spotifyLoginError = e.message ?: "Spotify login failed"
            }
        }
    }

    fun submitSpotifyCode(code: String) {
        spotifyCodeDeferred?.complete(code.trim())
        spotifyCodeDeferred = null
    }

    fun cancelSpotifyCodePrompt() {
        spotifyCodeDeferred?.complete("")
        spotifyCodeDeferred = null
        state.spotifyCodePrompt = null
    }

    fun logoutSpotify() {
        scope.launch {
            spotifyAuth.logout()
            state.spotify = store.loadSpotify()
            state.spotifyPlaylists = emptyList()
            state.showSpotifyLogin = false
            snackbar("Spotify disconnected")
        }
    }

    fun loadSpotifyPlaylists() {
        if (!state.spotify.connected) return
        scope.launch {
            state.spotifyPlaylistsLoading = true
            state.spotifyLoginError = null
            try {
                if (!spotifyAuth.ensureAuthenticated()) {
                    throw IllegalStateException("Spotify session expired. Please connect Spotify again.")
                }
                val all = mutableListOf<SpotifyPlaylist>()
                var offset = 0
                while (true) {
                    val page = withContext(Dispatchers.IO) { Spotify.myPlaylists(limit = 50, offset = offset).getOrThrow() }
                    all += page.items
                    val nextOffset = offset + page.items.size
                    if (page.items.isEmpty() || nextOffset >= page.total || all.size >= 300) break
                    offset = nextOffset
                }
                state.spotifyPlaylists = all.distinctBy { it.id }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state.spotifyLoginError = e.message ?: "Could not load Spotify playlists"
            } finally {
                state.spotifyPlaylistsLoading = false
            }
        }
    }

    private suspend fun fetchSpotifyTracks(playlistId: String): List<SpotifyPlaylistTrack> = withContext(Dispatchers.IO) {
        val all = mutableListOf<SpotifyPlaylistTrack>()
        var offset = 0
        while (true) {
            val page = Spotify.playlistTracks(playlistId, limit = 100, offset = offset).getOrThrow()
            all += page.items
            val next = offset + page.items.size
            if (page.items.isEmpty() || next >= page.total || all.size >= 2000) break
            offset = next
        }
        all
    }

    private suspend fun matchSpotifyTrack(track: SpotifyTrack): SongItem? {
        val explicitFilter = state.settings.explicitFilter
        return withContext(Dispatchers.IO) {
            val artistText = track.artists.joinToString(" ") { it.name }
            val query = "${track.name} $artistText".trim()
            if (query.isBlank()) return@withContext null
            val result = runCatching {
                YouTube.search(query, filter = SearchFilter.FILTER_SONG).getOrNull()
            }.getOrNull()
            val candidates = result?.items?.filterIsInstance<SongItem>()
                ?.filter { !explicitFilter || !it.explicit }
                .orEmpty()
            if (candidates.isEmpty()) return@withContext null
            val wantedTitle = normalizeKey(track.name)
            val wantedArtists = track.artists.map { normalizeKey(it.name) }.filter { it.isNotEmpty() }
            val wantedDuration = (track.durationMs / 1000).takeIf { it > 0 }
            candidates.maxByOrNull { c ->
                var score = 0.0
                val ct = normalizeKey(c.title)
                if (ct == wantedTitle) score += 5.0
                else if (ct.contains(wantedTitle) || wantedTitle.contains(ct)) score += 2.5
                val ca = c.artists.map { normalizeKey(it.name) }
                if (wantedArtists.any { wa -> ca.any { it == wa || it.contains(wa) || wa.contains(it) } }) score += 3.0
                val candidateDuration = c.duration
                if (wantedDuration != null && candidateDuration != null) {
                    val diff = abs(candidateDuration - wantedDuration)
                    score += when {
                        diff <= 3 -> 2.0
                        diff <= 8 -> 1.0
                        diff <= 20 -> 0.3
                        else -> -1.0
                    }
                }
                if (c.artists.isNotEmpty() && wantedArtists.isEmpty()) score += 0.5
                score
            }
        }
    }

    private fun normalizeKey(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

    fun importSpotifyPlaylist(playlist: SpotifyPlaylist) {
        if (state.spotifyImportBusy) return
        scope.launch {
            state.spotifyImportBusy = true
            state.spotifyImportProgress = "Reading \"${playlist.name}\"…"
            try {
                if (!spotifyAuth.ensureAuthenticated()) {
                    throw IllegalStateException("Spotify session expired. Please connect Spotify again.")
                }
                val tracks = fetchSpotifyTracks(playlist.id)
                val usable = tracks.filter { item ->
                    val t = item.track
                    !item.isLocal && t != null && t.name.isNotBlank() && t.id.isNotBlank()
                }
                if (usable.isEmpty()) throw IllegalStateException("This Spotify playlist has no importable songs.")
                val matched = mutableListOf<SongItem>()
                val seen = mutableSetOf<String>()
                usable.forEachIndexed { index, item ->
                    val track = item.track ?: return@forEachIndexed
                    state.spotifyImportProgress = "Matching ${index + 1}/${usable.size}: ${track.name}"
                    val match = matchSpotifyTrack(track)
                    if (match != null && seen.add(match.id)) matched += match
                }
                if (matched.isEmpty()) throw IllegalStateException("No matching songs found on YouTube Music.")
                val now = System.currentTimeMillis()
                val local = LocalPlaylist(
                    id = "local-" + UUID.randomUUID(),
                    title = playlist.name.ifBlank { "Spotify playlist" },
                    description = playlist.description.orEmpty(),
                    thumbnail = playlist.images.firstOrNull()?.url ?: matched.firstOrNull()?.thumbnail,
                    songs = matched,
                    remote = false,
                    author = playlist.owner?.displayName ?: "Spotify",
                    createdAt = now,
                    updatedAt = now,
                )
                state.library = state.library.copy(playlists = state.library.playlists + local)
                persistLibrary()
                if (syncStarted) syncManager.requestSync()
                snackbar("Imported ${matched.size} of ${usable.size} tracks into \"${local.title}\"")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                snackbar("Spotify import failed: ${e.message ?: "unknown error"}")
            } finally {
                state.spotifyImportBusy = false
                state.spotifyImportProgress = null
            }
        }
    }

    // ── Storage / reset ──────────────────────────────────────────────────

    fun dataSizeLabel(): String = re.muwmix.yuma.desktop.util.Fmt.bytes(store.dataSizeBytes())

    fun cacheSizeLabel(): String = re.muwmix.yuma.desktop.util.Fmt.bytes(store.cacheSizeBytes())

    fun clearCache() {
        scope.launch(Dispatchers.IO) {
            runCatching { store.clearCache() }
            withContext(Dispatchers.Main) { snackbar("Cache cleared") }
        }
    }

    fun resetAllData() {
        scope.launch {
            runCatching { player.stop() }
            loadedSongId = null
            activeHistoryId = null
            runCatching { syncManager.stop() }
            syncStarted = false
            withContext(Dispatchers.IO) { runCatching { store.resetAllData() } }
            state.settings = DesktopSettings()
            state.accounts = AccountsData()
            state.library = LibraryData()
            state.history = re.muwmix.yuma.desktop.data.HistoryData()
            state.spotify = SpotifySessionData()
            state.currentAccount = null
            state.queue = emptyList()
            state.queueIndex = -1
            state.shuffleOrder = emptyList()
            state.currentSong = null
            state.isPlaying = false
            state.homePage = null
            state.detail = null
            state.showLogin = false
            state.showResetConfirm = false
            applyAccountAuth()
            runCatching { DesktopPlatform.applySettings(state.settings) }
            snackbar("All local Yuma data was reset")
        }
    }

    // ── App lifecycle ────────────────────────────────────────────────────

    fun shutdown() {
        runCatching { syncManager.stop() }
        runCatching { player.close() }
        runCatching { scope.cancel() }
    }
}

/**
 * Drops YouTube dataSyncId values that are not Gaia/datasync numeric IDs. Legacy backups stored
 * channel-scoped IDs (e.g. "V476823b4") that YouTube rejects as onBehalfOfUser with HTTP 400.
 */
internal fun PlaybackAuthState.sanitizedDataSyncId(): PlaybackAuthState {
    val normalized = normalized()
    val usable = normalized.dataSyncId?.takeIf { it.isNotBlank() && it.all(Char::isDigit) }
    return if (usable == normalized.dataSyncId) normalized else normalized.copy(dataSyncId = usable)
}
