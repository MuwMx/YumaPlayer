/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.repository

import android.content.Context
import com.google.common.collect.ImmutableList
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.constants.SongSortType
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.LibraryTopMixEntity
import re.muwmix.yuma.db.entities.LibraryTopMixSongMap
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.filterExplicit
import re.muwmix.yuma.library.GeneratedLibraryTopMix
import re.muwmix.yuma.library.LibraryTopMix
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.utils.dataStore
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

private const val LibraryTopMixCandidateLimit = 300
private const val LibraryTopMixDisplayLimit = 5

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LibraryTopMixRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
    ) {
        fun observePersistedTopMixes(): Flow<List<LibraryTopMix>> =
            hideExplicitEnabled()
                .flatMapLatest { hideExplicit ->
                    database
                        .libraryTopMixes(LibraryTopMixDisplayLimit)
                        .map { mixes ->
                            mixes.mapNotNull { mix ->
                                val tracks =
                                    database
                                        .libraryTopMixSongs(mix.id)
                                        .filterExplicit(hideExplicit)
                                        .map { it.toMediaMetadata() }
                                if (tracks.isEmpty()) {
                                    null
                                } else {
                                    LibraryTopMix(
                                        id = mix.id,
                                        title = mix.title,
                                        description = mix.description,
                                        tracks = ImmutableList.copyOf(tracks),
                                    )
                                }
                            }
                        }
                }.flowOn(Dispatchers.IO)

        suspend fun recentSongsForTopMixes(limit: Int): List<Song> =
            hideExplicitEnabled()
                .flatMapLatest { hideExplicit ->
                    database
                        .recentSongs(limit)
                        .map { songs -> songs.filterExplicit(hideExplicit) }
                }.first()

        suspend fun replaceTopMixes(mixes: List<GeneratedLibraryTopMix>) {
            database.withTransaction {
                deleteLibraryTopMixes()
                mixes
                    .take(LibraryTopMixDisplayLimit)
                    .forEachIndexed { mixIndex, mix ->
                        insert(
                            LibraryTopMixEntity(
                                id = mix.id,
                                title = mix.title,
                                description = mix.description,
                                position = mixIndex,
                                createdAt = LocalDateTime.now(),
                            ),
                        )
                        mix.tracks.forEachIndexed { trackIndex, track ->
                            insert(track)
                            insert(
                                LibraryTopMixSongMap(
                                    mixId = mix.id,
                                    songId = track.id,
                                    position = trackIndex,
                                ),
                            )
                        }
                    }
            }
        }

        fun observeRecentTracks(): Flow<List<MediaMetadata>> =
            hideExplicitEnabled()
                .flatMapLatest { hideExplicit ->
                    database
                        .recentSongs(LibraryTopMixCandidateLimit)
                        .map { songs -> songs.filterExplicit(hideExplicit).map { it.toMediaMetadata() } }
                }.flowOn(Dispatchers.IO)

        fun observeLikedTracks(): Flow<List<MediaMetadata>> =
            hideExplicitEnabled()
                .flatMapLatest { hideExplicit ->
                    database
                        .likedSongsByCreateDateAsc(LikeSource.YTM)
                        .map { songs ->
                            songs
                                .filterExplicit(hideExplicit)
                                .asReversed()
                                .map { it.toMediaMetadata() }
                        }
                }.flowOn(Dispatchers.IO)

        fun observeListenedTracks(): Flow<List<MediaMetadata>> =
            hideExplicitEnabled()
                .flatMapLatest { hideExplicit ->
                    database
                        .songs(SongSortType.PLAY_TIME, descending = true, filterVideo = true)
                        .map { songs ->
                            songs
                                .filterExplicit(hideExplicit)
                                .filter { it.song.totalPlayTime > 0L }
                                .map { it.toMediaMetadata() }
                        }
                }.flowOn(Dispatchers.IO)

        fun observeLibraryTracks(): Flow<List<MediaMetadata>> =
            hideExplicitEnabled()
                .flatMapLatest { hideExplicit ->
                    database
                        .songs(SongSortType.CREATE_DATE, descending = true, filterVideo = true)
                        .map { songs ->
                            songs
                                .filterExplicit(hideExplicit)
                                .map { it.toMediaMetadata() }
                        }
                }.flowOn(Dispatchers.IO)

        private fun hideExplicitEnabled(): Flow<Boolean> =
            context.dataStore.data
                .map { preferences -> preferences[HideExplicitKey] ?: false }
                .distinctUntilChanged()
    }
