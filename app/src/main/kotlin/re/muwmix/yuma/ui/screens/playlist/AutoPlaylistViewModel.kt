/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.playlist

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.offline.Download
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.constants.AutoPlaylistSongSortDescendingKey
import re.muwmix.yuma.constants.AutoPlaylistSongSortType
import re.muwmix.yuma.constants.AutoPlaylistSongSortTypeKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.constants.HideYtmLikedSongsKey
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.constants.SongSortType
import re.muwmix.yuma.constants.SpotifySyncLikesKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.extensions.filterExplicit
import re.muwmix.yuma.extensions.reversed
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.download.DownloadUtil
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.reportException
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AutoPlaylistViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
        downloadUtil: DownloadUtil,
        savedStateHandle: SavedStateHandle,
        private val syncUtils: SyncUtils,
    ) : ViewModel() {
        val playlist = savedStateHandle.get<String>("playlist")!!

        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing = _isRefreshing.asStateFlow()

        private fun AutoPlaylistSongSortType.toSongSortType(): SongSortType =
            when (this) {
                AutoPlaylistSongSortType.CREATE_DATE -> SongSortType.CREATE_DATE
                AutoPlaylistSongSortType.NAME -> SongSortType.NAME
                AutoPlaylistSongSortType.ARTIST -> SongSortType.ARTIST
                AutoPlaylistSongSortType.PLAY_TIME -> SongSortType.PLAY_TIME
            }

        @OptIn(ExperimentalCoroutinesApi::class)
        val likedSongs: StateFlow<List<Song>?> =
            context.dataStore.data
                .map {
                    Pair(
                        listOf(
                            it[AutoPlaylistSongSortTypeKey].toEnum(AutoPlaylistSongSortType.CREATE_DATE),
                            it[AutoPlaylistSongSortDescendingKey] ?: true,
                            it[HideYtmLikedSongsKey] ?: false,
                        ),
                        Pair(
                            it[HideExplicitKey] ?: false,
                            it[HideVideoKey] ?: false,
                        ),
                    )
                }.distinctUntilChanged()
                .flatMapLatest { (configs, hideFlags) ->
                    val sortType = configs[0] as AutoPlaylistSongSortType
                    val descending = configs[1] as Boolean
                    val hideYtmLikedSongs = configs[2] as Boolean
                    val (hideExplicit, hideVideo) = hideFlags
                    val songSortType = sortType.toSongSortType()
                    when (playlist) {
                        "liked" -> {
                            val source = if (hideYtmLikedSongs) LikeSource.SPOTIFY else LikeSource.YTM
                            database
                                .likedSongs(songSortType, descending, hideVideo, source)
                                .map { it.filterExplicit(hideExplicit) }
                                .flowOn(Dispatchers.Default)
                        }

                        "downloaded" -> {
                            downloadUtil.completedDownloadIds.flatMapLatest { completedIds ->
                                database
                                    .allSongs()
                                    .flowOn(Dispatchers.IO)
                                    .map { songs ->
                                        songs.filter { completedIds.contains(it.id) }
                                    }.map { songs ->
                                        when (songSortType) {
                                            SongSortType.CREATE_DATE -> {
                                                songs.sortedBy {
                                                    downloadUtil.downloads.value[it.id]?.updateTimeMs ?: 0L
                                                }
                                            }

                                            SongSortType.NAME -> {
                                                val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
                                                songs.sortedWith(compareBy(collator) { it.song.title })
                                            }

                                            SongSortType.ARTIST -> {
                                                val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
                                                songs.sortedWith(compareBy(collator) { song ->
                                                    song.artists.joinToString(", ") { artist -> artist.name }
                                                })
                                            }

                                            SongSortType.PLAY_TIME -> {
                                                songs.sortedBy { it.song.totalPlayTime }
                                            }
                                        }.reversed(descending).filterExplicit(hideExplicit)
                                    }
                            }
                        }

                        else -> {
                            MutableStateFlow(emptyList())
                        }
                    }
                }.onEach { lastShown = playlist to it }
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(5_000),
                    lastShown?.takeIf { it.first == playlist }?.second,
                )

        fun refresh() {
            if (_isRefreshing.value) return
            viewModelScope.launch(Dispatchers.IO) {
                _isRefreshing.value = true
                try {
                    when (playlist) {
                        "liked" -> {
                            syncUtils.syncLikedSongs(
                                onFirstPageCommitted = { _isRefreshing.value = false },
                            )
                        }
                        else -> Unit
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    reportException(e)
                } finally {
                    _isRefreshing.value = false
                }
            }
        }

        fun syncLikedSongs() {
            refresh()
        }

        fun toggleLike(song: Song) {
            viewModelScope.launch(Dispatchers.IO) {
                val syncSpotifyLikes = context.dataStore.data.first()[SpotifySyncLikesKey] ?: false
                val source =
                    LikeSourceResolver.resolve(
                        mediaId = song.song.id,
                        isLocal = song.song.isLocal,
                    )
                val updated = song.song.localToggleLike(source, syncSpotifyLikes)
                database.query { update(updated) }
                val spotifyId = if (LikeSourceResolver.isSpotifyId(updated.id, updated.isLocal)) updated.id else null
                syncUtils.likeSong(updated, source, spotifyId)
            }
        }

        private companion object {
            @Volatile
            var lastShown: Pair<String, List<Song>>? = null
        }
    }
