/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalSharedTransitionApi::class)

package re.muwmix.yuma.ui.navigation

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.LocalTransitionBlurEnabled
import re.muwmix.yuma.ui.component.glass.BlurEffectCache

val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedContentScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

internal object ContainerTransformTokens {
    val DefaultCardCornerRadius = 16.dp
    const val OpenDamping = 0.88f
    const val OpenStiffness = 270f
    const val OpenMillis = 400
    val OpenEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val CloseMillis = 420
    val CloseEasing = CubicBezierEasing(0.4f, 0f, 0.1f, 1f)
    val RecedeSpring =
        spring<Float>(
            dampingRatio = OpenDamping,
            stiffness = OpenStiffness,
            visibilityThreshold = 0.001f,
        )
    val ReturnSpec = tween<Float>(CloseMillis, easing = CloseEasing)
    const val RecedeScale = 0.92f
    const val RecedeAlpha = 0.45f
    const val SourceFadeEndRemaining = 0.17f
    const val SourceFadeStartRemaining = 0.04f
    val MaxTransitionBlurRadius = 14.dp
    const val MaxTransitionBlurPx = 48f
}

internal val ContainerBoundsTransform = BoundsTransform { initialBounds, targetBounds ->
    if (targetBounds.width < initialBounds.width) {
        tween(
            durationMillis = ContainerTransformTokens.CloseMillis,
            easing = ContainerTransformTokens.CloseEasing,
        )
    } else {
        tween(
            durationMillis = ContainerTransformTokens.OpenMillis,
            easing = ContainerTransformTokens.OpenEasing,
        )
    }
}

internal object ContainerTransformRegistry {
    val sourceWidths = mutableMapOf<String, Float>()
    val sourceHeights = mutableMapOf<String, Float>()
    val sourceRadii = mutableMapOf<String, Float>()
    val sourceCircles = mutableMapOf<String, Boolean>()
    val sourceCovers = mutableMapOf<String, String>()
    val hosts = mutableMapOf<String, MutableList<String>>()
    val scopedOwners = mutableMapOf<String, MutableList<TransformOwner>>()
    val claimed = mutableStateMapOf<String, TransformOwner>()
    val activeSourceHosts = mutableMapOf<String, String>()
    private val poppingEntryIds = mutableSetOf<String>()
    var targetWidth: Float = 0f
    var targetHeight: Float = 0f

    fun markPopping(entryId: String) {
        if (entryId.isNotEmpty()) poppingEntryIds += entryId
    }

    fun clearPopping(entryId: String) {
        poppingEntryIds.remove(entryId)
    }

    fun isPopping(entryId: String): Boolean = entryId in poppingEntryIds
}

@Composable
internal fun currentScreenId(): String =
    (LocalViewModelStoreOwner.current as? NavBackStackEntry)?.id.orEmpty()

internal fun screenKey(
    key: String,
    screenId: String?,
): String = "$key@$screenId"

@Composable
internal fun rememberContainerSourceScopedKey(key: String): String = screenKey(key, currentScreenId())

@Composable
internal fun rememberContainerTargetScopedKey(
    key: String,
    containerKey: String,
): String {
    val own = currentScreenId()
    return rememberSaveable(key, containerKey) {
        screenKey(key, ContainerTransformRegistry.hosts[containerKey]?.lastOrNull { it != own })
    }
}

internal class TransformOwner(
    private val scoped: String,
) : RememberObserver {
    private val owners: MutableList<TransformOwner>
        get() = ContainerTransformRegistry.scopedOwners.getOrPut(scoped) { mutableListOf() }

    init {
        owners += this
    }

    val isPrimary: Boolean
        get() {
            val list = ContainerTransformRegistry.scopedOwners[scoped] ?: return false
            val picked = ContainerTransformRegistry.claimed[scoped]
            return if (picked != null && picked in list) picked === this else list.firstOrNull() === this
        }

    fun claim() {
        val list = ContainerTransformRegistry.scopedOwners[scoped] ?: return
        if (list.size > 1 && ContainerTransformRegistry.claimed[scoped] !== this) {
            ContainerTransformRegistry.claimed[scoped] = this
        }
    }

    override fun onRemembered() = Unit

    override fun onForgotten() {
        release()
    }

    override fun onAbandoned() {
        release()
    }

    private fun release() {
        val list = ContainerTransformRegistry.scopedOwners[scoped] ?: return
        val wasPrimary = ContainerTransformRegistry.claimed[scoped] === this
        list.remove(this)
        if (list.isEmpty()) {
            ContainerTransformRegistry.scopedOwners.remove(scoped)
            ContainerTransformRegistry.claimed.remove(scoped)
        } else if (wasPrimary) {
            ContainerTransformRegistry.claimed[scoped] = list.first()
        }
    }
}

internal class MorphingCornerClip(
    private val key: String,
    private val sourceCornerRadiusPx: Float,
    private val targetCornerRadiusPx: Float,
    private val isCircle: Boolean = false,
) : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val sourceWidth = ContainerTransformRegistry.sourceWidths[key]
        val sourceHeight = ContainerTransformRegistry.sourceHeights[key]
        val targetWidth = ContainerTransformRegistry.targetWidth
        val targetHeight = ContainerTransformRegistry.targetHeight
        val dw = if (sourceWidth != null && targetWidth > sourceWidth) targetWidth - sourceWidth else 0f
        val dh = if (sourceHeight != null && targetHeight > sourceHeight) targetHeight - sourceHeight else 0f
        val t =
            when {
                dh > dw && dh > 1f && sourceHeight != null ->
                    ((bounds.height - sourceHeight) / dh).coerceIn(0f, 1f)
                dw > 1f && sourceWidth != null ->
                    ((bounds.width - sourceWidth) / dw).coerceIn(0f, 1f)
                else -> 1f
            }
        val startRadiusPx =
            if (isCircle && sourceWidth != null && sourceHeight != null) {
                minOf(sourceWidth, sourceHeight) / 2f
            } else {
                sourceCornerRadiusPx
            }
        val radiusPx = lerp(startRadiusPx, targetCornerRadiusPx, t)
        return Path().apply {
            addRoundRect(RoundRect(bounds, CornerRadius(radiusPx, radiusPx)))
        }
    }
}

internal object UnclippedOverlayClip : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? = null
}

fun containerTransformCover(key: String?): String? =
    if (key == null) null else ContainerTransformRegistry.sourceCovers[key]

@Composable
private fun rememberSystemCornerRadiusPx(): Float {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0f
    val view = LocalView.current
    return remember(view) {
        view.rootWindowInsets
            ?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
            ?.radius
            ?.toFloat()
            ?: 0f
    }
}

@Composable
fun Modifier.containerTransformSource(
    key: String?,
    cornerRadius: Dp = ContainerTransformTokens.DefaultCardCornerRadius,
    coverUrl: String? = null,
    isCircle: Boolean = false,
): Modifier {
    if (key == null || LocalAnimationsDisabled.current) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalNavAnimatedContentScope.current ?: return this

    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { cornerRadius.toPx() }
    val systemCornerRadiusPx = rememberSystemCornerRadiusPx()
    val screenId = currentScreenId()
    val scoped = screenKey(key, screenId)
    val owner = remember(scoped) { TransformOwner(scoped) }

    DisposableEffect(key, screenId) {
        val list = ContainerTransformRegistry.hosts.getOrPut(key) { mutableListOf() }
        list += screenId
        onDispose {
            list.remove(screenId)
            if (list.isEmpty()) {
                ContainerTransformRegistry.hosts.remove(key)
            }
            ContainerTransformRegistry.sourceWidths.remove(scoped)
            ContainerTransformRegistry.sourceHeights.remove(scoped)
            ContainerTransformRegistry.sourceRadii.remove(scoped)
            ContainerTransformRegistry.sourceCircles.remove(scoped)
        }
    }

    SideEffect {
        ContainerTransformRegistry.sourceRadii[scoped] = cornerRadiusPx
        ContainerTransformRegistry.sourceCircles[scoped] = isCircle
        if (coverUrl != null) {
            ContainerTransformRegistry.sourceCovers[key] = coverUrl
        }
    }

    val claimModifier =
        Modifier
            .pointerInput(owner) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    owner.claim()
                }
            }
            .onFocusChanged {
                if (it.hasFocus) owner.claim()
            }
            .onSizeChanged { size ->
                ContainerTransformRegistry.sourceWidths[scoped] = size.width.toFloat()
                ContainerTransformRegistry.sourceHeights[scoped] = size.height.toFloat()
            }

    if (!owner.isPrimary) {
        return this.then(claimModifier)
    }

    val clip =
        remember(scoped, cornerRadiusPx, systemCornerRadiusPx, isCircle) {
            MorphingCornerClip(
                key = scoped,
                sourceCornerRadiusPx = cornerRadiusPx,
                targetCornerRadiusPx = systemCornerRadiusPx,
                isCircle = isCircle,
            )
        }

    return with(sharedTransitionScope) {
        val sharedState = rememberSharedContentState(key = scoped)
        val sourceProgress =
            animatedContentScope.transition.animateFloat(
                transitionSpec = {
                    if (targetState == EnterExitState.Visible) {
                        tween(
                            durationMillis = ContainerTransformTokens.CloseMillis,
                            easing = ContainerTransformTokens.CloseEasing,
                        )
                    } else {
                        tween(
                            durationMillis = ContainerTransformTokens.OpenMillis,
                            easing = ContainerTransformTokens.OpenEasing,
                        )
                    }
                },
                label = "ContainerSourceProgress",
            ) { state ->
                if (state == EnterExitState.Visible) 0f else 1f
            }
        this@containerTransformSource
            .then(claimModifier)
            .sharedBounds(
                sharedContentState = sharedState,
                animatedVisibilityScope = animatedContentScope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = ContainerBoundsTransform,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillBounds),
                zIndexInOverlay = 2f,
                clipInOverlayDuringTransition = clip,
            )
            .graphicsLayer {
                alpha =
                    if (sharedTransitionScope.isTransitionActive && sharedState.isMatchFound) {
                        val remaining = sourceProgress.value
                        val range =
                            ContainerTransformTokens.SourceFadeEndRemaining -
                                ContainerTransformTokens.SourceFadeStartRemaining
                        ((ContainerTransformTokens.SourceFadeEndRemaining - remaining) / range)
                            .coerceIn(0f, 1f)
                    } else {
                        1f
                    }
            }
    }
}

@Composable
fun Modifier.containerTransformTarget(
    key: String?,
    sourceCornerRadius: Dp = ContainerTransformTokens.DefaultCardCornerRadius,
): Modifier {
    if (key == null || LocalAnimationsDisabled.current) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalNavAnimatedContentScope.current ?: return this

    val own = currentScreenId()
    val hostScreenId: String? =
        remember(key) {
            ContainerTransformRegistry.hosts[key]?.lastOrNull { it != own }
        }
    if (hostScreenId == null) return this
    val scoped = screenKey(key, hostScreenId)

    if (own.isNotEmpty()) {
        DisposableEffect(own, hostScreenId) {
            ContainerTransformRegistry.activeSourceHosts[own] = hostScreenId
            onDispose {
                if (ContainerTransformRegistry.activeSourceHosts[own] == hostScreenId) {
                    ContainerTransformRegistry.activeSourceHosts.remove(own)
                }
            }
        }
    }

    val density = LocalDensity.current
    val fallbackRadiusPx = with(density) { sourceCornerRadius.toPx() }
    val sourceRadiusPx = ContainerTransformRegistry.sourceRadii[scoped] ?: fallbackRadiusPx
    val sourceIsCircle = ContainerTransformRegistry.sourceCircles[scoped] ?: false
    val systemCornerRadiusPx = rememberSystemCornerRadiusPx()

    val clip =
        remember(scoped, sourceRadiusPx, systemCornerRadiusPx, sourceIsCircle) {
            MorphingCornerClip(
                key = scoped,
                sourceCornerRadiusPx = sourceRadiusPx,
                targetCornerRadiusPx = systemCornerRadiusPx,
                isCircle = sourceIsCircle,
            )
        }

    return with(sharedTransitionScope) {
        val sharedState = rememberSharedContentState(key = scoped)
        this@containerTransformTarget
            .onSizeChanged { size ->
                ContainerTransformRegistry.targetWidth = size.width.toFloat()
                ContainerTransformRegistry.targetHeight = size.height.toFloat()
            }
            .sharedBounds(
                sharedContentState = sharedState,
                animatedVisibilityScope = animatedContentScope,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                boundsTransform = ContainerBoundsTransform,
                resizeMode =
                    SharedTransitionScope.ResizeMode.scaleToBounds(
                        ContentScale.Crop,
                        Alignment.TopCenter,
                    ),
                zIndexInOverlay = 1f,
                clipInOverlayDuringTransition = clip,
            )
    }
}

internal fun hasActiveSourceForEntry(
    targetEntry: NavBackStackEntry,
    sourceEntry: NavBackStackEntry,
): Boolean {
    val key = containerTransformKeyForEntry(targetEntry) ?: return false
    return ContainerTransformRegistry.hosts[key]?.contains(sourceEntry.id) == true
}

internal fun hasConfirmedSharedPair(
    initialEntry: NavBackStackEntry,
    targetEntry: NavBackStackEntry,
): Boolean {
    if (containerTransformKeyForEntry(initialEntry) == null) return false
    val hostScreenId = ContainerTransformRegistry.activeSourceHosts[initialEntry.id] ?: return false
    return hostScreenId == targetEntry.id
}

internal fun containerTransformKeyForEntry(entry: NavBackStackEntry): String? {
    val route = entry.destination.route?.substringBefore('?') ?: return null
    if (route == "stats") {
        return "settings-stats"
    }
    if (route.startsWith("settings/")) {
        val normalized = route.removePrefix("settings/").trim('/')
        if (normalized.isNotEmpty() && !normalized.contains('/')) {
            return "settings-$normalized"
        }
    }
    val args = entry.arguments ?: return null
    return when (route) {
        "album/{albumId}",
        "spotify_album/{albumId}",
        -> args.getString("albumId")?.let { "album-$it" }

        "artist/{artistId}" -> args.getString("artistId")?.let { "artist-$it" }

        "online_playlist/{playlistId}",
        "local_playlist/{playlistId}",
        "spotify_playlist/{playlistId}",
        -> args.getString("playlistId")?.let { "playlist-$it" }

        "auto_playlist/{playlist}",
        "cache_playlist/{playlist}",
        -> args.getString("playlist")?.let { "playlist-$it" }

        "top_playlist/{top}" -> args.getString("top")?.let { "playlist-$it" }

        "youtube_browse/{browseId}" ->
            args.getString("browseId")?.let { browseId ->
                val params = args.getString("params")?.takeIf { it.isNotBlank() }
                if (params != null) "youtube_browse-$browseId-$params" else "youtube_browse-$browseId"
            }

        else -> null
    }
}

internal fun NavGraphBuilder.yumaComposable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    deepLinks: List<NavDeepLink> = emptyList(),
    enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null,
    exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null,
    popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null,
    popExitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null,
    sizeTransform: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> SizeTransform?)? = null,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable(
        route = route,
        arguments = arguments,
        deepLinks = deepLinks,
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition,
        sizeTransform = sizeTransform,
    ) { backStackEntry ->
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            val key = containerTransformKeyForEntry(backStackEntry)
            val entryId = backStackEntry.id
            DisposableEffect(entryId) {
                onDispose {
                    ContainerTransformRegistry.clearPopping(entryId)
                }
            }
            val isPredictiveBackCapable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            val transitionBlurEnabled =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    LocalTransitionBlurEnabled.current &&
                    !LocalAnimationsDisabled.current &&
                    (isPredictiveBackCapable || key == null)
            val density = LocalDensity.current
            val maxBlurPx =
                remember(density) {
                    with(density) { ContainerTransformTokens.MaxTransitionBlurRadius.toPx() }
                        .coerceAtMost(ContainerTransformTokens.MaxTransitionBlurPx)
                }
            val blurProgress =
                if (transitionBlurEnabled) {
                    transition.animateFloat(
                        transitionSpec = {
                            if (targetState == EnterExitState.PostExit) {
                                tween(
                                    durationMillis = ContainerTransformTokens.OpenMillis,
                                    easing = ContainerTransformTokens.OpenEasing,
                                )
                            } else {
                                tween(
                                    durationMillis = ContainerTransformTokens.CloseMillis,
                                    easing = ContainerTransformTokens.CloseEasing,
                                )
                            }
                        },
                        label = "TransitionBlurProgress",
                    ) { state ->
                        if (state == EnterExitState.PostExit) 1f else 0f
                    }
                } else {
                    null
                }
            val blurModifier =
                if (blurProgress != null) {
                    Modifier.graphicsLayer {
                        val isPopping = ContainerTransformRegistry.isPopping(entryId)
                        val progress = blurProgress.value
                        val radiusPx = progress * maxBlurPx
                        renderEffect =
                            if (!isPopping && progress > 0.01f && radiusPx > 0.5f) {
                                BlurEffectCache.element(radiusPx)
                            } else {
                                null
                            }
                    }
                } else {
                    Modifier
                }

            if (key != null) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(blurModifier)
                            .containerTransformTarget(key),
                ) {
                    content(backStackEntry)
                }
            } else if (blurProgress != null) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(blurModifier),
                ) {
                    content(backStackEntry)
                }
            } else {
                content(backStackEntry)
            }
        }
    }
}
