// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/**
 * Shared transition state for launching and collapsing the Recap story overlay
 * from the HomeScreen entry card while driving the underlying backdrop recession.
 */
@Stable
internal object RecapTransitionState {
    var isOpen by mutableStateOf(false)
        private set

    var targetYear by mutableIntStateOf(0)
        private set

    var originBounds by mutableStateOf(Rect.Zero)
        private set

    var avatarBounds by mutableStateOf(Rect.Zero)
        private set

    var backdropProgress by mutableFloatStateOf(0f)

    fun open(year: Int, bounds: Rect, avatar: Rect = Rect.Zero) {
        targetYear = year
        originBounds = bounds
        avatarBounds = avatar
        isOpen = true
    }

    fun updateBounds(bounds: Rect, avatar: Rect = avatarBounds) {
        if (isOpen) {
            if (bounds != Rect.Zero) originBounds = bounds
            if (avatar != Rect.Zero) avatarBounds = avatar
        }
    }

    fun close() {
        isOpen = false
        backdropProgress = 0f
        originBounds = Rect.Zero
        avatarBounds = Rect.Zero
    }
}
