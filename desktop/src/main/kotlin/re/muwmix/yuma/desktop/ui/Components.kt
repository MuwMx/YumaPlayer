/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import re.muwmix.yuma.desktop.state.AppController
import re.muwmix.yuma.desktop.state.AppState
import re.muwmix.yuma.desktop.state.DetailRoute
import re.muwmix.yuma.desktop.theme.LocalYumaPalette
import re.muwmix.yuma.desktop.theme.YumaPalette
import re.muwmix.yuma.desktop.util.Fmt
import re.muwmix.yuma.desktop.util.ImageLoader
import re.muwmix.yuma.desktop.util.initials
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem

@Composable
fun Artwork(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    iconSize: Dp = size * 0.36f,
) {
    ArtworkBox(
        url = url,
        modifier = modifier.size(size),
        shape = shape,
        iconSize = iconSize,
    )
}

@Composable
fun ArtworkBox(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    iconSize: Dp = 36.dp,
) {
    val palette = LocalYumaPalette.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = url) {
        value = if (url.isNullOrBlank()) null else ImageLoader.load(url)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        palette.surfaceHigher,
                        palette.surfaceHigh,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun Avatar(url: String?, name: String, size: Dp = 40.dp) {
    val palette = LocalYumaPalette.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = url) {
        value = if (url.isNullOrBlank()) null else ImageLoader.load(url)
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.gradientPrimary),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = name.initials(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    color: Color = LocalYumaPalette.current.surface,
    borderColor: Color = LocalYumaPalette.current.divider,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Box(modifier = Modifier.padding(contentPadding)) { content() }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val palette = LocalYumaPalette.current
    val shape = CircleShape
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (enabled) palette.gradientPrimary else Brush.linearGradient(listOf(palette.surfaceHigher, palette.surfaceHigher)))
            .clickable(enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Text(
                text = text,
                color = if (enabled) Color.White else palette.textTertiary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val palette = LocalYumaPalette.current
    val shape = CircleShape
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(palette.surfaceHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
        }
        Text(
            text = text,
            color = if (enabled) palette.textPrimary else palette.textTertiary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tint: Color = LocalYumaPalette.current.textSecondary,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Text(text = text, color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 21.dp,
    tint: Color = LocalYumaPalette.current.textPrimary,
    background: Color = LocalYumaPalette.current.surfaceHigh,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun YumaChip(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    val palette = LocalYumaPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = if (selected) palette.primary else palette.surfaceHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon,
                    contentDescription = null,
                    tint = if (selected) palette.onPrimary else palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                color = if (selected) palette.onPrimary else palette.textSecondary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            GhostButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(palette.surfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(30.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(2.dp))
            PrimaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    EmptyState(
        icon = Icons.Rounded.Warning,
        title = "Something went wrong",
        message = message,
        modifier = modifier,
        actionLabel = if (onRetry != null) "Try again" else null,
        onAction = onRetry,
    )
}

@Composable
fun LoadingBox(
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier.fillMaxWidth().padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(color = palette.primary, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        if (label != null) {
            Text(label, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun YumaDialog(
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 480.dp,
    buttons: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val palette = LocalYumaPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier.widthIn(max = maxWidth).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.glassBorder),
            tonalElevation = 0.dp,
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    CircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = onDismiss,
                        size = 32.dp,
                        iconSize = 17.dp,
                        background = palette.surfaceHigh,
                        tint = palette.textSecondary,
                    )
                }
                content()
                if (true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        buttons()
                    }
                }
            }
        }
    }
}

@Composable
fun ExplicitBadge() {
    val palette = LocalYumaPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(palette.surfaceHigher)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(
            text = "E",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textSecondary,
        )
    }
}

@Composable
fun LikeButton(
    song: SongItem,
    controller: AppController,
    size: Dp = 36.dp,
) {
    val palette = LocalYumaPalette.current
    val liked = controller.state.isLiked(song.id)
    IconButton(
        onClick = { controller.toggleLike(song) },
        modifier = Modifier.size(size),
    ) {
        Icon(
            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (liked) "Unlike" else "Like",
            tint = if (liked) palette.primary else palette.textSecondary,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}

@Composable
fun SongRow(
    song: SongItem,
    controller: AppController,
    modifier: Modifier = Modifier,
    index: Int? = null,
    showAlbum: Boolean = true,
    showArtwork: Boolean = true,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    val state = controller.state
    val current = state.currentSong?.id == song.id
    var menuOpen by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (hovered) palette.surfaceHigh.copy(alpha = 0.7f) else Color.Transparent)
            .hoverable(interaction)
            .clickable {
                if (onClick != null) onClick() else controller.playSong(song)
            }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                if (current) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = palette.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary,
                    )
                }
            }
        }
        if (showArtwork) {
            Artwork(url = song.thumbnail, size = 44.dp, shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (current) palette.primary else palette.textPrimary,
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (song.explicit) ExplicitBadge()
            }
            val albumName = song.album?.name?.takeIf { it.isNotBlank() }
            val subtitle = buildString {
                append(song.artists.joinToString(", ") { it.name }.ifBlank { "Unknown artist" })
                if (showAlbum && albumName != null) {
                    append(" • ")
                    append(albumName)
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        }
        Spacer(Modifier.width(4.dp))
        LikeButton(song = song, controller = controller)
        Text(
            text = Fmt.duration(song.duration),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = palette.textSecondary)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = palette.surfaceHigh,
            ) {
                DropdownMenuItem(
                    text = { Text("Play next", color = palette.textPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.SkipNext, null, tint = palette.textSecondary) },
                    onClick = {
                        menuOpen = false
                        controller.playNext(song)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to queue", color = palette.textPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.QueueMusic, null, tint = palette.textSecondary) },
                    onClick = {
                        menuOpen = false
                        controller.addToQueue(song)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to playlist", color = palette.textPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = palette.textSecondary) },
                    onClick = {
                        menuOpen = false
                        state.showAddToPlaylist = song
                    },
                )
                song.album?.id?.takeIf { it.isNotBlank() }?.let { albumId ->
                    DropdownMenuItem(
                        text = { Text("Go to album", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Album, null, tint = palette.textSecondary) },
                        onClick = {
                            menuOpen = false
                            controller.openDetail(DetailRoute.AlbumDetail(browseId = albumId))
                        },
                    )
                }
                song.artists.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let { artistId ->
                    DropdownMenuItem(
                        text = { Text("Go to artist", color = palette.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Person, null, tint = palette.textSecondary) },
                        onClick = {
                            menuOpen = false
                            controller.openDetail(DetailRoute.ArtistDetail(id = artistId))
                        },
                    )
                }
                if (onRemove != null) {
                    DropdownMenuItem(
                        text = { Text("Remove", color = palette.error) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = palette.error) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

fun openYTItem(controller: AppController, item: YTItem) {
    when (item) {
        is SongItem -> controller.playSong(item)
        is AlbumItem -> controller.openDetail(DetailRoute.AlbumDetail(browseId = item.browseId, playlistId = item.playlistId))
        is PlaylistItem -> controller.openDetail(DetailRoute.YouTubePlaylistDetail(id = item.id, title = item.title))
        is ArtistItem -> controller.openDetail(DetailRoute.ArtistDetail(id = item.id))
    }
}

@Composable
fun YTItemCard(
    item: YTItem,
    controller: AppController,
    modifier: Modifier = Modifier,
    width: Dp = 168.dp,
) {
    val palette = LocalYumaPalette.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(18.dp))
            .background(if (hovered) palette.surfaceHigh.copy(alpha = 0.6f) else Color.Transparent)
            .hoverable(interaction)
            .clickable { openYTItem(controller, item) }
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            val shape = when (item) {
                is ArtistItem -> CircleShape
                else -> RoundedCornerShape(16.dp)
            }
            Artwork(
                url = item.thumbnail,
                size = width - 16.dp,
                shape = shape,
            )
            if (item is SongItem || item is PlaylistItem || item is AlbumItem) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.primary)
                        .clickable {
                            when (item) {
                                is SongItem -> controller.playSong(item)
                                is AlbumItem -> controller.openDetail(
                                    DetailRoute.AlbumDetail(browseId = item.browseId, playlistId = item.playlistId),
                                )
                                is PlaylistItem -> controller.openDetail(
                                    DetailRoute.YouTubePlaylistDetail(id = item.id, title = item.title),
                                )
                                else -> Unit
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = palette.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (item.explicit) ExplicitBadge()
        }
        val subtitle = when (item) {
            is SongItem -> item.artists.joinToString(", ") { it.name }.ifBlank { "Song" }
            is AlbumItem -> buildString {
                append(item.artists?.joinToString(", ") { it.name }.orEmpty().ifBlank { "Album" })
                item.year?.let { append(" • $it") }
            }
            is PlaylistItem -> item.author?.name ?: item.songCountText ?: "Playlist"
            is ArtistItem -> item.subscriberCountText ?: item.monthlyListenerCountText ?: "Artist"
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun YTItemRow(
    item: YTItem,
    controller: AppController,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    if (item is SongItem) {
        SongRow(song = item, controller = controller, modifier = modifier, onRemove = onRemove, onClick = onClick)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (hovered) palette.surfaceHigh.copy(alpha = 0.7f) else Color.Transparent)
            .hoverable(interaction)
            .clickable { openYTItem(controller, item) }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.thumbnail,
            size = 48.dp,
            shape = if (item is ArtistItem) CircleShape else RoundedCornerShape(10.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when (item) {
                is AlbumItem -> buildString {
                    append("Album")
                    item.artists?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                    item.year?.let { append(" • $it") }
                }
                is PlaylistItem -> "Playlist • ${item.author?.name ?: item.songCountText ?: "YouTube Music"}"
                is ArtistItem -> "Artist • ${item.subscriberCountText ?: item.monthlyListenerCountText ?: "YouTube Music"}"
                else -> ""
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val countText = (item as? PlaylistItem)?.songCountText
        if (countText != null) {
            Text(countText, style = MaterialTheme.typography.bodySmall, color = palette.textTertiary)
            Spacer(Modifier.width(8.dp))
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = palette.textSecondary)
            }
        }
    }
}

@Composable
fun PlaylistCard(
    title: String,
    subtitle: String,
    thumbnail: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickPlay: (() -> Unit)? = null,
    badge: String? = null,
    menu: (@Composable () -> Unit)? = null,
) {
    val palette = LocalYumaPalette.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (hovered) palette.surfaceHigh.copy(alpha = 0.6f) else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Artwork(url = thumbnail, size = 156.dp, shape = RoundedCornerShape(16.dp))
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface.copy(alpha = 0.85f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(badge, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                }
            }
            if (onClickPlay != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.primary)
                        .clickable(onClick = onClickPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = palette.onPrimary, modifier = Modifier.size(22.dp))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (menu != null) menu()
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null) {
            CircleIconButton(
                icon = Icons.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                size = 40.dp,
                background = palette.surfaceHigh,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
fun GradientButtonSmall(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.gradientPrimary)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PlayAllButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.PlayArrow,
) {
    val palette = LocalYumaPalette.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.onPrimary, modifier = Modifier.size(20.dp))
        Text(text, color = palette.onPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun VerticalScrollbarHint(modifier: Modifier = Modifier) {
    // Reserved hook for desktop-specific scroll affordances.
    Spacer(modifier)
}

@Composable
fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    val palette = LocalYumaPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
    }
}

@Composable
fun DividerLine(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalYumaPalette.current.divider),
    )
}

@Composable
fun PaletteAccentDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(8.dp).clip(CircleShape).background(color))
}

fun AppState.accountLabel(): String = currentAccount?.label ?: "Guest listener"

fun YumaPalette.softText() = textSecondary
