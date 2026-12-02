/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.audiolab.quality

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.settings.SettingsDimensions

@Composable
internal fun QualityConfigSheetShell(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    YumaPopupSheet(
        visible = true,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        ProvideTextStyle(
            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        ) {
            Text(
                text = title,
                modifier = Modifier.padding(
                    bottom = if (subtitle != null) SettingsDimensions.SegmentGap else SettingsDimensions.BottomSheetTitleBottomPadding,
                ),
            )
        }

        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = SettingsDimensions.BottomSheetTitleBottomPadding),
            )
        }

        content()
    }
}
