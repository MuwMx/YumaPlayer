/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.host

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import re.muwmix.yuma.R
import re.muwmix.yuma.musicrecognition.MusicRecognitionRoute
import re.muwmix.yuma.ui.component.FloatingNavigationToolbar
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.screens.Screens
import re.muwmix.yuma.ui.navigation.findTabForRoute
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.utils.LocalAppContentObscured

@Composable
internal fun BoxScope.NavigationToolbarBridge(
    barShape: Shape,
    navigationItems: List<Screens>,
    pureBlack: Boolean,
    glassState: GlassState?,
    blurNavBar: Boolean,
    blurRadius: Float,
    isMiniPlayerActive: Boolean,
    playerExpansionAnimatable: Animatable<Float, AnimationVector1D>,
    bottomNavigationBarHeight: Dp,
    navVisibleHeight: Dp,
    scrollVisibilityFactor: Float,
    floatingToolbarBottomPadding: Dp,
    shouldShowHomeShuffleButton: Boolean,
    onShuffleClick: (() -> Unit)?,
    navController: NavHostController,
    navBackStackEntry: NavBackStackEntry?,
    handlePrimaryNavigationClick: (Screens, Boolean) -> Unit,
    onSearchItemDoubleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isObscured = LocalAppContentObscured.current.value
    FloatingNavigationToolbar(
        items = navigationItems,
        pureBlack = pureBlack,
        capsuleShape = barShape,
        glassState = glassState,
        blurNavBar = blurNavBar,
        blurRadius = blurRadius,
        showBorder = !isMiniPlayerActive,
        blurEnabled = bottomNavigationBarHeight != 0.dp &&
            playerExpansionAnimatable.value < bottomNavigationBarHeight.coerceAtMost(navVisibleHeight) / navVisibleHeight,
        visibilityFactor = scrollVisibilityFactor * (1f - playerExpansionAnimatable.value.coerceIn(0f, 1f)),
        isObscured = isObscured,
        modifier =
            modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = floatingToolbarBottomPadding,
                ).height(navVisibleHeight),
        onShuffleClick = onShuffleClick,
        shuffleIconRes = if (onShuffleClick != null) R.drawable.shuffle else null,
        shuffleContentDescription =
            if (onShuffleClick != null) {
                stringResource(
                    R.string.shuffle,
                )
            } else {
                ""
            },
        onMusicRecognitionClick =
            if (shouldShowHomeShuffleButton) {
                { navController.navigate(MusicRecognitionRoute) }
            } else {
                null
            },
        musicRecognitionContentDescription =
            if (shouldShowHomeShuffleButton) {
                stringResource(
                    R.string.music_recognition,
                )
            } else {
                ""
            },
        onMusicTogetherClick =
            if (shouldShowHomeShuffleButton) {
                { navController.navigate("settings/music_together") }
            } else {
                null
            },
        isSelected = { screen ->
            val destinationRoute = navBackStackEntry?.destination?.route
            if (destinationRoute == screen.route) {
                true
            } else {
                val owningTab = findTabForRoute(destinationRoute)
                if (owningTab != null) {
                    owningTab == screen
                } else {
                    navBackStackEntry?.destination?.hierarchy?.any { it.route == screen.route } == true
                }
            }
        },
        onItemClick = { screen, isSelected ->
            handlePrimaryNavigationClick(screen, isSelected)
        },
        onSearchItemDoubleClick = onSearchItemDoubleClick,
    )
}
