/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.playlist.spotify

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import re.muwmix.yuma.R
import re.muwmix.yuma.spotify.models.SpotifyPlaylist
import re.muwmix.yuma.ui.component.YumaHeroHeaderContainer
import re.muwmix.yuma.ui.screens.playlist.MetadataChip
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun SpotifyPlaylistHeader(
    playlist: SpotifyPlaylist,
    tracksCount: Int,
    loadedDurationMs: Long,
    thumbnailUrl: String?,
    systemBarsTopPadding: Dp,
    hasTracks: Boolean,
    isCollectionPlaying: Boolean = false,
    isRefreshing: Boolean = false,
    headerProgress: () -> Float,
    disableBlur: Boolean = false,
    onReload: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasArtwork = !thumbnailUrl.isNullOrBlank()

    YumaHeroHeaderContainer(
        systemBarsTopPadding = systemBarsTopPadding,
        headerProgress = headerProgress,
        thumbnailUrl = thumbnailUrl,
        disableBlur = disableBlur,
        modifier = modifier,
    ) {
        if (!hasArtwork) {
            val tokens = LocalYumaDesignTokens.current
            val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = 16f)
            Surface(
                modifier =
                    Modifier
                        .size(120.dp)
                        .padding(bottom = 16.dp)
                        .yumaCoverBorder(shape = coverShape, tokens = tokens),
                shape = coverShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.queue_music),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Text(
            text = playlist.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        playlist.owner?.displayName?.takeIf(String::isNotBlank)?.let { owner ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = owner,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val trackCount = playlist.tracks?.total ?: tracksCount
            MetadataChip(
                icon = R.drawable.music_note,
                text = pluralStringResource(R.plurals.n_song, trackCount, trackCount),
                useRollingAccent = true,
                modifier = Modifier.weight(1f, fill = false),
            )

            if (loadedDurationMs > 0L) {
                val context = LocalContext.current
                MetadataChip(
                    icon = R.drawable.timer,
                    text = makeTimeString(loadedDurationMs, context),
                    useRollingAccent = true,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }

        val cleanDescription = remember(playlist.description) {
            playlist.description?.let { raw ->
                HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
            }
        }
        cleanDescription?.takeIf(String::isNotBlank)?.let { description ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SpotifyPlaylistControls(
            hasTracks = hasTracks,
            isCollectionPlaying = isCollectionPlaying,
            isRefreshing = isRefreshing,
            onReload = onReload,
            onPlay = onPlay,
            onShuffle = onShuffle,
        )
    }
}
