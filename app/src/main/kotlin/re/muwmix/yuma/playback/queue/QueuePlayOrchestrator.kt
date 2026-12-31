/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.queue

import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.playback.PlaybackTiming

import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.aicontentfilter.AiContentFilterPolicy
import re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase
import re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase
import re.muwmix.yuma.constants.AutoLoadMoreKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.constants.PermanentShuffleKey
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.playback.queues.SpotifyQueue
import re.muwmix.yuma.playback.queues.filterBlockedArtists
import re.muwmix.yuma.playback.queues.filterDisliked
import re.muwmix.yuma.playback.queues.filterExplicit
import re.muwmix.yuma.playback.queues.filterVideo
import re.muwmix.yuma.playback.queues.hasBlockedArtist
import re.muwmix.yuma.playback.queue.ReadOnlyTimelineDelegate
import re.muwmix.yuma.playback.queue.applyCurrentFirstShuffleOrder
import re.muwmix.yuma.playback.queues.EmptyQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.utils.DislikeStore
import re.muwmix.yuma.utils.get
import timber.log.Timber
import kotlin.coroutines.coroutineContext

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
    private val dislikeStore: DislikeStore? = null,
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
    private var shuffleExpansionJob: Job? = null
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
        shuffleExpansionJob?.cancel()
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
        expandQueueForShuffle()
    }

    /**
     * Shuffle must cover the whole playlist, not only the initially loaded window.
     * Paged queues load the rest lazily, so shuffle alone leaves playback inside the
     * first window. When playback starts near the end of a Spotify playlist, the pool
     * stays at the last songs because backward pages never load.
     *
     * This drives every remaining page into the timeline in the background and merges
     * each batch into the unplayed part of the shuffle order. Stream resolution stays
     * per-item at playback time, so this loads metadata batches only.
     */
    private fun expandQueueForShuffle() {
        val queue = getActiveQueue()
        // Radio and automix streams generate pages endlessly. Expanding them
        // would never terminate, and they already grow the queue on their own.
        // isNextPageAutomatic also covers the album radio queues, which keep
        // isAutomaticStream false but paginate a radio continuation forever.
        if (queue.isAutomaticStream || queue.isNextPageAutomatic) return
        val spotifyQueue = queue as? SpotifyQueue
        val hasForwardWork = queue.hasNextPage() || queue.hasPendingContextItems
        val hasBackwardWork = spotifyQueue?.hasPreviousPage() == true
        if (!hasForwardWork && !hasBackwardWork) return
        if (shuffleExpansionJob?.isActive == true) return

        val generation = playGeneration
        val job =
            scope.launch(SilentHandler) {
                try {
                    val blockedIds = database?.getBlockedArtistIds()?.toSet().orEmpty()
                    val blockedNames =
                        database
                            ?.getBlockedArtistNames()
                            ?.map { it.trim().lowercase() }
                            ?.filter { it.isNotBlank() }
                            ?.toSet()
                            .orEmpty()
                    val dislikedIds = dislikeStore?.loadExpandedDislikedIds(database).orEmpty()
                    expandForwardForShuffle(queue, generation, blockedIds, blockedNames, dislikedIds)
                    expandBackwardForShuffle(queue, generation, blockedIds, blockedNames, dislikedIds)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("ShuffleExpansion").w(e, "Shuffle expansion failed")
                } finally {
                    if (shuffleExpansionJob === coroutineContext[Job]) {
                        shuffleExpansionJob = null
                    }
                }
            }
        shuffleExpansionJob = job
    }

    private suspend fun expandForwardForShuffle(
        queue: Queue,
        generation: Long,
        blockedIds: Set<String>,
        blockedNames: Set<String>,
        dislikedIds: Set<String>,
    ) {
        var emptyBatches = 0
        while (coroutineContext.isActive && isShuffleExpansionAlive(queue, generation)) {
            if (isInitializingQueue) {
                delay(SHUFFLE_EXPANSION_POLL_MS)
                continue
            }
            if (!queue.hasNextPage() && !queue.hasPendingContextItems) return
            val rawBatch =
                try {
                    withContext(ioDispatcher) {
                        queue.nextPage()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("ShuffleExpansion").w(e, "nextPage failed during shuffle expansion")
                    return
                }
            // The fetch already advanced the queue cursor. Drop the batch only
            // when the queue itself changed. Otherwise keep it in normal order,
            // even when shuffle was turned off during the fetch.
            if (!isSameQueueForExpansion(queue, generation)) return
            if (rawBatch.isEmpty()) {
                emptyBatches++
                if (emptyBatches >= MAX_EMPTY_SHUFFLE_EXPANSION_BATCHES) return
                continue
            }
            emptyBatches = 0
            val batch = rawBatch.filterForShuffleExpansion(blockedIds, blockedNames, dislikedIds)
            if (!isSameQueueForExpansion(queue, generation)) return
            if (batch.isEmpty()) continue
            appendBatchForShuffleExpansion(batch)
        }
    }

    private suspend fun expandBackwardForShuffle(
        queue: Queue,
        generation: Long,
        blockedIds: Set<String>,
        blockedNames: Set<String>,
        dislikedIds: Set<String>,
    ) {
        val spotifyQueue = queue as? SpotifyQueue ?: return
        var emptyBatches = 0
        while (coroutineContext.isActive && isShuffleExpansionAlive(queue, generation)) {
            if (isInitializingQueue) {
                delay(SHUFFLE_EXPANSION_POLL_MS)
                continue
            }
            if (!spotifyQueue.hasPreviousPage()) return
            val page =
                try {
                    withContext(ioDispatcher) {
                        spotifyQueue.previousPage()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("ShuffleExpansion").w(e, "previousPage failed during shuffle expansion")
                    return
                }
            if (page.generation != spotifyQueue.contextGeneration) return
            // Same rule as forward expansion: the fetch already advanced the
            // matcher cursor, so keep the batch unless the queue changed.
            if (!isSameQueueForExpansion(queue, generation)) return
            if (page.items.isEmpty()) {
                emptyBatches++
                if (emptyBatches >= MAX_EMPTY_SHUFFLE_EXPANSION_BATCHES) return
                continue
            }
            emptyBatches = 0
            val items = page.items.filterForShuffleExpansion(blockedIds, blockedNames, dislikedIds)
            if (!isSameQueueForExpansion(queue, generation)) return
            if (items.isEmpty()) continue
            val wasEndedBeforeAdd =
                delegate.getPlaybackState() == Player.STATE_ENDED && delegate.isPlayWhenReady()
            val shuffleOrder =
                if (delegate.isShuffleModeEnabled()) {
                    buildPrependShuffleOrder(
                        timeline = delegate.getCurrentTimeline(),
                        prependedCount = items.size,
                        currentWindowIndex = delegate.getCurrentMediaItemIndex(),
                    )
                } else {
                    null
                }
            delegate.addMediaItems(0, items)
            shuffleOrder?.let(delegate::setShuffleOrder)
            // With shuffle off, seekToNext() moves forward in timeline order and
            // cannot select the prepended items before the current one.
            if (wasEndedBeforeAdd && delegate.isShuffleModeEnabled()) {
                delegate.seekToNext()
                delegate.prepare()
                delegate.setPlayWhenReady(true)
            }
        }
    }

    private fun isSameQueueForExpansion(queue: Queue, generation: Long): Boolean =
        generation == playGeneration && getActiveQueue() === queue

    private fun isShuffleExpansionAlive(queue: Queue, generation: Long): Boolean =
        isSameQueueForExpansion(queue, generation) &&
            delegate.isShuffleModeEnabled() &&
            delegate.getPlaybackState() != Player.STATE_IDLE

    private fun appendBatchForShuffleExpansion(items: List<MediaItem>) {
        val wasEndedBeforeAdd =
            delegate.getPlaybackState() == Player.STATE_ENDED && delegate.isPlayWhenReady()
        val shuffleOrder =
            if (delegate.isShuffleModeEnabled()) {
                buildAppendShuffleOrder(
                    timeline = delegate.getCurrentTimeline(),
                    addedCount = items.size,
                    currentWindowIndex = delegate.getCurrentMediaItemIndex(),
                )
            } else {
                null
            }
        delegate.addMediaItems(items)
        shuffleOrder?.let(delegate::setShuffleOrder)
        if (wasEndedBeforeAdd) {
            delegate.seekToNext()
            delegate.prepare()
            delegate.setPlayWhenReady(true)
        }
    }

    private suspend fun List<MediaItem>.filterForShuffleExpansion(
        blockedIds: Set<String>,
        blockedNames: Set<String>,
        dislikedIds: Set<String>,
    ): List<MediaItem> =
        filterExplicit(dataStore.get(HideExplicitKey, false))
            .filterVideo(dataStore.get(HideVideoKey, false))
            .filterBlockedArtists(blockedIds, blockedNames)
            .filterDisliked(dislikedIds)

    fun playQueue(queue: Queue, playWhenReady: Boolean = true) {
        if (delegate.gatePlayQueue(queue, playWhenReady)) return
        val orchestratorStartNanos = if (re.muwmix.yuma.BuildConfig.DEBUG) PlaybackTiming.nowNanos() else 0L
        val targetMediaId = queue.preloadItem?.id
            ?: (queue as? re.muwmix.yuma.playback.queues.LocalAlbumRadio)?.let { it.albumWithSongs.songs.getOrNull(it.startIndex)?.id }
            ?: (queue as? re.muwmix.yuma.playback.queues.YouTubeQueue)?.endpoint?.videoId
            ?: PlaybackTiming.lastClickMediaId
        val attemptId = if (re.muwmix.yuma.BuildConfig.DEBUG) PlaybackTiming.getAttemptId(targetMediaId) else 0L
        val clickTimestamp = if (re.muwmix.yuma.BuildConfig.DEBUG) PlaybackTiming.lastClickNanos else 0L
        if (re.muwmix.yuma.BuildConfig.DEBUG) {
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
        shuffleExpansionJob?.cancel()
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
            if (re.muwmix.yuma.BuildConfig.DEBUG) {
                PlaybackTiming.log(
                    "MEDIA_ITEMS_SET", attemptId = attemptId,
                    mediaId = runCatching { queue.preloadItem!!.toMediaItem().mediaId }.getOrNull(),
                    extra = "preload fast-path",
                )
                PlaybackTiming.log("PREPARE_CALLED", attemptId = attemptId, extra = "preload")
            }
            delegate.setMediaItem(queue.preloadItem!!.toMediaItem())
            delegate.prepare()
            if (re.muwmix.yuma.BuildConfig.DEBUG) {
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
                val ioStartNanos = if (re.muwmix.yuma.BuildConfig.DEBUG) PlaybackTiming.nowNanos() else 0L
                if (re.muwmix.yuma.BuildConfig.DEBUG) {
                    PlaybackTiming.log("QUEUE_IO_START", attemptId = attemptId)
                }
                val aiPolicy =
                    if (queue.isAutomaticStream && loadAiContentFilterPolicy != null && filterAiContent != null) {
                        loadAiContentFilterPolicy()
                    } else {
                        null
                    }
                val preloadMediaId =
                    if (queue.preloadItem != null && !isPreloadBlocked) {
                        queue.preloadItem!!.toMediaItem().mediaId
                    } else {
                        null
                    }
                val filteredInitialStatus = withContext(ioDispatcher) {
                    val dislikedIds = dislikeStore?.loadExpandedDislikedIds(database).orEmpty()
                    filterInitialStatusWithPreloadReason(
                        rawStatus = queue.getInitialStatus(),
                        preloadMediaId = preloadMediaId,
                        hideExplicit = hideExplicit,
                        hideVideo = hideVideo,
                        blockedIds = blockedIds,
                        blockedNames = blockedNames,
                        dislikedIds = dislikedIds,
                        aiPolicy = aiPolicy,
                        filterAiContent = filterAiContent,
                    )
                }
                val initialStatus = filteredInitialStatus.status
                val preloadDropReason = filteredInitialStatus.preloadDropReason
                if (re.muwmix.yuma.BuildConfig.DEBUG) {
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
                    if (preloadMediaId != null) {
                        Timber.tag("Queue").d(
                            "preloadItem preserved alone: mediaId=%s reason=%s",
                            preloadMediaId,
                            preloadDropReason ?: "empty_filtered_status",
                        )
                    } else {
                        return@launch
                    }
                }
                if (preloadMediaId != null) {
                    val candidateIndex = initialStatus.mediaItemIndex
                    val preloadIndexInItems =
                        if (candidateIndex in initialStatus.items.indices && initialStatus.items[candidateIndex].mediaId == preloadMediaId) {
                            candidateIndex
                        } else {
                            val indices = initialStatus.items.indices.filter { initialStatus.items[it].mediaId == preloadMediaId }
                            indices.minByOrNull { kotlin.math.abs(it - candidateIndex) } ?: -1
                        }

                    val wasEndedBeforeAdd = delegate.getPlaybackState() == androidx.media3.common.Player.STATE_ENDED && delegate.isPlayWhenReady()

                    val before: List<MediaItem>
                    val after: List<MediaItem>
                    if (preloadIndexInItems >= 0) {
                        before = initialStatus.items.subList(0, preloadIndexInItems)
                        after = initialStatus.items.subList(preloadIndexInItems + 1, initialStatus.items.size)
                    } else {
                        Timber.tag("Queue").d(
                            "preloadItem preserved at index 0: mediaId=%s reason=%s remainingItems=%d",
                            preloadMediaId,
                            preloadDropReason ?: "unknown",
                            initialStatus.items.size,
                        )
                        before = emptyList()
                        after = initialStatus.items
                    }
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

                    if (re.muwmix.yuma.BuildConfig.DEBUG) {
                        PlaybackTiming.log(
                            "MEDIA_ITEMS_SET", attemptId = attemptId,
                            mediaId = items.getOrNull(index)?.mediaId,
                            extra = "count=${items.size} index=$index",
                        )
                        PlaybackTiming.log("PREPARE_CALLED", attemptId = attemptId)
                    }
                    delegate.setMediaItems(items, index, initialStatus.position)
                    delegate.prepare()
                    if (re.muwmix.yuma.BuildConfig.DEBUG) {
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "playQueue failed for %s", queue.javaClass.simpleName)
                return@launch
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

            if (queue.isContextQueue && (queue.hasNextPage() || queue.hasPendingContextItems)) {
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

    private companion object {
        const val SHUFFLE_EXPANSION_POLL_MS = 200L
        const val MAX_EMPTY_SHUFFLE_EXPANSION_BATCHES = 3
    }
}

internal data class FilteredInitialStatus(
    val status: Queue.Status,
    val preloadDropReason: String?,
)

internal fun filterInitialStatusWithPreloadReason(
    rawStatus: Queue.Status,
    preloadMediaId: String?,
    hideExplicit: Boolean,
    hideVideo: Boolean,
    blockedIds: Set<String>,
    blockedNames: Set<String>,
    dislikedIds: Set<String>,
    aiPolicy: AiContentFilterPolicy?,
    filterAiContent: FilterAiContentUseCase?,
): FilteredInitialStatus {
    var preloadDropReason: String? = null
    if (preloadMediaId != null && rawStatus.items.none { it.mediaId == preloadMediaId }) {
        preloadDropReason = "missing_from_initial_status"
    }
    val afterExplicit = rawStatus.filterExplicit(hideExplicit)
    if (preloadDropReason == null && preloadMediaId != null && afterExplicit.items.none { it.mediaId == preloadMediaId }) {
        preloadDropReason = "explicit"
    }
    val afterVideo = afterExplicit.filterVideo(hideVideo)
    if (preloadDropReason == null && preloadMediaId != null && afterVideo.items.none { it.mediaId == preloadMediaId }) {
        preloadDropReason = "video"
    }
    val afterBlocked = afterVideo.filterBlockedArtists(blockedIds, blockedNames)
    if (preloadDropReason == null && preloadMediaId != null && afterBlocked.items.none { it.mediaId == preloadMediaId }) {
        preloadDropReason = "blocked_artist"
    }
    val afterDisliked = afterBlocked.filterDisliked(dislikedIds)
    if (preloadDropReason == null && preloadMediaId != null && afterDisliked.items.none { it.mediaId == preloadMediaId }) {
        preloadDropReason = "disliked"
    }
    val afterAi =
        if (aiPolicy != null && filterAiContent != null) {
            afterDisliked.filterAiContent { metadata -> filterAiContent.matchesMediaMetadata(metadata, aiPolicy) }
        } else {
            afterDisliked
        }
    if (preloadDropReason == null && preloadMediaId != null && afterAi.items.none { it.mediaId == preloadMediaId }) {
        preloadDropReason = "ai_content"
    }
    return FilteredInitialStatus(afterAi, preloadDropReason)
}
