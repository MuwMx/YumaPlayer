/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.scaffold

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.rememberGlassState
import moe.rukamori.archivetune.utils.rememberPreference

@Immutable
internal data class ScaffoldGlassState(
    val glassState: GlassState,
    val effectiveGlassState: GlassState?,
)

@Composable
internal fun rememberScaffoldGlassState(blurNavBar: Boolean): ScaffoldGlassState {
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val blurEnabled = blurNavBar && !disableBlur
    val glassState = rememberGlassState()

    return remember(glassState, blurEnabled) {
        ScaffoldGlassState(
            glassState = glassState,
            effectiveGlassState = if (blurEnabled) glassState else null,
        )
    }
}
