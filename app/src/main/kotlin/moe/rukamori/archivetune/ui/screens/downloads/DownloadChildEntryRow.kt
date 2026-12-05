/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.downloads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.media3.exoplayer.offline.Download
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.downloads.DownloadEntryUiModel
import moe.rukamori.archivetune.ui.component.YumaTrackRow
import moe.rukamori.archivetune.ui.component.YumaTrackRowStyle
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition

@Composable
internal fun DownloadChildEntryRow(
    child: DownloadEntryUiModel,
    segmentIndex: Int,
    segmentCount: Int,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YumaTrackRow(
        title = child.title,
        subtitle = child.supportingText.orEmpty(),
        thumbnailUrl = child.thumbnailUrl,
        durationMs = (child.durationSeconds ?: 0) * 1_000L,
        onClick = onOpen,
        showLikedIcon = false,
        showDownloadIcon = true,
        downloadState = Download.STATE_COMPLETED,
        style = YumaTrackRowStyle.Segmented,
        segmentPosition = yumaSegmentPosition(segmentIndex, segmentCount),
        segmentIndex = segmentIndex,
        segmentCount = segmentCount,
        trailingContent = {
            YdsHeaderActionButton(
                icon = R.drawable.delete,
                contentDescription = stringResource(R.string.remove_download),
                onClick = onRemove,
            )
        },
        modifier = modifier,
    )
}
