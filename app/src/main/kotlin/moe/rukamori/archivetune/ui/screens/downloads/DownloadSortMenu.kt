/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.screens.settings.components.segmentedSettingsItemShape
import moe.rukamori.archivetune.ui.settings.SettingsAnimations
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.theme.yumaSegmentPosition
import moe.rukamori.archivetune.viewmodels.DownloadLibrarySortField
import moe.rukamori.archivetune.viewmodels.DownloadLibrarySortOrder

@Composable
internal fun DownloadSortMenu(
    sortField: DownloadLibrarySortField,
    sortOrder: DownloadLibrarySortOrder,
    onSortFieldSelected: (DownloadLibrarySortField) -> Unit,
    onSortOrderSelected: (DownloadLibrarySortOrder) -> Unit,
) {
    var sheetVisible by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { sheetVisible = true }) {
            Icon(
                painter = painterResource(R.drawable.tune),
                contentDescription = stringResource(R.string.sort_by_name),
            )
        }

        if (sheetVisible) {
            Dialog(
                onDismissRequest = { sheetVisible = false },
                properties =
                    DialogProperties(
                        usePlatformDefaultWidth = false,
                        decorFitsSystemWindows = false,
                    ),
            ) {
                val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                SideEffect {
                    dialogWindow?.setDimAmount(0f)
                }

                YumaPopupSheet(
                    visible = true,
                    onDismiss = { sheetVisible = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = stringResource(R.string.sort_by_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                        )

                        val fieldOptions =
                            listOf(
                                DownloadLibrarySortField.NAME to R.string.sort_by_name,
                                DownloadLibrarySortField.DATE_MODIFIED to R.string.sort_by_last_updated,
                            )

                        fieldOptions.forEachIndexed { index, (field, titleRes) ->
                            val isSelected = sortField == field
                            SortOptionRow(
                                title = stringResource(titleRes),
                                isSelected = isSelected,
                                index = index,
                                count = fieldOptions.size,
                                onClick = {
                                    onSortFieldSelected(field)
                                },
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        val orderOptions =
                            listOf(
                                DownloadLibrarySortOrder.ASCENDING to R.string.sort_order_ascending,
                                DownloadLibrarySortOrder.DESCENDING to R.string.sort_order_descending,
                            )

                        orderOptions.forEachIndexed { index, (order, titleRes) ->
                            val isSelected = sortOrder == order
                            SortOptionRow(
                                title = stringResource(titleRes),
                                isSelected = isSelected,
                                index = index,
                                count = orderOptions.size,
                                onClick = {
                                    onSortOrderSelected(order)
                                },
                            )
                        }
                }
            }
        }
    }
}

@Composable
private fun SortOptionRow(
    title: String,
    isSelected: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val shape = segmentedSettingsItemShape(index, count)
    val position = yumaSegmentPosition(index, count)
    val backgroundColor =
        if (isSelected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            colors.glassBackground
        }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = onClick,
                )
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor = backgroundColor,
                    borderColor = colors.glassBorder,
                    position = position,
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                )
                .clip(shape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (isSelected) {
                Icon(
                    painter = painterResource(R.drawable.done),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
