/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.flow.Flow
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.db.entities.PlaylistSong
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.playlist.cache.CachedSong
import moe.rukamori.archivetune.spotify.models.SpotifyTrack

/**
 * What a playlist source can do. Drives UI gating in the unified playlist
 * detail screen: capabilities are honored by the UI AND enforced by the
 * implementations (calling an unsupported operation returns a failed
 * [Result], never throws silently).
 */
data class PlaylistCapabilities(
    val editable: Boolean = false,
    val reorderable: Boolean = false,
    val sortable: Boolean = false,
    val paginated: Boolean = false,
    val swipeDelete: Boolean = false,
    val supportsDownload: Boolean = false,
    /** Hero shows an add-to-queue button (Auto/Cache/Top; NOT Local/Online/Spotify). */
    val supportsQueue: Boolean = false,
    /** Rows show their 1-based rank (TopPlaylistScreen.kt:415 albumIndex). */
    val showsTrackNumbers: Boolean = false,
) {
    companion object {
        /** Room-backed local playlists: the full feature set. */
        val Room = PlaylistCapabilities(
            editable = true,
            reorderable = true,
            sortable = true,
            paginated = false,
            swipeDelete = true,
            supportsDownload = true,
            supportsQueue = false,
        )

        /** InnerTube (YouTube Music) playlists: read-only, paginated, downloadable. */
        val InnerTube = PlaylistCapabilities(
            supportsDownload = true,
            paginated = true,
        )

        /** Spotify playlists: read-only display (no server-side pagination). */
        val Spotify = PlaylistCapabilities(
            paginated = false,
        )

        /** Auto playlists (liked / downloaded): sortable by global preference. */
        val Auto = PlaylistCapabilities(
            sortable = true,
            supportsDownload = true,
            supportsQueue = true,
        )

        /** Cache playlists: read-only + sort (persisted to SongSortTypeKey). */
        val Cache = PlaylistCapabilities(
            sortable = true,
            supportsQueue = true,
        )

        /** Bare read-only baseline used as the pre-observe default. */
        val ReadOnly = PlaylistCapabilities()

        /** Read-only, downloadable, and ranked (1-based chart position). */
        val Top = PlaylistCapabilities(
            supportsDownload = true,
            supportsQueue = true,
            showsTrackNumbers = true,
        )
    }
}

/**
 * Strongly typed backing origin for a [PlaylistTrack], eliminating unchecked
 * `as?` casts across keys, row rendering, playback dispatch, and menus.
 */
sealed interface PlaylistTrackOrigin {
    data class Local(val playlistSong: PlaylistSong) : PlaylistTrackOrigin

    data class Online(val songItem: SongItem) : PlaylistTrackOrigin

    data class Spotify(val track: SpotifyTrack) : PlaylistTrackOrigin

    data class Auto(val song: Song) : PlaylistTrackOrigin

    data class Cache(val cachedSong: CachedSong) : PlaylistTrackOrigin

    data class Top(val song: Song) : PlaylistTrackOrigin
}

/**
 * One row of a playlist as the unified detail screen renders it.
 * [origin] carries the exact typed item via [PlaylistTrackOrigin] so menus,
 * badges, keys, and playback queues stay type-safe without flattening.
 */
data class PlaylistTrack(
    val id: String,
    val title: String,
    val artists: List<String> = emptyList(),
    val durationMs: Long? = null,
    val thumbnailUrl: String? = null,
    val explicit: Boolean = false,
    val origin: PlaylistTrackOrigin,
)

/** Lowest-common-denominator header info for the hero section. */
data class PlaylistHeaderInfo(
    val id: String,
    val title: String,
    val author: String? = null,
    /** Author channel id when clickable into the artist page (null for Spotify). */
    val authorId: String? = null,
    val thumbnailUrl: String? = null,
    val songCount: Int? = null,
    /** Total playlist length for the hero's duration chip; null = no chip. */
    val totalDurationMs: Long? = null,
    val description: String? = null,
)

/** Snapshot emitted by [PlaylistTracksSource.observe]. */
data class PlaylistTracksResult(
    val header: PlaylistHeaderInfo? = null,
    val tracks: List<PlaylistTrack> = emptyList(),
    val sortInfo: PlaylistSortInfo? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val hasContinuation: Boolean = false,
)

/**
 * A playlist's track list abstracted over the backing store so the unified
 * playlist detail screen can render Local, Online, Spotify, Auto, Cache, and
 * Top playlists with one code path.
 */
interface PlaylistTracksSource {
    val id: String
    val capabilities: PlaylistCapabilities

    fun observe(): Flow<PlaylistTracksResult>

    /** Loads the next page; no-op (success) when the source is not paginated. */
    suspend fun loadMore(): Result<Unit> = Result.success(Unit)

    /** Refreshes from the origin; supported by live sources. */
    suspend fun refresh(): Result<Unit> = Result.success(Unit)

    /** Open-time one-shot work (initial network load or Room hygiene). */
    suspend fun ensureLoaded(): Result<Unit> = Result.success(Unit)

    /** Reorders [from] to [to] (indices into the current track list). */
    suspend fun reorder(
        from: Int,
        to: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Source $id is not reorderable"))

    /** Removes the track at [position]. */
    suspend fun removeSong(
        position: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Source $id does not support removal"))

    /** Persists and applies the sort selection when [PlaylistCapabilities.sortable]. */
    suspend fun setSort(
        sortType: PlaylistSongSortType,
        descending: Boolean,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Source $id is not sortable"))
}

data class PlaylistSortInfo(
    val sortType: PlaylistSongSortType,
    val descending: Boolean,
)
