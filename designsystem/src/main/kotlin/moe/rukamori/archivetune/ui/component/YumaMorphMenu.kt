/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package moe.rukamori.archivetune.ui.component

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.designsystem.R
import moe.rukamori.archivetune.ui.haptics.LocalYumaHaptics
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalDisableAnimations
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.YumaMotion
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

private val PillCornerRadius = 24.dp
private val HeaderHorizontalPadding = 16.dp
private val HeaderVerticalPadding = 10.dp
private val HeaderIconSize = 18.dp
private val HeaderSpacing = 8.dp
private const val FLASH_PEAK_ALPHA = 0.18f
private const val FLASH_DURATION_MS = 180

@Composable
fun YumaMorphMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val disableAnimations = LocalDisableAnimations.current
    val haptics = LocalYumaHaptics.current
    val yumaColors = LocalYumaColors.current
    val flashColor = MaterialTheme.colorScheme.onSurface

    val cornerRadius by animateDpAsState(
        targetValue = if (expanded) SettingsDimensions.GroupCardCornerRadius else PillCornerRadius,
        animationSpec = YumaMotion.morphSpec(),
        label = "yumaMorphMenuCorner",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = YumaMotion.morphSpec(),
        label = "yumaMorphMenuChevron",
    )

    val flashAlpha = remember { Animatable(0f) }
    var hasMounted by remember { mutableStateOf(false) }

    LaunchedEffect(expanded, disableAnimations) {
        if (!hasMounted) {
            hasMounted = true
            return@LaunchedEffect
        }
        if (disableAnimations) {
            flashAlpha.snapTo(0f)
        } else {
            flashAlpha.snapTo(FLASH_PEAK_ALPHA)
            flashAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = FLASH_DURATION_MS),
            )
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .yumaGlassCard(shape = shape)
            .clip(shape)
            .drawWithCache {
                onDrawWithContent {
                    drawContent()
                    val alpha = flashAlpha.value
                    if (alpha > 0.001f) {
                        drawRect(color = flashColor.copy(alpha = alpha))
                    }
                }
            }
            .animateContentSize(animationSpec = YumaMotion.morphSpec()),
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        val next = !expanded
                        if (next) haptics.toggleOn() else haptics.toggleOff()
                        onExpandedChange(next)
                    },
                )
                .padding(horizontal = HeaderHorizontalPadding, vertical = HeaderVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HeaderSpacing),
        ) {
            if (leadingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides yumaColors.textPrimary) {
                    leadingIcon()
                }
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = yumaColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (expanded) {
                Spacer(modifier = Modifier.weight(1f))
            }

            Icon(
                painter = painterResource(R.drawable.expand_more),
                contentDescription = null,
                tint = yumaColors.textSecondary,
                modifier = Modifier
                    .size(HeaderIconSize)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = HeaderHorizontalPadding,
                        end = HeaderHorizontalPadding,
                        bottom = HeaderVerticalPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun YumaMorphMenuPreview() {
    TestThemeWrapper {
        Column(
            modifier = Modifier.padding(SettingsDimensions.ScreenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            YumaMorphMenu(
                expanded = false,
                onExpandedChange = {},
                label = "Sort options",
            ) {}

            YumaMorphMenu(
                expanded = true,
                onExpandedChange = {},
                label = "Sort options",
            ) {
                Text(
                    text = "Recently added",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalYumaColors.current.textPrimary,
                )
                Text(
                    text = "Title (A-Z)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalYumaColors.current.textSecondary,
                )
            }
        }
    }
}
