/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.together

import re.muwmix.yuma.playback.MusicService

import androidx.annotation.OptIn
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.playback.queue.GuestAddTracksGateDecision
import re.muwmix.yuma.playback.queue.GuestPlayQueuePlan
import re.muwmix.yuma.playback.queue.PlayQueueGateDecision
import re.muwmix.yuma.playback.queue.gateAddTracks
import re.muwmix.yuma.playback.queue.gatePlayQueue
import re.muwmix.yuma.playback.queue.planGuestPlayQueue
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.together.AddTrackMode
import re.muwmix.yuma.together.ControlAction
import re.muwmix.yuma.together.TogetherGuestOp
import re.muwmix.yuma.together.TogetherSessionState
import re.muwmix.yuma.together.TogetherTrack
import re.muwmix.yuma.utils.get

@OptIn(UnstableApi::class)
internal class TogetherGuestCoordinator(
    private val scope: CoroutineScope,
    private val dataStore: DataStore<Preferences>,
    private val delegate: Delegate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    interface Delegate {
        fun getTogetherSessionState(): Any?
        fun isTogetherApplyingRemote(): Boolean
        fun showTogetherNotice(message: String, key: String)
        fun requestTogetherControl(action: ControlAction)
        fun requestTogetherAddTrack(track: TogetherTrack, mode: AddTrackMode)
        fun getString(resId: Int): String
        fun ensureScopesActive()
    }

    fun gatePlayQueue(queue: Queue, playWhenReady: Boolean): Boolean {
        val joined = delegate.getTogetherSessionState() as? TogetherSessionState.Joined
        val decision = gatePlayQueue(
            role = joined?.role,
            allowGuestsToControlPlayback = joined?.roomState?.settings?.allowGuestsToControlPlayback ?: false,
            isApplyingRemote = delegate.isTogetherApplyingRemote(),
        )
        when (decision) {
            is PlayQueueGateDecision.Denied -> {
                delegate.showTogetherNotice(delegate.getString(R.string.not_allowed), key = decision.noticeKey)
                return true
            }
            PlayQueueGateDecision.HandleAsGuest -> {
                if (joined == null) return true
                delegate.ensureScopesActive()
                scope.launch(SilentHandler) {
                    val initialStatus = withContext(ioDispatcher) {
                        queue
                            .getInitialStatus()
                            .filterExplicit(dataStore.get(HideExplicitKey, false))
                            .filterVideo(dataStore.get(HideVideoKey, false))
                    }

                    val targetItem = initialStatus.items.getOrNull(initialStatus.mediaItemIndex)
                        ?: queue.preloadItem?.toMediaItem()

                    val plan = planGuestPlayQueue(
                        roomState = joined.roomState,
                        targetItem = targetItem,
                        positionMs = initialStatus.position,
                        playWhenReady = playWhenReady,
                    )
                    when (plan) {
                        is GuestPlayQueuePlan.Blocked -> {
                            delegate.showTogetherNotice(delegate.getString(R.string.not_allowed), key = plan.noticeKey)
                        }
                        is GuestPlayQueuePlan.Execute -> {
                            delegate.showTogetherNotice(
                                delegate.getString(R.string.together_requesting_song_change),
                                key = plan.noticeKey,
                            )
                            plan.ops.forEach { op ->
                                when (op) {
                                    is TogetherGuestOp.Control -> delegate.requestTogetherControl(op.action)
                                    is TogetherGuestOp.AddTrack -> delegate.requestTogetherAddTrack(op.track, op.mode)
                                }
                            }
                        }
                    }
                }
                return true
            }
            PlayQueueGateDecision.PassThrough -> return false
        }
    }

    fun gatePlayNext(items: List<MediaItem>): Boolean =
        gateAddTracksInternal(items, AddTrackMode.PLAY_NEXT)

    fun gateAddToQueue(items: List<MediaItem>): Boolean =
        gateAddTracksInternal(items, AddTrackMode.ADD_TO_QUEUE)

    private fun gateAddTracksInternal(items: List<MediaItem>, mode: AddTrackMode): Boolean {
        val joined = delegate.getTogetherSessionState() as? TogetherSessionState.Joined
        val decision = gateAddTracks(
            role = joined?.role,
            allowGuestAdd = joined?.roomState?.settings?.allowGuestsToAddTracks ?: false,
            items = items,
        )
        when (decision) {
            is GuestAddTracksGateDecision.Allowed -> {
                val ordered = if (mode == AddTrackMode.PLAY_NEXT) decision.tracks.asReversed() else decision.tracks
                ordered.forEach { track ->
                    delegate.requestTogetherAddTrack(track, mode)
                }
                return true
            }
            GuestAddTracksGateDecision.Denied -> return true
            GuestAddTracksGateDecision.PassThrough -> return false
        }
    }
}
