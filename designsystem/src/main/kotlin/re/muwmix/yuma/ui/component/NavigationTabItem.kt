/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import re.muwmix.yuma.ui.screens.Screens
import re.muwmix.yuma.ui.theme.yumaCombinedClickable

import re.muwmix.yuma.constants.NavigationTabContentPaddingVertical
import re.muwmix.yuma.constants.NavigationTabIconSize
import re.muwmix.yuma.constants.NavigationTabLabelSize
import re.muwmix.yuma.constants.NavigationTabLabelTopPadding
import re.muwmix.yuma.constants.NavigationTabPressedScale
import re.muwmix.yuma.constants.NavigationTabSelectorInitialScale
import re.muwmix.yuma.constants.NavigationTabSelectorVisibleThreshold
import re.muwmix.yuma.constants.NavigationTabSelectorAlpha
import re.muwmix.yuma.constants.NavigationTabSelectionDurationMs
import re.muwmix.yuma.constants.NavigationTabContentDurationMs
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
) {
    val selectionFactor by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(
            durationMillis = NavigationTabSelectionDurationMs,
            easing = LinearOutSlowInEasing,
        ),
        label = "SelectionFactor",
    )

    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            NavBarColors.iconActive(pureBlack)
        } else {
            NavBarColors.iconInactive(pureBlack)
        },
        animationSpec = tween(durationMillis = NavigationTabContentDurationMs),
        label = "ContentColor",
    )

    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(
                horizontal = NavigationTabSlotPaddingHorizontal,
                vertical = NavigationTabSlotPaddingVertical,
            )
            .clip(CircleShape)
            .yumaCombinedClickable(
                pressedScale = NavigationTabPressedScale,
                onClick = onClick,
                onDoubleClick = onDoubleClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (drawSelector && selectionFactor > NavigationTabSelectorVisibleThreshold) {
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
                        shape = CircleShape,
                    ),
            )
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