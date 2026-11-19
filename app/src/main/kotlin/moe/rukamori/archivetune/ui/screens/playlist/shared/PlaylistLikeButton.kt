/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.shared

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.settings.SettingsDimensions

/**
 * Pure stateless trailing row heart button (left of the 3-dot menu) on unified
 * playlist rows. All DB/sync mutations are handled by the ViewModel via MVI
 * intents, never inside this leaf Composable.
 */
@Composable
fun PlaylistLikeButton(
    isLiked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onToggle,
        onLongClick = {},
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
            tint = if (isLiked) MaterialTheme.colorScheme.error else LocalContentColor.current,
            contentDescription = null,
            modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
        )
    }
}
