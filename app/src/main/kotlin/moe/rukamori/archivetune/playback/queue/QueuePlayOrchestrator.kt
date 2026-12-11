/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.queue

import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.PlaybackTiming

import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.aicontentfilter.FilterAiContentUseCase
import moe.rukamori.archivetune.aicontentfilter.LoadAiContentFilterPolicyUseCase
import moe.rukamori.archivetune.constants.AutoLoadMoreKey
import moe.rukamori.archivetune.constants.HideExplicitKey
import moe.rukamori.archivetune.constants.HideVideoKey
import moe.rukamori.archivetune.constants.PermanentShuffleKey
import moe.rukamori.archivetune.extensions.SilentHandler
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.playback.queues.filterBlockedArtists
import moe.rukamori.archivetune.playback.queues.hasBlockedArtist
import moe.rukamori.archivetune.playback.queue.ReadOnlyTimelineDelegate
import moe.rukamori.archivetune.playback.queue.applyCurrentFirstShuffleOrder
import moe.rukamori.archivetune.playback.queues.EmptyQueue
import moe.rukamori.archivetune.playback.queues.Queue
import moe.rukamori.archivetune.utils.get

@OptIn(UnstableApi::class)
internal class QueuePlayOrchestrator(
    private val queueHolder: PlaybackQueueManager.QueueHolder,
    private val scope: CoroutineScope,
    private val dataStore: DataStore<Preferences>,
    private val delegate: Delegate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: MusicDatabase? = null,
    private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase? = null,
    private val filterAiContent: FilterAiContentUseCase? = null,
) {
    interface Delegate : ReadOnlyTimelineDelegate {
        fun gatePlayQueue(queue: Queue, playWhenReady: Boolean): Boolean
        fun cancelIdleStop()
        fun promoteToStartedService()
        fun ensureStartedAsForeground()
        fun cancelRestoredQueueHydration()
        fun ensureScopesActive()
        fun cancelCrossfade(resetVolume: Boolean, resetPauseAtEnd: Boolean)
        fun cancelInfiniteQueueBootstrap()
        fun setSuppressAutoPlayback(suppress: Boolean)
        fun setInitializingQueue(isInitializing: Boolean)
        fun isShuffleModeEnabled(): Boolean
        fun setShuffleModeEnabled(enabled: Boolean)
        fun setShuffleOrder(shuffleOrder: ShuffleOrder)
        fun clearAutomix()
        fun setMediaItem(item: MediaItem)
        fun setMediaItems(items: List<MediaItem>, index: Int, positionMs: Long)
        fun addMediaItems(items: List<MediaItem>)
        fun addMediaItems(index: Int, items: List<MediaItem>)
        fun prepare()
        fun stop()
        fun clearMediaItems()
        fun setPlayWhenReady(playWhenReady: Boolean)
        fun onInfiniteQueueEnabled()
        fun getPlaybackState(): Int
        fun seekToNext()
        fun isPlayWhenReady(): Boolean
        fun isSuppressAutoPlayback(): Boolean
        fun getRepeatMode(): Int
        fun triggerPagination(isPlaybackEnded: Boolean)
    }

    private sealed interface FollowUpAction {
        data object TriggerPaginationEnded : FollowUpAction
        data object TriggerPaginationNearEnd : FollowUpAction
        data object InfiniteQueue : FollowUpAction
    }

    internal var currentQueue: Queue = queueHolder.currentQueue
    internal var queueTitle: String? = queueHolder.queueTitle
    internal var queueOriginRoute: String? = queueHolder.queueOriginRoute
    private var playQueueJob: Job? = null
    @Volatile
    private var playGeneration = 0L
    @Volatile
    internal var isInitializingQueue = false
        private set

    fun getCurrentQueue(): Queue = getActiveQueue()
    fun getQueueTitle(): String? = queueTitle

    fun getActiveQueue(): Queue {
        if (queueHolder.currentQueue !== currentQueue && queueHolder.currentQueue != EmptyQueue) {
            currentQueue = queueHolder.currentQueue
            queueTitle = queueHolder.queueTitle
            queueOriginRoute = queueHolder.queueOriginRoute
        }
        return currentQueue
    }

    fun resetQueueHolders() {
        currentQueue = EmptyQueue
        queueTitle = null
        queueOriginRoute = null
        queueHolder.currentQueue = EmptyQueue
        queueHolder.queueTitle = null
        queueHolder.queueOriginRoute = null
    }

    private fun setInitializingQueue(initializing: Boolean) {
        isInitializingQueue = initializing
        delegate.setInitializingQueue(initializing)
    }

    fun applyCurrentFirstShuffleOrder() {
        applyCurrentFirstShuffleOrder(delegate.getMediaItemCount(), delegate.getCurrentMediaItemIndex())
            ?.let(delegate::setShuffleOrder)
    }

    fun playQueue(queue: Queue, playWhenReady: Boolean = true) {
        if (delegate.gatePlayQueue(queue, playWhenReady)) return
        val orchestratorStartNanos = if (moe.rukamori.archivetune.BuildConfig.DEBUG) PlaybackTiming.nowNanos() else 0L
        val targetMediaId = queue.preloadItem?.id
            ?: (queue as? moe.rukamori.archivetune.playback.queues.LocalAlbumRadio)?.let { it.albumWithSongs.songs.getOrNull(it.startIndex)?.id }
            ?: (queue as? moe.rukamori.archivetune.playback.queues.YouTubeQueue)?.endpoint?.videoId
            ?: PlaybackTiming.lastClickMediaId
        val attemptId = if (moe.rukamori.archivetune.BuildConfig.DEBUG) PlaybackTiming.getAttemptId(targetMediaId) else 0L
        val clickTimestamp = if (moe.rukamori.archivetune.BuildConfig.DEBUG) PlaybackTiming.lastClickNanos else 0L
        if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
            PlaybackTiming.log(
                "ORCHESTRATOR_STARTED", attemptId = attemptId,
                mediaId = targetMediaId,
                startNanos = clickTimestamp.takeIf { it > 0L } ?: orchestratorStartNanos,
                extra = "queue=${queue.javaClass.simpleName}",
            )
        }
        val generation = ++playGeneration
        if (playWhenReady) {
            delegate.cancelIdleStop()
            delegate.promoteToStartedService()
            delegate.ensureStartedAsForeground()
        }
        delegate.cancelRestoredQueueHydration()
        delegate.ensureScopesActive()
        delegate.cancelCrossfade(resetVolume = true, resetPauseAtEnd = true)
        delegate.cancelInfiniteQueueBootstrap()
        delegate.setSuppressAutoPlayback(false)
        playQueueJob?.cancel()
        setInitializingQueue(true)
        currentQueue = queue
        queueHolder.currentQueue = queue
        queueTitle = null
        queueOriginRoute = null
        queueHolder.queueTitle = null
        queueHolder.queueOriginRoute = null
        val permanentShuffle = dataStore.get(PermanentShuffleKey, false)
        if (!permanentShuffle) {
            delegate.setShuffleModeEnabled(false)
        }

        delegate.clearAutomix()
        val cachedBlockedIds = database?.getBlockedArtistIdsCached().orEmpty()
        val cachedBlockedNames = database?.getBlockedArtistNamesCached().orEmpty()
        val isPreloadBlocked = queue.preloadItem?.toMediaItem()?.hasBlockedArtist(cachedBlockedIds, cachedBlockedNames) == true
        if (queue.preloadItem != null && !isPreloadBlocked) {
            if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                PlaybackTiming.log(
                    "MEDIA_ITEMS_SET", attemptId = attemptId,
                    mediaId = runCatching { queue.preloadItem!!.toMediaItem().mediaId }.getOrNull(),
                    extra = "preload fast-path",
                )
                PlaybackTiming.log("PREPARE_CALLED", attemptId = attemptId, extra = "preload")
            }
            delegate.setMediaItem(queue.preloadItem!!.toMediaItem())
            delegate.prepare()
            if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                PlaybackTiming.log("PLAY_REQUESTED", attemptId = attemptId, extra = "playWhenReady=$playWhenReady preload")
            }
            delegate.setPlayWhenReady(playWhenReady)
        }
        playQueueJob = scope.launch(SilentHandler) {
            var followUpAction: FollowUpAction? = null
            try {
                val hideExplicit = dataStore.get(HideExplicitKey, false)
                val hideVideo = dataStore.get(HideVideoKey, false)
                val blockedIds = database?.getBlockedArtistIds()?.toSet().orEmpty()
                val blockedNames = database?.getBlockedArtistNames()?.map { it.trim().lowercase() }?.filter { it.isNotBlank() }?.toSet().orEmpty()
                val ioStartNanos = if (moe.rukamori.archivetune.BuildConfig.DEBUG) PlaybackTiming.nowNanos() else 0L
                if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                    PlaybackTiming.log("QUEUE_IO_START", attemptId = attemptId)
                }
                val aiPolicy =
                    if (queue.isAutomaticStream && loadAiContentFilterPolicy != null && filterAiContent != null) {
                        loadAiContentFilterPolicy()
                    } else {
                        null
                    }
                val initialStatus = withContext(ioDispatcher) {
                    queue
                        .getInitialStatus()
                        .filterExplicit(hideExplicit)
                        .filterVideo(hideVideo)
                        .filterBlockedArtists(blockedIds, blockedNames)
                        .let { status ->
                            if (aiPolicy != null && filterAiContent != null) {
                                status.filterAiContent { metadata -> filterAiContent.matchesMediaMetadata(metadata, aiPolicy) }
                            } else {
                                status
                            }
                        }
                }
                if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                    PlaybackTiming.log(
                        "QUEUE_IO_END", attemptId = attemptId,
                        startNanos = ioStartNanos, extra = "items=${initialStatus.items.size} index=${initialStatus.mediaItemIndex}",
                    )
                }
                if (!isActive || generation != playGeneration || getActiveQueue() !== queue) return@launch
                if (initialStatus.title != null) {
                    queueTitle = initialStatus.title
                    queueHolder.queueTitle = initialStatus.title
                }
                queueOriginRoute = initialStatus.originRoute
                queueHolder.queueOriginRoute = initialStatus.originRoute
                if (initialStatus.items.isEmpty()) {
                    if (queue.preloadItem != null && !isPreloadBlocked) {
                        delegate.clearMediaItems()
                        delegate.stop()
                    }
                    return@launch
                }
                if (queue.preloadItem != null && !isPreloadBlocked) {
                    val preloadMediaId = queue.preloadItem!!.toMediaItem().mediaId
                    val candidateIndex = initialStatus.mediaItemIndex
                    val preloadIndexInItems =
                        if (candidateIndex in initialStatus.items.indices && initialStatus.items[candidateIndex].mediaId == preloadMediaId) {
                            candidateIndex
                        } else {
                            val indices = initialStatus.items.indices.filter { initialStatus.items[it].mediaId == preloadMediaId }
                            indices.minByOrNull { kotlin.math.abs(it - candidateIndex) } ?: -1
                        }

                    val wasEndedBeforeAdd = delegate.getPlaybackState() == androidx.media3.common.Player.STATE_ENDED && delegate.isPlayWhenReady()

                    if (preloadIndexInItems >= 0) {
                        val before = initialStatus.items.subList(0, preloadIndexInItems)
                        val after = initialStatus.items.subList(preloadIndexInItems + 1, initialStatus.items.size)
                        if (before.isNotEmpty()) {
                            delegate.addMediaItems(0, before)
                        }
                        if (after.isNotEmpty()) {
                            delegate.addMediaItems(after)
                        }
                        if (delegate.isShuffleModeEnabled()) {
                            applyCurrentFirstShuffleOrder()
                        }
                        if (wasEndedBeforeAdd) {
                            if (after.isNotEmpty()) {
                                delegate.seekToNext()
                                delegate.prepare()
                                delegate.setPlayWhenReady(playWhenReady)
                            } else if (queue.hasNextPage() || queue.hasPendingContextItems) {
                                followUpAction = FollowUpAction.TriggerPaginationEnded
                            } else if (dataStore.get(AutoLoadMoreKey, true) &&
                                !delegate.isSuppressAutoPlayback() &&
                                delegate.getRepeatMode() == androidx.media3.common.Player.REPEAT_MODE_OFF
                            ) {
                                followUpAction = FollowUpAction.InfiniteQueue
                            }
                        } else {
                            val remaining = delegate.getMediaItemCount() - delegate.getCurrentMediaItemIndex()
                            if (queue.isContextQueue && remaining <= 5 && (queue.hasNextPage() || queue.hasPendingContextItems)) {
                                followUpAction = FollowUpAction.TriggerPaginationNearEnd
                            }
                        }
                    } else {
                        val items = initialStatus.items
                        val index = initialStatus.mediaItemIndex

                        if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                            PlaybackTiming.log(
                                "MEDIA_ITEMS_SET", attemptId = attemptId,
                                mediaId = items.getOrNull(index)?.mediaId,
                                extra = "count=${items.size} index=$index",
                            )
                            PlaybackTiming.log("PREPARE_CALLED", attemptId = attemptId)
                        }
                        delegate.setMediaItems(items, index, initialStatus.position)
                        delegate.prepare()
                        if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                            PlaybackTiming.log("PLAY_REQUESTED", attemptId = attemptId, extra = "playWhenReady=$playWhenReady")
                        }
                        delegate.setPlayWhenReady(playWhenReady)
                        if (delegate.isShuffleModeEnabled()) {
                            applyCurrentFirstShuffleOrder()
                        }
                    }
                } else {
                    val items = initialStatus.items
                    val index = initialStatus.mediaItemIndex

                    if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                        PlaybackTiming.log(
                            "MEDIA_ITEMS_SET", attemptId = attemptId,
                            mediaId = items.getOrNull(index)?.mediaId,
                            extra = "count=${items.size} index=$index",
                        )
                        PlaybackTiming.log("PREPARE_CALLED", attemptId = attemptId)
                    }
                    delegate.setMediaItems(items, index, initialStatus.position)
                    delegate.prepare()
                    if (moe.rukamori.archivetune.BuildConfig.DEBUG) {
                        PlaybackTiming.log("PLAY_REQUESTED", attemptId = attemptId, extra = "playWhenReady=$playWhenReady")
                    }
                    delegate.setPlayWhenReady(playWhenReady)
                    if (delegate.isShuffleModeEnabled()) {
                        applyCurrentFirstShuffleOrder()
                    }
                    val remaining = delegate.getMediaItemCount() - delegate.getCurrentMediaItemIndex()
                    if (queue.isContextQueue && remaining <= 5 && (queue.hasNextPage() || queue.hasPendingContextItems)) {
                        followUpAction = FollowUpAction.TriggerPaginationNearEnd
                    }
                }
            } finally {
                if (generation == playGeneration) {
                    setInitializingQueue(false)
                }
            }

            if (!isActive || generation != playGeneration || getActiveQueue() !== queue) return@launch
            when (followUpAction) {
                FollowUpAction.TriggerPaginationEnded -> {
                    delegate.triggerPagination(isPlaybackEnded = true)
                }
                FollowUpAction.TriggerPaginationNearEnd -> {
                    delegate.triggerPagination(isPlaybackEnded = false)
                }
                FollowUpAction.InfiniteQueue -> {
                    delegate.onInfiniteQueueEnabled()
                }
                null -> Unit
            }

            if (queue.isContextQueue) {
                return@launch
            }
            scope.launch(SilentHandler) {
                if (generation != playGeneration || getActiveQueue() !== queue) return@launch
                if (delegate.getMediaItemCount() - delegate.getCurrentMediaItemIndex() <= 3 &&
                    !getActiveQueue().hasNextPage() &&
                    dataStore.get(AutoLoadMoreKey, true)
                ) {
                    delegate.onInfiniteQueueEnabled()
                }
            }
        }
    }
}
