/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.queue

import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import re.muwmix.yuma.aicontentfilter.AiMarkedArtistsStore
import re.muwmix.yuma.aicontentfilter.normalizeChannelKey
import re.muwmix.yuma.constants.AutoDownloadOnLikeKey
import re.muwmix.yuma.constants.SpotifySyncLikesKey
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.utils.DislikeStore
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.reportException
import timber.log.Timber

@OptIn(UnstableApi::class)
internal class QueueLibraryToggles(
    private val scope: CoroutineScope,
    private val ioScope: CoroutineScope,
    private val database: MusicDatabase,
    private val syncUtils: SyncUtils,
    private val dislikeStore: DislikeStore,
    private val dataStore: DataStore<Preferences>,
    private val delegate: Delegate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val aiMarkedArtistsStore: AiMarkedArtistsStore? = null,
) {
    constructor(
        scope: CoroutineScope,
        database: MusicDatabase,
        syncUtils: SyncUtils,
        dislikeStore: DislikeStore,
        dataStore: DataStore<Preferences>,
        delegate: Delegate,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        scope = scope,
        ioScope = scope,
        database = database,
        syncUtils = syncUtils,
        dislikeStore = dislikeStore,
        dataStore = dataStore,
        delegate = delegate,
        ioDispatcher = ioDispatcher,
    )

    interface Delegate {
        fun ensureScopesActive()
        suspend fun resolveVoiceMediaItems(query: String): List<MediaItem>
        fun playQueue(queue: Queue)
        fun getCurrentSong(): Song?
        fun getCurrentMediaMetadata(): MediaMetadata?
        fun getCurrentMetadata(): MediaMetadata?
        fun getActiveQueue(): Queue
        fun downloadSong(song: SongEntity)
        fun getCurrentTimeline(): Timeline
        fun getMediaItemCount(): Int
        fun getCurrentMediaItemIndex(): Int
        fun getMediaItemAt(index: Int): MediaItem
        fun getRepeatMode(): Int
        fun isShuffleModeEnabled(): Boolean
        fun seekToDefaultPosition(index: Int)
        fun setPlayWhenReady(playWhenReady: Boolean)
    }

    private val toggleLikeMutex = Mutex()

    fun playFromVoiceSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        delegate.ensureScopesActive()
        scope.launch(SilentHandler) {
            val mediaItems =
                withContext(ioDispatcher) {
                    delegate.resolveVoiceMediaItems(trimmed)
                }
            if (mediaItems.isEmpty()) return@launch
            delegate.playQueue(ListQueue(items = mediaItems))
        }
    }

    fun toggleLibrary() {
        database.query {
            delegate.getCurrentSong()?.let {
                update(it.song.toggleLibrary())
            }
        }
    }

    fun toggleDislike(songId: String) {
        setDislike(songId, !dislikeStore.isDisliked(songId))
    }

    fun setDislike(songId: String, disliked: Boolean) {
        if (songId.isBlank()) return
        syncUtils.dislikeSong(songId, disliked)
        if (!disliked) return
        val currentMediaId = delegate.getCurrentMediaMetadata()?.id ?: delegate.getCurrentMetadata()?.id
        if (currentMediaId == songId) {
            val nextIndex =
                findNextNonDislikedIndex(
                    timeline = delegate.getCurrentTimeline(),
                    startIndex = delegate.getCurrentMediaItemIndex(),
                    mediaItemCount = delegate.getMediaItemCount(),
                    repeatMode = delegate.getRepeatMode(),
                    shuffleModeEnabled = delegate.isShuffleModeEnabled(),
                    getMediaIdAt = { idx -> runCatching { delegate.getMediaItemAt(idx).mediaId }.getOrNull() },
                    isDisliked = { id -> id == songId || dislikeStore.isDisliked(id) },
                    isSkippedAt = { idx -> isMediaItemMarkedAsAi(idx) },
                )
            if (nextIndex != null) {
                Timber.i("QueueLibraryToggles: auto-skipping disliked track songId=%s targetIndex=%d", songId, nextIndex)
                delegate.seekToDefaultPosition(nextIndex)
            } else {
                Timber.i("QueueLibraryToggles: pausing playback, all tracks in queue are disliked (songId=%s)", songId)
                delegate.setPlayWhenReady(false)
            }
        }
    }

    fun markArtistAsAi(
        artistId: String?,
        artistName: String,
    ) {
        val store = aiMarkedArtistsStore ?: return
        val cleanId = artistId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanName = artistName.trim()
        if (cleanId == null && cleanName.isEmpty()) return

        store.markArtistAsync(cleanId, cleanName)
        val currentMeta = delegate.getCurrentMediaMetadata() ?: delegate.getCurrentMetadata() ?: return
        val currentMatches =
            currentMeta.artists.any { artist ->
                artistMatches(artist.id, artist.name, cleanId, cleanName) ||
                    store.isArtistMarked(artist.id, artist.name)
            }
        if (!currentMatches) return

        val nextIndex =
            findNextNonDislikedIndex(
                timeline = delegate.getCurrentTimeline(),
                startIndex = delegate.getCurrentMediaItemIndex(),
                mediaItemCount = delegate.getMediaItemCount(),
                repeatMode = delegate.getRepeatMode(),
                shuffleModeEnabled = delegate.isShuffleModeEnabled(),
                getMediaIdAt = { idx -> runCatching { delegate.getMediaItemAt(idx).mediaId }.getOrNull() },
                isDisliked = dislikeStore::isDisliked,
                isSkippedAt = { idx -> isMediaItemMarkedAsAi(idx) },
            )
        if (nextIndex != null) {
            Timber.i("QueueLibraryToggles: auto-skipping AI-marked artist=%s targetIndex=%d", cleanName, nextIndex)
            delegate.seekToDefaultPosition(nextIndex)
        } else {
            Timber.i("QueueLibraryToggles: pausing playback, all tracks in queue are disliked or marked AI (artist=%s)", cleanName)
            delegate.setPlayWhenReady(false)
        }
    }

    fun unmarkArtistAsAi(
        artistId: String?,
        artistName: String,
    ) {
        aiMarkedArtistsStore?.unmarkArtistAsync(artistId, artistName)
    }

    private fun isMediaItemMarkedAsAi(index: Int): Boolean {
        val store = aiMarkedArtistsStore ?: return false
        val item = runCatching { delegate.getMediaItemAt(index) }.getOrNull() ?: return false
        val meta = item.metadata
        if (meta != null) {
            return meta.artists.any { artist -> store.isArtistMarked(artist.id, artist.name) }
        }
        val fallbackArtist = item.mediaMetadata.artist?.toString()?.trim().orEmpty()
        return fallbackArtist.isNotEmpty() && store.isArtistMarked(null, fallbackArtist)
    }

    private fun artistMatches(
        candidateId: String?,
        candidateName: String,
        targetId: String?,
        targetName: String,
    ): Boolean {
        val cleanCandidateId = candidateId?.trim()?.takeIf { it.isNotEmpty() }
        if (targetId != null && cleanCandidateId == targetId) return true
        val normCandidate = normalizeChannelKey(candidateName) ?: candidateName.trim().lowercase()
        val normTarget = normalizeChannelKey(targetName) ?: targetName.trim().lowercase()
        return normTarget.isNotEmpty() && normCandidate == normTarget
    }

    fun toggleLike() {
        val mediaMetadata = delegate.getCurrentMediaMetadata() ?: delegate.getCurrentMetadata() ?: return
        Timber.tag("MediaNotification").d("toggleLike() called for mediaId=${mediaMetadata.id}, title=${mediaMetadata.title}")
        val currentSongSong = delegate.getCurrentSong()?.song
        val source = LikeSourceResolver.resolve(
            mediaId = mediaMetadata.id,
            spotifyTrackId = mediaMetadata.spotifyTrackId,
            queue = delegate.getActiveQueue(),
            isLocal = currentSongSong?.isLocal ?: mediaMetadata.id.isLocalMediaId(),
        )
        val cleanSpotifyId = LikeSourceResolver.extractCleanSpotifyId(mediaMetadata.spotifyTrackId ?: mediaMetadata.id)
        ioScope.launch {
            try {
                val syncSpotifyLikes = dataStore.data.first()[SpotifySyncLikesKey] ?: false
                val song =
                    toggleLikeMutex.withLock {
                        database.withTransaction {
                            val currentSongEntity =
                                getSongByMetadata(
                                    songId = mediaMetadata.id,
                                    spotifyId = cleanSpotifyId,
                                    isrc = mediaMetadata.isrc?.takeIf { it.isNotBlank() },
                                )
                                    ?: run {
                                        insert(mediaMetadata) {
                                            it.copy(isLocal = mediaMetadata.id.isLocalMediaId())
                                        }
                                        getSongByMetadata(
                                            songId = mediaMetadata.id,
                                            spotifyId = cleanSpotifyId,
                                            isrc = mediaMetadata.isrc?.takeIf { it.isNotBlank() },
                                        ) ?: getSongById(mediaMetadata.id)
                                    }
                                    ?: return@withTransaction null
                            currentSongEntity.song.localToggleLike(source, syncSpotifyLikes).also(::update)
                        }
                    } ?: return@launch

                Timber.tag("MediaNotification").d("toggleLike() successful: song=${song.id}, liked=${song.liked}")
                val spotifyId = if (!mediaMetadata.spotifyTrackId.isNullOrBlank()) {
                    mediaMetadata.spotifyTrackId
                } else if (cleanSpotifyId != null && LikeSourceResolver.isSpotifyId(mediaMetadata.id, song.isLocal)) {
                    cleanSpotifyId
                } else if (LikeSourceResolver.isSpotifyId(song.id, song.isLocal)) {
                    song.id
                } else {
                    null
                }
                syncUtils.likeSong(song, source, spotifyId)

                if (!song.isLocal && dataStore.get(AutoDownloadOnLikeKey, false) && song.liked) {
                    delegate.downloadSong(song)
                }
            } catch (e: Exception) {
                Timber.tag("MediaNotification").e(e, "toggleLike() failed for mediaId=${mediaMetadata.id}")
                reportException(e)
            }
        }
    }
}
