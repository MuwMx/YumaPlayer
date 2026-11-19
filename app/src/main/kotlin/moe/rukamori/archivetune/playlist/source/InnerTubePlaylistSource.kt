/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.extensions.filterBlockedArtists
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.utils.reportException
import javax.inject.Inject

/**
 * Pure domain snapshot of playback endpoints resolved from an online playlist.
 * The playback/UI layer translates these into concrete Media3 queues via a
 * queue factory so `playlist/source/` never imports `playback/`.
 */
data class OnlinePlaylistEndpoints(
    val playEndpoint: WatchEndpoint? = null,
    val shuffleEndpoint: WatchEndpoint? = null,
    val radioEndpoint: WatchEndpoint? = null,
)

/**
 * InnerTube (YouTube Music) source for the "online_playlist/{playlistId}"
 * route: one-shot load + continuation-based pagination + pull-to-refresh;
 * blocked artists filtered at ingest.
 */
class InnerTubePlaylistSource
    @Inject
    constructor(
        internal val browseId: String,
        internal val database: MusicDatabase,
    ) : PlaylistTracksSource {
    override val id: String = "yt:$browseId"
    override val capabilities: PlaylistCapabilities = PlaylistCapabilities.InnerTube

    private val state = MutableStateFlow(PlaylistTracksResult())
    override fun observe(): Flow<PlaylistTracksResult> = state.asStateFlow()

    internal val currentTracks: List<PlaylistTrack> get() = state.value.tracks

    private var continuation: String? = null
    private val loadMutex = Mutex()
    private var initialLoaded = false

    private val _endpoints = MutableStateFlow(OnlinePlaylistEndpoints())
    val endpoints: Flow<OnlinePlaylistEndpoints> = _endpoints.asStateFlow()

    internal val currentEndpoints: OnlinePlaylistEndpoints get() = _endpoints.value

    private val _playlistItem = MutableStateFlow<PlaylistItem?>(null)
    val playlistItemFlow: Flow<PlaylistItem?> = _playlistItem.asStateFlow()

    /** True when the browseId is "LM" (liked mix — not bookmarkable). */
    internal val isLikedPlaylist: Boolean get() = (_playlistItem.value?.id ?: browseId) == "LM"

    /** Playlist params for constructing per-song streaming endpoints. */
    internal val playlistPlayParams: String? get() = _endpoints.value.playEndpoint?.params

    /** Live Room bookmark status keyed by browseId. */
    val isBookmarked: Flow<Boolean> =
        database
            .playlistByBrowseId(browseId)
            .map { it?.playlist?.bookmarkedAt != null }
            .distinctUntilChanged()

    internal val playlistMenuItem: PlaylistItem? get() = _playlistItem.value

    override suspend fun refresh(): Result<Unit> = load(initial = false)

    override suspend fun ensureLoaded(): Result<Unit> = load(initial = true)

    override suspend fun loadMore(): Result<Unit> =
        continuation?.let { cont ->
            loadMutex.withLock {
                state.value = state.value.copy(isLoadingMore = true)
                val result =
                    YouTube
                        .playlistContinuation(cont, browseId)
                        .onSuccess { page ->
                            val visible =
                                page.songs.filterBlockedArtists(database.getBlockedArtistIds().toSet())
                            val currentTracks = state.value.tracks
                            state.value =
                                state.value.copy(
                                    tracks = currentTracks + visible.map { it.toPlaylistTrack() },
                                    isLoadingMore = false,
                                    hasContinuation = page.continuation != null,
                                    error = null,
                                )
                            continuation = page.continuation
                        }.onFailure { throwable ->
                            reportException(throwable)
                            state.value =
                                state.value.copy(
                                    isLoadingMore = false,
                                    hasContinuation = continuation != null,
                                )
                        }
                result.map { }
            }
        } ?: Result.success(Unit)

    suspend fun load(initial: Boolean): Result<Unit> =
        loadMutex.withLock {
            if (initial && initialLoaded) return Result.success(Unit)
            val wasRefresh = !initial
            state.value =
                state.value.copy(
                    isLoading = initial,
                    isRefreshing = wasRefresh,
                    error = null,
                )
            val result =
                YouTube
                    .playlist(browseId)
                    .onSuccess { page ->
                        val playlist: PlaylistItem = page.playlist
                        val visible =
                            page.songs.filterBlockedArtists(database.getBlockedArtistIds().toSet())
                        continuation = page.songsContinuation ?: page.continuation
                        _playlistItem.value = playlist
                        _endpoints.value =
                            OnlinePlaylistEndpoints(
                                playEndpoint = playlist.playEndpoint,
                                shuffleEndpoint = playlist.shuffleEndpoint,
                                radioEndpoint = playlist.radioEndpoint,
                            )
                        initialLoaded = true
                        state.value =
                            PlaylistTracksResult(
                                header =
                                    PlaylistHeaderInfo(
                                        id = playlist.id,
                                        title = playlist.title,
                                        author = playlist.author?.name,
                                        authorId = playlist.author?.id,
                                        thumbnailUrl = playlist.thumbnail,
                                        songCount = playlist.songCountText?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() },
                                        description = playlist.description,
                                    ),
                                tracks = visible.map { it.toPlaylistTrack() },
                                hasContinuation = continuation != null,
                            )
                    }.onFailure { throwable ->
                        if (initial) {
                            initialLoaded = false
                        }
                        reportException(throwable)
                        state.value =
                            state.value.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = throwable.message ?: "Failed to load playlist",
                            )
                    }
            result.map { }
        }
}
