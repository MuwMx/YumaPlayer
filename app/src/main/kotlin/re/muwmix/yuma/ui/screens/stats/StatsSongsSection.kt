/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.stats

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongWithStats
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.WatchEndpoint
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.ItemThumbnail
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.component.NavigationTitle
import re.muwmix.yuma.ui.haptics.YumaHaptics
import re.muwmix.yuma.ui.menu.SongMenu
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.statsSongsSection(
    mostPlayedSongsStats: List<SongWithStats>,
    mostPlayedSongs: List<Song>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    playerConnection: PlayerConnection,
    navController: NavController,
    menuState: MenuState,
    haptics: YumaHaptics,
) {
    item(key = "mostPlayedSongsHeader", contentType = "sectionHeader") {
        NavigationTitle(
            title = pluralStringResource(R.plurals.n_song, mostPlayedSongsStats.size, mostPlayedSongsStats.size),
            modifier = Modifier.animateItem(),
        )
    }

    val topSongStat = mostPlayedSongsStats.firstOrNull()
    val useTimeMetric = (topSongStat?.timeListened ?: 0L) > 0L
    val maxMetric =
        topSongStat?.let {
            if (useTimeMetric) (it.timeListened ?: 0L).toFloat() else it.songCountListened.toFloat()
        }?.coerceAtLeast(1f) ?: 1f

    itemsIndexed(
        items = mostPlayedSongsStats,
        key = { index, song -> "${song.id}_$index" },
        contentType = { _, _ -> "ranked_song" },
    ) { index, song ->
        val songMetric =
            if (useTimeMetric) (song.timeListened ?: 0L).toFloat() else song.songCountListened.toFloat()
        val playFraction = (songMetric / maxMetric).coerceIn(0f, 1f)
        val songEntity = mostPlayedSongs.firstOrNull { it.id == song.id }
        val context = LocalContext.current
        val isTopOne = index == 0
        val tokens = LocalYumaDesignTokens.current
        val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
        val cardShape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .padding(end = shadowPad, bottom = shadowPad)
                    .yumaClickable(
                        onClick = {
                            if (song.id == mediaMetadata?.id) {
                                playerConnection.player.togglePlayPause()
                            } else {
                                playerConnection.playQueue(
                                    YouTubeQueue(
                                        endpoint = WatchEndpoint(song.id),
                                        preloadItem = songEntity?.toMediaMetadata(),
                                    ),
                                )
                            }
                        },
                        onLongClick = {
                            val targetSong = songEntity ?: return@yumaClickable
                            haptics.longPress()
                            menuState.show {
                                SongMenu(
                                    originalSong = targetSong,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    )
                    .yumaHardShadow(
                        shape = cardShape,
                        enabled = tokens.hardShadowEnabled,
                        offsetX = 2.dp,
                        offsetY = 2.dp,
                    )
                    .yumaGlassCard(shape = cardShape)
                    .clip(cardShape)
                    .animateItem(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = LocalAccentFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        color =
                            if (isTopOne) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 26.dp),
                    )
                    ItemThumbnail(
                        thumbnailUrl = song.thumbnailUrl,
                        isActive = song.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        shape = RoundedCornerShape(YumaThumbnailCornerRadius),
                        modifier = Modifier.size(52.dp),
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                joinByBullet(
                                    pluralStringResource(R.plurals.n_time, song.songCountListened, song.songCountListened),
                                    makeTimeString(song.timeListened, context),
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(playFraction)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isTopOne) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    },
                                ),
                    )
                }
            }
        }
    }
}
