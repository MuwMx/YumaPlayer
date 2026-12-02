/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import dev.chrisbanes.haze.hazeSource
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AppBarHeight
import moe.rukamori.archivetune.constants.BlurNavBarKey
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.ui.scaffold.HeaderHazeBackdrop
import moe.rukamori.archivetune.ui.settings.SettingsAnimations
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
fun rememberCollapseProgress(
    listState: LazyListState,
    enterThreshold: Dp = 24.dp,
    exitThreshold: Dp = 6.dp,
): State<Float> {
    val density = LocalDensity.current
    val enterPx = remember(density, enterThreshold) { with(density) { enterThreshold.toPx() } }
    val exitPx = remember(density, exitThreshold) { with(density) { exitThreshold.toPx() } }
    val animationsDisabled = LocalAnimationsDisabled.current

    var isCollapsed by remember(listState) {
        mutableStateOf(
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset >= enterPx,
        )
    }

    LaunchedEffect(listState, enterPx, exitPx) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                isCollapsed = when {
                    index > 0 -> true
                    !isCollapsed -> offset >= enterPx
                    else -> offset > exitPx
                }
            }
    }

    return animateFloatAsState(
        targetValue = if (isCollapsed) 1f else 0f,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            spring(dampingRatio = 0.62f, stiffness = 320f)
        },
        label = "yumaCollapseProgress",
    )
}

@Composable
fun rememberCollapseProgress(
    scrollState: ScrollState,
    enterThreshold: Dp = 24.dp,
    exitThreshold: Dp = 6.dp,
): State<Float> {
    val density = LocalDensity.current
    val enterPx = remember(density, enterThreshold) { with(density) { enterThreshold.toPx() } }
    val exitPx = remember(density, exitThreshold) { with(density) { exitThreshold.toPx() } }
    val animationsDisabled = LocalAnimationsDisabled.current

    var isCollapsed by remember(scrollState) {
        mutableStateOf(scrollState.value >= enterPx)
    }

    LaunchedEffect(scrollState, enterPx, exitPx) {
        snapshotFlow { scrollState.value }
            .collect { offset ->
                isCollapsed = if (!isCollapsed) {
                    offset >= enterPx
                } else {
                    offset > exitPx
                }
            }
    }

    return animateFloatAsState(
        targetValue = if (isCollapsed) 1f else 0f,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            spring(dampingRatio = 0.72f, stiffness = 360f)
        },
        label = "yumaCollapseProgress",
    )
}

@Composable
fun rememberCollapseProgress(
    gridState: LazyGridState,
    enterThreshold: Dp = 24.dp,
    exitThreshold: Dp = 6.dp,
): State<Float> {
    val density = LocalDensity.current
    val enterPx = remember(density, enterThreshold) { with(density) { enterThreshold.toPx() } }
    val exitPx = remember(density, exitThreshold) { with(density) { exitThreshold.toPx() } }
    val animationsDisabled = LocalAnimationsDisabled.current

    var isCollapsed by remember(gridState) {
        mutableStateOf(
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset >= enterPx,
        )
    }

    LaunchedEffect(gridState, enterPx, exitPx) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                isCollapsed = when {
                    index > 0 -> true
                    !isCollapsed -> offset >= enterPx
                    else -> offset > exitPx
                }
            }
    }

    return animateFloatAsState(
        targetValue = if (isCollapsed) 1f else 0f,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            spring(dampingRatio = 0.72f, stiffness = 360f)
        },
        label = "yumaCollapseProgress",
    )
}

@Composable
fun YumaBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .yumaClickable(
                pressedScale = SettingsAnimations.PressScale,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer(scaleX = -1f),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun YumaTopBarTitle(
    visible: Boolean,
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (animationsDisabled) {
            EnterTransition.None
        } else {
            fadeIn(animationSpec = tween(durationMillis = 220)) +
                    slideInVertically(
                        animationSpec = tween(durationMillis = 220),
                        initialOffsetY = { it / 4 },
                    )
        },
        exit = if (animationsDisabled) {
            ExitTransition.None
        } else {
            fadeOut(animationSpec = tween(durationMillis = 180)) +
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 180),
                        targetOffsetY = { it / 4 },
                    )
        },
    ) {
        Text(
            text = text,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun YumaCollapsingScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onBackLongClick: (() -> Unit)? = null,
    progressProvider: () -> Float = { 0f },
    actions: @Composable RowScope.() -> Unit = {},
    searchBar: (@Composable () -> Unit)? = null,
    subHeader: (@Composable () -> Unit)? = null,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    YumaCollapsingScaffoldInternal(
        titleContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        onBack = onBack,
        onBackLongClick = onBackLongClick,
        progressProvider = progressProvider,
        actions = actions,
        searchBar = searchBar,
        subHeader = subHeader,
        snackbarHost = snackbarHost,
        externalHazeState = null,
        content = content,
    )
}

@Composable
internal fun YumaCollapsingScaffoldInternal(
    titleContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onBackLongClick: (() -> Unit)? = null,
    progressProvider: () -> Float = { 0f },
    actions: @Composable RowScope.() -> Unit = {},
    searchBar: (@Composable () -> Unit)? = null,
    subHeader: (@Composable () -> Unit)? = null,
    snackbarHost: @Composable () -> Unit = {},
    externalHazeState: HazeState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val internalHazeState = remember { HazeState() }
    val hazeState = externalHazeState ?: internalHazeState
    val applyContentHazeSource = externalHazeState == null
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val (blurNavBar) = rememberPreference(BlurNavBarKey, true)
    val (pureBlack) = rememberPreference(PureBlackKey, false)
    val animationsDisabled = LocalAnimationsDisabled.current

    val canElementBlur = blurNavBar &&
        !disableBlur &&
        !animationsDisabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val surfaceColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val horizontalPaddingPx = with(density) { SettingsDimensions.ScreenHorizontalPadding.toPx() }
    val appBarHeightPx = with(density) { AppBarHeight.toPx() }
    val backButtonSizePx = with(density) { 36.dp.toPx() }
    val backTitleGapPx = with(density) { 12.dp.toPx() }
    val titleClearancePx = with(density) { 8.dp.toPx() }
    val titleBottomSpacingPx = with(density) { 12.dp.roundToPx() }
    val targetScale = 20f / 32f

    SubcomposeLayout(modifier = modifier.fillMaxSize()) { constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val topBarPlaceables = subcompose("topBar") {
            if (searchBar != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                ) {
                    searchBar()
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(AppBarHeight)
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onBack != null) {
                        YumaBackButton(
                            onClick = onBack,
                            onLongClick = onBackLongClick,
                        )
                    }
                }
            }
        }.map { it.measure(looseConstraints) }

        val topBarHeightPx = topBarPlaceables.maxOfOrNull { it.height } ?: 0
        val statusBarTopPx = (topBarHeightPx - appBarHeightPx).coerceAtLeast(0f)

        val actionsPlaceables = if (searchBar == null) {
            subcompose("actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }.map { it.measure(looseConstraints) }
        } else {
            emptyList()
        }
        val actionsWidthPx = actionsPlaceables.maxOfOrNull { it.width } ?: 0

        val subHeaderPlaceables = if (subHeader != null) {
            subcompose("subHeader") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    subHeader()
                }
            }.map { it.measure(looseConstraints) }
        } else {
            emptyList()
        }
        val subHeaderHeightPx = subHeaderPlaceables.maxOfOrNull { it.height } ?: 0

        val expandedY = topBarHeightPx.toFloat()
        val collapsedX = if (onBack != null) {
            horizontalPaddingPx + backButtonSizePx + backTitleGapPx
        } else {
            horizontalPaddingPx
        }

        val titlePlaceables = if (searchBar == null) {
            val actionsStartX = constraints.maxWidth - horizontalPaddingPx - actionsWidthPx
            val availableCollapsedWidth = (actionsStartX - titleClearancePx - collapsedX).coerceAtLeast(0f)
            val maxExpandedWidth = (constraints.maxWidth - horizontalPaddingPx - horizontalPaddingPx).coerceAtLeast(0f)
            val titleMaxWidthPx = minOf(maxExpandedWidth, availableCollapsedWidth / targetScale)
                .toInt()
                .coerceAtLeast(0)
            val titleConstraints = looseConstraints.copy(maxWidth = titleMaxWidthPx)

            subcompose("title") {
                ProvideTextStyle(
                    value = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    titleContent()
                }
            }.map { it.measure(titleConstraints) }
        } else {
            emptyList()
        }

        val titleHeightPx = titlePlaceables.maxOfOrNull { it.height } ?: 0
        val titleSlotHeightPx = if (searchBar == null) titleHeightPx + titleBottomSpacingPx else 0
        val titleTravelPx = titleSlotHeightPx.toFloat()
        val collapsedY = statusBarTopPx + (appBarHeightPx - titleHeightPx) / 2f

        val expandedHeaderHeightPx = topBarHeightPx + titleSlotHeightPx + subHeaderHeightPx
        val collapsedBackdropHeightPx = topBarHeightPx + subHeaderHeightPx
        val expandedHeaderHeightDp = with(density) { expandedHeaderHeightPx.toDp() }
        val collapsedBackdropHeightDp = with(density) { collapsedBackdropHeightPx.toDp() }

        val contentPadding = PaddingValues(top = expandedHeaderHeightDp)

        val contentPlaceables = subcompose("content") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .let { if (applyContentHazeSource) it.hazeSource(hazeState) else it },
            ) {
                content(contentPadding)
            }
        }.map { it.measure(constraints) }

        val backdropPlaceables = subcompose("backdrop") {
            HeaderHazeBackdrop(
                progress = progressProvider,
                hazeState = hazeState,
                hasCollapsibleHeader = false,
                pureBlack = pureBlack,
                height = collapsedBackdropHeightDp,
                alwaysShowFallback = true,
                surfaceColor = surfaceColor,
            )
        }.map { it.measure(looseConstraints) }

        val snackbarPlaceables = subcompose("snackbar") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                snackbarHost()
            }
        }.map { it.measure(looseConstraints) }

        layout(constraints.maxWidth, constraints.maxHeight) {
            contentPlaceables.forEach { it.placeRelative(0, 0) }
            backdropPlaceables.forEach { it.placeRelative(0, 0) }
            topBarPlaceables.forEach { it.placeRelative(0, 0) }
            actionsPlaceables.forEach { placeable ->
                val actionsX = (constraints.maxWidth - horizontalPaddingPx - placeable.width).roundToInt()
                val actionsY = (statusBarTopPx + (appBarHeightPx - placeable.height) / 2f).roundToInt()
                placeable.placeRelative(actionsX, actionsY)
            }
            titlePlaceables.forEach { placeable ->
                placeable.placeRelativeWithLayer(
                    x = horizontalPaddingPx.roundToInt(),
                    y = expandedY.roundToInt(),
                ) {
                    val p = progressProvider().coerceIn(0f, 1f)
                    translationX = lerp(0f, collapsedX - horizontalPaddingPx, p)
                    translationY = lerp(0f, collapsedY - expandedY, p)
                    val scale = lerp(1f, targetScale, p)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    renderEffect = if (canElementBlur) {
                        val midBlur = sin(p * PI).toFloat()
                        val quantised = ((midBlur * 10f) / 3f).toInt() * 3
                        if (quantised > 0) BlurEffectCache.get(quantised.toFloat()) else null
                    } else {
                        null
                    }
                }
            }
            subHeaderPlaceables.forEach { placeable ->
                placeable.placeRelativeWithLayer(0, topBarHeightPx + titleSlotHeightPx) {
                    val p = progressProvider().coerceIn(0f, 1f)
                    translationY = -p * titleTravelPx
                }
            }
            snackbarPlaceables.forEach { placeable ->
                placeable.placeRelative(0, constraints.maxHeight - placeable.height)
            }
        }
    }
}
