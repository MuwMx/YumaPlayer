/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.TestThemeWrapper
import re.muwmix.yuma.ui.theme.ThemePreviews
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun YumaAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val tokens = LocalYumaDesignTokens.current
        val dialogRadiusDp = (tokens.cornerRadiusDp * (SettingsDimensions.DialogCornerRadius.value / 16f)).coerceAtMost(32f)
        val dialogShape = rememberYumaCardShape(
            tokens = tokens,
            radiusOverrideDp = dialogRadiusDp,
        )
        val sheetBg = LocalYumaColors.current.sheetBackground
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val pixelTopHighlight = Color.White.copy(alpha = if (isDark) 0.10f else 0.22f)
        val borderColor = LocalYumaColors.current.glassBorder.let {
            it.copy(alpha = (it.alpha * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f))
        }
        val borderWidth = if (tokens.borderWidthDp != 1f) {
            (tokens.borderWidthDp * 0.7f).dp
        } else {
            SettingsDimensions.GlassBorderThickness
        }
        Surface(
            modifier = modifier
                .padding(horizontal = SettingsDimensions.DialogHorizontalMargin)
                .widthIn(max = SettingsDimensions.DialogMaxWidth)
                .fillMaxWidth()
                .yumaHardShadow(shape = dialogShape, enabled = tokens.hardShadowEnabled)
                .then(
                    if (tokens.pixelCornersEnabled) {
                        Modifier.yumaPixelSurface(
                            backgroundColor = sheetBg,
                            borderColor = borderColor,
                            borderWidth = borderWidth,
                            cornerRadiusDp = dialogRadiusDp,
                            topHighlightColor = pixelTopHighlight,
                            tokens = tokens,
                        )
                    } else {
                        Modifier
                    },
                ),
            shape = dialogShape,
            color = if (tokens.pixelCornersEnabled) Color.Transparent else sheetBg,
            border = if (!tokens.pixelCornersEnabled && borderWidth > 0.dp && borderColor.alpha > 0f) {
                BorderStroke(width = borderWidth, color = borderColor)
            } else {
                null
            },
            tonalElevation = 0.dp,
        ) {
            CompositionLocalProvider(LocalYumaSurfaceColor provides sheetBg) {
                Column(
                    modifier = Modifier.padding(SettingsDimensions.DialogContentPadding),
                ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (title != null || text != null) 16.dp else 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.secondary,
                        ) {
                            icon()
                        }
                    }
                }

                if (title != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (text != null) 16.dp else 24.dp),
                        contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart,
                    ) {
                        ProvideTextStyle(
                            value = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = LocalAccentFontFamily.current,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            title()
                        }
                    }
                }

                if (text != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 24.dp),
                    ) {
                        ProvideTextStyle(
                            value = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) {
                            text()
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun YumaAlertDialogPreview() {
    TestThemeWrapper {
        YumaAlertDialog(
            onDismissRequest = {},
            title = { Text("Delete playlist?") },
            text = { Text("This action cannot be undone.") },
            dismissButton = {
                YumaButton(
                    onClick = {},
                    variant = YumaButtonVariant.Secondary,
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                YumaButton(
                    onClick = {},
                    variant = YumaButtonVariant.Destructive,
                ) {
                    Text("Delete")
                }
            },
        )
    }
}
