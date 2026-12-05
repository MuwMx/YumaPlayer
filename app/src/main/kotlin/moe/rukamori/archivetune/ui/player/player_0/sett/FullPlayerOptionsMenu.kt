/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.player.player_0.sett

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.player.player_0.buttons.PlayerAction
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.state.PlayerUiState
import moe.rukamori.archivetune.ui.state.UpdateState
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.darkYumaColorScheme
import moe.rukamori.archivetune.ui.utils.ShowMediaInfoContent

enum class PlayerMenuScreen { SETTINGS, CUSTOMIZATION, SLEEP_TIMER, ABOUT, DETAILS, DOWNLOAD }

@Composable
fun FullPlayerOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    state: PlayerUiState,
    updateState: UpdateState,
    onAction: (PlayerAction) -> Unit,
    onBackgroundStyleChanged: (Boolean) -> Unit,
    onImmersiveChanged: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onOpenPlaybackSpeed: () -> Unit = {},
    onOpenAddToPlaylist: () -> Unit = {},
    hasArtistId: Boolean = false,
    hasAlbumId: Boolean = false,
    modifier: Modifier = Modifier,
    initialScreen: PlayerMenuScreen = PlayerMenuScreen.SETTINGS
) {
    var currentScreen by remember { mutableStateOf(initialScreen) }

    LaunchedEffect(expanded, initialScreen) {
        if (expanded) {
            currentScreen = initialScreen
        }
    }

    YumaPopupSheet(
        visible = expanded,
        onDismiss = onDismissRequest,
        modifier = modifier,
        containerColor = Color(state.darkMutedColor).copy(alpha = 1f),
        contentColor = Color.White,
        onDismissFinished = {
            currentScreen = initialScreen
        },
    ) {
        BackHandler(enabled = expanded && currentScreen != PlayerMenuScreen.SETTINGS) {
            currentScreen = PlayerMenuScreen.SETTINGS
        }

        val darkScheme = darkColorScheme()
        MaterialTheme(colorScheme = darkScheme) {
            CompositionLocalProvider(
                LocalContentColor provides Color.White,
                LocalYumaColors provides darkYumaColorScheme(darkScheme),
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    transitionSpec = {
                        if (targetState != PlayerMenuScreen.SETTINGS) {
                            (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it } + fadeOut())
                        } else {
                            (slideInHorizontally { -it } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
                        }.using(SizeTransform(clip = true))
                    },
                    label = "MenuScreenTransition"
                ) { screen ->
                    when (screen) {
                        PlayerMenuScreen.SETTINGS -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SettingsMenuContent(
                                    state = state,
                                    updateState = updateState,
                                    onNavigateToAbout = { currentScreen = PlayerMenuScreen.ABOUT },
                                    onNavigateToCustomization = { currentScreen = PlayerMenuScreen.CUSTOMIZATION },
                                    onNavigateToSleepTimer = { currentScreen = PlayerMenuScreen.SLEEP_TIMER },
                                    onNavigateToDetails = { currentScreen = PlayerMenuScreen.DETAILS },
                                    onNavigateToDownload = { currentScreen = PlayerMenuScreen.DOWNLOAD },
                                    onOpenEqualizer = onOpenEqualizer,
                                    onOpenPlaybackSpeed = onOpenPlaybackSpeed,
                                    onOpenAddToPlaylist = onOpenAddToPlaylist,
                                    onDismissRequest = onDismissRequest,
                                    hasArtistId = hasArtistId,
                                    hasAlbumId = hasAlbumId,
                                    onAction = onAction
                                )
                            }
                        }

                        PlayerMenuScreen.CUSTOMIZATION -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                CustomizationMenuContent(
                                    state = state,
                                    onBackgroundStyleChanged = onBackgroundStyleChanged,
                                    onImmersiveChanged = onImmersiveChanged,
                                    onAction = onAction
                                )
                            }
                        }
                        PlayerMenuScreen.SLEEP_TIMER -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SleepTimerMenuContent(
                                    state = state,
                                    onAction = onAction,
                                    onBackClick = { currentScreen = PlayerMenuScreen.SETTINGS }
                                )
                            }
                        }
                        PlayerMenuScreen.ABOUT -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = SettingsDimensions.SectionSpacing)
                            ) {
                                AboutMenuSection(
                                    state = state,
                                    updateState = updateState,
                                    onAction = onAction,
                                    onDismissRequest = onDismissRequest
                                )
                            }
                        }
                        PlayerMenuScreen.DOWNLOAD -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                DownloadMenuContent(
                                    state = state,
                                    onDismissRequest = onDismissRequest
                                )
                            }
                        }
                        PlayerMenuScreen.DETAILS -> {
                            val songId = state.trackUrl
                            if (songId.isNotBlank()) {
                                ShowMediaInfoContent(
                                    videoId = songId,
                                    onDismiss = onDismissRequest,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
