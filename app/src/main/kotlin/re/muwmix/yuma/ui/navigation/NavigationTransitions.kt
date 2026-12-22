/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

internal object NavigationTransitions {
    private const val StackingDurationMs = 350
    private const val PopExitFadeMs = 200
    private const val TopLevelFadeInDurationMs = 250
    private const val TopLevelFadeOutDurationMs = 200
    private const val SettingsFadeOutMs = 100
    private const val SettingsFadeInMs = 200

    private val StackingEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    private val ImmediateFadeIn = fadeIn(tween(0))
    private val ImmediateFadeOut = fadeOut(tween(0))
    private val TopLevelFadeIn = fadeIn(tween(TopLevelFadeInDurationMs))
    private val TopLevelFadeOut = fadeOut(tween(TopLevelFadeOutDurationMs))

    private val SettingsFadeThroughEnter: EnterTransition =
        fadeIn(
            animationSpec =
                tween(
                    durationMillis = SettingsFadeInMs,
                    delayMillis = SettingsFadeOutMs,
                    easing = StackingEasing,
                ),
        ) + scaleIn(
            initialScale = 0.96f,
            animationSpec =
                tween(
                    durationMillis = SettingsFadeInMs,
                    delayMillis = SettingsFadeOutMs,
                    easing = StackingEasing,
                ),
        )

    private val SettingsFadeThroughExit: ExitTransition =
        fadeOut(
            animationSpec = tween(durationMillis = SettingsFadeOutMs),
            targetAlpha = 0f,
        ) + scaleOut(
            targetScale = 0.96f,
            animationSpec = tween(durationMillis = SettingsFadeOutMs),
        )

    private val StackEnter: EnterTransition =
        slideInHorizontally(
            animationSpec = tween(StackingDurationMs, easing = StackingEasing),
            initialOffsetX = { it / 3 },
        ) + fadeIn(
            animationSpec = tween(200, delayMillis = 80),
        )

    private val StackExit: ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { -it / 3 },
            animationSpec = tween(StackingDurationMs, easing = StackingEasing),
        ) + scaleOut(
            targetScale = 0.92f,
            animationSpec = tween(StackingDurationMs, easing = StackingEasing),
        ) + fadeOut(
            animationSpec = tween(110),
            targetAlpha = 0f,
        )

    private val StackPopEnter: EnterTransition =
        slideInHorizontally(
            animationSpec = tween(StackingDurationMs, easing = StackingEasing),
            initialOffsetX = { -it / 3 },
        ) + scaleIn(
            initialScale = 0.92f,
            animationSpec = tween(StackingDurationMs, easing = StackingEasing),
        ) + fadeIn(
            animationSpec = tween(StackingDurationMs),
        )

    private val StackPopExit: ExitTransition =
        slideOutHorizontally(
            targetOffsetX = { it },
            animationSpec = tween(StackingDurationMs, easing = LinearEasing),
        ) + scaleOut(
            targetScale = 0.85f,
            animationSpec = tween(StackingDurationMs, easing = StackingEasing),
        ) + fadeOut(
            animationSpec = tween(PopExitFadeMs),
        )

    private fun isTopLevelTransition(
        initialRoute: String?,
        targetRoute: String?,
        topLevelScreens: List<String>,
    ): Boolean = initialRoute in topLevelScreens && targetRoute in topLevelScreens

    private fun isSettingsContainerTransformRoute(route: String?): Boolean {
        val cleanRoute = route?.substringBefore('?') ?: return false
        return cleanRoute.startsWith("settings/") || cleanRoute == "stats"
    }

    fun enter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): EnterTransition {
        ContainerTransformRegistry.clearPopping(scope.targetState.id)
        if (disableAnimations) return ImmediateFadeIn
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> TopLevelFadeIn
            isSettingsContainerTransformRoute(targetRoute) -> SettingsFadeThroughEnter
            isArtworkDetailRoute(targetRoute) &&
                hasActiveSourceForEntry(scope.targetState, scope.initialState) ->
                EnterTransition.None
            else -> StackEnter
        }
    }

    fun exit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): ExitTransition {
        ContainerTransformRegistry.clearPopping(scope.initialState.id)
        ContainerTransformRegistry.clearPopping(scope.targetState.id)
        if (disableAnimations) return ImmediateFadeOut
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> TopLevelFadeOut
            isSettingsContainerTransformRoute(targetRoute) -> SettingsFadeThroughExit
            isArtworkDetailRoute(targetRoute) ->
                scaleOut(
                    ContainerTransformTokens.RecedeSpring,
                    targetScale = ContainerTransformTokens.RecedeScale,
                ) + fadeOut(
                    animationSpec = ContainerTransformTokens.RecedeSpring,
                    targetAlpha = ContainerTransformTokens.RecedeAlpha,
                )
            else -> StackExit
        }
    }

    fun popEnter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): EnterTransition {
        ContainerTransformRegistry.clearPopping(scope.targetState.id)
        if (disableAnimations) return ImmediateFadeIn
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> TopLevelFadeIn
            isSettingsContainerTransformRoute(initialRoute) -> SettingsFadeThroughEnter
            isArtworkDetailRoute(initialRoute) -> {
                val returnScale =
                    scaleIn(
                        ContainerTransformTokens.ReturnSpec,
                        initialScale = ContainerTransformTokens.RecedeScale,
                    )
                val initialAlpha =
                    if (hasConfirmedSharedPair(scope.initialState, scope.targetState)) {
                        ContainerTransformTokens.RecedeAlpha
                    } else {
                        0f
                    }
                returnScale + fadeIn(
                    animationSpec = ContainerTransformTokens.ReturnSpec,
                    initialAlpha = initialAlpha,
                )
            }
            else -> StackPopEnter
        }
    }

    fun popExit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): ExitTransition {
        ContainerTransformRegistry.markPopping(scope.initialState.id)
        if (disableAnimations) return ImmediateFadeOut
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> TopLevelFadeOut
            isSettingsContainerTransformRoute(initialRoute) -> SettingsFadeThroughExit
            isArtworkDetailRoute(initialRoute) ->
                if (hasConfirmedSharedPair(scope.initialState, scope.targetState)) {
                    ExitTransition.None
                } else {
                    scaleOut(
                        animationSpec =
                            tween(
                                durationMillis = 260,
                                easing = ContainerTransformTokens.CloseEasing,
                            ),
                        targetScale = ContainerTransformTokens.RecedeScale,
                    ) + fadeOut(tween(200))
                }
            else -> StackPopExit
        }
    }
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.navigationEnterTransition(
    disableAnimations: Boolean,
    topLevelScreens: List<String>,
): EnterTransition = NavigationTransitions.enter(this, disableAnimations, topLevelScreens)

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.navigationExitTransition(
    disableAnimations: Boolean,
    topLevelScreens: List<String>,
): ExitTransition = NavigationTransitions.exit(this, disableAnimations, topLevelScreens)

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.navigationPopEnterTransition(
    disableAnimations: Boolean,
    topLevelScreens: List<String>,
): EnterTransition = NavigationTransitions.popEnter(this, disableAnimations, topLevelScreens)

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.navigationPopExitTransition(
    disableAnimations: Boolean,
    topLevelScreens: List<String>,
): ExitTransition = NavigationTransitions.popExit(this, disableAnimations, topLevelScreens)
