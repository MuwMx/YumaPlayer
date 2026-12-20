/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.scaffold

import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.constants.DisableBlurKey
import re.muwmix.yuma.ui.component.glass.GlassPillBackground
import re.muwmix.yuma.ui.component.glass.GlassState
import re.muwmix.yuma.ui.component.glass.LocalGlassConfig
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.utils.rememberPreference

private val PillShape = RoundedCornerShape(50)
private val PillEnterOffset = 28.dp
private val PillExitOffset = 24.dp
private const val PillMaxWidthDp = 420

@Composable
internal fun YumaSnackbarPillHost(
    hostState: SnackbarHostState,
    glassState: GlassState?,
    blurRadius: Float,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
) {
    val currentSnackbarData = hostState.currentSnackbarData
    val accessibilityManager = LocalAccessibilityManager.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val density = LocalDensity.current
    val enterOffsetPx = with(density) { PillEnterOffset.toPx() }
    val exitOffsetPx = with(density) { PillExitOffset.toPx() }

    LaunchedEffect(currentSnackbarData) {
        if (currentSnackbarData != null) {
            val duration = currentSnackbarData.visuals.duration.toMillis(
                hasAction = currentSnackbarData.visuals.actionLabel != null,
                accessibilityManager = accessibilityManager,
            )
            delay(duration)
            currentSnackbarData.dismiss()
        }
    }

    var renderedData by remember { mutableStateOf(currentSnackbarData) }
    var isExiting by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(currentSnackbarData, animationsDisabled) {
        if (currentSnackbarData != null) {
            if (animationsDisabled) {
                isExiting = false
                renderedData = currentSnackbarData
                progress.snapTo(1f)
                return@LaunchedEffect
            }
            if (renderedData != null && renderedData !== currentSnackbarData) {
                isExiting = true
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 120),
                )
            }
            isExiting = false
            renderedData = currentSnackbarData
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 380f),
            )
        } else if (renderedData != null) {
            if (animationsDisabled) {
                isExiting = false
                progress.snapTo(0f)
                renderedData = null
            } else {
                isExiting = true
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 180),
                )
                renderedData = null
                isExiting = false
            }
        }
    }

    val data = renderedData
    if (data != null) {
        Box(
            modifier = modifier.graphicsLayer {
                val p = progress.value
                transformOrigin = TransformOrigin(0.5f, 0f)
                if (isExiting) {
                    scaleX = lerp(0.9f, 1f, p)
                    scaleY = lerp(0.75f, 1f, p)
                    translationY = -exitOffsetPx * (1f - p)
                    alpha = p.coerceIn(0f, 1f)
                } else {
                    scaleX = lerp(0.86f, 1f, p).coerceAtLeast(0f)
                    scaleY = lerp(0.68f, 1f, p).coerceAtLeast(0f)
                    translationY = -enterOffsetPx * (1f - p)
                    alpha = (p / 0.55f).coerceIn(0f, 1f)
                }
            },
            contentAlignment = Alignment.TopCenter,
        ) {
            YumaSnackbarPill(
                data = data,
                glassState = glassState,
                blurRadius = blurRadius,
                pureBlack = pureBlack,
            )
        }
    }
}

@Composable
private fun YumaSnackbarPill(
    data: SnackbarData,
    glassState: GlassState?,
    blurRadius: Float,
    pureBlack: Boolean,
) {
    val glassConfig = LocalGlassConfig.current
    val (disableBlurPref) = rememberPreference(DisableBlurKey, false)
    val yumaColors = LocalYumaColors.current
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.surface.luminance() < 0.5f

    val isBlurActive = glassState != null &&
        !glassConfig.disableBlur &&
        !disableBlurPref &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseSurface = when {
        pureBlack && isDark -> Color(0xFF141414)
        else -> colorScheme.surfaceContainerHigh
    }
    val contentColor = colorScheme.onSurface
    val borderColor = if (isBlurActive) {
        yumaColors.glassBorder
    } else {
        colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val borderWidth = if (isBlurActive) SettingsDimensions.GlassBorderThickness else 1.dp

    Box(
        modifier = Modifier
            .widthIn(max = PillMaxWidthDp.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss {
                    data.dismiss()
                    true
                }
            }
            .shadow(
                elevation = 8.dp,
                shape = PillShape,
                clip = false,
            )
            .yumaClickable(
                pressedScale = 0.97f,
                onClick = { data.dismiss() },
            )
            .clip(PillShape)
            .then(
                if (isBlurActive) {
                    Modifier
                } else {
                    Modifier.background(baseSurface, PillShape)
                },
            )
            .border(
                width = borderWidth,
                color = borderColor,
                shape = PillShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isBlurActive) {
            GlassPillBackground(
                state = glassState,
                blurRadius = { blurRadius },
                tint = baseSurface.copy(alpha = 0.72f),
                foundationColor = baseSurface.copy(alpha = 0.86f),
                shape = PillShape,
                tileMode = Shader.TileMode.CLAMP,
                bleed = true,
                modifier = Modifier.matchParentSize(),
            )
        }

        Row(
            modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        color = colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
            }

            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )

            data.visuals.actionLabel?.let { actionLabel ->
                Box(
                    modifier = Modifier
                        .yumaClickable(
                            pressedScale = 0.94f,
                            onClick = { data.performAction() },
                        )
                        .clip(RoundedCornerShape(50))
                        .background(colorScheme.primary.copy(alpha = if (isDark) 0.18f else 0.12f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun SnackbarDuration.toMillis(
    hasAction: Boolean,
    accessibilityManager: AccessibilityManager?,
): Long {
    val original = when (this) {
        SnackbarDuration.Indefinite -> Long.MAX_VALUE
        SnackbarDuration.Long -> 10_000L
        SnackbarDuration.Short -> 4_000L
    }
    if (accessibilityManager == null) {
        return original
    }
    return accessibilityManager.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = original,
        containsIcons = true,
        containsText = true,
        containsControls = hasAction,
    )
}
