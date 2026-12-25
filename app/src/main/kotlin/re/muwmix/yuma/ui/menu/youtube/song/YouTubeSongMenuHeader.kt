/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.menu.youtube.song

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.LocalMarqueeEnabled
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.constants.ListThumbnailSize
import re.muwmix.yuma.constants.ThumbnailCornerRadius
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.ui.component.YumaIconButton
import re.muwmix.yuma.ui.component.rememberEffectiveLiked
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.utils.SyncUtils
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun YouTubeSongMenuHeader(
    song: SongItem,
    librarySong: Song?,
    database: MusicDatabase,
    syncUtils: SyncUtils,
) {
    val context = LocalContext.current
    val tokens = LocalYumaDesignTokens.current
    val headerShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (28f / 16f)).coerceAtMost(32f),
    )
    val thumbShape = rememberYumaCardShape(
        tokens = tokens,
        radiusOverrideDp = (tokens.cornerRadiusDp * (ThumbnailCornerRadius.value / 16f)).coerceAtMost(32f),
    )
    val isLiked = librarySong?.let { rememberEffectiveLiked(it.song) } == true
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .yumaGlassCard(shape = headerShape),
    ) {
        ListItem(
            headlineContent = {
                Text(
                    text = song.title,
                    modifier = if (LocalMarqueeEnabled.current) Modifier.basicMarquee() else Modifier,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            supportingContent = {
                Text(
                    text =
                        joinByBullet(
                            song.artists.joinToString { it.name },
                            song.duration?.let { makeTimeString(it * 1000L, context) },
                        ),
                )
            },
            leadingContent = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(ListThumbnailSize)
                            .clip(thumbShape)
                            .yumaCoverBorder(shape = thumbShape, tokens = tokens),
                ) {
                    AsyncImage(
                        model = song.thumbnail,
                        contentDescription = null,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(thumbShape),
                    )
                }
            },
            trailingContent = {
                YumaIconButton(
                    onClick = {
                        database.transaction {
                            val updatedSong: SongEntity
                            if (librarySong == null) {
                                insert(song.toMediaMetadata()) { it.localToggleLike(LikeSource.YTM) }
                                updatedSong = song.toMediaMetadata().toSongEntity().let { it.localToggleLike(LikeSource.YTM) }
                            } else {
                                updatedSong = librarySong.song.localToggleLike(LikeSource.YTM)
                                update(updatedSong)
                            }
                            syncUtils.likeSong(updatedSong, LikeSource.YTM)
                        }
                    },
                ) {
                    Icon(
                        painter =
                            painterResource(
                                if (isLiked) {
                                    R.drawable.favorite
                                } else {
                                    R.drawable.favorite_border
                                },
                            ),
                        tint = if (isLiked) MaterialTheme.colorScheme.error else LocalContentColor.current,
                        contentDescription = null,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}
