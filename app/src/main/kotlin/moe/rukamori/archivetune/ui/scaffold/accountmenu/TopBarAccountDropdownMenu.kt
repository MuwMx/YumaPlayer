/*
 * YumaPlayer (2026) | Original work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.scaffold.accountmenu

import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.glass.GlassPillBackground
import moe.rukamori.archivetune.ui.component.glass.GlassState
import moe.rukamori.archivetune.ui.settings.SettingsDimensions

@Composable
internal fun TopBarAccountDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    glassState: GlassState? = null,
    @Suppress("UNUSED_PARAMETER") blurRadius: Float = SettingsDimensions.BlurRadiusDefault,
    blurNavBar: Boolean = true,
    pureBlack: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return

    val shape = RoundedCornerShape(20.dp)
    val surfaceColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface
    val isGlassActive = blurNavBar && glassState != null
    val menuTitle = stringResource(R.string.more_options)
    val fixedTintAlpha = if (pureBlack) SettingsDimensions.HazePureBlackTintAlpha else SettingsDimensions.HazeDefaultTintAlpha

    val popupBackground = if (isGlassActive) Color.Transparent else surfaceColor
    val popupBorderColor = if (isGlassActive) {
        contentColor.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }

    val density = LocalDensity.current
    val positionProvider = remember(density) { TopEndDropdownPositionProvider(density) }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Box(
            modifier = modifier
                .widthIn(min = 230.dp, max = 290.dp)
                .shadow(SettingsDimensions.BottomSheetShadowElevation, shape)
                .clip(shape)
                .background(popupBackground)
                .border(
                    width = SettingsDimensions.GlassBorderThickness,
                    color = popupBorderColor,
                    shape = shape,
                )
                .semantics { paneTitle = menuTitle },
        ) {
            if (isGlassActive) {
                GlassPillBackground(
                    state = glassState,
                    blurRadius = { SettingsDimensions.BlurRadiusDefault },
                    tint = surfaceColor.copy(alpha = fixedTintAlpha),
                    foundationColor = surfaceColor,
                    shape = shape,
                    tileMode = Shader.TileMode.CLAMP,
                    bleed = true,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                content = content,
            )
        }
    }
}

private class TopEndDropdownPositionProvider(
    private val density: Density,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val marginPx = with(density) { 8.dp.roundToPx() }
        val preferredX = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = preferredX.coerceIn(marginPx, maxX)

        val belowY = anchorBounds.bottom
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val y = belowY.coerceIn(marginPx, maxY)

        return IntOffset(x, y)
    }
}
