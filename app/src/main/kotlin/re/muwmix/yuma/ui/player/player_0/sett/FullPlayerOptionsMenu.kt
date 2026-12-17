/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.sett

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.SpotlightTutorialOverlay
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.state.UpdateState
import re.muwmix.yuma.ui.utils.ShowMediaInfoContent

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
    initialScreen: PlayerMenuScreen = PlayerMenuScreen.SETTINGS,
    tutorialActive: Boolean = false,
    onTutorialFinish: () -> Unit = {}
) {
    var currentScreen by remember { mutableStateOf(initialScreen) }
    var visualsTileBounds by remember { mutableStateOf<Rect?>(null) }
    var showVisualsTutorial by remember { mutableStateOf(false) }

    LaunchedEffect(expanded, initialScreen) {
        if (expanded) {
            currentScreen = initialScreen
        } else {
            visualsTileBounds = null
        }
    }

    LaunchedEffect(expanded, tutorialActive, currentScreen) {
        if (expanded && tutorialActive && currentScreen == PlayerMenuScreen.SETTINGS) {
            delay(550)
            showVisualsTutorial = true
        } else {
            showVisualsTutorial = false
        }
    }

    YumaPopupSheet(
        visible = expanded,
        onDismiss = onDismissRequest,
        modifier = modifier,
        onDismissFinished = {
            currentScreen = initialScreen
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            BackHandler(enabled = expanded && currentScreen != PlayerMenuScreen.SETTINGS) {
                currentScreen = PlayerMenuScreen.SETTINGS
            }

            AnimatedContent(
                targetState = currentScreen,
                modifier = Modifier.fillMaxWidth(),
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
                            onAction = onAction,
                            onVisualsTileBoundsChanged = { visualsTileBounds = it }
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

    if (expanded && showVisualsTutorial && visualsTileBounds != null) {
        val popupPositionProvider = remember {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize,
                ): IntOffset = IntOffset.Zero
            }
        }
        Popup(
            popupPositionProvider = popupPositionProvider,
            onDismissRequest = onTutorialFinish,
            properties = PopupProperties(focusable = true, clippingEnabled = false),
        ) {
            SpotlightTutorialOverlay(
                targetBounds = visualsTileBounds,
                cornerRadius = SettingsDimensions.RadiusL,
                title = stringResource(R.string.full_player_tutorial_visuals_title),
                description = stringResource(R.string.full_player_tutorial_visuals_desc),
                skipLabel = stringResource(R.string.full_player_tutorial_skip),
                onSkip = onTutorialFinish,
                onTargetClick = {
                    onTutorialFinish()
                    currentScreen = PlayerMenuScreen.CUSTOMIZATION
                },
                onDismiss = onTutorialFinish,
            )
        }
    }
}
