/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.album

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.db.entities.AlbumWithSongs
import re.muwmix.yuma.ui.component.YumaHeroHeaderContainer
import re.muwmix.yuma.ui.utils.HeaderDownloadState

@Composable
internal fun AlbumHeroHeader(
    albumWithSongs: AlbumWithSongs,
    songCount: Int,
    downloadState: HeaderDownloadState,
    systemBarsTopPadding: Dp,
    actions: AlbumActions,
    headerProgress: () -> Float,
    disableBlur: Boolean = false,
    onArtistClick: (String) -> Unit,
    isCollectionPlaying: Boolean = false,
    onPlayClick: () -> Unit = actions.onPlay,
    modifier: Modifier = Modifier,
) {
    YumaHeroHeaderContainer(
        systemBarsTopPadding = systemBarsTopPadding,
        headerProgress = headerProgress,
        thumbnailUrl = albumWithSongs.album.thumbnailUrl,
        disableBlur = disableBlur,
        modifier = modifier,
    ) {
        AlbumHeroTitleMeta(
            albumWithSongs = albumWithSongs,
            songCount = songCount,
            onArtistClick = onArtistClick,
        )

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumHeroLikeButton(
                albumWithSongs = albumWithSongs,
                actions = actions,
            )

            AlbumHeroPlayButton(
                actions = actions,
                isCollectionPlaying = isCollectionPlaying,
                onPlayClick = onPlayClick,
            )

            AlbumHeroShuffleButton(
                actions = actions,
            )

            AlbumHeroDownloadButton(
                downloadState = downloadState,
                actions = actions,
            )

            AlbumHeroMenuButton(
                actions = actions,
            )
        }
    }
}
