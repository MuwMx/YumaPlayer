/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaGroupedShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Composable
internal fun MenuPlayNextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YumaButton(
        onClick = onClick,
        variant = YumaButtonVariant.Primary,
        modifier = modifier.fillMaxWidth(),
    ) {
        Icon(
            painter = painterResource(R.drawable.playlist_play),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.play_next),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal data class MenuSecondaryTileItem(
    val iconResId: Int,
    val text: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val isLoading: Boolean = false,
    val isError: Boolean = false,
)

@Composable
internal fun MenuSecondaryTileGrid(
    items: List<MenuSecondaryTileItem>,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val gridSpacing = if (tokens.pixelCornersEnabled) 10.dp else SettingsDimensions.SpaceS
    val rows = remember(items) { items.chunked(2) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gridSpacing),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
            ) {
                rowItems.forEach { item ->
                    MenuSecondaryGlassTile(
                        item = item,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun MenuSecondaryGlassTile(
    item: MenuSecondaryTileItem,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.RadiusL.value / 16f)).coerceAtMost(32f),
    )
    val contentColor = when {
        !item.enabled -> colors.textPrimary.copy(alpha = SettingsDimensions.AlphaDisabled)
        item.isError -> MaterialTheme.colorScheme.error
        else -> colors.textPrimary
    }
    val containerColor = if (item.enabled) colors.buttonSecondary else colors.buttonSecondary.copy(alpha = colors.buttonSecondary.alpha * SettingsDimensions.AlphaDisabled)
    val tileBorderColor = if (tokens.pixelCornersEnabled) colors.glassBorder else colors.glassBorder.copy(alpha = 0.35f)

    Column(
        modifier = modifier
            .yumaClickable(
                enabled = item.enabled,
                pressedScale = 0.96f,
                onClick = item.onClick,
            )
            .yumaHardShadow(shape = shape, enabled = tokens.hardShadowEnabled)
            .yumaGlassCard(
                shape = shape,
                backgroundColor = containerColor,
                borderColor = tileBorderColor,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
            )
            .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(shape))
            .padding(horizontal = SettingsDimensions.SpaceM, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (item.isLoading) {
            CircularWavyProgressIndicator(
                modifier = Modifier.size(24.dp),
            )
        } else {
            Icon(
                painter = painterResource(item.iconResId),
                contentDescription = item.text,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = item.text,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun MenuSegmentedGlassRow(
    title: String,
    iconResId: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRotationZ: Float = 0f,
    showArrow: Boolean = true,
    index: Int = 0,
    count: Int = 1,
) {
    val tokens = LocalYumaDesignTokens.current
    val position = remember(index, count) { yumaSegmentPosition(index, count) }
    val shape = rememberYumaGroupedShape(
        position = position,
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
        alwaysSegmented = true,
    )
    val colors = LocalYumaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .yumaClickable(pressedScale = 0.98f, onClick = onClick)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
                segmentPosition = position,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder.copy(alpha = 0.35f),
                strokeWidth = SettingsDimensions.GlassBorderThickness,
                position = position,
            )
            .clip(shape)
            .padding(horizontal = SettingsDimensions.SpaceM, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(id = iconResId),
            contentDescription = null,
            tint = colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowIconAlpha),
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer(rotationZ = iconRotationZ),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showArrow) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowArrowAlpha),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
