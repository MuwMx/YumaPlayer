/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.home

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.HomeBackgroundStyle
import re.muwmix.yuma.home.effects.LocalHomeBackgroundStyle
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    thumbnail: (@Composable () -> Unit)? = null,
    marqueeEnabled: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalYumaColors.current
    val hasActiveBackground = LocalHomeBackgroundStyle.current.style != HomeBackgroundStyle.OFF
    val headerShape = remember { RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge) }
    val headerBackground = colors.glassBackground.copy(alpha = (colors.glassBackground.alpha + 0.14f).coerceAtMost(0.86f))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .wrapContentWidth()
                    .heightIn(min = if (hasActiveBackground) 0.dp else 64.dp)
                    .then(
                        if (onClick != null) {
                            Modifier.yumaClickable(onClick = onClick)
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (hasActiveBackground) {
                            Modifier
                                .yumaGlassCard(
                                    shape = headerShape,
                                    backgroundColor = headerBackground,
                                    borderColor = colors.glassBorder,
                                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                                )
                                .clip(headerShape)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            thumbnail?.invoke()
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                label?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = LocalAccentFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (marqueeEnabled) Modifier.basicMarquee() else Modifier,
                )
            }
            if (onClick != null) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
