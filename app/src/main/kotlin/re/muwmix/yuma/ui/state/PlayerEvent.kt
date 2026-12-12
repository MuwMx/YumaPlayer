/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.state

import androidx.annotation.StringRes

sealed interface PlayerEvent {
    data class ShareTrack(val url: String) : PlayerEvent
    data class Navigate(val route: String) : PlayerEvent
    data class ShowToast(@StringRes val messageRes: Int) : PlayerEvent
}
