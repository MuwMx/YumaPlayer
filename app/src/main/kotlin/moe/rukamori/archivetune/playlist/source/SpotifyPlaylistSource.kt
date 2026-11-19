/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.spotify.SpotifyMapper
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.utils.reportException
import javax.inject.Inject

/**
 * Spotify source for the "spotify_playlist/{playlistId}" route.
 * Tracks `initialLoaded` only on success so transient network errors can be
 * retried cleanly via `ensureLoaded()` or `refresh()`.
 */
class SpotifyPlaylistSource
    @Inject
    constructor(
        private val playlistId: String,
        private val repository: SpotifyLibraryRepository,
    ) : PlaylistTracksSource {
    override val id: String = "spotify:$playlistId"
    override val capabilities: PlaylistCapabilities = PlaylistCapabilities.Spotify

    private val state = MutableStateFlow(PlaylistTracksResult())
    override fun observe(): Flow<PlaylistTracksResult> = state.asStateFlow()

    private val loadMutex = Mutex()
    private var initialLoaded = false

    override suspend fun refresh(): Result<Unit> = load(isRefresh = true)

    override suspend fun ensureLoaded(): Result<Unit> = load(isRefresh = false)

    private suspend fun load(isRefresh: Boolean): Result<Unit> =
        loadMutex.withLock {
            if (!isRefresh && initialLoaded) return Result.success(Unit)
            runSuspendCatching {
                if (playlistId.isBlank()) {
                    state.value = state.value.copy(isLoading = false, error = "Missing Spotify playlist")
                    throw IllegalArgumentException("Missing Spotify playlist")
                }
                state.value =
                    state.value.copy(
                        isLoading = !isRefresh && state.value.tracks.isEmpty(),
                        isRefreshing = isRefresh,
                        error = null,
                    )
                val playlist = repository.playlist(playlistId)
                val tracks: List<SpotifyTrack> = repository.playlistTracks(playlistId)
                initialLoaded = true
                state.value =
                    PlaylistTracksResult(
                        header =
                            PlaylistHeaderInfo(
                                id = playlist.id,
                                title = playlist.name,
                                author = playlist.owner?.displayName,
                                thumbnailUrl = SpotifyMapper.getPlaylistThumbnail(playlist),
                                songCount = playlist.tracks?.total,
                                totalDurationMs = tracks.sumOf { it.durationMs.toLong() },
                                description = playlist.description,
                            ),
                        tracks = tracks.map { it.toPlaylistTrack() },
                    )
            }.onFailure { error ->
                if (!isRefresh) {
                    initialLoaded = false
                }
                reportException(error)
                state.value =
                    state.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = error.message,
                    )
            }
        }
}
