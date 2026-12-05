/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.spotify.transfer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.utils.reportException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyTransferSession
    @Inject
    constructor(
        private val engine: SpotifyTransferEngine,
        private val spotifyLibraryRepository: SpotifyLibraryRepository,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _uiState = MutableStateFlow(SpotifyTransferUiState())
        val uiState: StateFlow<SpotifyTransferUiState> = _uiState.asStateFlow()

        private var transferJob: Job? = null
        private var manualSearchJob: Job? = null
        private var currentSourceThumbnailUrl: String? = null

        init {
            loadUserSources()
        }

        fun loadUserSourcesIfIdle() {
            val current = _uiState.value
            if (current.phase == TransferPhase.SelectSource && !current.isLoadingSources) {
                loadUserSources()
            }
        }

        fun loadUserSources() {
            scope.launch {
                _uiState.update { it.copy(isLoadingSources = true) }
                runCatching {
                    val session = spotifyLibraryRepository.restoreSession()
                    if (!session.isAuthenticated) {
                        return@runCatching Triple(false, emptyList<TransferPlaylistOption>(), 0)
                    }
                    spotifyLibraryRepository.restoreCachedPlaylists()
                    val playlists =
                        spotifyLibraryRepository.playlists.value.ifEmpty {
                            spotifyLibraryRepository.refreshPlaylists()
                        }
                    spotifyLibraryRepository.refreshLikedSongsTotal()
                    val likedTotal = spotifyLibraryRepository.likedSongsTotal.value
                    val options =
                        playlists.map { playlist ->
                            TransferPlaylistOption(
                                id = playlist.id,
                                name = playlist.name,
                                trackCount = playlist.tracks?.total ?: 0,
                                thumbnailUrl = playlist.images.firstOrNull()?.url,
                            )
                        }
                    Triple(true, options, likedTotal)
                }.onSuccess { (authenticated, options, likedTotal) ->
                    _uiState.update {
                        it.copy(
                            isSpotifyAuthenticated = authenticated,
                            userPlaylists = options,
                            likedSongsCount = likedTotal,
                            isLoadingSources = false,
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    reportException(error)
                    _uiState.update { it.copy(isLoadingSources = false) }
                }
            }
        }

        fun onUrlInputChange(value: String) {
            _uiState.update { it.copy(playlistUrlInput = value, errorMessage = null) }
        }

        fun dismissError() {
            _uiState.update { it.copy(errorMessage = null) }
        }

        fun startFromUrl() {
            val rawInput = _uiState.value.playlistUrlInput
            if (engine.parsePlaylistId(rawInput) == null) {
                _uiState.update { it.copy(errorMessage = "Invalid Spotify playlist link or ID") }
                return
            }
            launchTransfer(sourceTitle = "") {
                engine.loadSourceFromUrl(rawInput)
            }
        }

        fun startFromPlaylist(
            option: TransferPlaylistOption,
            likedSongsTitle: String,
        ) {
            launchTransfer(sourceTitle = if (option.isLikedSongs) likedSongsTitle else option.name) {
                if (option.isLikedSongs) {
                    engine.loadSourceFromLikedSongs(likedSongsTitle)
                } else {
                    engine.loadSourceFromUserPlaylist(option.id, option.name, option.thumbnailUrl)
                }
            }
        }

        private fun launchTransfer(
            sourceTitle: String,
            loader: suspend () -> SpotifyTransferEngine.LoadedSource,
        ) {
            transferJob?.cancel()
            currentSourceThumbnailUrl = null
            transferJob =
                scope.launch {
                    _uiState.update {
                        it.copy(
                            phase = TransferPhase.Matching,
                            sourceName = sourceTitle,
                            isFetchingSourceTracks = true,
                            totalTracks = 0,
                            processedTracks = 0,
                            matchedCount = 0,
                            needsLookCount = 0,
                            notFoundCount = 0,
                            duplicateCount = 0,
                            items = emptyList(),
                            reviewItemIndex = null,
                            summary = null,
                            errorMessage = null,
                        )
                    }

                    try {
                        val loaded = loader()
                        currentSourceThumbnailUrl = loaded.thumbnailUrl
                        val tracks = loaded.tracks
                        if (tracks.isEmpty()) {
                            _uiState.update {
                                it.copy(
                                    phase = TransferPhase.SelectSource,
                                    isFetchingSourceTracks = false,
                                    errorMessage = "No tracks found in this Spotify source",
                                )
                            }
                            return@launch
                        }

                        _uiState.update {
                            it.copy(
                                sourceName = loaded.name,
                                isFetchingSourceTracks = false,
                                totalTracks = tracks.size,
                            )
                        }

                        val results = matchAllTracks(tracks)
                        val counts = computeCounts(results)

                        if (counts.needsLook == 0 && counts.notFound == 0) {
                            _uiState.update {
                                it.copy(
                                    items = results,
                                    matchedCount = counts.matched,
                                    needsLookCount = counts.needsLook,
                                    notFoundCount = counts.notFound,
                                    duplicateCount = counts.duplicates,
                                    phase = TransferPhase.Saving,
                                )
                            }
                            val summary = engine.savePlaylist(loaded.name, results, loaded.thumbnailUrl)
                            _uiState.update {
                                it.copy(
                                    phase = TransferPhase.Complete,
                                    summary = summary,
                                )
                            }
                        } else {
                            val defaultFilter =
                                if (counts.needsLook > 0) TransferReviewFilter.NeedsLook else TransferReviewFilter.NotFound
                            _uiState.update {
                                it.copy(
                                    items = results,
                                    matchedCount = counts.matched,
                                    needsLookCount = counts.needsLook,
                                    notFoundCount = counts.notFound,
                                    duplicateCount = counts.duplicates,
                                    reviewFilter = defaultFilter,
                                    phase = TransferPhase.Review,
                                )
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                        _uiState.update {
                            it.copy(
                                phase = TransferPhase.SelectSource,
                                isFetchingSourceTracks = false,
                                errorMessage = e.message ?: "Transfer failed",
                            )
                        }
                    }
                }
        }

        private suspend fun matchAllTracks(tracks: List<SpotifyTrack>): List<TransferTrackItem> {
            val semaphore = Semaphore(MATCH_CONCURRENCY)
            val stateMutex = Mutex()
            val seenVideoIds = HashSet<String>()
            val results = arrayOfNulls<TransferTrackItem>(tracks.size)

            coroutineScope {
                tracks
                    .mapIndexed { index, track ->
                        async {
                            val item =
                                semaphore.withPermit {
                                    engine.matchTrack(index, track)
                                }
                            stateMutex.withLock {
                                results[index] = item
                                var isDup = false
                                if (item.status == TransferMatchStatus.Matched) {
                                    val vid = item.selectedCandidate?.id
                                    if (vid != null && !seenVideoIds.add(vid)) {
                                        isDup = true
                                    }
                                }
                                _uiState.update { state ->
                                    state.copy(
                                        processedTracks = state.processedTracks + 1,
                                        matchedCount = state.matchedCount + if (item.status == TransferMatchStatus.Matched) 1 else 0,
                                        needsLookCount = state.needsLookCount + if (item.status == TransferMatchStatus.NeedsLook) 1 else 0,
                                        notFoundCount = state.notFoundCount + if (item.status == TransferMatchStatus.NotFound) 1 else 0,
                                        duplicateCount = state.duplicateCount + if (isDup) 1 else 0,
                                    )
                                }
                            }
                        }
                    }.awaitAll()
            }

            return results.filterNotNull()
        }

        fun cancelTransfer() {
            transferJob?.cancel()
            manualSearchJob?.cancel()
            currentSourceThumbnailUrl = null
            _uiState.update {
                it.copy(
                    phase = TransferPhase.SelectSource,
                    isFetchingSourceTracks = false,
                    reviewItemIndex = null,
                )
            }
        }

        fun setReviewFilter(filter: TransferReviewFilter) {
            _uiState.update { it.copy(reviewFilter = filter) }
        }

        fun openReviewItem(index: Int) {
            val item = _uiState.value.items.getOrNull(index) ?: return
            val defaultQuery =
                buildString {
                    val artist = item.spotifyTrack.artists.firstOrNull()?.name.orEmpty()
                    if (artist.isNotBlank()) {
                        append(artist)
                        append(' ')
                    }
                    append(item.spotifyTrack.name)
                }.trim()
            _uiState.update {
                it.copy(
                    reviewItemIndex = index,
                    manualSearchQuery = defaultQuery,
                    manualSearchResults = emptyList(),
                    isManualSearching = false,
                )
            }
        }

        fun dismissReviewItem() {
            manualSearchJob?.cancel()
            _uiState.update {
                it.copy(
                    reviewItemIndex = null,
                    manualSearchResults = emptyList(),
                    isManualSearching = false,
                )
            }
        }

        fun onManualSearchQueryChange(query: String) {
            _uiState.update { it.copy(manualSearchQuery = query) }
        }

        fun runManualSearch() {
            val query = _uiState.value.manualSearchQuery.trim()
            if (query.isEmpty()) return
            manualSearchJob?.cancel()
            manualSearchJob =
                scope.launch {
                    _uiState.update { it.copy(isManualSearching = true) }
                    val results = engine.searchManual(query)
                    _uiState.update {
                        it.copy(
                            isManualSearching = false,
                            manualSearchResults = results,
                        )
                    }
                }
        }

        fun pickCandidate(
            trackIndex: Int,
            candidate: TransferCandidate,
        ) {
            manualSearchJob?.cancel()
            _uiState.update { state ->
                val updatedItems =
                    state.items.map { item ->
                        if (item.index == trackIndex) {
                            item.copy(
                                selectedCandidate = candidate,
                                status = TransferMatchStatus.Matched,
                            )
                        } else {
                            item
                        }
                    }
                val counts = computeCounts(updatedItems)
                state.copy(
                    items = updatedItems,
                    matchedCount = counts.matched,
                    needsLookCount = counts.needsLook,
                    notFoundCount = counts.notFound,
                    duplicateCount = counts.duplicates,
                    reviewItemIndex = null,
                    manualSearchResults = emptyList(),
                    isManualSearching = false,
                )
            }
        }

        fun skipTrack(trackIndex: Int) {
            manualSearchJob?.cancel()
            _uiState.update { state ->
                val updatedItems =
                    state.items.map { item ->
                        if (item.index == trackIndex) {
                            item.copy(
                                selectedCandidate = null,
                                status = TransferMatchStatus.Skipped,
                            )
                        } else {
                            item
                        }
                    }
                val counts = computeCounts(updatedItems)
                state.copy(
                    items = updatedItems,
                    matchedCount = counts.matched,
                    needsLookCount = counts.needsLook,
                    notFoundCount = counts.notFound,
                    duplicateCount = counts.duplicates,
                    reviewItemIndex = null,
                    manualSearchResults = emptyList(),
                    isManualSearching = false,
                )
            }
        }

        fun savePlaylist() {
            val currentState = _uiState.value
            if (currentState.phase == TransferPhase.Saving) return
            transferJob?.cancel()
            transferJob =
                scope.launch {
                    _uiState.update { it.copy(phase = TransferPhase.Saving, errorMessage = null) }
                    try {
                        val summary =
                            engine.savePlaylist(
                                currentState.sourceName,
                                currentState.items,
                                currentSourceThumbnailUrl,
                            )
                        _uiState.update {
                            it.copy(
                                phase = TransferPhase.Complete,
                                summary = summary,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                        _uiState.update {
                            it.copy(
                                phase = TransferPhase.Review,
                                errorMessage = e.message ?: "Failed to create playlist",
                            )
                        }
                    }
                }
        }

        fun reset() {
            transferJob?.cancel()
            manualSearchJob?.cancel()
            currentSourceThumbnailUrl = null
            _uiState.update { state ->
                SpotifyTransferUiState(
                    isSpotifyAuthenticated = state.isSpotifyAuthenticated,
                    userPlaylists = state.userPlaylists,
                    likedSongsCount = state.likedSongsCount,
                )
            }
        }

        private data class StatusCounts(
            val matched: Int,
            val needsLook: Int,
            val notFound: Int,
            val duplicates: Int,
        )

        private fun computeCounts(items: List<TransferTrackItem>): StatusCounts {
            var matched = 0
            var needsLook = 0
            var notFound = 0
            var duplicates = 0
            val seen = HashSet<String>()

            items.forEach { item ->
                when (item.status) {
                    TransferMatchStatus.Matched -> {
                        matched++
                        val vid = item.selectedCandidate?.id
                        if (vid != null && !seen.add(vid)) {
                            duplicates++
                        }
                    }
                    TransferMatchStatus.NeedsLook -> needsLook++
                    TransferMatchStatus.NotFound -> notFound++
                    TransferMatchStatus.Skipped -> Unit
                }
            }
            return StatusCounts(matched, needsLook, notFound, duplicates)
        }

        private companion object {
            const val MATCH_CONCURRENCY = 3
        }
    }
