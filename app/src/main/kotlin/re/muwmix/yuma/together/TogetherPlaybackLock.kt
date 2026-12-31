/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.together

import androidx.compose.runtime.Immutable

@Immutable
enum class TogetherPlaybackSpeedLockState {
    Unlocked,
    LockedAsHost,
    LockedAsGuest,
    ;

    val isLocked: Boolean
        get() = this != Unlocked
}

fun resolveTogetherPlaybackSpeedLock(state: TogetherSessionState): TogetherPlaybackSpeedLockState {
    if (state is TogetherSessionState.Joined && state.roomState.settings.lockPlaybackSpeed) {
        return when (state.role) {
            TogetherRole.Host -> TogetherPlaybackSpeedLockState.LockedAsHost
            TogetherRole.Guest -> TogetherPlaybackSpeedLockState.LockedAsGuest
        }
    }
    return TogetherPlaybackSpeedLockState.Unlocked
}
