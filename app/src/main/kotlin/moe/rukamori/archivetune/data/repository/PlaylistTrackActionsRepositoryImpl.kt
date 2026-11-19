/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.LikeSource
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.playlist.source.PlaylistTrackActionsRepository
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.sync.SpotifyLibraryMutations
import moe.rukamori.archivetune.utils.LikeSourceResolver
import moe.rukamori.archivetune.utils.SyncUtils
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistTrackActionsRepositoryImpl
    @Inject
    constructor(
        private val database: MusicDatabase,
        private val syncUtils: SyncUtils,
    ) : PlaylistTrackActionsRepository {
        override suspend fun toggleSongLike(
            seed: SongEntity,
            source: LikeSource,
        ) {
            withContext(Dispatchers.IO) {
                val live = database.getSongByIdBlocking(seed.id)?.song ?: seed
                val updated = live.localToggleLike(source)
                database.upsert(updated)
                val spotifyId = if (LikeSourceResolver.isSpotifyId(updated.id, updated.isLocal)) updated.id else null
                syncUtils.likeSong(updated, source, spotifyId)
            }
        }

        override suspend fun toggleSpotifyTrackLike(track: SpotifyTrack) {
            withContext(Dispatchers.IO) {
                SpotifyLibraryMutations.toggleTrackLike(track, database, syncUtils)
            }
        }

        override suspend fun fetchViewCount(videoId: String): Int? =
            withContext(Dispatchers.IO) {
                YouTube.getMediaInfo(videoId).getOrNull()?.viewCount?.takeIf { it >= 0 }
            }
    }
