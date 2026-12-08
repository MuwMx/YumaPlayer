/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import android.view.WindowManager
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

object YumaSheetTokens {
    const val MaxHeightFraction = 0.86f
    val TopClearance = 12.dp
    val HorizontalMargin = 16.dp
    val ContentHorizontalPadding = 20.dp
    val ContentTopPadding = 16.dp
    val ContentBottomPadding = 20.dp
    val HandleWidth = 40.dp
    val HandleHeight = 4.dp
    val HandleBottomPadding = 12.dp
    val DismissExtraClearance = 24.dp
    const val ScrimMaxAlpha = 0.55f
    const val DismissDragFraction = 0.35f
    const val DismissVelocityPx = 1200f
}

private const val SheetOffscreenFallbackPx = 10_000f

@Composable
fun YumaPopupSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    showDragHandle: Boolean = true,
    onProgressProviderChanged: (((() -> Float)) -> Unit)? = null,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var isMounted by remember { mutableStateOf(visible) }
    if (visible && !isMounted) {
        isMounted = true
    }

    if (!isMounted) return

    val scope = rememberCoroutineScope()

    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val extraClearancePx = with(density) { YumaSheetTokens.DismissExtraClearance.toPx() }

    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var hasInitializedEnter by remember { mutableStateOf(false) }
    val offsetY = remember { Animatable(0f) }

    val progressProvider: () -> Float = remember {
        {
            if (sheetHeightPx <= 0f || (!hasInitializedEnter && visible)) {
                0f
            } else {
                (1f - (offsetY.value / sheetHeightPx)).coerceIn(0f, 1f)
            }
        }
    }

    DisposableEffect(onProgressProviderChanged) {
        onProgressProviderChanged?.invoke(progressProvider)
        onDispose {
            onProgressProviderChanged?.invoke { 0f }
        }
    }

    LaunchedEffect(visible, sheetHeightPx) {
        val animSpec = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )
        val offscreenY = sheetHeightPx + navBarBottomPx + extraClearancePx
        if (visible) {
            if (sheetHeightPx <= 0f) return@LaunchedEffect
            if (!hasInitializedEnter) {
                offsetY.snapTo(offscreenY)
                hasInitializedEnter = true
            }
            offsetY.animateTo(0f, animSpec)
        } else {
            if (sheetHeightPx > 0f && hasInitializedEnter) {
                offsetY.animateTo(offscreenY, animSpec)
            }
            hasInitializedEnter = false
            isMounted = false
            onDismissFinished?.invoke()
        }
    }

    BackHandler(enabled = visible) {
        onDismiss()
    }

    fun settleOrDismiss(velocityY: Float) {
        if (!visible || sheetHeightPx <= 0f) return
        val shouldDismiss =
            offsetY.value > sheetHeightPx * YumaSheetTokens.DismissDragFraction ||
                (velocityY > YumaSheetTokens.DismissVelocityPx && offsetY.value > 0f)
        if (shouldDismiss) {
            onDismiss()
        } else {
            scope.launch {
                offsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
    }

    val nestedScrollConnection = remember(visible) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || !visible || offsetY.value <= 0f) {
                    return Offset.Zero
                }
                val newOffset = (offsetY.value + available.y).coerceAtLeast(0f)
                val consumedY = newOffset - offsetY.value
                scope.launch { offsetY.snapTo(newOffset) }
                return Offset(0f, consumedY)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput || !visible || available.y <= 0f) {
                    return Offset.Zero
                }
                val newOffset = (offsetY.value + available.y).coerceAtLeast(0f)
                val consumedY = newOffset - offsetY.value
                scope.launch { offsetY.snapTo(newOffset) }
                return Offset(0f, consumedY)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!visible || offsetY.value <= 0f) return Velocity.Zero
                settleOrDismiss(available.y)
                return Velocity(0f, available.y)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!visible || offsetY.value <= 0f) return Velocity.Zero
                settleOrDismiss(available.y)
                return Velocity(0f, available.y)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { window ->
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
        }

        Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val alpha = (YumaSheetTokens.ScrimMaxAlpha * progressProvider()).coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(Color.Black.copy(alpha = alpha))
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val maxSheetHeight = minOf(
                maxHeight * YumaSheetTokens.MaxHeightFraction,
                (maxHeight - statusBarTop - YumaSheetTokens.TopClearance).coerceAtLeast(120.dp),
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = YumaSheetTokens.HorizontalMargin)
                    .heightIn(max = maxSheetHeight)
                    .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                    .graphicsLayer {
                        translationY = if (!hasInitializedEnter && visible) {
                            SheetOffscreenFallbackPx
                        } else {
                            offsetY.value
                        }
                    }
                    .nestedScroll(nestedScrollConnection)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            if (!visible || sheetHeightPx <= 0f) return@rememberDraggableState
                            scope.launch {
                                offsetY.snapTo((offsetY.value + delta).coerceAtLeast(0f))
                            }
                        },
                        onDragStopped = { velocity ->
                            settleOrDismiss(velocity)
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(SettingsDimensions.BottomSheetCornerRadius),
                color = containerColor,
                contentColor = contentColor,
                border = BorderStroke(
                    width = SettingsDimensions.GlassBorderThickness,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                ),
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = YumaSheetTokens.ContentHorizontalPadding,
                            end = YumaSheetTokens.ContentHorizontalPadding,
                            top = YumaSheetTokens.ContentTopPadding,
                            bottom = YumaSheetTokens.ContentBottomPadding,
                        ),
                ) {
                    if (showDragHandle) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = YumaSheetTokens.HandleBottomPadding)
                                .size(
                                    width = YumaSheetTokens.HandleWidth,
                                    height = YumaSheetTokens.HandleHeight,
                                )
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        content = content,
                    )
                }
            }
        }
        }
    }
}
