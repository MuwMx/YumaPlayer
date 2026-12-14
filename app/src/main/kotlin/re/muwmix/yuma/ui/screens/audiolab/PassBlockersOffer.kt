/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.audiolab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import re.muwmix.yuma.ui.component.YumaButton
import re.muwmix.yuma.ui.component.YumaButtonVariant
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.audio.pass.PassBlocker
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.settings.SettingsDimensions

@Composable
fun PassBlockersOfferSheet(
    visible: Boolean,
    blockers: Set<PassBlocker>,
    onTurnOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    YumaPopupSheet(
        visible = visible,
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = stringResource(R.string.audiopass_offer_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.audiopass_offer_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        PassBlocker.entries.filter { it in blockers }.forEach { blocker ->
            Row(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(blocker.label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            YumaButton(
                onClick = onTurnOff,
                variant = YumaButtonVariant.Primary,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(SettingsDimensions.GlassCornerRadius),
            ) {
                Text(stringResource(R.string.audiopass_blockers_button))
            }
            YumaButton(
                onClick = onDismiss,
                variant = YumaButtonVariant.Secondary,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(SettingsDimensions.GlassCornerRadius),
            ) {
                Text(stringResource(R.string.audiopass_offer_keep))
            }
        }
    }
}
