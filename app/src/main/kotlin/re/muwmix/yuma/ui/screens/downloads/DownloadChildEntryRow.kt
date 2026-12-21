/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.downloads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.media3.exoplayer.offline.Download
import re.muwmix.yuma.R
import re.muwmix.yuma.downloads.DownloadEntryUiModel
import re.muwmix.yuma.ui.component.YumaTrackRow
import re.muwmix.yuma.ui.component.YumaTrackRowStyle
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

@Composable
internal fun DownloadChildEntryRow(
    child: DownloadEntryUiModel,
    segmentIndex: Int,
    segmentCount: Int,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val failureLabel = if (child.failed) stringResource(child.failureReason.labelRes()) else null
    val subtitle =
        listOfNotNull(
            child.supportingText?.takeIf { it.isNotBlank() },
            failureLabel,
        ).joinToString(" · ")
    YumaTrackRow(
        title = child.title,
        subtitle = subtitle,
        thumbnailUrl = child.thumbnailUrl,
        durationMs = (child.durationSeconds ?: 0) * 1_000L,
        onClick = if (selectionMode && onToggleSelect != null) onToggleSelect else onOpen,
        onLongClick = onLongClick,
        isSelected = isSelected,
        showLikedIcon = false,
        showDownloadIcon = true,
        downloadState = child.downloadState,
        downloadProgress =
            if (child.downloadState == Download.STATE_DOWNLOADING) {
                child.progress.coerceIn(0f, 1f)
            } else {
                -1f
            },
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
