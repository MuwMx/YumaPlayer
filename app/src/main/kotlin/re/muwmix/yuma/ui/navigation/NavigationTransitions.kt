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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.navigation.NavBackStackEntry
import java.util.concurrent.ConcurrentHashMap

internal object NavigationTransitions {
    private const val StackingDurationMs = 350
    private const val PopExitFadeMs = 200
    private const val TopLevelFadeInDurationMs = 250
    private const val TopLevelFadeOutDurationMs = 200

    private val transitionBlurEntryIds = ConcurrentHashMap.newKeySet<String>()

    private val StackingEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    private val ImmediateFadeIn = fadeIn(tween(0))
    private val ImmediateFadeOut = fadeOut(tween(0))
    private val TopLevelFadeIn = fadeIn(tween(TopLevelFadeInDurationMs))
    private val TopLevelFadeOut = fadeOut(tween(TopLevelFadeOutDurationMs))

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

    internal fun isContainerTransformRoute(route: String?): Boolean =
        isArtworkDetailRoute(route) || isSettingsContainerTransformRoute(route)

    fun isTransitionBlurActive(entryId: String): Boolean =
        transitionBlurEntryIds.contains(entryId)

    fun clearTransitionBlur(entryId: String) {
        transitionBlurEntryIds.remove(entryId)
    }

    fun enter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): EnterTransition {
        if (disableAnimations) return ImmediateFadeIn
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> TopLevelFadeIn
            isContainerTransformRoute(targetRoute) ->
                fadeIn(tween(220, delayMillis = 35))
            else -> StackEnter
        }
    }

    fun exit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): ExitTransition {
        if (disableAnimations) {
            transitionBlurEntryIds.remove(scope.initialState.id)
            return ImmediateFadeOut
        }
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> {
                transitionBlurEntryIds.remove(scope.initialState.id)
                TopLevelFadeOut
            }
            isContainerTransformRoute(targetRoute) -> {
                transitionBlurEntryIds.add(scope.initialState.id)
                scaleOut(
                    ContainerTransformTokens.RecedeSpring,
                    targetScale = ContainerTransformTokens.RecedeScale,
                ) + fadeOut(tween(120), targetAlpha = 0f)
            }
            else -> {
                transitionBlurEntryIds.remove(scope.initialState.id)
                StackExit
            }
        }
    }

    fun popEnter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): EnterTransition {
        if (disableAnimations) {
            transitionBlurEntryIds.remove(scope.targetState.id)
            return ImmediateFadeIn
        }
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> {
                transitionBlurEntryIds.remove(scope.targetState.id)
                TopLevelFadeIn
            }
            isContainerTransformRoute(initialRoute) -> {
                transitionBlurEntryIds.add(scope.targetState.id)
                scaleIn(
                    ContainerTransformTokens.ReturnSpec,
                    initialScale = ContainerTransformTokens.RecedeScale,
                ) + fadeIn(
                    tween(ContainerTransformTokens.CloseMillis, easing = LinearEasing),
                    initialAlpha = 0f,
                )
            }
            else -> {
                transitionBlurEntryIds.remove(scope.targetState.id)
                StackPopEnter
            }
        }
    }

    fun popExit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        disableAnimations: Boolean,
        topLevelScreens: List<String>,
    ): ExitTransition {
        if (disableAnimations) return ImmediateFadeOut
        val initialRoute = scope.initialState.destination.route
        val targetRoute = scope.targetState.destination.route
        return when {
            isTopLevelTransition(initialRoute, targetRoute, topLevelScreens) -> TopLevelFadeOut
            isContainerTransformRoute(initialRoute) ->
                scaleOut(
                    tween(260),
                    targetScale = 0.82f,
                    transformOrigin = TransformOrigin(0.5f, 0.22f),
                ) + fadeOut(tween(180))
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
