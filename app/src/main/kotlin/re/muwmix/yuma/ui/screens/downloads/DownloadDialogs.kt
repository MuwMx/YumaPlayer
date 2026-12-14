/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.downloads

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.YumaAlertDialog
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import re.muwmix.yuma.viewmodels.DownloadRemovalConfirmation

@Composable
internal fun DownloadRemovalConfirmationDialog(
    pendingRemoval: DownloadRemovalConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    YumaAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.remove_download))
        },
        text = {
            Text(text = stringResource(pendingRemoval.confirmationMessageRes()))
        },
        confirmButton = {
            YumaButton(
                onClick = onConfirm,
                variant = YumaButtonVariant.Destructive,
            ) {
                Text(text = stringResource(R.string.delete))
            }
        },
        dismissButton = {
            YumaButton(
                onClick = onDismiss,
                variant = YumaButtonVariant.Ghost,
            ) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

private fun DownloadRemovalConfirmation.confirmationMessageRes(): Int =
    when (this) {
        is DownloadRemovalConfirmation.Entry -> R.string.remove_download_confirm
        is DownloadRemovalConfirmation.Section -> R.string.remove_download_section_confirm
    }
