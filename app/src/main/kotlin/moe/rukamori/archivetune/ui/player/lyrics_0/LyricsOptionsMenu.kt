/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.player.lyrics_0

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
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
import moe.rukamori.archivetune.ui.player.lyrics_0.menu.LyricsMenuEdit
import moe.rukamori.archivetune.ui.player.lyrics_0.menu.LyricsMenuMain
import moe.rukamori.archivetune.ui.player.lyrics_0.menu.LyricsMenuProviders
import moe.rukamori.archivetune.ui.player.lyrics_0.menu.LyricsMenuSyncOffset
import moe.rukamori.archivetune.ui.player.lyrics_0.menu.LyricsMenuTranslate
import moe.rukamori.archivetune.ui.player.player_0.buttons.LyricsMenuScreen
import moe.rukamori.archivetune.ui.player.player_0.buttons.PlayerAction
import moe.rukamori.archivetune.ui.state.PlayerUiState
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.darkYumaColorScheme

@Composable
fun LyricsOptionsMenu(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    onAction: (PlayerAction) -> Unit,
    state: PlayerUiState,
    modifier: Modifier = Modifier,
) {
    var currentScreen by remember { mutableStateOf(LyricsMenuScreen.MAIN) }

    LaunchedEffect(isVisible) {
        Log.d("SpotLyrics", "LyricsOptionsMenu: isVisible = $isVisible")
    }

    val isTranslating = state.isAiTranslating || state.isStandardTranslating
    LaunchedEffect(isTranslating) {
        if (!isTranslating && state.aiTranslationError == null && currentScreen == LyricsMenuScreen.TRANSLATE) {
            currentScreen = LyricsMenuScreen.MAIN
        }
    }

    YumaPopupSheet(
        visible = isVisible,
        onDismiss = onDismiss,
        modifier = modifier,
        containerColor = Color(state.darkMutedColor).copy(alpha = 1f),
        contentColor = Color.White,
        onDismissFinished = {
            currentScreen = LyricsMenuScreen.MAIN
        },
    ) {
        BackHandler(enabled = isVisible && currentScreen != LyricsMenuScreen.MAIN) {
            currentScreen = LyricsMenuScreen.MAIN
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
                        if (targetState != LyricsMenuScreen.MAIN) {
                            (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it } + fadeOut())
                        } else {
                            (slideInHorizontally { -it } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
                        }.using(SizeTransform(clip = true))
                    },
                    label = "LyricsMenuTransition"
                ) { screen ->
                    when (screen) {
                        LyricsMenuScreen.MAIN -> LyricsMenuMain(
                            state = state,
                            onAction = onAction,
                            onDismiss = onDismiss,
                            onNavigateTo = { currentScreen = it }
                        )
                        LyricsMenuScreen.EDIT -> LyricsMenuEdit(
                            state = state,
                            onAction = onAction,
                            onBack = { currentScreen = LyricsMenuScreen.MAIN }
                        )
                        LyricsMenuScreen.TRANSLATE -> LyricsMenuTranslate(
                            state = state,
                            onAction = onAction,
                            onBack = { currentScreen = LyricsMenuScreen.MAIN }
                        )
                        LyricsMenuScreen.SYNC_OFFSET -> LyricsMenuSyncOffset(
                            state = state,
                            onAction = onAction,
                            onBack = { currentScreen = LyricsMenuScreen.MAIN }
                        )
                        LyricsMenuScreen.PROVIDERS -> LyricsMenuProviders(
                            state = state,
                            onAction = onAction,
                            onBack = { currentScreen = LyricsMenuScreen.MAIN }
                        )
                    }
                }
            }
        }
    }
}
