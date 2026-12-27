/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.providers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaAlertDialog
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnsavedAccountDialog(
    onDismissRequest: () -> Unit,
    onCancel: () -> Unit,
    onNoThanks: () -> Unit,
    onSaveYes: () -> Unit,
) {
    YumaAlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(R.string.unsaved_account_dialog_title))
        },
        text = {
            Text(text = stringResource(R.string.unsaved_account_dialog_text))
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                YumaButton(
                    onClick = onCancel,
                    variant = YumaButtonVariant.Ghost,
                ) {
                    Text(text = stringResource(R.string.unsaved_account_dialog_cancel))
                }
                YumaButton(
                    onClick = onNoThanks,
                    variant = YumaButtonVariant.Secondary,
                ) {
                    Text(text = stringResource(R.string.unsaved_account_dialog_no_thanks))
                }
                YumaButton(
                    onClick = onSaveYes,
                    variant = YumaButtonVariant.Primary,
                ) {
                    Text(text = stringResource(R.string.unsaved_account_dialog_save_yes))
                }
            }
        },
    )
}
