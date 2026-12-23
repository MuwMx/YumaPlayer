/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalAnimationsDisabled

@Composable
fun rememberCollapseProgress(
    listState: LazyListState,
    enterThreshold: Dp = 10.dp,
    exitThreshold: Dp = 2.dp,
    animationSpec: FiniteAnimationSpec<Float>? = null,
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
        animationSpec =
            animationSpec ?: if (animationsDisabled) {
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
    enterThreshold: Dp = 10.dp,
    exitThreshold: Dp = 2.dp,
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
    enterThreshold: Dp = 10.dp,
    exitThreshold: Dp = 2.dp,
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
