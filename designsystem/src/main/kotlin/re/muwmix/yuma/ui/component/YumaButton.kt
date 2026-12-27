/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

enum class YumaButtonVariant {
    Primary,
    Secondary,
    Ghost,
    Destructive,
}

@Composable
fun YumaButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: YumaButtonVariant = YumaButtonVariant.Primary,
    enabled: Boolean = true,
    shape: Shape = rememberYumaCardShape(
        tokens = LocalYumaDesignTokens.current,
        radiusOverrideDp = SettingsDimensions.ButtonCornerRadius.value,
    ),
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = SettingsDimensions.ButtonHorizontalPadding,
        vertical = SettingsDimensions.ButtonVerticalPadding,
    ),
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val baseContainer = when {
        containerColor.isSpecified -> containerColor
        else -> when (variant) {
            YumaButtonVariant.Primary -> yumaColors.chipSelectedBackground
            YumaButtonVariant.Secondary -> yumaColors.buttonSecondary
            YumaButtonVariant.Ghost -> Color.Transparent
            YumaButtonVariant.Destructive -> yumaColors.buttonDestructiveBg
        }
    }
    val baseContent = when {
        contentColor.isSpecified -> contentColor
        else -> when (variant) {
            YumaButtonVariant.Primary -> yumaColors.chipSelectedContent
            YumaButtonVariant.Secondary -> yumaColors.textPrimary
            YumaButtonVariant.Ghost -> yumaColors.textPrimary
            YumaButtonVariant.Destructive -> yumaColors.buttonDestructiveContent
        }
    }

    val resolvedContainer = if (enabled) {
        baseContainer
    } else {
        baseContainer.copy(alpha = baseContainer.alpha * SettingsDimensions.AlphaDisabled)
    }
    val resolvedContent = if (enabled) {
        baseContent
    } else {
        baseContent.copy(alpha = baseContent.alpha * SettingsDimensions.AlphaDisabled)
    }
    val hasFilledContainer = variant != YumaButtonVariant.Ghost && resolvedContainer.alpha > 0f
    val surfaceColor = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surface }
        .copy(alpha = 1f)
    val isStandardOpaqueVariant = variant == YumaButtonVariant.Primary ||
        variant == YumaButtonVariant.Secondary ||
        variant == YumaButtonVariant.Destructive
    val useOpaquePixelBg = tokens.pixelCornersEnabled && hasFilledContainer &&
        (isStandardOpaqueVariant || resolvedContainer.alpha >= 0.99f)
    val pixelBg = if (useOpaquePixelBg) {
        if (resolvedContainer.alpha < 1f) {
            lerp(surfaceColor, resolvedContainer.copy(alpha = 1f), resolvedContainer.alpha).copy(alpha = 1f)
        } else {
            resolvedContainer.copy(alpha = 1f)
        }
    } else {
        resolvedContainer
    }
    val allowHardShadow = enabled && tokens.hardShadowEnabled && hasFilledContainer &&
        (if (tokens.pixelCornersEnabled) useOpaquePixelBg else resolvedContainer.alpha >= 0.99f)

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = SettingsDimensions.ButtonHeight)
            .semantics { role = Role.Button }
            .yumaClickable(
                enabled = enabled,
                pressedScale = SettingsAnimations.PressScale,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .yumaHardShadow(
                shape = shape,
                enabled = allowHardShadow,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .then(
                if (useOpaquePixelBg) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = pixelBg,
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                        ),
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = SettingsDimensions.ButtonCornerRadius.value,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(shape)
                        .background(resolvedContainer, shape)
                        .then(
                            if (hasFilledContainer && tokens.hardShadowEnabled) {
                                Modifier.yumaCoverBorder(shape = shape, tokens = tokens)
                            } else {
                                Modifier
                            },
                        )
                },
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            SettingsDimensions.SpaceS,
            Alignment.CenterHorizontally,
        ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides resolvedContent,
            LocalTextStyle provides MaterialTheme.typography.labelLarge,
        ) {
            content()
        }
    }
}

@Composable
fun YumaIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.Transparent,
    contentColor: Color = LocalContentColor.current,
    shape: Shape = rememberYumaCardShape(
        tokens = LocalYumaDesignTokens.current,
        radiusOverrideDp = SettingsDimensions.ButtonHeight.value / 2f,
    ),
    cornerRadiusDp: Float? = null,
    size: Dp = SettingsDimensions.ButtonHeight,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val tokens = LocalYumaDesignTokens.current
    val resolvedCornerRadiusDp = cornerRadiusDp
        ?: (shape as? re.muwmix.yuma.ui.theme.YumaPixelRectShape)?.topStartDp
        ?: (size.value / 2f)
    val resolvedContainer = if (enabled) {
        containerColor
    } else {
        containerColor.copy(alpha = containerColor.alpha * SettingsDimensions.AlphaDisabled)
    }
    val resolvedContent = if (enabled) {
        contentColor
    } else {
        contentColor.copy(alpha = contentColor.alpha * SettingsDimensions.AlphaDisabled)
    }
    val hasFilledContainer = resolvedContainer.alpha > 0f
    val surfaceColor = LocalYumaSurfaceColor.current
        .takeOrElse { MaterialTheme.colorScheme.surface }
        .copy(alpha = 1f)
    val useOpaquePixelBg = tokens.pixelCornersEnabled && hasFilledContainer
    val pixelBg = if (useOpaquePixelBg) {
        if (resolvedContainer.alpha < 1f) {
            lerp(surfaceColor, resolvedContainer.copy(alpha = 1f), resolvedContainer.alpha).copy(alpha = 1f)
        } else {
            resolvedContainer.copy(alpha = 1f)
        }
    } else {
        resolvedContainer
    }
    val allowHardShadow = enabled && tokens.hardShadowEnabled && hasFilledContainer && resolvedContainer.alpha >= 0.99f

    Box(
        modifier = modifier
            .size(size)
            .semantics { role = Role.Button }
            .yumaClickable(
                enabled = enabled,
                pressedScale = SettingsAnimations.PressScale,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .yumaHardShadow(
                shape = shape,
                enabled = allowHardShadow,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .then(
                if (useOpaquePixelBg) {
                    Modifier.yumaPixelSurface(
                        backgroundColor = pixelBg,
                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = tokens.surfaceBorderAlpha.coerceIn(0f, 1f),
                        ),
                        borderWidth = tokens.borderWidthDp.dp,
                        cornerRadiusDp = resolvedCornerRadiusDp,
                        tokens = tokens,
                    )
                } else {
                    Modifier
                        .clip(shape)
                        .background(resolvedContainer, shape)
                        .then(
                            if (hasFilledContainer && tokens.hardShadowEnabled) {
                                Modifier.yumaCoverBorder(shape = shape, tokens = tokens)
                            } else {
                                Modifier
                            },
                        )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides resolvedContent,
            content = content,
        )
    }
}

@ThemePreviews
@Composable
private fun YumaButtonPreview() {
    TestThemeWrapper {
        Column(
            modifier = Modifier.padding(SettingsDimensions.ScreenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SpaceM),
        ) {
            YumaButton(onClick = {}, variant = YumaButtonVariant.Primary) {
                Text("Primary")
            }
            YumaButton(onClick = {}, variant = YumaButtonVariant.Secondary) {
                Text("Secondary")
            }
            YumaButton(onClick = {}, variant = YumaButtonVariant.Ghost) {
                Text("Ghost")
            }
            YumaButton(onClick = {}, variant = YumaButtonVariant.Destructive) {
                Text("Destructive")
            }
            YumaButton(onClick = {}, enabled = false) {
                Text("Disabled")
            }
            val previewColors = LocalYumaColors.current
            YumaIconButton(
                onClick = {},
                containerColor = previewColors.buttonSecondary,
                contentColor = previewColors.textPrimary,
            ) {
                Text("+", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
