/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.album

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.ui.component.MenuSurfaceSection
import re.muwmix.yuma.ui.component.NewMenuItem
import re.muwmix.yuma.ui.menu.MenuSegmentedGlassRow
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaInPixelGroup
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.yumaPixelGroupContainer

@Composable
internal fun AlbumMenuSecondaryNavigationSection(
    isLocalAlbum: Boolean,
    rotationAnimation: Float,
    onViewArtist: () -> Unit,
    onRefetch: () -> Unit,
) {
    val itemCount = if (!isLocalAlbum) 2 else 1
    val tokens = LocalYumaDesignTokens.current
    val colors = LocalYumaColors.current
    val groupCornerDp = (tokens.cornerRadiusDp * (SettingsDimensions.SegmentedCornerLarge.value / 16f)).coerceAtMost(32f)
    val groupSurfaceColor = colors.glassBackground.copy(alpha = 1f)
    val parentSurfaceColor = LocalYumaSurfaceColor.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .yumaPixelGroupContainer(
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder.copy(alpha = 0.35f),
                cornerRadiusDp = groupCornerDp,
                tokens = tokens,
            ),
        verticalArrangement = Arrangement.spacedBy(if (tokens.pixelCornersEnabled) 0.dp else SettingsDimensions.SegmentedItemGap),
    ) {
        CompositionLocalProvider(
            LocalYumaInPixelGroup provides tokens.pixelCornersEnabled,
            LocalYumaSurfaceColor provides if (tokens.pixelCornersEnabled) groupSurfaceColor else parentSurfaceColor,
        ) {
            MenuSegmentedGlassRow(
                title = stringResource(R.string.view_artist),
                iconResId = R.drawable.artist,
                onClick = onViewArtist,
                index = 0,
                count = itemCount,
            )

            if (!isLocalAlbum) {
                MenuSegmentedGlassRow(
                    title = stringResource(R.string.refetch),
                    iconResId = R.drawable.sync,
                    iconRotationZ = rotationAnimation,
                    showArrow = false,
                    onClick = onRefetch,
                    index = 1,
                    count = itemCount,
                )
            }
        }
    }
}

@Composable
internal fun AlbumMenuPlaybackAndPinSection(
    album: Album,
    songs: List<Song>,
    isInSpeedDial: Boolean,
    playerConnection: PlayerConnection,
    onToggleSpeedDial: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actionCount = 3
    MenuSurfaceSection {
        NewMenuItem(
            headlineContent = { Text(text = stringResource(R.string.play)) },
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                )
            },
            onClick = {
                onDismiss()
                if (songs.isNotEmpty()) {
                    playerConnection.playQueue(
                        ListQueue(
                            title = album.album.title,
                            items = songs.map(Song::toMediaItem),
                        ),
                    )
                }
            },
            index = 0,
            count = actionCount,
        )

        NewMenuItem(
            headlineContent = { Text(text = stringResource(R.string.shuffle)) },
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.shuffle),
                    contentDescription = null,
                )
            },
            onClick = {
                onDismiss()
                if (songs.isNotEmpty()) {
                    playerConnection.playQueue(
                        ListQueue(
                            title = album.album.title,
                            items = songs.shuffled().map(Song::toMediaItem),
                        ),
                    )
                }
            },
            index = 1,
            count = actionCount,
        )

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isInSpeedDial) {
                                R.string.remove_from_speed_dial
                            } else {
                                R.string.pin_to_speed_dial
                            },
                        ),
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(if (isInSpeedDial) R.drawable.bookmark_filled else R.drawable.bookmark),
                    contentDescription = null,
                )
            },
            onClick = onToggleSpeedDial,
            index = 2,
            count = actionCount,
        )
    }
}
