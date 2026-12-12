/*
 * YumaPlayer (2026) | Original work by MuwMix
 * https://github.com/MuwMx/YumaPlayer
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.player.queue_0

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.player.player_0.sett.SettingsMenuRow
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors

@Composable
fun QueueOptionsMenu(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    onAction: (PlayerAction) -> Unit,
    onSaveAsPlaylist: () -> Unit,
    state: PlayerUiState,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberYumaHaptics()
    val font = LocalAccentFontFamily.current

    YumaPopupSheet(
        visible = isVisible,
        onDismiss = onDismiss,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        val colors = LocalYumaColors.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = stringResource(R.string.queue),
                color = colors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = font,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp),
            )

            val count = 3

            SettingsMenuRow(
                title = stringResource(R.string.clear_queue),
                subtitle = stringResource(R.string.clear_queue_desc),
                iconResId = R.drawable.clear_all,
                onClick = {
                    haptics.click()
                    onAction(PlayerAction.ClearQueue)
                    onDismiss()
                },
                index = 0,
                count = count,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

            SettingsMenuRow(
                title = stringResource(R.string.shuffle),
                subtitle = stringResource(R.string.shuffle_queue_desc),
                iconResId = R.drawable.shuffle,
                onClick = {
                    haptics.click()
                    onAction(PlayerAction.ShuffleQueue)
                    onDismiss()
                },
                index = 1,
                count = count,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

            SettingsMenuRow(
                title = stringResource(R.string.save_as_playlist),
                subtitle = stringResource(R.string.save_as_playlist_desc),
                iconResId = R.drawable.playlist_add,
                onClick = {
                    haptics.click()
                    onSaveAsPlaylist()
                },
                index = 2,
                count = count,
            )
        }
    }
}
