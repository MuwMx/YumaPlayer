/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.PlaylistSong
import moe.rukamori.archivetune.downloads.DownloadRepository
import moe.rukamori.archivetune.extensions.reversed
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.playlist.remote.removeSongFromRemotePlaylist
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.reportException
import java.text.Collator
import java.util.Locale

/**
 * Room-backed source for local playlists ("local_playlist/{playlistId}").
 * Created per-screen by [PlaylistSourceFactory].
 */
class RoomPlaylistSource(
    internal val playlistId: String,
    internal val database: MusicDatabase,
    private val syncUtils: SyncUtils,
    internal val coverPermissionManager: PlaylistCoverPermissionManager,
    internal val downloadRepository: DownloadRepository,
) : PlaylistTracksSource {
    override val id: String = "local:$playlistId"
    override val capabilities: PlaylistCapabilities = PlaylistCapabilities.Room

    private val _isRefreshing = MutableStateFlow(false)

    val browseId: Flow<String?> =
        database.playlist(playlistId).map { it?.playlist?.browseId }.distinctUntilChanged()

    val editable: Flow<Boolean> =
        database.playlist(playlistId).map { it?.playlist?.isEditable == true }.distinctUntilChanged()

    val liked: Flow<Boolean> =
        database.playlist(playlistId).map { it?.playlist?.bookmarkedAt != null }.distinctUntilChanged()

    val playlistName: Flow<String?> =
        database.playlist(playlistId).map { it?.playlist?.name }.distinctUntilChanged()

    override fun observe(): Flow<PlaylistTracksResult> =
        combine(
            database.playlist(playlistId),
            database.playlistSongs(playlistId),
            _isRefreshing,
        ) { playlist, rawSongs, refreshing ->
            val sortType = playlist?.playlist?.songSortType.toEnum(PlaylistSongSortType.CUSTOM)
            val sortDescending = playlist?.playlist?.songSortDescending ?: true
            val visibleSongs = rawSongs.filter { ps -> ps.song.artists.none { it.blockedAt != null } }
            val sorted = sortInto(sortType, sortDescending, visibleSongs)
            PlaylistTracksResult(
                header =
                    playlist?.let {
                        val remoteSongCount = it.playlist.remoteSongCount
                        PlaylistHeaderInfo(
                            id = it.id,
                            title = it.playlist.name,
                            author = null,
                            thumbnailUrl = it.thumbnails.firstOrNull(),
                            songCount =
                                if (it.songCount == 0 && remoteSongCount != null) {
                                    remoteSongCount
                                } else {
                                    it.songCount
                                },
                            totalDurationMs = sorted.sumOf { ps -> ps.song.song.duration * 1000L },
                        )
                    },
                tracks = sorted.map { it.toPlaylistTrack() },
                sortInfo = PlaylistSortInfo(sortType, sortDescending),
                isRefreshing = refreshing,
            )
        }.flowOn(Dispatchers.Default)

    private fun sortInto(
        sortType: PlaylistSongSortType,
        sortDescending: Boolean,
        visibleSongs: List<PlaylistSong>,
    ): List<PlaylistSong> =
        when (sortType) {
            PlaylistSongSortType.CUSTOM -> visibleSongs
            PlaylistSongSortType.CREATE_DATE -> visibleSongs.sortedBy { it.map.id }
            PlaylistSongSortType.NAME -> visibleSongs.sortedBy { it.song.song.title }
            PlaylistSongSortType.ARTIST -> {
                val collator = Collator.getInstance(Locale.getDefault())
                collator.strength = Collator.PRIMARY
                visibleSongs
                    .sortedWith(compareBy(collator) { ps -> ps.song.artists.joinToString("") { it.name } })
                    .groupBy { it.song.album?.title }
                    .flatMap { (_, byAlbum) ->
                        byAlbum.sortedBy { ps -> ps.song.artists.joinToString("") { it.name } }
                    }
            }
            PlaylistSongSortType.PLAY_TIME -> visibleSongs.sortedBy { it.song.song.totalPlayTime }
        }.reversed(sortDescending && sortType != PlaylistSongSortType.CUSTOM)

    override suspend fun refresh(): Result<Unit> =
        runSuspendCatching {
            val playlistRow = database.playlist(playlistId).first() ?: return Result.success(Unit)
            val browseId = playlistRow.playlist.browseId ?: return Result.success(Unit)
            _isRefreshing.value = true
            try {
                syncUtils.syncPlaylistNow(browseId = browseId, playlistId = playlistId)
            } finally {
                _isRefreshing.value = false
            }
        }

    override suspend fun reorder(
        from: Int,
        to: Int,
    ): Result<Unit> =
        runSuspendCatching {
            val orderedBeforeMove = currentOrderSongs()
            val browseId = database.playlist(playlistId).first()?.playlist?.browseId
            val movedSetVideoId = orderedBeforeMove.getOrNull(from)?.map?.setVideoId
            val successorIndex = if (from > to) to else to + 1
            val successorSetVideoId = orderedBeforeMove.getOrNull(successorIndex)?.map?.setVideoId

            database.withTransaction {
                move(playlistId, from, to)
            }

            if (browseId != null && movedSetVideoId != null) {
                runSuspendCatching {
                    YouTube.moveSongPlaylist(browseId, movedSetVideoId, successorSetVideoId).getOrThrow()
                }.onFailure { reportException(it) }
            }
        }

    override suspend fun removeSong(position: Int): Result<Unit> =
        runSuspendCatching {
            val song = currentOrderSongs().getOrNull(position) ?: return@runSuspendCatching
            val map = song.map
            val browseId = database.playlist(playlistId).first()?.playlist?.browseId
            if (browseId != null) {
                removeSongFromRemotePlaylist(browseId, map).getOrThrow()
            }
            database.withTransaction {
                move(map.playlistId, map.position, Int.MAX_VALUE)
                delete(map.copy(position = Int.MAX_VALUE))
            }
        }

    internal suspend fun currentOrderSongs(): List<PlaylistSong> {
        val playlistRow = database.playlist(playlistId).first()
        val sortType = playlistRow?.playlist?.songSortType.toEnum(PlaylistSongSortType.CUSTOM)
        val sortDescending = playlistRow?.playlist?.songSortDescending ?: true
        val rawSongs = database.playlistSongs(playlistId).first()
        val visible = rawSongs.filter { ps -> ps.song.artists.none { it.blockedAt != null } }
        return sortInto(sortType, sortDescending, visible)
    }

    override suspend fun setSort(
        sortType: PlaylistSongSortType,
        descending: Boolean,
    ): Result<Unit> =
        runSuspendCatching {
            database.updatePlaylistSortPreference(
                playlistId = playlistId,
                sortType = sortType.name,
                descending = descending,
            )
        }

    override suspend fun ensureLoaded(): Result<Unit> =
        runSuspendCatching {
            val sortedSongs =
                database
                    .playlistSongs(playlistId)
                    .first()
                    .sortedWith(compareBy({ it.map.position }, { it.map.id }))
            database.withTransaction {
                sortedSongs.forEachIndexed { index, playlistSong ->
                    if (playlistSong.map.position != index) {
                        update(playlistSong.map.copy(position = index))
                    }
                }
            }
        }.also {
            runSuspendCatching {
                val playlistRow = database.playlist(playlistId).first() ?: return@runSuspendCatching
                val browseId = playlistRow.playlist.browseId ?: return@runSuspendCatching
                if (browseId.startsWith("VL") && playlistRow.songCount == 0) {
                    syncUtils.syncPlaylistNow(browseId = browseId, playlistId = playlistRow.id)
                }
            }.onFailure { reportException(it) }
        }
}
