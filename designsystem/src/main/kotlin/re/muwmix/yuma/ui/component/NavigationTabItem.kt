/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import re.muwmix.yuma.ui.screens.Screens
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaMotion
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaPixelActiveSurfaceColor
import re.muwmix.yuma.ui.theme.yumaCombinedClickable
import re.muwmix.yuma.ui.theme.yumaPixelSurface

import re.muwmix.yuma.constants.NavigationTabContentPaddingVertical
import re.muwmix.yuma.constants.NavigationTabIconSize
import re.muwmix.yuma.constants.NavigationTabLabelSize
import re.muwmix.yuma.constants.NavigationTabLabelTopPadding
import re.muwmix.yuma.constants.NavigationTabPressedScale
import re.muwmix.yuma.constants.NavigationTabSelectorInitialScale
import re.muwmix.yuma.constants.NavigationTabSelectorVisibleThreshold
import re.muwmix.yuma.constants.NavigationTabSelectorAlpha
import re.muwmix.yuma.constants.NavigationTabSlotPaddingHorizontal
import re.muwmix.yuma.constants.NavigationTabSlotPaddingVertical

@Composable
internal fun RowScope.NavigationTabItem(
    screen: Screens,
    selected: Boolean,
    pureBlack: Boolean,
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    drawSelector: Boolean = false,
    isDragging: Boolean = false,
) {
    val selectionFactor by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = YumaMotion.spatialStandardSpec(),
        label = "SelectionFactor",
    )

    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            NavBarColors.iconActive(pureBlack)
        } else {
            NavBarColors.iconInactive(pureBlack)
        },
        animationSpec = YumaMotion.effectsShortSpec(),
        label = "ContentColor",
    )

    val tokens = LocalYumaDesignTokens.current
    val tabShape = if (tokens.pixelCornersEnabled) {
        rememberYumaCardShape(tokens = tokens)
    } else {
        CircleShape
    }

    val doubleTapTimeoutMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
    val lastTap = remember { longArrayOf(0L) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnDoubleClick by rememberUpdatedState(onDoubleClick)
    val handleTap: () -> Unit = {
        val doubleClick = currentOnDoubleClick
        if (doubleClick != null) {
            val now = SystemClock.uptimeMillis()
            if (lastTap[0] != 0L && now - lastTap[0] < doubleTapTimeoutMillis) {
                lastTap[0] = 0L
                doubleClick()
            } else {
                lastTap[0] = now
                currentOnClick()
            }
        } else {
            currentOnClick()
        }
    }

    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(
                horizontal = NavigationTabSlotPaddingHorizontal,
                vertical = NavigationTabSlotPaddingVertical,
            )
            .yumaCombinedClickable(
                pressedScale = NavigationTabPressedScale,
                onClick = handleTap,
            )
            .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(tabShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (drawSelector && !isDragging && selectionFactor > NavigationTabSelectorVisibleThreshold) {
            if (tokens.pixelCornersEnabled) {
                val activeBg = rememberYumaPixelActiveSurfaceColor()
                val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                )
                val outerRadiusDp = tokens.cornerRadiusDp.coerceAtMost(18f)
                val selectorRadiusDp = (outerRadiusDp - 4f).coerceAtLeast(tokens.pixelStepDp)
                val selectorHorizontalInsetDp = maxOf(tokens.borderWidthDp.dp + 1.dp, 2.dp)
                val extraVerticalInsetDp = maxOf(
                    (4.dp - NavigationTabSlotPaddingVertical).coerceAtLeast(0.dp),
                    (tokens.borderWidthDp.dp + 2.dp - NavigationTabSlotPaddingVertical).coerceAtLeast(0.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = selectorHorizontalInsetDp,
                            vertical = extraVerticalInsetDp,
                        )
                        .graphicsLayer {
                            val scale = lerp(NavigationTabSelectorInitialScale, 1.0f, selectionFactor)
                            scaleX = scale
                            scaleY = scale
                            alpha = selectionFactor
                        }
                        .yumaPixelSurface(
                            backgroundColor = activeBg,
                            borderColor = borderColor,
                            borderWidth = tokens.borderWidthDp.dp,
                            cornerRadiusDp = selectorRadiusDp,
                            tokens = tokens,
                        ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scale = lerp(NavigationTabSelectorInitialScale, 1.0f, selectionFactor)
                            scaleX = scale
                            scaleY = scale
                            alpha = selectionFactor
                        }
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = NavigationTabSelectorAlpha),
                            shape = tabShape,
                        ),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = NavigationTabContentPaddingVertical),
        ) {
            Icon(
                painter = painterResource(if (selected) screen.iconIdActive else screen.iconIdInactive),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(NavigationTabIconSize),
            )
            Text(
                text = stringResource(screen.titleId),
                color = contentColor,
                fontSize = NavigationTabLabelSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier.padding(top = NavigationTabLabelTopPadding),
            )
        }
    }
}