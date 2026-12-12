/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.rememberGlassState
import re.muwmix.yuma.utils.rememberPreference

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
