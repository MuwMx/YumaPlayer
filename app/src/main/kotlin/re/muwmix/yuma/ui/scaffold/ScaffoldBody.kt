/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.navigation.NavHostController
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.UpdateChannel
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.LocalYumaPopupSheetHost
import re.muwmix.yuma.ui.component.sheet.yumaSheetBackdropRecession
import re.muwmix.yuma.ui.navigation.NavigationHost
import re.muwmix.yuma.ui.screens.recap.RecapTransitionState
import re.muwmix.yuma.ui.utils.LocalAppContentObscured
import re.muwmix.yuma.ui.utils.homeBackdropFadeAlpha

@Composable
internal fun ScaffoldBody(
    navController: NavHostController,
    appState: ScaffoldAppState,
    scaffoldGlassState: ScaffoldGlassState,
    updateChannel: UpdateChannel,
    playerExpansionFraction: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    disableAnimations: Boolean = LocalAnimationsDisabled.current,
) {
    val menuState = LocalMenuState.current
    val popupSheetHost = LocalYumaPopupSheetHost.current
    // Discrete derived flag: composition re-runs only when the threshold flips,
    // while the continuous fraction itself stays in the draw phase below.
    val playerExpanded by remember(playerExpansionFraction, disableAnimations) {
        derivedStateOf {
            !disableAnimations && playerExpansionFraction().coerceIn(0f, 1f) > 0.9f
        }
    }

    val isObscured = LocalAppContentObscured.current.value

    NavigationHost(
        navController = navController,
        topAppBarScrollBehavior = appState.scrollController.topAppBarScrollBehavior,
        glassState = scaffoldGlassState.effectiveGlassState,
        isGlassActive = {
            if (disableAnimations) {
                true
            } else {
                val glassState = scaffoldGlassState.effectiveGlassState
                glassState?.hasContent != true || playerExpansionFraction() <= 0.001f
            }
        },
        updateState = appState.updateState,
        modifier = modifier
            .fillMaxSize()
            .then(if (isObscured) Modifier.clearAndSetSemantics {} else Modifier)
            .yumaSheetBackdropRecession(
                progressProvider = {
                    val playerProgress = if (disableAnimations) 0f else playerExpansionFraction().coerceIn(0f, 1f)
                    val menuProgress = if (disableAnimations) 0f else menuState.progressProvider().coerceIn(0f, 1f)
                    val popupProgress =
                        if (disableAnimations) 0f else (popupSheetHost?.progressProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
                    val recapProgress = if (disableAnimations) 0f else RecapTransitionState.backdropProgress.coerceIn(0f, 1f)
                    maxOf(playerProgress, menuProgress, popupProgress, recapProgress)
                },
                alphaProvider = {
                    val playerProgress = if (disableAnimations) 0f else playerExpansionFraction().coerceIn(0f, 1f)
                    homeBackdropFadeAlpha(playerProgress)
                },
                enabled = !disableAnimations,
                disableOffscreen = playerExpanded,
            ),
        homeScrollConnection = appState.scrollController.homeScrollBehavior.nestedScrollConnection,
        searchScrollConnection = appState.scrollController.searchScrollBehavior.nestedScrollConnection,
        onClearUpdateBadge = { appState.updateViewModel.dismissUpdate() },
        disableAnimations = disableAnimations,
        isTvDevice = appState.isTvDevice,
        contentAreaFocusRequester = appState.searchState.contentAreaFocusRequester,
        launchMusicRecognitionFromShortcut = appState.launchMusicRecognitionFromShortcut,
        tabOpenedFromShortcut = appState.tabOpenedFromShortcut,
        defaultOpenTab = appState.defaultOpenTab,
        navigationItems = appState.navigationItems,
        updateChannel = updateChannel,
    )
}
