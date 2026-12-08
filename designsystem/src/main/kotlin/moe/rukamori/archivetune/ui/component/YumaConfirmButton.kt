/* YumaPlayer (2026) | Original work by MuwMix | GPL-3.0 License */

package moe.rukamori.archivetune.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.designsystem.R
import moe.rukamori.archivetune.ui.haptics.LocalYumaHaptics
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalDisableAnimations
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.YumaMotion

enum class YumaConfirmPhase { Idle, Confirm, Busy, Done }

private val ButtonHeight = 40.dp
private val PillShape = RoundedCornerShape(20.dp)
private val IdleBorderWidth = 1.dp
private val HorizontalPadding = 16.dp
private val ActionGap = 8.dp
private val IndicatorSize = 16.dp
private const val DONE_RESET_DELAY_MS = 1500L
private const val DISABLED_ALPHA = 0.38f

@Composable
fun YumaConfirmButton(
    idleLabel: String,
    confirmLabel: String,
    cancelLabel: String,
    busyLabel: String,
    doneLabel: String,
    onConfirm: suspend () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var phase by remember { mutableStateOf(YumaConfirmPhase.Idle) }
    val scope = rememberCoroutineScope()
    val haptics = LocalYumaHaptics.current
    val disableAnimations = LocalDisableAnimations.current
    val colorScheme = MaterialTheme.colorScheme

    LaunchedEffect(phase) {
        if (phase == YumaConfirmPhase.Done) {
            delay(DONE_RESET_DELAY_MS)
            phase = YumaConfirmPhase.Idle
        }
    }

    Box(
        modifier = modifier.animateContentSize(animationSpec = YumaMotion.morphSpec()),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                if (disableAnimations) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(150)) togetherWith fadeOut(tween(120))
            },
            label = "yumaConfirmPhase",
        ) { currentPhase ->
            when (currentPhase) {
                YumaConfirmPhase.Idle -> {
                    val alpha = if (enabled) 1f else DISABLED_ALPHA
                    ConfirmPill(
                        label = idleLabel,
                        textColor = colorScheme.onSurface.copy(alpha = alpha),
                        backgroundColor = Color.Transparent,
                        borderColor = colorScheme.outline.copy(alpha = alpha),
                        enabled = enabled,
                        onClick = { haptics.click(); phase = YumaConfirmPhase.Confirm },
                    )
                }
                YumaConfirmPhase.Confirm -> Row(
                    horizontalArrangement = Arrangement.spacedBy(ActionGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConfirmPill(
                        label = cancelLabel,
                        textColor = colorScheme.onSurfaceVariant,
                        backgroundColor = colorScheme.surfaceContainerHighest,
                        onClick = { haptics.reject(); phase = YumaConfirmPhase.Idle },
                    )
                    ConfirmPill(
                        label = confirmLabel,
                        textColor = colorScheme.onError,
                        backgroundColor = colorScheme.error,
                        bold = true,
                        onClick = {
                            haptics.confirm()
                            phase = YumaConfirmPhase.Busy
                            scope.launch {
                                try {
                                    onConfirm()
                                    phase = YumaConfirmPhase.Done
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    phase = YumaConfirmPhase.Idle
                                }
                            }
                        },
                    )
                }
                YumaConfirmPhase.Busy -> ConfirmPill(
                    label = busyLabel,
                    textColor = colorScheme.onSurface,
                    backgroundColor = colorScheme.surfaceContainerHigh,
                    leading = {
                        CircularProgressIndicator(
                            modifier = Modifier.size(IndicatorSize),
                            strokeWidth = 2.dp,
                            color = colorScheme.primary,
                            trackColor = Color.Transparent,
                        )
                    },
                )
                YumaConfirmPhase.Done -> ConfirmPill(
                    label = doneLabel,
                    textColor = colorScheme.onPrimaryContainer,
                    backgroundColor = colorScheme.primaryContainer,
                    bold = true,
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(IndicatorSize),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ConfirmPill(
    label: String,
    textColor: Color,
    backgroundColor: Color,
    borderColor: Color? = null,
    bold: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
) {
    val pillModifier = Modifier
        .height(ButtonHeight)
        .clip(PillShape)
        .let { if (backgroundColor != Color.Transparent) it.background(backgroundColor, PillShape) else it }
        .let { if (borderColor != null) it.border(IdleBorderWidth, borderColor, PillShape) else it }
        .let {
            if (onClick == null) it
            else it.clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick)
        }
        .padding(horizontal = HorizontalPadding)

    Row(
        modifier = pillModifier,
        horizontalArrangement = Arrangement.spacedBy(ActionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) leading()
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@ThemePreviews
@Composable
private fun YumaConfirmButtonPreview() {
    TestThemeWrapper {
        Box(modifier = Modifier.padding(SettingsDimensions.ScreenHorizontalPadding)) {
            YumaConfirmButton("Clear cache", "Delete", "Cancel", "Clearing…", "Cleared", onConfirm = {})
        }
    }
}
