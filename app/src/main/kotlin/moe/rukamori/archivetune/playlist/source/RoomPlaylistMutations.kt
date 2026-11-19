/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.flow.first
import moe.rukamori.archivetune.innertube.YouTube
import java.time.LocalDateTime

/**
 * LOCAL PLAYLIST SLOT — local-only mutations driven by [PlaylistDetailViewModel]
 * beyond the base [PlaylistTracksSource] interface. Pure Kotlin/domain types
 * only: URI permission management and download removal are injected via
 * [PlaylistCoverPermissionManager] and `DownloadRepository` instead of passing
 * `android.content.Context`.
 */

/** Rename (legacy renameLocalPlaylist). */
internal suspend fun RoomPlaylistSource.rename(name: String): Result<Unit> =
    runSuspendCatching {
        val playlistRow = database.getPlaylistById(playlistId) ?: return@runSuspendCatching
        database.query {
            update(
                playlistRow.playlist.copy(
                    name = name,
                    lastUpdateTime = LocalDateTime.now(),
                ),
            )
        }
        playlistRow.playlist.browseId?.let { YouTube.renamePlaylist(it, name) }
    }

/**
 * Delete the whole playlist: local delete fires first, then remote delete for
 * synced playlists.
 */
internal suspend fun RoomPlaylistSource.deletePlaylist(): Result<Unit> =
    runSuspendCatching {
        val playlistRow = database.getPlaylistById(playlistId) ?: return@runSuspendCatching
        database.query {
            delete(playlistRow.playlist)
        }
        playlistRow.playlist.browseId?.let { YouTube.deletePlaylist(it) }
    }

/**
 * Pick-cover persistence: takes the persistable read grant via
 * [PlaylistCoverPermissionManager], releases the replaced URI's grant, and
 * persists the new cover with an updated timestamp.
 */
internal suspend fun RoomPlaylistSource.updateCover(
    uriString: String?,
): Result<Unit> =
    runSuspendCatching {
        if (uriString.isNullOrBlank()) return@runSuspendCatching
        val playlistRow = database.getPlaylistById(playlistId) ?: return@runSuspendCatching
        val oldUriString = playlistRow.playlist.thumbnailUrl
        coverPermissionManager.persistReadGrant(uriString)
        if (!oldUriString.isNullOrBlank() && oldUriString != uriString) {
            coverPermissionManager.releaseReadGrant(oldUriString)
        }
        database.query {
            update(
                playlistRow.playlist.copy(
                    thumbnailUrl = uriString,
                    lastUpdateTime = LocalDateTime.now(),
                ),
            )
        }
    }

/** Bookmark toggle for non-editable synced playlists. */
internal suspend fun RoomPlaylistSource.toggleLike(): Result<Unit> =
    runSuspendCatching {
        val playlistRow = database.getPlaylistById(playlistId) ?: return@runSuspendCatching
        database.transaction {
            update(playlistRow.playlist.toggleLike())
        }
    }

/**
 * Remove-downloads confirm path: non-editable playlists also clear their songs
 * before dispatching removal through `DownloadRepository`.
 */
internal suspend fun RoomPlaylistSource.removeDownloads(
    editable: Boolean,
): Result<Unit> =
    runSuspendCatching {
        val songs = database.playlistSongs(playlistId).first()
        val songIds = songs.map { it.song.id }
        if (!editable) {
            database.transaction { clearPlaylist(playlistId) }
        }
        downloadRepository.remove(songIds)
    }
