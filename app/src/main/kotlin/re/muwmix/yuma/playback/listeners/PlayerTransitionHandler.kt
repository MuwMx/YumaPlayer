/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.listeners

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Player.STATE_READY
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.audiodsp.VarispeedEffectsState
import re.muwmix.yuma.constants.AutoLoadMoreKey
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.constants.PersistentQueueKey
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.extensions.currentMetadata
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.listeners.MusicServicePlayerListeners
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.playback.queues.filterBlockedArtists
import re.muwmix.yuma.playback.queues.filterDisliked
import re.muwmix.yuma.playback.queues.filterExplicit
import re.muwmix.yuma.playback.queues.filterVideo
import re.muwmix.yuma.together.TogetherRole
import re.muwmix.yuma.together.TogetherSessionState
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.playback.queue.buildAppendShuffleOrder
import re.muwmix.yuma.playback.queue.findNextNonDislikedIndex
import re.muwmix.yuma.playback.queue.findPreviousNonDislikedIndex
import re.muwmix.yuma.playback.queue.songsLeftInPlayOrder
import timber.log.Timber

@OptIn(UnstableApi::class)
internal class PlayerTransitionHandler(
    private val scope: CoroutineScope,
    private val playerDelegate: MusicServicePlayerListeners.PlayerDelegate,
    private val queueDelegate: MusicServicePlayerListeners.QueueDelegate,
    private val historyDelegate: MusicServicePlayerListeners.HistoryDelegate,
    private val widgetDelegate: MusicServicePlayerListeners.WidgetDelegate,
    private val metadataDelegate: MusicServicePlayerListeners.MetadataDelegate,
    private val notificationDelegate: MusicServicePlayerListeners.NotificationDelegate,
    private val togetherPlaybackEchoPolicy: TogetherPlaybackEchoPolicy = TogetherPlaybackEchoPolicy,
    private val crossfadeHooks: MusicServicePlayerListeners.CrossfadeHooks,
) {
    constructor(
        scope: CoroutineScope,
        playerDelegate: MusicServicePlayerListeners.PlayerDelegate,
        queueDelegate: MusicServicePlayerListeners.QueueDelegate,
        historyDelegate: MusicServicePlayerListeners.HistoryDelegate,
        widgetDelegate: MusicServicePlayerListeners.WidgetDelegate,
        metadataDelegate: MusicServicePlayerListeners.MetadataDelegate,
        notificationDelegate: MusicServicePlayerListeners.NotificationDelegate,
        crossfadeHooks: MusicServicePlayerListeners.CrossfadeHooks,
    ) : this(
        scope = scope,
        playerDelegate = playerDelegate,
        queueDelegate = queueDelegate,
        historyDelegate = historyDelegate,
        widgetDelegate = widgetDelegate,
        metadataDelegate = metadataDelegate,
        notificationDelegate = notificationDelegate,
        togetherPlaybackEchoPolicy = TogetherPlaybackEchoPolicy,
        crossfadeHooks = crossfadeHooks,
    )

    private val player: Player get() = playerDelegate.player
    private val dataStore: DataStore<Preferences> get() = queueDelegate.dataStore

    private val togetherEchoSnapshot: TogetherEchoSnapshot
        get() =
            TogetherEchoSnapshot(
                isApplyingRemote = queueDelegate.isTogetherApplyingRemote(),
                suppressEchoUntilElapsedMs = queueDelegate.togetherSuppressEchoUntilElapsedMs,
                lastRemoteAppliedIndex = queueDelegate.togetherLastRemoteAppliedIndex,
                lastRemoteAppliedPlayWhenReady = queueDelegate.togetherLastRemoteAppliedPlayWhenReady,
            )

    private var pagingJob: Job? = null
    private var pagingQueue: Queue? = null
    private var previousTransitionIndex: Int = C.INDEX_UNSET

    private val transitionSideEffects =
        MutableSharedFlow<TransitionSideEffect>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    private val internalSyncEffects =
        MutableSharedFlow<TransitionInternalSyncEffect>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    init {
        launchDebouncedCollectors()
    }

    @kotlin.OptIn(FlowPreview::class)
    private fun launchDebouncedCollectors() {
        scope.launch {
            transitionSideEffects
                .debounce(DEBOUNCE_MS)
                .collectLatest { effect ->
                    try {
                        handleDebouncedTransitionSideEffect(effect)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to process debounced transition side effect")
                    }
                }
        }
        scope.launch {
            internalSyncEffects
                .debounce(DEBOUNCE_MS)
                .collectLatest { effect ->
                    try {
                        handleDebouncedInternalSyncEffect(effect)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Failed to process debounced internal sync effect")
                    }
                }
        }
    }

    fun triggerPagination(isPlaybackEnded: Boolean = false) {
        val targetQueue = queueDelegate.currentQueue
        if (!targetQueue.hasNextPage() && !targetQueue.hasPendingContextItems) return
        if (queueDelegate.isInitializingQueue) return
        if (!targetQueue.isContextQueue && !dataStore.get(AutoLoadMoreKey, true)) return

        if (pagingJob?.isActive == true) {
            if (pagingQueue === targetQueue) {
                return
            } else {
                pagingJob?.cancel()
            }
        }

        val job =
            scope.launch(start = CoroutineStart.LAZY, context = SilentHandler) {
                try {
                    var loadedItems = emptyList<MediaItem>()
                    while (targetQueue.hasNextPage() && loadedItems.isEmpty()) {
                        val blockedIds = queueDelegate.database.getBlockedArtistIds().toSet()
                        val blockedNames = queueDelegate.database.getBlockedArtistNames().map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                        val aiPolicy =
                            if (targetQueue.isNextPageAutomatic) {
                                queueDelegate.loadAiContentFilterPolicy()
                            } else {
                                null
                            }
                        val batch =
                            withContext(Dispatchers.IO) {
                                val dislikedIds = queueDelegate.loadExpandedDislikedIds()
                                targetQueue
                                    .nextPage()
                                    .filterExplicit(dataStore.get(HideExplicitKey, false))
                                    .filterVideo(dataStore.get(HideVideoKey, false))
                                    .filterBlockedArtists(blockedIds, blockedNames)
                                    .filterDisliked(dislikedIds)
                                    .let { items ->
                                        if (aiPolicy != null) {
                                            queueDelegate.filterAiMediaItems(items, aiPolicy)
                                        } else {
                                            items
                                        }
                                    }
                            }
                        if (!isActive || queueDelegate.currentQueue !== targetQueue) return@launch
                        loadedItems = batch
                    }

                    if (!isActive || queueDelegate.currentQueue !== targetQueue) return@launch

                    if (loadedItems.isNotEmpty()) {
                        if (player.playbackState != STATE_IDLE) {
                            val wasEndedImmediatelyBeforeMutation = player.playbackState == STATE_ENDED && player.playWhenReady
                            val shuffleOrder =
                                if (player.shuffleModeEnabled) {
                                    buildAppendShuffleOrder(
                                        timeline = player.currentTimeline,
                                        addedCount = loadedItems.size,
                                        currentWindowIndex = player.currentMediaItemIndex,
                                    )
                                } else {
                                    null
                                }
                            player.addMediaItems(loadedItems)
                            shuffleOrder?.let(playerDelegate.localPlayer::setShuffleOrder)
                            if (wasEndedImmediatelyBeforeMutation) {
                                player.seekToNext()
                                player.prepare()
                                player.play()
                            }
                        } else {
                            metadataDelegate.requestDiscordSync(
                                reason = "player_idle_after_queue_extension",
                                force = true,
                            )
                        }
                    } else if (isPlaybackEnded || player.playbackState == STATE_ENDED) {
                        if (dataStore.get(AutoLoadMoreKey, true) &&
                            !queueDelegate.suppressAutoPlayback &&
                            player.repeatMode == REPEAT_MODE_OFF
                        ) {
                            queueDelegate.onInfiniteQueueEnabled()
                        }
                    }
                } finally {
                    if (pagingJob === coroutineContext[Job]) {
                        pagingJob = null
                        pagingQueue = null
                    }
                }
            }
        pagingJob = job
        pagingQueue = targetQueue
        job.start()
    }

    fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        val prevIndex = previousTransitionIndex
        previousTransitionIndex = player.currentMediaItemIndex

        val transitionedMediaId = mediaItem?.mediaId
        VarispeedEffectsState.onTrackChanged(transitionedMediaId)
        val isDisliked = queueDelegate.isDisliked(mediaItem)
        val isMarkedAi = queueDelegate.isArtistMarkedAsAi(mediaItem)
        if (isDisliked || isMarkedAi) {
            val timeline = player.currentTimeline
            val effectiveRepeatMode =
                if (player.repeatMode == Player.REPEAT_MODE_ONE) REPEAT_MODE_OFF else player.repeatMode
            val isBackwardSeek =
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK &&
                    prevIndex != C.INDEX_UNSET &&
                    !timeline.isEmpty &&
                    prevIndex in 0 until timeline.windowCount &&
                    timeline.getPreviousWindowIndex(
                        prevIndex,
                        effectiveRepeatMode,
                        player.shuffleModeEnabled,
                    ) == player.currentMediaItemIndex
            val findTargetIndex =
                if (isBackwardSeek) ::findPreviousNonDislikedIndex else ::findNextNonDislikedIndex
            val targetIndex =
                findTargetIndex(
                    timeline,
                    player.currentMediaItemIndex,
                    player.mediaItemCount,
                    player.repeatMode,
                    player.shuffleModeEnabled,
                    { idx -> runCatching { player.getMediaItemAt(idx).mediaId }.getOrNull() },
                    { id -> queueDelegate.isDisliked(id) },
                    { idx ->
                        val candidate = runCatching { player.getMediaItemAt(idx) }.getOrNull()
                        queueDelegate.isDisliked(candidate) || queueDelegate.isArtistMarkedAsAi(candidate)
                    },
                )
            if (targetIndex != null) {
                Timber.i(
                    "PlayerTransitionHandler: auto-skipping track songId=%s disliked=%s markedAi=%s backward=%s targetIndex=%d",
                    transitionedMediaId,
                    isDisliked,
                    isMarkedAi,
                    isBackwardSeek,
                    targetIndex,
                )
                player.seekToDefaultPosition(targetIndex)
            } else {
                Timber.i(
                    "PlayerTransitionHandler: pausing playback, no valid track found (songId=%s backward=%s)",
                    transitionedMediaId,
                    isBackwardSeek,
                )
                player.playWhenReady = false
            }
            return
        }

        crossfadeHooks.secondaryPreparationFailedMediaId = null
        crossfadeHooks.hasPreparedSecondaryPlayer = false

        if (!crossfadeHooks.isCrossfading &&
            !crossfadeHooks.crossfadeHandoffInProgress &&
            !crossfadeHooks.isCrossmixTransitioning
        ) {
            val localPlayer = playerDelegate.localPlayer
            if (crossfadeHooks.currentEffectivePlayerVolume() > 0f && localPlayer.volume <= 0f) {
                Timber.tag(TAG).w(
                    "Silent deck on transition: player.volume=%.3f localPlayer.volume=%.3f focus=%.3f playerVolume=%.3f handoff=%s",
                    player.volume,
                    localPlayer.volume,
                    crossfadeHooks.audioFocusVolumeFactor(),
                    crossfadeHooks.playerVolumeSetting(),
                    crossfadeHooks.crossfadeHandoffInProgress,
                )
            }
            crossfadeHooks.applyEffectiveVolumeImmediately()
            crossfadeHooks.crossmixProcessorFor(localPlayer)?.let { processor ->
                if (!processor.idle || processor.silenced) {
                    processor.clear()
                }
            }
        }

        val currentIndex = player.currentMediaItemIndex
        val (lyricsWindowIndex, lyricsWindow) = snapshotLyricsWindow(currentIndex)
        metadataDelegate.registerCacheListenersForMediaItem(mediaItem)
        val nextIdx = player.nextMediaItemIndex
        if (nextIdx != C.INDEX_UNSET && nextIdx in 0 until player.mediaItemCount) {
            metadataDelegate.registerCacheListenersForMediaItem(runCatching { player.getMediaItemAt(nextIdx) }.getOrNull())
        }

        val joined = queueDelegate.togetherSessionState.value as? TogetherSessionState.Joined
        if (joined?.role is TogetherRole.Guest &&
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
        ) {
            if (!joined.roomState.settings.allowGuestsToControlPlayback) {
                scope.launch(SilentHandler) { queueDelegate.applyRemoteRoomState(joined.roomState, force = true) }
                return
            }
            val now = SystemClock.elapsedRealtime()
            val index = player.currentMediaItemIndex.coerceAtLeast(0)
            val isEcho =
                togetherPlaybackEchoPolicy.isTransitionEcho(
                    snapshot = togetherEchoSnapshot,
                    currentIndex = index,
                    nowElapsedMs = now,
                )
            if (!isEcho) {
                val trackId = (mediaItem?.metadata ?: player.currentMetadata)?.id
                queueDelegate.requestTogetherControl(
                    togetherPlaybackEchoPolicy.buildSeekAction(
                        trackId = trackId,
                        index = index,
                        positionMs = player.currentPosition,
                    ),
                )
            }
        }

        val timelineEmpty = player.currentTimeline.isEmpty || player.mediaItemCount == 0 || player.currentMediaItem == null
        val currentMeta = if (timelineEmpty) null else (mediaItem?.metadata ?: player.currentMetadata)
        metadataDelegate.updateCurrentMediaMetadata(currentMeta)
        notificationDelegate.updateNotification()

        metadataDelegate.onScrobbleSongStop()

        if (!timelineEmpty &&
            dataStore.get(AutoLoadMoreKey, true) &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.repeatMode == REPEAT_MODE_OFF
        ) {
            // No redundant seeding update check.
        }

        val remainingTracks =
            songsLeftInPlayOrder(player.currentTimeline, player.currentMediaItemIndex, player.shuffleModeEnabled, limit = 6)
        val currentQ = queueDelegate.currentQueue

        val shouldPage = if (currentQ.isContextQueue) true else dataStore.get(AutoLoadMoreKey, true)

        if (!queueDelegate.suppressAutoPlayback &&
            !queueDelegate.isInitializingQueue &&
            !timelineEmpty &&
            shouldPage &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.repeatMode == REPEAT_MODE_OFF
        ) {
            if (remainingTracks in 1..5 && (currentQ.hasNextPage() || currentQ.hasPendingContextItems)) {
                triggerPagination(isPlaybackEnded = false)
            }
        }

        if (!queueDelegate.suppressAutoPlayback &&
            !queueDelegate.isInitializingQueue &&
            !timelineEmpty &&
            dataStore.get(AutoLoadMoreKey, true) &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.repeatMode == REPEAT_MODE_OFF &&
            remainingTracks in 1..3 &&
            !currentQ.hasNextPage() &&
            (!currentQ.isContextQueue || (!currentQ.hasNextPage() && !currentQ.hasPendingContextItems))
        ) {
            queueDelegate.onInfiniteQueueEnabled()
        }

        val shouldScrobbleStart = player.playWhenReady && player.playbackState == STATE_READY
        val scrobbleMetadata = if (shouldScrobbleStart) player.currentMetadata else null
        val scrobbleDurationMs = if (shouldScrobbleStart) player.duration else 0L

        transitionSideEffects.tryEmit(
            TransitionSideEffect(
                mediaItem = mediaItem,
                mediaId = mediaItem?.mediaId,
                currentIndex = currentIndex,
                lyricsWindowIndex = lyricsWindowIndex,
                lyricsWindow = lyricsWindow,
                shouldScrobbleStart = shouldScrobbleStart,
                scrobbleMetadata = scrobbleMetadata,
                scrobbleDurationMs = scrobbleDurationMs,
            ),
        )
        scope.launch(Dispatchers.IO) {
            if (dataStore.get(PersistentQueueKey, true)) {
                withContext(Dispatchers.Main.immediate) {
                    queueDelegate.saveQueueToDisk()
                }
            }
        }
        metadataDelegate.ensurePresenceManager()
        if (!crossfadeHooks.isCrossfading) {
            crossfadeHooks.scheduleCrossfade()
        }
    }

    private fun snapshotLyricsWindow(currentIndex: Int): Pair<Int, List<MediaMetadata>> {
        val count = player.mediaItemCount
        if (count <= 0 || currentIndex !in 0 until count) return -1 to emptyList()
        val windowStart = maxOf(0, currentIndex - LYRICS_WINDOW_BEFORE)
        val windowEnd = minOf(count - 1, currentIndex + LYRICS_WINDOW_AFTER)
        val window = ArrayList<MediaMetadata>(windowEnd - windowStart + 1)
        var mappedCurrentIndex = -1
        for (i in windowStart..windowEnd) {
            val meta = runCatching { player.getMediaItemAt(i).metadata }.getOrNull()
            if (meta != null) {
                if (i == currentIndex) {
                    mappedCurrentIndex = window.size
                }
                window.add(meta)
            }
        }
        return mappedCurrentIndex to window
    }

    private suspend fun handleDebouncedTransitionSideEffect(effect: TransitionSideEffect) {
        withContext(Dispatchers.Main.immediate) {
            historyDelegate.beginHistorySession(effect.mediaId, forceNew = true)
            if (effect.lyricsWindowIndex >= 0 && effect.lyricsWindow.isNotEmpty()) {
                metadataDelegate.onLyricsSongChanged(effect.lyricsWindowIndex, effect.lyricsWindow)
            }
            metadataDelegate.prefetchAround(effect.currentIndex)
            metadataDelegate.kickOffUpcomingTrackAnalysis(effect.currentIndex)
            metadataDelegate.kickOffTrackAnalysis(effect.mediaItem)
            widgetDelegate.update()
            if (effect.shouldScrobbleStart) {
                metadataDelegate.onScrobbleSongStart(effect.scrobbleMetadata, durationMs = effect.scrobbleDurationMs)
            }
        }
    }

    private suspend fun handleDebouncedInternalSyncEffect(effect: TransitionInternalSyncEffect) {
        metadataDelegate.requestDiscordSync(
            reason = "media_item_transition",
            force = false,
        )
        metadataDelegate.submitPlayingNow(
            mediaId = effect.mediaId,
            mediaMetadata = effect.mediaMetadata,
            durationMs = effect.durationMs,
            positionMs = effect.positionMs,
            reason = "media_item_transition",
        )
    }

    private data class TransitionSideEffect(
        val mediaItem: MediaItem?,
        val mediaId: String?,
        val currentIndex: Int,
        val lyricsWindowIndex: Int,
        val lyricsWindow: List<MediaMetadata>,
        val shouldScrobbleStart: Boolean,
        val scrobbleMetadata: MediaMetadata?,
        val scrobbleDurationMs: Long,
    )

    private data class TransitionInternalSyncEffect(
        val mediaId: String?,
        val mediaMetadata: MediaMetadata?,
        val durationMs: Long,
        val positionMs: Long,
    )

    private companion object {
        private const val TAG = "PlayerTransitionHandler"
        private const val DEBOUNCE_MS = 250L
        private const val LYRICS_WINDOW_BEFORE = 3
        // Matches UI QueueLyricsPreloadCountKey maxValue = 10 in LyricsSections.kt.
        private const val LYRICS_WINDOW_AFTER = 10
    }

    fun onMediaItemTransitionInternal() {
        if (player.playbackState == STATE_IDLE || player.playbackState == STATE_ENDED) {
            metadataDelegate.onScrobbleSongStop()
        }

        if (!queueDelegate.suppressAutoPlayback &&
            !(queueDelegate.isInitializingQueue && queueDelegate.currentQueue.isContextQueue) &&
            player.playbackState == STATE_ENDED &&
            player.repeatMode == REPEAT_MODE_OFF &&
            player.currentMediaItem != null
        ) {
            if (queueDelegate.currentQueue.hasNextPage() || queueDelegate.currentQueue.hasPendingContextItems) {
                triggerPagination(isPlaybackEnded = true)
            } else if (dataStore.get(AutoLoadMoreKey, true)) {
                queueDelegate.onInfiniteQueueEnabled()
            }
        }

        internalSyncEffects.tryEmit(
            TransitionInternalSyncEffect(
                mediaId = player.currentMediaItem?.mediaId,
                mediaMetadata = player.currentMetadata,
                durationMs = player.duration,
                positionMs = player.currentPosition,
            ),
        )
    }
}
