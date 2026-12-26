/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalPlayerAwareWindowInsets
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.downloads.DownloadEntryUiModel
import re.muwmix.yuma.downloads.DownloadMediaType
import re.muwmix.yuma.downloads.DownloadSectionUiModel
import re.muwmix.yuma.ui.component.YumaEmptyState
import re.muwmix.yuma.ui.component.YumaMood
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.formatFileSize
import re.muwmix.yuma.ui.theme.yumaSegmentPosition

private const val CONTENT_TYPE_SECTION_HEADER = "download_section_header"
private const val CONTENT_TYPE_STATUS_BAR = "download_status_bar"
private const val CONTENT_TYPE_DOWNLOAD_ENTRY = "download_entry"
private const val CONTENT_TYPE_CHILD_ENTRY = "download_child_entry"
private const val CONTENT_TYPE_SECTION_SPACER = "download_section_spacer"

@Composable
internal fun DownloadSections(
    sections: List<DownloadSectionUiModel>,
    inProgress: Boolean,
    query: String,
    listState: LazyListState,
    contentPadding: PaddingValues,
    selectionMode: Boolean,
    selectedSongIds: Set<String>,
    onToggleSongSelection: (Song) -> Unit,
    onEnterSelection: (Song) -> Unit,
    onOpenEntry: (DownloadEntryUiModel) -> Unit,
    onPauseEntry: (DownloadEntryUiModel) -> Unit,
    onResumeEntry: (DownloadEntryUiModel) -> Unit,
    onRemoveEntry: (DownloadEntryUiModel) -> Unit,
    onRequestRemoveEntry: (DownloadEntryUiModel) -> Unit,
    onPauseSection: (DownloadSectionUiModel) -> Unit,
    onResumeSection: (DownloadSectionUiModel) -> Unit,
    onRemoveSection: (DownloadSectionUiModel) -> Unit,
    onRequestRemoveSection: (DownloadSectionUiModel) -> Unit,
) {
    var expandedItemIds by remember { mutableStateOf(emptySet<String>()) }
    if (sections.isEmpty()) {
        YumaEmptyState(
            title =
                stringResource(
                    if (query.isNotBlank()) {
                        R.string.no_matching_downloads
                    } else if (inProgress) {
                        R.string.no_downloads_in_progress
                    } else {
                        R.string.no_downloads
                    },
                ),
            mood = if (query.isNotBlank()) YumaMood.Search else YumaMood.NoMusic,
            modifier = Modifier.padding(contentPadding),
        )
        return
    }

    val layoutDirection = LocalLayoutDirection.current
    val playerPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding =
            PaddingValues(
                start = contentPadding.calculateStartPadding(layoutDirection) + SettingsDimensions.ScreenHorizontalPadding,
                top = contentPadding.calculateTopPadding() + 8.dp,
                end = contentPadding.calculateEndPadding(layoutDirection) + SettingsDimensions.ScreenHorizontalPadding,
                bottom = playerPadding.calculateBottomPadding() + SettingsDimensions.ScreenBottomPadding,
            ),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
    ) {
        if (inProgress) {
            val activeEntries = sections.flatMap { it.entries }
            val uniqueSongCount = sections.flatMap { it.songIds }.distinct().size
            val totalSpeedBytesPerSecond =
                sections.firstOrNull { it.mediaType == DownloadMediaType.SONG }?.speedBytesPerSecond
                    ?: sections.sumOf { it.speedBytesPerSecond }
            val allPaused = activeEntries.isNotEmpty() && activeEntries.all { it.paused }

            item(
                key = "in_progress_status_bar",
                contentType = CONTENT_TYPE_STATUS_BAR,
            ) {
                DownloadInProgressStatusBar(
                    songCount = uniqueSongCount,
                    speedBytesPerSecond = totalSpeedBytesPerSecond,
                    allPaused = allPaused,
                    onPauseAll = { sections.forEach(onPauseSection) },
                    onResumeAll = { sections.forEach(onResumeSection) },
                    onCancelAll = { sections.forEach(onRemoveSection) },
                    modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp).animateItem(),
                )
            }

            item(
                key = "in_progress_status_gap",
                contentType = CONTENT_TYPE_SECTION_SPACER,
            ) {
                Spacer(Modifier.height(6.dp))
            }

            itemsIndexed(
                items = activeEntries,
                key = { _, entry -> "progress:${entry.id}" },
                contentType = { _, _ -> CONTENT_TYPE_DOWNLOAD_ENTRY },
            ) { index, entry ->
                val entrySong = entry.song
                DownloadEntry(
                    entry = entry,
                    inProgress = true,
                    shape = segmentedSettingsItemShape(index, activeEntries.size),
                    position = yumaSegmentPosition(index, activeEntries.size),
                    onOpen = { onOpenEntry(entry) },
                    onPause = { onPauseEntry(entry) },
                    onResume = { onResumeEntry(entry) },
                    onRemove = { onRemoveEntry(entry) },
                    selectionMode = selectionMode,
                    isSelected = selectionMode && entrySong != null && entrySong.id in selectedSongIds,
                    onToggleSelect = entrySong?.let { song -> { onToggleSongSelection(song) } },
                    onLongClick = entrySong?.let { song -> { onEnterSelection(song) } },
                    modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp).animateItem(),
                )
            }
        } else {
            sections.forEach { section ->
                item(
                    key = "header:${section.mediaType}",
                    contentType = CONTENT_TYPE_SECTION_HEADER,
                ) {
                    DownloadSectionHeader(
                        section = section,
                        inProgress = false,
                        onPause = { onPauseSection(section) },
                        onResume = { onResumeSection(section) },
                        onRemove = { onRequestRemoveSection(section) },
                        modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp).animateItem(),
                    )
                }

                item(key = "header_gap:${section.mediaType}") {
                    Spacer(Modifier.height(6.dp))
                }

                val entries = section.entries
                entries.forEachIndexed { entryIndex, entry ->
                    val isExpanded = entry.id in expandedItemIds
                    val hasChildren = isExpanded && entry.children.isNotEmpty()
                    val groupCount = if (hasChildren) 1 + entry.children.size else entries.size
                    val parentIndex = if (hasChildren) 0 else entryIndex
                    val entryPosition = yumaSegmentPosition(parentIndex, groupCount)

                    item(
                        key = entry.id,
                        contentType = CONTENT_TYPE_DOWNLOAD_ENTRY,
                    ) {
                        val entryShape = segmentedSettingsItemShape(parentIndex, groupCount)
                        val entrySong = entry.song
                        DownloadEntry(
                            entry = entry,
                            inProgress = false,
                            shape = entryShape,
                            position = entryPosition,
                            onOpen = { onOpenEntry(entry) },
                            onPause = { onPauseEntry(entry) },
                            onResume = { onResumeEntry(entry) },
                            onRemove = { onRequestRemoveEntry(entry) },
                            isExpanded = isExpanded,
                            onExpandToggle = {
                                expandedItemIds =
                                    if (isExpanded) {
                                        expandedItemIds - entry.id
                                    } else {
                                        expandedItemIds + entry.id
                                    }
                            },
                            selectionMode = selectionMode,
                            isSelected = selectionMode && entrySong != null && entrySong.id in selectedSongIds,
                            onToggleSelect = entrySong?.let { song -> { onToggleSongSelection(song) } },
                            onLongClick = entrySong?.let { song -> { onEnterSelection(song) } },
                            modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp).animateItem(),
                        )
                    }

                    if (hasChildren) {
                        val expandedCount = 1 + entry.children.size
                        entry.children.forEachIndexed { childIndex, child ->
                            item(
                                key = "${entry.id}_child_${child.id}",
                                contentType = CONTENT_TYPE_CHILD_ENTRY,
                            ) {
                                val childSong = child.song
                                DownloadChildEntryRow(
                                    child = child,
                                    segmentIndex = 1 + childIndex,
                                    segmentCount = expandedCount,
                                    onOpen = { onOpenEntry(child) },
                                    onRemove = { onRequestRemoveEntry(child) },
                                    selectionMode = selectionMode,
                                    isSelected = selectionMode && childSong != null && childSong.id in selectedSongIds,
                                    onToggleSelect = childSong?.let { song -> { onToggleSongSelection(song) } },
                                    onLongClick = childSong?.let { song -> { onEnterSelection(song) } },
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp).animateItem(),
                                )
                            }
                        }
                    }
                }

                item(
                    key = "spacer:${section.mediaType}",
                    contentType = CONTENT_TYPE_SECTION_SPACER,
                ) {
                    Spacer(Modifier.height(SettingsDimensions.SectionSpacing))
                }
            }
        }
    }
}

@Composable
private fun DownloadInProgressStatusBar(
    songCount: Int,
    speedBytesPerSecond: Long,
    allPaused: Boolean,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onCancelAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val shape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)

    Box(
        modifier = modifier
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
                position = YumaSegmentPosition.Single,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
            )
            .clip(shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val countText = pluralStringResource(R.plurals.n_song, songCount, songCount)
            val speedText = stringResource(R.string.download_speed, formatFileSize(speedBytesPerSecond))

            Text(
                text = "$countText · $speedText",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YdsHeaderActionButton(
                    icon = if (allPaused) R.drawable.play else R.drawable.pause,
                    contentDescription = stringResource(
                        if (allPaused) R.string.resume_download else R.string.pause_download,
                    ),
                    onClick = if (allPaused) onResumeAll else onPauseAll,
                )
                YdsHeaderActionButton(
                    icon = R.drawable.close,
                    contentDescription = stringResource(android.R.string.cancel),
                    onClick = onCancelAll,
                )
            }
        }
    }
}
