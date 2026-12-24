/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard

@Composable
fun YumaChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) {
            SettingsDimensions.YumaChipSelectedCornerRadius
        } else {
            SettingsDimensions.YumaChipUnselectedCornerRadius
        },
        animationSpec = if (animationsDisabled) {
            snap()
        } else {
            spring(
                dampingRatio = SettingsAnimations.ChipMorphDampingRatio,
                stiffness = SettingsAnimations.ChipMorphStiffness,
            )
        },
        label = "yumaChipCornerRadius",
    )
    val shape = RoundedCornerShape(cornerRadius)

    val yumaColors = LocalYumaColors.current
    val contentColor = if (selected) {
        yumaColors.chipSelectedContent
    } else {
        yumaColors.chipUnselectedContent
    }

    val containerModifier = modifier
        .height(SettingsDimensions.YumaChipHeight)
        .yumaClickable(onClick = onClick)
        .let { clickableModifier ->
            if (selected) {
                clickableModifier
                    .clip(shape)
                    .background(yumaColors.chipSelectedBackground, shape)
            } else {
                clickableModifier.yumaGlassCard(
                    shape = shape,
                    backgroundColor = yumaColors.chipUnselectedBackground,
                    borderColor = yumaColors.chipUnselectedBorder,
                )
            }
        }

    Row(
        modifier = containerModifier.padding(horizontal = SettingsDimensions.YumaChipPaddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.YumaChipIconSpacing, Alignment.CenterHorizontally),
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                leadingIcon()
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (trailingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                trailingIcon()
            }
        }
    }
}

@ThemePreviews
@Composable
private fun YumaChipPreview() {
    TestThemeWrapper {
        Row(
            modifier = Modifier.padding(SettingsDimensions.ScreenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.YumaCategorySpacing),
        ) {
            YumaChip(
                label = "Playlists",
                selected = true,
                onClick = {},
            )
            YumaChip(
                label = "Albums",
                selected = false,
                onClick = {},
            )
            YumaChip(
                label = "Artists",
                selected = false,
                onClick = {},
            )
        }
    }
}
