/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package moe.rukamori.archivetune.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import moe.rukamori.archivetune.designsystem.R
import moe.rukamori.archivetune.ui.haptics.LocalYumaHaptics
import moe.rukamori.archivetune.ui.theme.LocalAccentFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.YumaMotion

private val MenuCornerRadius = 24.dp
private val MenuBorderWidth = 0.5.dp
private val MenuHorizontalPadding = 16.dp
private val MenuVerticalPadding = 14.dp
private val CloseButtonSize = 28.dp
private val CloseIconSize = 18.dp
private const val ClosedScale = 0.92f
private const val VisibilityThreshold = 0.01f

@Composable
fun YumaMorphMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = YumaMotion.morphSpec(),
        label = "yumaMorphMenuProgress",
    )

    if (!expanded && progress <= VisibilityThreshold) return

    val haptics = LocalYumaHaptics.current
    val yumaColors = LocalYumaColors.current
    val accentFontFamily = LocalAccentFontFamily.current
    val menuShape = remember { RoundedCornerShape(MenuCornerRadius) }
    val closeInteractionSource = remember { MutableInteractionSource() }

    Popup(
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = true,
            clippingEnabled = true,
        ),
    ) {
        Column(
            modifier = modifier
                .width(228.dp)
                .graphicsLayer {
                    val scale = lerp(ClosedScale, 1f, progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                .clip(menuShape)
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    shape = menuShape,
                )
                .border(
                    width = MenuBorderWidth,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    shape = menuShape,
                )
                .padding(
                    horizontal = MenuHorizontalPadding,
                    vertical = MenuVerticalPadding,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = accentFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = yumaColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Box(
                    modifier = Modifier
                        .size(CloseButtonSize)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = closeInteractionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                haptics.click()
                                onDismissRequest()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                        tint = yumaColors.textSecondary,
                        modifier = Modifier.size(CloseIconSize),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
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
        YumaMorphMenu(
            expanded = true,
            onDismissRequest = {},
            title = "Sort options",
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
