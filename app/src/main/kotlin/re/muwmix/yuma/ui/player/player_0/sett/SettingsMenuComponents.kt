/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.sett

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.LocalMarqueeEnabled
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Composable
fun CompactMenuRow(
    title: String,
    subtitle: String,
    iconResId: Int? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArrow: Boolean = false,
    isActive: Boolean = false,
    activeIconTint: Color = LocalYumaColors.current.textPrimary,
    index: Int = 0,
    count: Int = 1,
) {
    val shape = remember(index, count) {
        val large = SettingsDimensions.SegmentedCornerLarge
        val small = SettingsDimensions.SegmentedCornerSmall
        when {
            count <= 1 -> RoundedCornerShape(large)
            index == 0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomEnd = small, bottomStart = small)
            index == count - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomEnd = large, bottomStart = large)
            else -> RoundedCornerShape(small)
        }
    }
    val position = remember(index, count) { yumaSegmentPosition(index, count) }
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val containerBg = if (isActive) activeIconTint.copy(alpha = 0.15f) else colors.glassBackground

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
                segmentPosition = position,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = containerBg,
                borderColor = if (isActive) activeIconTint.copy(alpha = 0.3f) else colors.glassBorder.copy(alpha = 0.35f),
                strokeWidth = SettingsDimensions.GlassBorderThickness,
                position = position,
            )
            .padding(horizontal = SettingsDimensions.SpaceM, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                Box(
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    contentAlignment = Alignment.Center
                ) {
                    leadingContent()
                }
            } else if (iconResId != null) {
                Icon(
                    painter = painterResource(id = iconResId),
                    contentDescription = title,
                    tint = if (isActive) activeIconTint else colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowIconAlpha),
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (isActive) activeIconTint else colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp
                )
            }
            if (showArrow) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    painter = painterResource(id = R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowArrowAlpha),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun MenuRowButton(
    iconRes: Int,
    timerText: String? = null,
    isActive: Boolean = false,
    vibrantColor: Color = Color.Transparent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val buttonShape = RoundedCornerShape(SettingsDimensions.RadiusL)
    val contentColor = if (isActive) {
        if (vibrantColor.luminance() > 0.5f) Color.Black else Color.White
    } else {
        colors.textPrimary
    }
    val backgroundColor = if (isActive) vibrantColor else MaterialTheme.colorScheme.surfaceContainerHighest
    val borderColor = if (isActive) Color.Transparent else colors.glassBorder.copy(alpha = 0.35f)

    Box(
        modifier = modifier
            .height(48.dp)
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .yumaHardShadow(
                shape = buttonShape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(
                shape = buttonShape,
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isActive && timerText != null) {
            Text(
                text = timerText,
                color = contentColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = if (isActive) contentColor else colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowIconAlpha),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
internal fun MiniBentoTile(
    iconResId: Int,
    title: String,
    statusLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    activeColor: Color = Color.Unspecified,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = remember { RoundedCornerShape(SettingsDimensions.RadiusL) }
    val resolvedAccent = if (activeColor.isSpecified) activeColor else colors.textPrimary
    val backgroundColor = if (isActive) resolvedAccent else colors.glassBackground
    val borderColor = if (isActive) Color.Transparent else colors.glassBorder.copy(alpha = 0.35f)
    val contentColor = if (isActive) {
        if (resolvedAccent.luminance() > 0.5f) Color.Black else Color.White
    } else {
        colors.textPrimary
    }
    val secondaryColor = if (isActive) {
        contentColor.copy(alpha = 0.8f)
    } else {
        colors.textSecondary
    }
    val marqueeEnabled = LocalMarqueeEnabled.current

    Column(
        modifier = modifier
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
            )
            .clip(shape)
            .padding(horizontal = SettingsDimensions.SpaceM, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = iconResId),
                contentDescription = title,
                tint = if (isActive) contentColor else colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowIconAlpha),
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusLabel,
                color = secondaryColor,
                fontFamily = LocalAccentFontFamily.current,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (marqueeEnabled) Modifier.basicMarquee() else Modifier,
            )
        }
        Text(
            text = title,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (marqueeEnabled) Modifier.basicMarquee() else Modifier,
        )
    }
}

@Composable
internal fun MenuQuickActionButton(
    text: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    activeColor: Color = Color.Unspecified,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = remember { RoundedCornerShape(SettingsDimensions.RadiusL) }
    val resolvedAccent = if (activeColor.isSpecified) activeColor else colors.textPrimary
    val backgroundColor = if (isActive) resolvedAccent.copy(alpha = 0.18f) else colors.glassBackground
    val borderColor = if (isActive) resolvedAccent.copy(alpha = 0.35f) else colors.glassBorder.copy(alpha = 0.35f)
    val contentColor = if (isActive) resolvedAccent else colors.textPrimary

    Column(
        modifier = modifier
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
            )
            .clip(shape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                icon()
            }
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SegmentedGlassMenuRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconResId: Int? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    showArrow: Boolean = false,
    isActive: Boolean = false,
    activeIconTint: Color = LocalYumaColors.current.textPrimary,
    index: Int = 0,
    count: Int = 1,
) {
    val shape = remember(index, count) {
        val large = SettingsDimensions.SegmentedCornerLarge
        val small = SettingsDimensions.SegmentedCornerSmall
        when {
            count <= 1 -> RoundedCornerShape(large)
            index == 0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomEnd = small, bottomStart = small)
            index == count - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomEnd = large, bottomStart = large)
            else -> RoundedCornerShape(small)
        }
    }
    val position = remember(index, count) { yumaSegmentPosition(index, count) }
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val containerBg = if (isActive) activeIconTint.copy(alpha = 0.15f) else colors.glassBackground
    val borderColor = if (isActive) activeIconTint.copy(alpha = 0.3f) else colors.glassBorder.copy(alpha = 0.35f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(end = shadowPad, bottom = shadowPad)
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
                backgroundColor = containerBg,
                borderColor = borderColor,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
                position = position,
            )
            .clip(shape)
            .padding(horizontal = SettingsDimensions.SpaceM, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            Box(
                modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                contentAlignment = Alignment.Center,
            ) {
                leadingContent()
            }
        } else if (iconResId != null) {
            Icon(
                painter = painterResource(id = iconResId),
                contentDescription = title,
                tint = if (isActive) activeIconTint else colors.textPrimary.copy(alpha = SettingsDimensions.YumaRowIconAlpha),
                modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isActive) activeIconTint else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
