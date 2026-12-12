/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.system

import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import re.muwmix.yuma.constants.PlayerBackgroundStyle
import re.muwmix.yuma.constants.PlayerBackgroundStyleKey
import re.muwmix.yuma.constants.PlayerDesignStyle
import re.muwmix.yuma.constants.PlayerDesignStyleKey
import re.muwmix.yuma.ui.component.BottomSheetState
import re.muwmix.yuma.utils.rememberEnumPreference

@Composable
internal fun PlayerSystemBars(
    targetWindow: Window?,
    aodModeEnabled: Boolean,
    systemBarController: SystemBarController?,
    useDarkTheme: Boolean,
    sheetState: BottomSheetState,
    isYearInMusic: Boolean,
) {
    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.DEFAULT,
    )
    val playerDesignStyle by rememberEnumPreference(
        key = PlayerDesignStyleKey,
        defaultValue = PlayerDesignStyle.V4,
    )

    LaunchedEffect(useDarkTheme, sheetState.isExpanded, playerBackground, aodModeEnabled) {
        if (aodModeEnabled) return@LaunchedEffect
        val isDarkStatusBar =
            if (sheetState.isExpanded &&
                playerBackground != PlayerBackgroundStyle.DEFAULT
            ) {
                true
            } else {
                useDarkTheme
            }
        if (systemBarController != null) {
            systemBarController.setSystemBarAppearance(isDarkStatusBar)
        } else if (targetWindow != null) {
            setSystemBarAppearance(targetWindow, isDarkStatusBar)
        }
    }

    val shouldHideStatusBars =
        isYearInMusic ||
            (sheetState.isExpanded && playerDesignStyle == PlayerDesignStyle.V7)

    LaunchedEffect(shouldHideStatusBars, aodModeEnabled) {
        if (aodModeEnabled) return@LaunchedEffect
        if (systemBarController != null) {
            systemBarController.setStatusBarsHidden(shouldHideStatusBars)
        } else if (targetWindow != null) {
            setStatusBarsHidden(targetWindow, shouldHideStatusBars)
        }
    }
}
