/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.component

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
fun YumaDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded

    if (!expandedState.currentState && !expandedState.targetState) return

    val animationsDisabled = LocalAnimationsDisabled.current
    val transition = rememberTransition(expandedState, label = "yumaDropdownMenu")
    val scaleState = transition.animateFloat(
        transitionSpec = {
            if (animationsDisabled) snap() else spring(dampingRatio = 0.62f, stiffness = 320f)
        },
        label = "yumaDropdownScale",
    ) { isExpanded ->
        if (isExpanded) 1f else 0.85f
    }
    val alphaState = transition.animateFloat(
        transitionSpec = {
            if (animationsDisabled) snap() else spring(dampingRatio = 0.8f, stiffness = 420f)
        },
        label = "yumaDropdownAlpha",
    ) { isExpanded ->
        if (isExpanded) 1f else 0f
    }

    var openedAbove by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val positionProvider = remember(offset, density) {
        YumaDropdownPositionProvider(
            contentOffset = offset,
            density = density,
            onOpenedAboveChanged = { openedAbove = it },
        )
    }

    val containerShape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
    val yumaColors = LocalYumaColors.current
    val (pureBlack) = rememberPreference(PureBlackKey, false)
    val baseSurfaceColor = if (pureBlack) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        Column(
            modifier = modifier
                .graphicsLayer {
                    val scale = scaleState.value
                    scaleX = scale
                    scaleY = scale
                    alpha = alphaState.value
                    transformOrigin = if (openedAbove) {
                        TransformOrigin(0.2f, 1f)
                    } else {
                        TransformOrigin(0.2f, 0f)
                    }
                }
                .width(IntrinsicSize.Max)
                .clip(containerShape)
                .background(baseSurfaceColor, containerShape)
                .yumaGlassCard(
                    shape = containerShape,
                    backgroundColor = yumaColors.glassBackground,
                    borderColor = yumaColors.glassBorder,
                )
                .padding(6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

@Composable
fun YumaDropdownMenuItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val itemShape = RoundedCornerShape(SettingsDimensions.LibraryCardRadius)
    val backgroundColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = SettingsDimensions.YumaRowDisabledAlpha)
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .yumaClickable(enabled = enabled, onClick = onClick)
            .clip(itemShape)
            .background(backgroundColor, itemShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (selected) {
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                painter = painterResource(R.drawable.check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private class YumaDropdownPositionProvider(
    private val contentOffset: DpOffset,
    private val density: Density,
    private val onOpenedAboveChanged: (Boolean) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val marginPx = with(density) { 8.dp.roundToPx() }
        val offsetX = with(density) {
            contentOffset.x.roundToPx() * if (layoutDirection == LayoutDirection.Ltr) 1 else -1
        }
        val offsetY = with(density) { contentOffset.y.roundToPx() }

        val preferredX = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.left + offsetX
        } else {
            anchorBounds.right - popupContentSize.width + offsetX
        }
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = preferredX.coerceIn(marginPx, maxX)

        val belowY = anchorBounds.bottom + offsetY
        val aboveY = anchorBounds.top - popupContentSize.height - offsetY
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val spaceBelow = windowSize.height - marginPx - belowY
        val spaceAbove = anchorBounds.top - offsetY - marginPx
        val openAbove = popupContentSize.height > spaceBelow && spaceAbove > spaceBelow
        onOpenedAboveChanged(openAbove)
        val y = if (openAbove) {
            aboveY.coerceIn(marginPx, maxY)
        } else {
            belowY.coerceIn(marginPx, maxY)
        }

        return IntOffset(x, y)
    }
}
