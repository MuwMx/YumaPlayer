/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.scaffold

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.utils.rememberPreference

val LocalScaffoldHazeState = staticCompositionLocalOf<HazeState?> { null }

@Immutable
internal data class ScaffoldHazeState(
    val hazeState: HazeState,
    val effectiveHazeState: HazeState?,
    val searchHazeState: HazeState,
    val effectiveSearchHazeState: HazeState?,
)

@Composable
internal fun rememberScaffoldHazeState(blurNavBar: Boolean): ScaffoldHazeState {
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val blurEnabled = blurNavBar && !disableBlur
    val hazeState = remember { HazeState() }
    val searchHazeState = remember { HazeState() }

    return remember(hazeState, searchHazeState, blurEnabled) {
        ScaffoldHazeState(
            hazeState = hazeState,
            effectiveHazeState = if (blurEnabled) hazeState else null,
            searchHazeState = searchHazeState,
            effectiveSearchHazeState = if (blurEnabled) searchHazeState else null,
        )
    }
}
