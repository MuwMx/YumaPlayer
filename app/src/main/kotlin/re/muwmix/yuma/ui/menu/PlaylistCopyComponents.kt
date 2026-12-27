/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 * Contributors: see git history
 */

package re.muwmix.yuma.ui.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.PlaylistEntity
import re.muwmix.yuma.models.PlaylistSource
import re.muwmix.yuma.models.playlistSource
import re.muwmix.yuma.playlistcopy.CopyFailure
import re.muwmix.yuma.playlistcopy.CopyFailureReason
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.rememberYumaGroupedShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition


private const val MAX_LISTED_FAILURES = 5


@Composable
internal fun rememberSegmentedCopyRowShape(
    index: Int,
    total: Int,
): Shape {
    val tokens = LocalYumaDesignTokens.current
    return rememberYumaGroupedShape(
        position = yumaSegmentPosition(index, total),
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f),
        alwaysSegmented = true,
    )
}

@Composable
internal fun CopySheetFooterButton(
    text: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val buttonShape = if (tokens.pixelCornersEnabled) rememberYumaCardShape(tokens = tokens) else CircleShape
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(46.dp)
                .yumaClickable(onClick = onClick)
                .yumaHardShadow(shape = buttonShape, enabled = tokens.hardShadowEnabled)
                .yumaGlassCard(
                    shape = buttonShape,
                    backgroundColor =
                        if (isPrimary) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            yumaColors.glassBackground
                        },
                    borderColor =
                        if (isPrimary) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            yumaColors.glassBorder
                        },
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                )
                .clip(buttonShape),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
            color =
                if (isPrimary) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


@Composable
internal fun PlaylistEntity.sourceLabel(): String =
    stringResource(
        when (playlistSource()) {
            PlaylistSource.SPOTIFY -> R.string.spotify_integration
            PlaylistSource.YOUTUBE -> R.string.youtube_synced
            PlaylistSource.PERSONAL -> R.string.personal_label
        },
    )

@Composable
internal fun FailureList(failed: List<CopyFailure>) {
    if (failed.isEmpty()) return
    Text(
        text = pluralStringResource(R.plurals.copy_missing, failed.size, failed.size),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
    failed.take(MAX_LISTED_FAILURES).forEach { failure ->
        val reason =
            stringResource(
                when (failure.reason) {
                    CopyFailureReason.NO_MATCH -> R.string.copy_reason_no_match
                    CopyFailureReason.SEARCH_FAILED -> R.string.copy_reason_search_failed
                    CopyFailureReason.LOCAL_FILE -> R.string.copy_reason_local_file
                },
            )
        Text(
            text = stringResource(R.string.copy_failure_item, failure.title, failure.artist, reason),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
