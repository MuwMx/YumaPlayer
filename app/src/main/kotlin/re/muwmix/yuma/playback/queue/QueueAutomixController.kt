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
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.aicontentfilter.FilterAiContentUseCase
import re.muwmix.yuma.aicontentfilter.LoadAiContentFilterPolicyUseCase
import re.muwmix.yuma.constants.AutoLoadMoreKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.playback.queues.EmptyQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.playback.queues.filterBlockedArtists
import re.muwmix.yuma.playback.queues.filterDisliked
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.together.TogetherSessionState
import re.muwmix.yuma.utils.DislikeStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.isLocalMediaId
import timber.log.Timber
import java.util.Collections

@OptIn(UnstableApi::class)
internal class QueueAutomixController(
    private val scope: CoroutineScope,
    private val delegate: Delegate,
    private val dataStore: DataStore<Preferences>? = null,
    private val database: MusicDatabase? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase? = null,
    private val filterAiContent: FilterAiContentUseCase? = null,
    private val dislikeStore: DislikeStore? = null,
) {
    constructor(
        scope: CoroutineScope,
        dataStore: DataStore<Preferences>,
        delegate: Delegate,
        database: MusicDatabase? = null,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        loadAiContentFilterPolicy: LoadAiContentFilterPolicyUseCase? = null,
        filterAiContent: FilterAiContentUseCase? = null,
        dislikeStore: DislikeStore? = null,
    ) : this(scope, delegate, dataStore, database, ioDispatcher, loadAiContentFilterPolicy, filterAiContent, dislikeStore)

    interface Delegate : ReadOnlyTimelineDelegate {
        var currentQueue: Queue
        var queueTitle: String?

        fun getActiveQueue(): Queue = currentQueue

        fun getCurrentMetadata(): MediaMetadata?
        fun isCurrentSongLocal(): Boolean
        fun isCurrentPlaybackItemLocal(metadata: MediaMetadata): Boolean

        fun getPlaybackState(): Int
        fun getMediaItemAt(index: Int): MediaItem
        fun addMediaItems(items: List<MediaItem>)
        fun addMediaItems(index: Int, items: List<MediaItem>)
        fun isShuffleModeEnabled(): Boolean
        fun setShuffleOrder(shuffleOrder: ShuffleOrder)
        fun removeMediaItem(index: Int)
        fun removeMediaItems(fromIndex: Int, toIndex: Int)
        fun seekToNext()
        fun play()
        fun setSuppressAutoPlayback(suppress: Boolean)
        fun setInfiniteQueueLoading(isLoading: Boolean)
        fun recordAutoAddedMediaId(mediaId: String)
        fun clearAutoAddedMediaIds()

        fun getTogetherSessionState(): Any?
        fun isTogetherApplyingRemote(): Boolean
        fun showTogetherNotice(message: String, key: String)

        fun getString(resId: Int): String
        fun showToast(resId: Int)

        val dataStore: DataStore<Preferences>? get() = null
    }

    private var infiniteQueueJob: Job? = null
    @Volatile
    private var isInfiniteQueueLoading = false
    private val autoAddedMediaIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val effectiveDataStore: DataStore<Preferences>?
        get() = dataStore ?: delegate.dataStore

    private fun setInfiniteQueueLoading(loading: Boolean) {
        isInfiniteQueueLoading = loading
        delegate.setInfiniteQueueLoading(loading)
    }

    fun startRadioSeamlessly() {
        val joined = delegate.getTogetherSessionState() as? TogetherSessionState.Joined
        when (
            val decision =
                gateStartRadio(
                    role = joined?.role,
                    allowGuestsToControlPlayback = joined?.roomState?.settings?.allowGuestsToControlPlayback ?: false,
                    isApplyingRemote = delegate.isTogetherApplyingRemote(),
                )
        ) {
            is GuestRadioGateDecision.Denied -> {
                delegate.showTogetherNotice(delegate.getString(R.string.not_allowed), key = decision.noticeKey)
                return
            }

            GuestRadioGateDecision.PassThrough -> Unit
        }
        cancelInfiniteQueueBootstrap()
        delegate.setSuppressAutoPlayback(false)
        val currentMediaMetadata = delegate.getCurrentMetadata() ?: return

        val currentMediaId = currentMediaMetadata.id
        if (delegate.isCurrentSongLocal() || currentMediaId.isLocalMediaId()) {
            return
        }

        val targetQueue = delegate.getActiveQueue()
        scope.launch(
            CoroutineExceptionHandler { _, throwable ->
                Timber.e(throwable, "Failed to start radio seamlessly")
            },
        ) {
            val resolvedSeedId = SpotifyPlaceholders.youtubeIdFor(currentMediaId)
            val radioQueue =
                YouTubeQueue(
                    endpoint = WatchEndpoint(videoId = resolvedSeedId),
                    followAutomixPreview = true,
                )
            val ds = effectiveDataStore
            val hideExplicit = ds?.get(HideExplicitKey, false) ?: false
            val hideVideo = ds?.get(HideVideoKey, false) ?: false
            val blockedIds = database?.getBlockedArtistIds()?.toSet().orEmpty()
            val blockedNames = database?.getBlockedArtistNames()?.map { it.trim().lowercase() }?.filter { it.isNotBlank() }?.toSet().orEmpty()
            val aiPolicy =
                if (loadAiContentFilterPolicy != null && filterAiContent != null) {
                    loadAiContentFilterPolicy()
                } else {
                    null
                }
            val initialStatus =
                withContext(ioDispatcher) {
                    val dislikedIds = dislikeStore?.loadExpandedDislikedIds(database).orEmpty()
                    radioQueue
                        .getInitialStatus()
                        .filterExplicit(hideExplicit)
                        .filterVideo(hideVideo)
                        .filterBlockedArtists(blockedIds, blockedNames)
                        .filterDisliked(dislikedIds)
                        .let { status ->
                            if (aiPolicy != null && filterAiContent != null) {
                                status.filterAiContent { metadata -> filterAiContent.matchesMediaMetadata(metadata, aiPolicy) }
                            } else {
                                status
                            }
                        }
                }
            if (!isActive) return@launch
            if (delegate.getActiveQueue() !== targetQueue) return@launch
            val nowMeta = delegate.getCurrentMetadata()
            if (nowMeta?.id != currentMediaId) return@launch

            if (initialStatus.title != null) {
                delegate.queueTitle = initialStatus.title
            }

            val radioItems =
                initialStatus.items.filter { item ->
                    item.mediaId != currentMediaId && item.mediaId != resolvedSeedId
                }

            if (radioItems.isNotEmpty()) {
                val latestIndex = delegate.getCurrentMediaItemIndex()
                val itemCount = delegate.getMediaItemCount()

                if (itemCount > latestIndex + 1) {
                    delegate.removeMediaItems(latestIndex + 1, itemCount)
                }

                delegate.addMediaItems(latestIndex + 1, radioItems)
            } else {
                withContext(Dispatchers.Main) {
                    delegate.showToast(R.string.no_results_found)
                }
            }

            if (!isActive || delegate.getActiveQueue() !== targetQueue) return@launch
            val nowMetaAfterToast = delegate.getCurrentMetadata()
            if (nowMetaAfterToast?.id != currentMediaId) return@launch
            delegate.currentQueue = radioQueue
        }
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    fun clearAutomix() {
        autoAddedMediaIds.clear()
        delegate.clearAutoAddedMediaIds()
    }

    fun onInfiniteQueueDisabled() {
        cancelInfiniteQueueBootstrap()
        val currentIndex = delegate.getCurrentMediaItemIndex()
        val idsToRemove = synchronized(autoAddedMediaIds) { autoAddedMediaIds.toSet() }
        if (idsToRemove.isEmpty()) {
            return
        }
        for (i in delegate.getMediaItemCount() - 1 downTo 0) {
            if (i == currentIndex) continue
            val item = delegate.getMediaItemAt(i)
            if (item.mediaId in idsToRemove) {
                delegate.removeMediaItem(i)
            }
        }
        autoAddedMediaIds.clear()
        delegate.clearAutoAddedMediaIds()
        delegate.currentQueue = EmptyQueue
    }

    fun onInfiniteQueueEnabled() {
        if (infiniteQueueJob?.isActive == true) return
        val activeQueue = delegate.getActiveQueue()
        if (activeQueue.isContextQueue) {
            if (!activeQueue.isFullyLoaded || activeQueue.isLoadFailed || activeQueue.isContextLoading || activeQueue.hasPendingContextItems || activeQueue.hasNextPage()) {
                return
            }
            if (delegate.getPlaybackState() != Player.STATE_ENDED) {
                return
            }
        }
        val currentMeta = delegate.getCurrentMetadata() ?: return
        if (delegate.isCurrentPlaybackItemLocal(currentMeta)) return
        if (isInfiniteQueueLoading) return
        setInfiniteQueueLoading(true)

        val targetQueue = delegate.getActiveQueue()
        val job =
            scope.launch(start = CoroutineStart.LAZY, context = SilentHandler) {
                try {
                    val seedId = SpotifyPlaceholders.youtubeIdFor(currentMeta.id)
                    val radioQueue = YouTubeQueue(WatchEndpoint(videoId = seedId), followAutomixPreview = true)
                    val ds = effectiveDataStore
                    val autoLoadMore = ds?.get(AutoLoadMoreKey, true) ?: true
                    if (!autoLoadMore) return@launch
                    val hideExplicit = ds?.get(HideExplicitKey, false) ?: false
                    val hideVideo = ds?.get(HideVideoKey, false) ?: false
                    val blockedIds = database?.getBlockedArtistIds()?.toSet().orEmpty()
                    val blockedNames = database?.getBlockedArtistNames()?.map { it.trim().lowercase() }?.filter { it.isNotBlank() }?.toSet().orEmpty()
                    val aiPolicy =
                        if (loadAiContentFilterPolicy != null && filterAiContent != null) {
                            loadAiContentFilterPolicy()
                        } else {
                            null
                        }
                    val status =
                        withContext(ioDispatcher) {
                            val dislikedIds = dislikeStore?.loadExpandedDislikedIds(database).orEmpty()
                            radioQueue
                                .getInitialStatus()
                                .filterExplicit(hideExplicit)
                                .filterVideo(hideVideo)
                                .filterBlockedArtists(blockedIds, blockedNames)
                                .filterDisliked(dislikedIds)
                                .let { loadedStatus ->
                                    if (aiPolicy != null && filterAiContent != null) {
                                        loadedStatus.filterAiContent { metadata ->
                                            filterAiContent.matchesMediaMetadata(metadata, aiPolicy)
                                        }
                                    } else {
                                        loadedStatus
                                    }
                                }
                        }
                    if (!isActive) return@launch
                    val currentActive = delegate.getActiveQueue()
                    if (currentActive !== targetQueue) return@launch
                    if (currentActive.isContextQueue) {
                        if (!currentActive.isFullyLoaded || currentActive.isLoadFailed || currentActive.isContextLoading || currentActive.hasPendingContextItems || currentActive.hasNextPage()) {
                            return@launch
                        }
                        if (delegate.getPlaybackState() != Player.STATE_ENDED) {
                            return@launch
                        }
                    }

                    val count = delegate.getMediaItemCount()
                    val existingIds = buildSet {
                        add(seedId)
                        for (i in 0 until count) {
                            val mediaId = delegate.getMediaItemAt(i).mediaId
                            add(mediaId)
                            add(SpotifyPlaceholders.youtubeIdFor(mediaId))
                        }
                    }
                    val newItems = status.items.filter { it.mediaId !in existingIds }

                    val wasEndedBeforeMutation = delegate.getPlaybackState() == Player.STATE_ENDED

                    if (newItems.isNotEmpty()) {
                        val shuffleOrder =
                            if (delegate.isShuffleModeEnabled()) {
                                buildAppendShuffleOrder(
                                    timeline = delegate.getCurrentTimeline(),
                                    addedCount = newItems.size,
                                    currentWindowIndex = delegate.getCurrentMediaItemIndex(),
                                )
                            } else {
                                null
                            }
                        delegate.addMediaItems(newItems)
                        shuffleOrder?.let(delegate::setShuffleOrder)
                        newItems.forEach {
                            autoAddedMediaIds.add(it.mediaId)
                            delegate.recordAutoAddedMediaId(it.mediaId)
                        }
                    }

                    delegate.currentQueue = radioQueue

                    val shouldResume =
                        if (currentActive.isContextQueue) {
                            wasEndedBeforeMutation
                        } else {
                            delegate.getPlaybackState() == Player.STATE_ENDED ||
                                delegate.getMediaItemCount() == delegate.getCurrentMediaItemIndex() + 1
                        }

                    if (shouldResume) {
                        delegate.seekToNext()
                        delegate.play()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Failed to bootstrap auto-queue")
                } finally {
                    val currentJob = coroutineContext[Job]
                    if (infiniteQueueJob === currentJob) {
                        infiniteQueueJob = null
                        setInfiniteQueueLoading(false)
                    }
                }
            }
        infiniteQueueJob = job
        job.start()
    }

    fun cancelInfiniteQueueBootstrap() {
        infiniteQueueJob?.cancel()
        infiniteQueueJob = null
        setInfiniteQueueLoading(false)
    }
}
