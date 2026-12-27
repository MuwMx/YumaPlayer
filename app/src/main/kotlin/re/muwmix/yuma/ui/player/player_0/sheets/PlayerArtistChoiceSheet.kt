/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.ArtistSeparatorsKey
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.ArtistEntity
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaSegmentPosition
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun PlayerArtistChoiceSheet(
    isVisible: Boolean,
    artists: List<MediaMetadata.Artist>,
    onArtistSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val (artistSeparators) = rememberPreference(ArtistSeparatorsKey, defaultValue = ",;/&")
    val splitArtists = remember(artists, artistSeparators) {
        val separatorRegex = if (artistSeparators.isNotEmpty()) "[${Regex.escape(artistSeparators)}]".toRegex() else null
        artists.flatMap { artist ->
            val id = artist.id
            if (separatorRegex != null && id != null) {
                val parts = artist.name.split(separatorRegex).map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size > 1) {
                    parts.mapIndexed { index, name ->
                        MediaMetadata.Artist(
                            id = if (index == 0) id else null,
                            name = name,
                        )
                    }
                } else listOf(artist)
            } else listOf(artist)
        }.filter { !it.id.isNullOrBlank() }.distinctBy { it.name }
    }

    YumaPopupSheet(
        visible = isVisible && splitArtists.isNotEmpty(),
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = stringResource(R.string.artists),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )

        splitArtists.forEachIndexed { index, artist ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(SettingsDimensions.SegmentGap))
            }
            ArtistChoiceItem(
                artist = artist,
                index = index,
                count = splitArtists.size,
                onClick = {
                    artist.id?.let { id ->
                        onArtistSelect(id)
                        onDismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun ArtistChoiceItem(
    artist: MediaMetadata.Artist,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val database = LocalDatabase.current
    val artistId = artist.id
    val dbArtist by remember(artistId) {
        if (!artistId.isNullOrBlank()) {
            database.artist(artistId)
        } else {
            flowOf<Artist?>(null)
        }
    }.collectAsStateWithLifecycle(initialValue = null)

    var avatarUrl by remember(artistId, artist.thumbnailUrl) {
        mutableStateOf(artist.thumbnailUrl)
    }

    LaunchedEffect(artistId) {
        if (artistId.isNullOrBlank()) return@LaunchedEffect

        val cachedThumb = database.artist(artistId).firstOrNull()?.artist?.thumbnailUrl
        if (!cachedThumb.isNullOrBlank()) {
            avatarUrl = cachedThumb
            return@LaunchedEffect
        }

        withContext(Dispatchers.IO) {
            YouTube.artist(artistId).onSuccess { page ->
                val fetchedUrl = page.artist.thumbnail
                if (!fetchedUrl.isNullOrBlank()) {
                    avatarUrl = fetchedUrl
                    database.query {
                        val existing = getArtistById(artistId)
                        if (existing != null) {
                            update(existing, page)
                        } else {
                            insert(
                                ArtistEntity(
                                    id = artistId,
                                    name = page.artist.title.ifEmpty { artist.name },
                                    thumbnailUrl = fetchedUrl.resize(1080, 1080),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    val displayThumbnail = avatarUrl ?: dbArtist?.artist?.thumbnailUrl ?: artist.thumbnailUrl

    val shape = remember(index, count) {
        val large = SettingsDimensions.SegmentedCornerLarge
        val small = SettingsDimensions.SegmentedCornerSmall
        when {
            count <= 1 -> RoundedCornerShape(large)
            index == 0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomEnd = small, bottomStart = small)
            index == count - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomEnd = large, bottomStart = large)
            else -> RoundedCornerShape(small)
        }
    }
    val position = remember(index, count) { yumaSegmentPosition(index, count) }
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(end = shadowPad, bottom = shadowPad)
            .yumaClickable(onClick = onClick)
            .yumaHardShadow(
                shape = shape,
                enabled = tokens.hardShadowEnabled,
                offsetX = 2.dp,
                offsetY = 2.dp,
                segmentPosition = position,
            )
            .yumaGlassCard(
                shape = shape,
                backgroundColor = colors.glassBackground,
                borderColor = colors.glassBorder,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
                position = position,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (displayThumbnail.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.artist),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            } else {
                AsyncImage(
                    model = displayThumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = artist.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                fontFamily = LocalArchiveTuneFontFamily.current,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
