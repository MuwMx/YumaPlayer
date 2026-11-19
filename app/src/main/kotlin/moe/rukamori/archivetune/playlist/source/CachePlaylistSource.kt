/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist.source

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.media3.datasource.cache.Cache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import moe.rukamori.archivetune.constants.HideExplicitKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.constants.PlaylistSongSortType
import moe.rukamori.archivetune.constants.SongSortDescendingKey
import moe.rukamori.archivetune.constants.SongSortType
import moe.rukamori.archivetune.constants.SongSortTypeKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.di.DownloadCache
import moe.rukamori.archivetune.di.PlayerCache
import moe.rukamori.archivetune.download.DownloadUtil
import moe.rukamori.archivetune.extensions.reversed
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.playlist.cache.CachedSong
import moe.rukamori.archivetune.playlist.cache.TrackFormatLengthLookup
import moe.rukamori.archivetune.playlist.cache.evaluateEligibleCachedSong
import moe.rukamori.archivetune.playlist.cache.extractCompletedDownloadKeys
import moe.rukamori.archivetune.playlist.cache.fetchSongsInBatches
import moe.rukamori.archivetune.playlist.cache.findPureCacheIds
import moe.rukamori.archivetune.playlist.cache.removeSongResources
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * Source for the cache playlist ("cache_playlist/{playlist}"), mirroring
 * CachePlaylistViewModel's updateCacheState: pure-cache media ids only
 * (cached but NOT completed downloads), refreshed on a periodic poll while
 * collected. Sort persists to SongSortTypeKey/SongSortDescendingKey.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CachePlaylistSource
    @Inject
    constructor(
        private val database: MusicDatabase,
        private val downloadUtil: DownloadUtil,
        @PlayerCache private val playerCache: Cache,
        @DownloadCache private val downloadCache: Cache,
        private val preferences: DataStore<Preferences>,
        private val formatLengthLookup: TrackFormatLengthLookup,
    ) : PlaylistTracksSource {
    override val id: String = "cache:all"
    override val capabilities: PlaylistCapabilities = PlaylistCapabilities.Cache

    private fun PlaylistSongSortType.toSongSortType(): SongSortType =
        when (this) {
            PlaylistSongSortType.CUSTOM -> SongSortType.CREATE_DATE
            PlaylistSongSortType.CREATE_DATE -> SongSortType.CREATE_DATE
            PlaylistSongSortType.NAME -> SongSortType.NAME
            PlaylistSongSortType.ARTIST -> SongSortType.ARTIST
            PlaylistSongSortType.PLAY_TIME -> SongSortType.PLAY_TIME
        }

    private fun SongSortType.toPlaylistSongSortType(): PlaylistSongSortType =
        when (this) {
            SongSortType.CREATE_DATE -> PlaylistSongSortType.CREATE_DATE
            SongSortType.NAME -> PlaylistSongSortType.NAME
            SongSortType.ARTIST -> PlaylistSongSortType.ARTIST
            SongSortType.PLAY_TIME -> PlaylistSongSortType.PLAY_TIME
        }

    override fun observe(): Flow<PlaylistTracksResult> =
        preferences.data
            .map { prefs ->
                Triple(
                    prefs[SongSortTypeKey].toEnum(SongSortType.CREATE_DATE),
                    prefs[SongSortDescendingKey] ?: true,
                    prefs[HideExplicitKey] ?: false,
                )
            }.distinctUntilChanged()
            .flatMapLatest { (sortType, descending, hideExplicit) ->
                flow {
                    while (true) {
                        emit(computeSnapshot(sortType, descending, hideExplicit))
                        delay(POLL_INTERVAL_MS)
                    }
                }.flowOn(Dispatchers.IO)
            }

    private suspend fun computeSnapshot(
        sortType: SongSortType,
        descending: Boolean,
        hideExplicit: Boolean,
    ): PlaylistTracksResult {
        val allCachedKeys = playerCache.keys + downloadCache.keys
        val completedDownloadKeys = extractCompletedDownloadKeys(downloadUtil.downloads.value.values)

        val pureCacheIds = findPureCacheIds(allCachedKeys, completedDownloadKeys)
        val songs = fetchSongsInBatches(database, pureCacheIds, BATCH_SIZE)

        val now = LocalDateTime.now()
        val evaluated =
            songs.mapNotNull { song ->
                val storedYtLength = formatLengthLookup.contentLengthFor(song.id, PlaybackSource.YT_MUSIC)
                val storedFlacLength = formatLengthLookup.contentLengthFor(song.id, PlaybackSource.FLAC)
                evaluateEligibleCachedSong(
                    song = song,
                    playerCache = playerCache,
                    downloadCache = downloadCache,
                    storedYtLength = storedYtLength,
                    storedFlacLength = storedFlacLength,
                    completedDownloadKeys = completedDownloadKeys,
                )
            }

        val withDownloadDates =
            evaluated.map { cachedSong ->
                if (cachedSong.song.song.dateDownload == null) {
                    cachedSong.copy(song = cachedSong.song.copy(song = cachedSong.song.song.copy(dateDownload = now)))
                } else {
                    cachedSong
                }
            }

        val tracks =
            withDownloadDates
                .asSequence()
                .filter { !hideExplicit || !it.song.song.explicit }
                .filter { it.song.artists.none { artist -> artist.blockedAt != null } }
                .toList()
                .let { sortCachedSongs(it, sortType).reversed(descending) }
                .map { it.toPlaylistTrack() }

        return PlaylistTracksResult(
            header =
                PlaylistHeaderInfo(
                    id = id,
                    title = "", // resolved UI-side
                    thumbnailUrl = tracks.firstOrNull()?.thumbnailUrl,
                    songCount = tracks.size,
                    totalDurationMs = tracks.sumOf { it.durationMs ?: 0L },
                ),
            tracks = tracks,
            sortInfo = PlaylistSortInfo(sortType.toPlaylistSongSortType(), descending),
        )
    }

    private fun sortCachedSongs(
        songs: List<CachedSong>,
        sortType: SongSortType,
    ): List<CachedSong> =
        when (sortType) {
            SongSortType.CREATE_DATE -> songs.sortedBy { it.song.song.dateDownload ?: LocalDateTime.MIN }
            SongSortType.NAME -> songs.sortedBy { it.title }
            SongSortType.ARTIST -> songs.sortedBy { item -> item.artists.joinToString(separator = "") { artist -> artist.name } }
            SongSortType.PLAY_TIME -> songs.sortedBy { it.song.song.totalPlayTime }
        }

    override suspend fun setSort(
        sortType: PlaylistSongSortType,
        descending: Boolean,
    ): Result<Unit> =
        runSuspendCatching {
            preferences.edit { prefs ->
                prefs[SongSortTypeKey] = sortType.toSongSortType().name
                prefs[SongSortDescendingKey] = descending
            }
        }

    fun removeSongFromCache(songId: String) {
        removeSongResources(songId, playerCache)
    }

    private companion object {
        const val BATCH_SIZE = 400
        const val POLL_INTERVAL_MS = 1000L
    }
}
