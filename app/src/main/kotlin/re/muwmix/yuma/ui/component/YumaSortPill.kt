/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.PlaylistSongSortType
import re.muwmix.yuma.constants.PlaylistSortType
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun YumaSortPill(
    sortTypeLabel: String,
    sortDescending: Boolean,
    onSortTypeClick: () -> Unit,
    onSortDescendingToggle: () -> Unit,
    modifier: Modifier = Modifier,
    showSortDirection: Boolean = true,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val rotationState = animateFloatAsState(
        targetValue = if (sortDescending) 0f else 180f,
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            spring(dampingRatio = 0.62f, stiffness = 320f)
        },
        label = "yumaSortPillDirection",
    )

    val hasArtworkSurface = LocalArtworkSurfaceColor.current != null
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val pillRadius = 20f
    val directionRadius = (pillRadius - 4f).coerceAtLeast(0f)
    val pillShape = rememberYumaCardShape(tokens, radiusOverrideDp = pillRadius)
    val directionShape = rememberYumaCardShape(tokens, radiusOverrideDp = directionRadius)
    val pillBackground =
        if (hasArtworkSurface) {
            yumaColors.artworkGlassBackground
        } else {
            yumaColors.glassBackground
        }
    val pillBorder =
        if (hasArtworkSurface) {
            yumaColors.artworkGlassBorder
        } else {
            yumaColors.glassBorder
        }

    Row(
        modifier = modifier
            .height(40.dp)
            .yumaClickable(
                pressedScale = 0.975f,
                onClick = onSortTypeClick,
            )
            .yumaHardShadow(
                shape = pillShape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(
                shape = pillShape,
                backgroundColor = pillBackground,
                borderColor = pillBorder,
            )
            .clip(pillShape)
            .padding(start = 14.dp, end = if (showSortDirection) 4.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = sortTypeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Icon(
                painter = painterResource(R.drawable.expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }

        if (showSortDirection) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .yumaClickable(onClick = onSortDescendingToggle)
                    .then(
                        if (tokens.pixelCornersEnabled) {
                            Modifier.yumaPixelSurface(
                                backgroundColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                    .copy(alpha = 0.65f)
                                    .compositeOver(pillBackground.copy(alpha = 1f)),
                                cornerRadiusDp = directionRadius,
                                tokens = tokens,
                            )
                        } else {
                            Modifier
                                .clip(directionShape)
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                                    shape = directionShape,
                                )
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.expand_more),
                    contentDescription = stringResource(
                        if (sortDescending) {
                            R.string.sort_order_descending
                        } else {
                            R.string.sort_order_ascending
                        },
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotationState.value },
                )
            }
        }
    }
}

@Composable
inline fun <reified T : Enum<T>> YumaSortHeader(
    sortType: T,
    sortDescending: Boolean,
    crossinline onSortTypeChange: (T) -> Unit,
    noinline onSortDescendingChange: (Boolean) -> Unit,
    crossinline sortTypeText: (T) -> Int,
    modifier: Modifier = Modifier,
    showDescending: Boolean? = true,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val allowDescending = when (sortType) {
        is PlaylistSongSortType -> sortType != PlaylistSongSortType.CUSTOM
        is PlaylistSortType -> sortType != PlaylistSortType.CUSTOM
        else -> true
    }
    val showSortDirection = showDescending == true && allowDescending

    Box(modifier = modifier.padding(vertical = 8.dp)) {
        YumaSortPill(
            sortTypeLabel = stringResource(sortTypeText(sortType)),
            sortDescending = sortDescending,
            onSortTypeClick = { menuExpanded = true },
            onSortDescendingToggle = { onSortDescendingChange(!sortDescending) },
            showSortDirection = showSortDirection,
        )

        YumaDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.widthIn(min = 172.dp),
        ) {
            enumValues<T>().forEach { type ->
                YumaDropdownMenuItem(
                    text = stringResource(sortTypeText(type)),
                    selected = sortType == type,
                    onClick = {
                        onSortTypeChange(type)
                        menuExpanded = false
                    },
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun YumaSortPillPreview() {
    TestThemeWrapper {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaSortPill(
                sortTypeLabel = "Date added",
                sortDescending = true,
                onSortTypeClick = {},
                onSortDescendingToggle = {},
            )
            YumaSortPill(
                sortTypeLabel = "Name",
                sortDescending = false,
                onSortTypeClick = {},
                onSortDescendingToggle = {},
            )
        }
    }
}
