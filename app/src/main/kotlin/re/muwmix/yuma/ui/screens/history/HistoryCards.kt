/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.HistorySource
import re.muwmix.yuma.ui.component.YumaChip
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

@Composable
internal fun HistoryOverviewCard(
    title: String,
    subtitle: String,
    visibleSongCount: Int,
    availableSources: List<HistorySource>,
    currentSource: HistorySource,
    onSourceChange: (HistorySource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val cardShape = remember { RoundedCornerShape(SettingsDimensions.LibraryCardRadius) }
    Box(
        modifier =
            modifier
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaHardShadow(
                    shape = cardShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(
                    shape = cardShape,
                    backgroundColor = LocalYumaColors.current.glassBackground,
                )
                .clip(cardShape),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = pluralStringResource(R.plurals.n_song, visibleSongCount, visibleSongCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            HistorySourceSelector(
                currentSource = currentSource,
                availableSources = availableSources,
                onSourceChange = onSourceChange,
            )
        }
    }
}
@Composable
internal fun HistorySourceSelector(
    currentSource: HistorySource,
    availableSources: List<HistorySource>,
    onSourceChange: (HistorySource) -> Unit,
) {
    if (availableSources.size == 1) {
        YumaChip(
            label = stringResource(R.string.local_history),
            selected = true,
            onClick = {},
        )
        return
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        availableSources.forEach { source ->
            val checked = source == currentSource
            YumaChip(
                label =
                    stringResource(
                        if (source == HistorySource.LOCAL) {
                            R.string.local_history
                        } else {
                            R.string.remote_history
                        },
                    ),
                selected = checked,
                onClick = {
                    if (!checked) {
                        onSourceChange(source)
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
