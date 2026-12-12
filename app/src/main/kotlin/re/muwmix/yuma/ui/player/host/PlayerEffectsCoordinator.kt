/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.host

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.flow.MutableStateFlow
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.ui.PlayerViewModel
import re.muwmix.yuma.ui.component.BottomSheetState
import re.muwmix.yuma.ui.system.PlayerSystemBars
import re.muwmix.yuma.ui.system.SystemBarController

@Composable
internal fun PlayerEffectsCoordinator(
    playerViewModel: PlayerViewModel,
    playerConnection: PlayerConnection?,
    navController: NavController,
    sheetState: BottomSheetState,
    playerExpansionAnimatable: Animatable<Float, AnimationVector1D>,
    window: Window? = null,
    systemBarController: SystemBarController? = null,
    useDarkTheme: Boolean = false,
    aodModeLaunchRequestCount: Int = 0,
    onResetAodLaunchRequestCount: () -> Unit = {},
    isYearInMusic: Boolean = false,
) {
    val context = LocalContext.current
    val targetWindow = window ?: remember(context) {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return@remember ctx.window
            ctx = ctx.baseContext
        }
        null
    }

    PlayerBackHandler(
        playerViewModel = playerViewModel,
        playerExpansionAnimatable = playerExpansionAnimatable,
    )

    val aodModeEnabled by remember(playerConnection) {
        playerConnection?.aodModeEnabled ?: MutableStateFlow(false)
    }.collectAsStateWithLifecycle()

    PlayerOverlayEffects(
        playerViewModel = playerViewModel,
        playerConnection = playerConnection,
        navController = navController,
        sheetState = sheetState,
        targetWindow = targetWindow,
        aodModeEnabled = aodModeEnabled,
        aodModeLaunchRequestCount = aodModeLaunchRequestCount,
        onResetAodLaunchRequestCount = onResetAodLaunchRequestCount,
        isYearInMusic = isYearInMusic,
    )

    PlayerSystemBars(
        targetWindow = targetWindow,
        aodModeEnabled = aodModeEnabled,
        systemBarController = systemBarController,
        useDarkTheme = useDarkTheme,
        sheetState = sheetState,
        isYearInMusic = isYearInMusic,
    )
}
