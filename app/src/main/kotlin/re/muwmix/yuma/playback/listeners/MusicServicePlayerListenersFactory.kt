/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.listeners

import re.muwmix.yuma.playback.crossfade.*
import re.muwmix.yuma.playback.crossmix.CrossmixTransitionAudioProcessor
import re.muwmix.yuma.playback.together.*
import re.muwmix.yuma.playback.engine.*
import re.muwmix.yuma.playback.host.*
import re.muwmix.yuma.playback.discord.*

import re.muwmix.yuma.playback.MusicService
import re.muwmix.yuma.utils.dataStore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import re.muwmix.yuma.aicontentfilter.AiContentFilterPolicy
import re.muwmix.yuma.audiodsp.CrossfadeTarget
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.playback.queues.filterAiContent
import re.muwmix.yuma.playback.crossfade.kickOffTrackAnalysis
import re.muwmix.yuma.playback.crossfade.kickOffUpcomingTrackAnalysis
import re.muwmix.yuma.playback.crossfade.recheckCacheReadinessForCurrentAndNext
import re.muwmix.yuma.playback.crossfade.registerCacheListenersForMediaItem
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.playback.queue.*
import re.muwmix.yuma.playback.audio.*

internal fun MusicService.createMusicServicePlayerListeners(): MusicServicePlayerListeners {
    val service = this
    val playerDelegate =
        object : MusicServicePlayerListeners.PlayerDelegate {
            override val player: Player get() = service.player
            override val localPlayer: ExoPlayer get() = service.localPlayer
        }
    val queueDelegate =
        object : MusicServicePlayerListeners.QueueDelegate {
            override var currentQueue: Queue
                get() = service.currentQueue
                set(value) {
                    service.currentQueue = value
                }
            override val suppressAutoPlayback: Boolean get() = service.suppressAutoPlayback
            override val isInitializingQueue: Boolean get() = service.isInitializingQueue
            override val autoAddedMediaIds: MutableSet<String> get() = service.autoAddedMediaIds
            override val dataStore: DataStore<Preferences> get() = service.dataStore
            override val database: MusicDatabase get() = service.database
            override fun onInfiniteQueueEnabled() = service.onInfiniteQueueEnabled()
            override fun setPreviousQueueLoading(isLoading: Boolean) {
                service.previousQueueLoading.value = isLoading
            }
            override suspend fun saveQueueToDisk() = service.saveQueueToDisk()
            override fun applyCurrentFirstShuffleOrder() = service.applyCurrentFirstShuffleOrder()
            override fun isDisliked(songId: String): Boolean = service.dislikeStore.isDisliked(songId)
            override fun isDisliked(mediaItem: MediaItem?): Boolean =
                mediaItem != null &&
                    service.dislikeStore.isDisliked(
                        mediaId = mediaItem.mediaId,
                        spotifyTrackId = mediaItem.metadata?.spotifyTrackId,
                    )
            override suspend fun loadExpandedDislikedIds(): Set<String> =
                service.dislikeStore.loadExpandedDislikedIds(service.database)
            override fun isArtistMarkedAsAi(mediaItem: MediaItem?): Boolean {
                if (mediaItem == null) return false
                val meta = mediaItem.metadata
                if (meta != null) {
                    return meta.artists.any { artist ->
                        service.aiMarkedArtistsStore.isArtistMarked(artist.id, artist.name)
                    }
                }
                val fallbackArtist = mediaItem.mediaMetadata.artist?.toString()?.trim().orEmpty()
                return fallbackArtist.isNotEmpty() && service.aiMarkedArtistsStore.isArtistMarked(null, fallbackArtist)
            }
            override suspend fun loadAiContentFilterPolicy(): AiContentFilterPolicy =
                service.loadAiContentFilterPolicyUseCase()
            override fun filterAiMediaItems(
                items: List<MediaItem>,
                policy: AiContentFilterPolicy,
            ): List<MediaItem> =
                items.filterAiContent { metadata ->
                    service.filterAiContentUseCase.matchesMediaMetadata(metadata, policy)
                }

            override val togetherSessionState: StateFlow<re.muwmix.yuma.together.TogetherSessionState>
                get() = service.togetherSessionState
            override val togetherSuppressEchoUntilElapsedMs: Long get() = service.configCollector.togetherSuppressEchoUntilElapsedMs
            override val togetherLastRemoteAppliedIndex: Int get() = service.configCollector.togetherLastRemoteAppliedIndex
            override val togetherLastRemoteAppliedPlayWhenReady: Boolean? get() = service.configCollector.togetherLastRemoteAppliedPlayWhenReady
            override fun isTogetherApplyingRemote(): Boolean = service.isTogetherApplyingRemote()
            override suspend fun applyRemoteRoomState(
                roomState: re.muwmix.yuma.together.TogetherRoomState,
                force: Boolean,
            ) {
                service.applyRemoteRoomState(roomState, force)
            }
            override fun requestTogetherControl(action: re.muwmix.yuma.together.ControlAction) {
                service.requestTogetherControl(action)
            }
        }
    val historyDelegate =
        re.muwmix.yuma.playback.history.PlaybackHistoryTracker.createHistoryDelegate(service)
    val widgetDelegate =
        object : MusicServicePlayerListeners.WidgetDelegate {
            override fun update() = service.widgetUpdater.update()
            override fun updateProgressTracking() = service.widgetUpdater.updateProgressTracking()
        }
    val metadataDelegate =
        object : MusicServicePlayerListeners.MetadataDelegate {
            override fun updateCurrentMediaMetadata(metadata: MediaMetadata?) {
                service.currentMediaMetadata.value = metadata
            }
            override fun onLyricsSongChanged(currentIndex: Int, queue: List<MediaMetadata>) {
                service.lyricsPreloadManager?.onSongChanged(currentIndex, queue)
            }
            override fun prefetchAround(index: Int) = service.prefetchAround(index)
            override fun cancelPrefetch() = service.cancelPrefetch()
            override fun kickOffUpcomingTrackAnalysis(index: Int) = service.kickOffUpcomingTrackAnalysis(index)
            override fun kickOffTrackAnalysis(mediaItem: MediaItem?) = service.kickOffTrackAnalysis(mediaItem)
            override fun registerCacheListenersForMediaItem(mediaItem: MediaItem?) =
                service.registerCacheListenersForMediaItem(mediaItem)
            override fun recheckCacheReadinessForCurrentAndNext() =
                service.recheckCacheReadinessForCurrentAndNext()
            override fun isCurrentPlaybackItemLocal(metadata: MediaMetadata): Boolean =
                service.isCurrentPlaybackItemLocal(metadata)
            override fun onScrobbleSongStart(metadata: MediaMetadata?, durationMs: Long) {
                service.scrobbleManager?.onSongStart(metadata, duration = durationMs)
            }
            override fun onScrobbleSongStop() {
                service.scrobbleManager?.onSongStop()
            }
            override fun onScrobblePlayerStateChanged(
                isPlaying: Boolean,
                metadata: MediaMetadata?,
                durationMs: Long,
            ) {
                service.scrobbleManager?.onPlayerStateChanged(isPlaying, metadata, duration = durationMs)
            }
            override fun ensurePresenceManager() = service.ensurePresenceManager()
            override fun requestDiscordSync(reason: String, force: Boolean) = service.requestDiscordSync(reason, force)
            override suspend fun submitPlayingNow(
                mediaId: String?,
                mediaMetadata: MediaMetadata?,
                durationMs: Long,
                positionMs: Long,
                reason: String,
            ) {
                service.handlePresenceAndListenBrainz(mediaId, mediaMetadata, durationMs, positionMs, reason)
            }
        }
    val notificationDelegate =
        object : MusicServicePlayerListeners.NotificationDelegate {
            override fun updateNotification() = service.updateNotification()
            override fun shouldKeepAudioEffectSessionOpen(): Boolean = service.shouldKeepAudioEffectSessionOpen()
            override fun ensureAudioFocusForActivePlayback(): Boolean = service.ensureAudioFocusForActivePlayback()
            override fun updateWakeLock() = service.updateWakeLock()
            override fun hasResumablePlaybackNotification(): Boolean = service.hasResumablePlaybackNotification()
            override fun cancelIdleStop() = service.cancelIdleStop()
            override fun promoteToStartedService() = service.promoteToStartedService()
            override fun ensureStartedAsForeground() = service.ensureStartedAsForeground()
            override fun scheduleStopIfIdle() = service.scheduleStopIfIdle()
            override fun handleDeviceMuteStateChanged(playbackRequestedWhileMuted: Boolean) {
                service.handleDeviceMuteStateChanged(playbackRequestedWhileMuted)
            }
            override fun isDeviceMutedNow(): Boolean = service.isDeviceMutedNow()
            override fun unregisterMuteRecoveryObserver() = service.unregisterMuteRecoveryObserver()
            override var wasAutoPausedByDeviceMute: Boolean
                get() = service.wasAutoPausedByDeviceMute
                set(value) {
                    service.wasAutoPausedByDeviceMute = value
                }
            override fun updateAudiblePlaybackRecovery() = service.updateAudiblePlaybackRecovery()
            override fun ensureAudiblePlaybackVolume(reason: String) = service.ensureAudiblePlaybackVolume(reason)
            override fun onPlaybackStreamMediaItemChanged(mediaId: String?) {
                service.playbackStreamRecoveryTracker.onMediaItemChanged(mediaId)
            }
            override fun onPlaybackStreamRecovered(mediaId: String?) {
                service.playbackStreamRecoveryTracker.onPlaybackRecovered(mediaId)
            }
            override fun reconcileAudioEffectSession() = service.reconcileAudioEffectSession()
            override fun onPlayerError(error: PlaybackException) {
                service.onPlayerError(error)
            }
        }
    val crossfadeHooks =
        object : MusicServicePlayerListeners.CrossfadeHooks {
            override val secondaryCrossfadePlayer: ExoPlayer? get() = service.secondaryCrossfadePlayer
            override var secondaryPreparationFailedMediaId: String?
                get() = service.crossfadeState.secondaryPreparationFailedMediaId
                set(value) {
                    service.crossfadeState.secondaryPreparationFailedMediaId = value
                }
            override var hasPreparedSecondaryPlayer: Boolean
                get() = service.crossfadeState.hasPreparedSecondaryPlayer
                set(value) {
                    service.crossfadeState.hasPreparedSecondaryPlayer = value
                }
            override var isCrossfading: Boolean
                get() = service.crossfadeState.isCrossfading
                set(value) {
                    service.crossfadeState.isCrossfading = value
                }
            override val crossfadeHandoffInProgress: Boolean get() = service.crossfadeState.crossfadeHandoffInProgress
            override val isCrossmixTransitioning: Boolean
                get() = service.isCrossmixDirectorInitialized && service.crossmixDirector.isTransitioning
            override var crossfadePlaybackRequested: Boolean
                get() = service.crossfadeState.crossfadePlaybackRequested
                set(value) {
                    service.crossfadeState.crossfadePlaybackRequested = value
                }
            override var crossfadeTriggerJob: Job?
                get() = service.crossfadeState.crossfadeTriggerJob
                set(value) {
                    service.crossfadeState.crossfadeTriggerJob = value
                }
            override var activeCrossfadeScheduledKey: Pair<String, CrossfadeTarget>?
                get() = service.crossfadeState.activeCrossfadeScheduledKey
                set(value) {
                    service.crossfadeState.activeCrossfadeScheduledKey = value
                }
            override fun currentEffectivePlayerVolume(): Float = service.currentEffectivePlayerVolume()
            override fun audioFocusVolumeFactor(): Float = service.audioFocusVolumeFactor.value
            override fun playerVolumeSetting(): Float = service.playerVolume.value
            override fun applyEffectiveVolumeImmediately() = service.applyEffectiveVolumeImmediately()
            override fun crossmixProcessorFor(player: Player?): CrossmixTransitionAudioProcessor? =
                service.crossmixProcessorFor(player)
            override fun scheduleCrossfade() = service.scheduleCrossfade()
            override fun cancelCrossfade(resetVolume: Boolean, resetPauseAtEnd: Boolean) {
                service.cancelCrossfade(resetVolume, resetPauseAtEnd)
            }
            override fun cancelSecondaryCrossfadePreparation() = service.cancelSecondaryCrossfadePreparation()
            override fun releaseSecondaryCrossfadePlayer() = service.releaseSecondaryCrossfadePlayer()
        }
    return MusicServicePlayerListeners(
        scope = service.scope,
        playerDelegate = playerDelegate,
        queueDelegate = queueDelegate,
        historyDelegate = historyDelegate,
        widgetDelegate = widgetDelegate,
        metadataDelegate = metadataDelegate,
        notificationDelegate = notificationDelegate,
        crossfadeHooks = crossfadeHooks,
    )
}
