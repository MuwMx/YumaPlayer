// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import kotlin.math.roundToInt

@Composable
internal fun VinylSummaryShareCard(
    s: StoryState,
    data: RecapStoryData,
    hideProfile: Boolean = false,
) {
    val heroSong = data.heroSong
    val palette = remember(heroSong?.thumbnailUrl, data.coverPalettes, s.paletteTo) {
        heroSong?.thumbnailUrl?.let { data.coverPalettes[it] } ?: s.paletteTo
    }
    val cardShape = RoundedCornerShape(26.dp)
    val tilt = rememberDeviceTilt(maxDegrees = 12f)
    val topSongs = remember(data.songs) { data.songs.take(3) }
    val topArtists = remember(data.artists) { data.artists.take(3) }
    val topAlbums = remember(data.stats.topAlbums) { data.stats.topAlbums.take(3) }
    val year = data.stats.range.year
    val topGenre = data.genres.firstOrNull()?.name
    val longestStreak = data.stats.habits?.longestStreak?.takeIf { it > 0 }
    val streakLabel = longestStreak?.let { stringResource(R.string.rc_story_vinyl_streak, it) }
    val footerMeta = listOfNotNull(topGenre, streakLabel).joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        lerp(StoryDark, palette.c0, 0.42f),
                        lerp(StoryDark, palette.c2, 0.28f),
                        StoryDark,
                    ),
                ),
            )
            .border(
                width = 0.5.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.24f),
                    ),
                ),
                shape = cardShape,
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .width(98.dp)
                    .height(68.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .size(62.dp)
                        .align(Alignment.CenterEnd),
                ) {
                    val discRadius = size.minDimension / 2f
                    drawCircle(color = Color(0xFF141416), radius = discRadius)
                    val sheenAngle = (tilt.rotationY - tilt.rotationX) * 2.5f
                    rotate(degrees = sheenAngle, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.16f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.10f),
                                    Color.Transparent,
                                ),
                                center = center,
                            ),
                            radius = discRadius,
                        )
                    }
                    listOf(0.86f, 0.72f, 0.58f).forEach { ringFactor ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = discRadius * ringFactor,
                            style = Stroke(width = 0.7.dp.toPx()),
                        )
                    }
                    drawCircle(color = palette.c0, radius = discRadius * 0.32f)
                    drawCircle(color = StoryDark, radius = discRadius * 0.09f)
                }
                Picture(
                    url = heroSong?.thumbnailUrl,
                    size = 240,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .size(68.dp)
                        .align(Alignment.CenterStart),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(R.string.rc_story_vinyl_total_listening),
                    style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f)),
                )
                Text(
                    formatHoursMinutes(data.stats.totalMs),
                    style = recapBold(22f, lineHeight = 25f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(R.plurals.rc_story_plays, data.stats.plays, data.stats.plays),
                    style = recapBold(13f, lineHeight = 16f).copy(color = Color.White.copy(alpha = 0.78f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!hideProfile) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .border(1.5.dp, Color.White.copy(alpha = 0.42f), CircleShape)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE8E8E8)),
                ) {
                    if (data.photo != null) {
                        AsyncImage(
                            model = data.photo,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Text(
                            text = data.name.first().uppercase(),
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF2C2C2E),
                        )
                    }
                }
            }
        }

        if (topSongs.isNotEmpty()) {
            VinylSectionBlock(title = stringResource(R.string.rc_story_vinyl_top_songs)) {
                topSongs.forEachIndexed { index, song ->
                    VinylSummaryRow(
                        rank = index + 1,
                        thumbnailUrl = song.thumbnailUrl,
                        thumbnailShape = RoundedCornerShape(6.dp),
                        title = song.title,
                        metric = "${song.plays}× · ${formatReceiptDuration(song.playTimeMs)}",
                    )
                }
            }
        }

        if (topArtists.isNotEmpty()) {
            VinylSectionBlock(title = stringResource(R.string.rc_story_vinyl_top_artists)) {
                topArtists.forEachIndexed { index, artist ->
                    VinylSummaryRow(
                        rank = index + 1,
                        thumbnailUrl = artist.thumbnailUrl,
                        thumbnailShape = CircleShape,
                        title = artist.name,
                        metric = "${artist.plays}× · ${formatReceiptDuration(artist.playTimeMs)}",
                    )
                }
            }
        }

        if (topAlbums.isNotEmpty()) {
            VinylSectionBlock(title = stringResource(R.string.rc_story_vinyl_top_albums)) {
                topAlbums.forEachIndexed { index, album ->
                    VinylSummaryRow(
                        rank = index + 1,
                        thumbnailUrl = album.thumbnailUrl,
                        thumbnailShape = RoundedCornerShape(6.dp),
                        title = album.title,
                        metric = "${album.playCount}× · ${formatReceiptDuration(album.playTimeMs)}",
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                footerMeta,
                style = MonoHint.copy(fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.65f)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "YUMA · $year",
                style = MonoHint.copy(fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.55f)),
            )
        }
    }
}

@Composable
private fun VinylSectionBlock(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            title,
            style = MonoHint.copy(fontSize = 10.sp, color = Color.White.copy(alpha = 0.62f)),
        )
        content()
    }
}

@Composable
private fun VinylSummaryRow(
    rank: Int,
    thumbnailUrl: String?,
    thumbnailShape: Shape,
    title: String,
    metric: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "$rank",
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f)),
            modifier = Modifier.width(12.dp),
        )
        Picture(
            url = thumbnailUrl,
            size = 96,
            shape = thumbnailShape,
            modifier = Modifier.size(22.dp),
        )
        Text(
            title,
            style = recapBold(13f, lineHeight = 15f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            metric,
            style = MonoHint.copy(fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.68f)),
            maxLines = 1,
        )
    }
}

@Composable
internal fun TopTrackSpotlightCard(
    s: StoryState,
    data: RecapStoryData,
    hideProfile: Boolean = false,
) {
    val song = data.heroSong
    val palette = remember(song?.thumbnailUrl, data.coverPalettes, s.paletteTo) {
        song?.thumbnailUrl?.let { data.coverPalettes[it] } ?: s.paletteTo
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(palette.c1, palette.c2, StoryDark)))
            .padding(24.dp),
    ) {
        Text(
            stringResource(R.string.rc_story_card_number_one, data.monthName.uppercase()),
            style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f)),
        )
        if (song != null) {
            Picture(
                url = song.thumbnailUrl,
                size = 544,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.size(168.dp),
            )
            Text(
                song.title,
                style = recapBold(24f, lineHeight = 28f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artistName,
                style = recapBold(16f).copy(color = Color.White.copy(alpha = 0.75f)),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${pluralStringResource(R.plurals.rc_story_plays, song.plays, song.plays)} · ${formatHoursMinutes(song.playTimeMs)}",
                style = MonoHint.copy(fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f)),
            )
        }
        Text(
            if (hideProfile) "YUMA \u00B7 ${data.stats.range.year}" else "YUMA \u00B7 ${data.name}",
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f)),
        )
    }
}

@Composable
internal fun TopMomentsShareCard(
    s: StoryState,
    data: RecapStoryData,
    hideProfile: Boolean = false,
) {
    val palette = remember(s.paletteTo) { s.paletteTo }
    val heroArtist = data.heroArtist
    val heroSong = data.heroSong
    val topAlbum = data.stats.topAlbums.firstOrNull()
    val topGenre = data.genres.firstOrNull()
    val emptyFallback = stringResource(R.string.rc_story_card_moment_empty)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(palette.c2, palette.c0, StoryDark)))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.rc_story_card_top_moments),
                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f)),
            )
            Text(
                data.monthName.uppercase(),
                style = MonoHint.copy(fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f)),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_artist),
                title = heroArtist?.name ?: emptyFallback,
                subtitle = heroArtist?.let { formatHoursMinutes(it.playTimeMs) }.orEmpty(),
                thumbnailUrl = heroArtist?.thumbnailUrl,
                thumbnailShape = CircleShape,
                accentColor = palette.c0,
                fallbackIcon = Icons.Rounded.Person,
                modifier = Modifier.weight(1f),
            )
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_track),
                title = heroSong?.title ?: emptyFallback,
                subtitle = heroSong?.artistName.orEmpty(),
                thumbnailUrl = heroSong?.thumbnailUrl,
                thumbnailShape = RoundedCornerShape(14.dp),
                accentColor = palette.c1,
                fallbackIcon = Icons.Rounded.MusicNote,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_album),
                title = topAlbum?.title ?: emptyFallback,
                subtitle = topAlbum?.artistName.orEmpty(),
                thumbnailUrl = topAlbum?.thumbnailUrl,
                thumbnailShape = RoundedCornerShape(14.dp),
                accentColor = palette.c2,
                fallbackIcon = Icons.Rounded.Album,
                modifier = Modifier.weight(1f),
            )
            MomentTile(
                label = stringResource(R.string.rc_story_card_moment_genre),
                title = topGenre?.name ?: emptyFallback,
                subtitle = topGenre?.let { "${(it.fraction * 100f).roundToInt()}%" }.orEmpty(),
                thumbnailUrl = topGenre?.thumbnailUrl,
                thumbnailShape = RoundedCornerShape(14.dp),
                accentColor = palette.c1,
                fallbackIcon = Icons.Rounded.GraphicEq,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            if (hideProfile) "YUMA \u00B7 ${data.stats.range.year}" else "YUMA \u00B7 ${data.name}",
            style = MonoHint.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f)),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun MomentTile(
    label: String,
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    thumbnailShape: Shape,
    accentColor: Color,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .padding(12.dp),
    ) {
        Text(
            label,
            style = MonoHint.copy(fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (thumbnailUrl != null) {
            Picture(
                url = thumbnailUrl,
                size = 160,
                shape = thumbnailShape,
                modifier = Modifier.size(56.dp),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(thumbnailShape)
                    .background(accentColor.copy(alpha = 0.38f)),
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = recapBold(14f, lineHeight = 17f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = recapBold(11.5f, lineHeight = 14f).copy(color = Color.White.copy(alpha = 0.68f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
