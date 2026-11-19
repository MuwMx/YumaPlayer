/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.playlist.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.settings.SettingsAnimations
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

/**
 * Pure stateless leading hero action for online playlists:
 * - Bookmark heart for bookmarkable playlists (`!isLikedPlaylist`), driven by
 *   [PlaylistDetailUiState.isOnlineBookmarked] and [onToggleBookmark];
 * - Radio button for the "LM" liked mix when [hasRadio] is true.
 */
@Composable
internal fun onlinePlaylistLeadingAction(
    isLikedPlaylist: Boolean,
    isBookmarked: Boolean,
    hasRadio: Boolean,
    onToggleBookmark: () -> Unit,
    onPlayRadio: () -> Unit,
): (@Composable () -> Unit)? {
    if (isLikedPlaylist) {
        if (!hasRadio) return null
        val radioLabel = stringResource(R.string.radio)
        return {
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .yumaClickable(
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = onPlayRadio,
                        ).yumaGlassCard(
                            shape = CircleShape,
                            backgroundColor = LocalYumaColors.current.glassBackground,
                        ).clip(CircleShape)
                        .semantics(mergeDescendants = true) {
                            contentDescription = radioLabel
                            role = Role.Button
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.radio),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }
        }
    }

    val likeLabel = stringResource(R.string.liked)
    return {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .yumaClickable(
                        pressedScale = SettingsAnimations.PressScale,
                        onClick = onToggleBookmark,
                    ).yumaGlassCard(
                        shape = CircleShape,
                        backgroundColor = LocalYumaColors.current.glassBackground,
                    ).clip(CircleShape)
                    .semantics(mergeDescendants = true) {
                        contentDescription = likeLabel
                        role = Role.Button
                    },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter =
                    painterResource(
                        if (isBookmarked) {
                            R.drawable.favorite
                        } else {
                            R.drawable.favorite_border
                        },
                    ),
                contentDescription = null,
                tint =
                    if (isBookmarked) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
            )
        }
    }
}
