/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastFirstOrNull
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.constants.UpdateChannel
import moe.rukamori.archivetune.defaultUpdateChannel
import moe.rukamori.archivetune.musicrecognition.MusicRecognitionRoute
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.component.glass.glassRoot
import moe.rukamori.archivetune.ui.navigation.navigationEnterTransition
import moe.rukamori.archivetune.ui.navigation.navigationExitTransition
import moe.rukamori.archivetune.ui.navigation.navigationPopEnterTransition
import moe.rukamori.archivetune.ui.navigation.navigationPopExitTransition
import moe.rukamori.archivetune.ui.screens.Screens
import moe.rukamori.archivetune.ui.screens.settings.NavigationTab
import moe.rukamori.archivetune.ui.screens.settings.SettingsScreen
import moe.rukamori.archivetune.ui.screens.settings.UpdateScreen
import moe.rukamori.archivetune.ui.state.UpdateState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NavigationHost(
    navController: NavHostController,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
    glassState: GlassState? = null,
    isGlassActive: () -> Boolean = { true },
    updateState: UpdateState,
    modifier: Modifier = Modifier,
    homeScrollConnection: NestedScrollConnection? = null,
    searchScrollConnection: NestedScrollConnection? = null,
    onClearUpdateBadge: () -> Unit = {},
    disableAnimations: Boolean = false,
    isTvDevice: Boolean = false,
    contentAreaFocusRequester: FocusRequester = remember { FocusRequester() },
    launchMusicRecognitionFromShortcut: Boolean = false,
    tabOpenedFromShortcut: NavigationTab? = null,
    defaultOpenTab: NavigationTab = NavigationTab.HOME,
    navigationItems: List<Screens> = remember(isTvDevice) {
        if (isTvDevice) Screens.TvMainScreens else Screens.MainScreens
    },
    @Suppress("UNUSED_PARAMETER") updateChannel: UpdateChannel = defaultUpdateChannel,
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val (previousTab) = rememberSaveable { mutableStateOf("home") }
    @Suppress("ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE", "UNUSED_VARIABLE")
    var transitionDirection = AnimatedContentTransitionScope.SlideDirection.Left

    if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
        if (navigationItems.fastAny { it.route == previousTab }) {
            val curIndex =
                navigationItems.indexOf(
                    navigationItems.fastFirstOrNull {
                        it.route == navBackStackEntry?.destination?.route
                    },
                )

            val prevIndex =
                navigationItems.indexOf(
                    navigationItems.fastFirstOrNull {
                        it.route == previousTab
                    },
                )

            if (prevIndex > curIndex) {
                AnimatedContentTransitionScope.SlideDirection.Right.also {
                    transitionDirection = it
                }
            }
        }
    }

    val topLevelScreens = remember(navigationItems) {
        navigationItems.map(Screens::route)
    }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination =
                    if (launchMusicRecognitionFromShortcut) {
                        MusicRecognitionRoute
                    } else {
                        when (tabOpenedFromShortcut ?: defaultOpenTab) {
                            NavigationTab.HOME -> Screens.Home.route
                            NavigationTab.LIBRARY -> Screens.Library.route
                            else -> Screens.Home.route
                        }
                    },
                enterTransition = {
                    navigationEnterTransition(
                        disableAnimations = disableAnimations,
                        topLevelScreens = topLevelScreens,
                    )
                },
                exitTransition = {
                    navigationExitTransition(
                        disableAnimations = disableAnimations,
                        topLevelScreens = topLevelScreens,
                    )
                },
                popEnterTransition = {
                    navigationPopEnterTransition(
                        disableAnimations = disableAnimations,
                        topLevelScreens = topLevelScreens,
                    )
                },
                popExitTransition = {
                    navigationPopExitTransition(
                        disableAnimations = disableAnimations,
                        topLevelScreens = topLevelScreens,
                    )
                },
                modifier =
                    modifier
                        .then(if (glassState != null) Modifier.glassRoot(glassState, isGlassActive) else Modifier)
                        .then(
                            if (isTvDevice) {
                                Modifier
                                    .focusRequester(contentAreaFocusRequester)
                                    .focusGroup()
                                    .focusable()
                            } else {
                                Modifier
                            },
                        ).nestedScroll(
                            topAppBarScrollBehavior.nestedScrollConnection,
                        ),
            ) {
                if (BuildConfig.UPDATER_AVAILABLE) {
                    yumaComposable(
                        route = "settings/update?autostart={autostart}&download={download}",
                        arguments =
                            listOf(
                                navArgument("autostart") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("download") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                            ),
                    ) { backStackEntry ->
                        val autostart = backStackEntry.arguments?.let { args ->
                            val raw = args.getString("autostart") ?: args.getString("download")
                            raw == "1" || raw.equals("true", ignoreCase = true)
                        } ?: false

                        UpdateScreen(
                            navController = navController,
                            onUpToDate = onClearUpdateBadge,
                            autostart = autostart,
                        )
                    }
                }

                yumaComposable("settings") {
                    SettingsScreen(
                        navController = navController,
                        updateState = updateState,
                        onClearUpdateBadge = onClearUpdateBadge,
                    )
                }

                navigationBuilder(
                    navController,
                    topAppBarScrollBehavior,
                    updateState,
                    disableAnimations,
                    homeScrollConnection = homeScrollConnection,
                    searchScrollConnection = searchScrollConnection,
                )
            }
        }
    }
}