/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.screens.search

import android.content.Context
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.models.AlbumItem
import re.muwmix.yuma.innertube.models.ArtistItem
import re.muwmix.yuma.innertube.models.PlaylistItem
import re.muwmix.yuma.innertube.models.SongItem
import re.muwmix.yuma.innertube.models.YTItem
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.toMediaMetadata
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.ItemExplicitBadge
import re.muwmix.yuma.ui.component.ItemThumbnail
import re.muwmix.yuma.ui.component.LocalMenuState
import re.muwmix.yuma.ui.component.MenuState
import re.muwmix.yuma.ui.haptics.YumaHaptics
import re.muwmix.yuma.ui.haptics.rememberYumaHaptics
import re.muwmix.yuma.ui.menu.YouTubeAlbumMenu
import re.muwmix.yuma.ui.menu.YouTubeArtistMenu
import re.muwmix.yuma.ui.menu.YouTubePlaylistMenu
import re.muwmix.yuma.ui.menu.YouTubeSongMenu
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun OnlineSearchTopResultCard(
    item: YTItem,
    navController: NavController,
    playerConnection: PlayerConnection,
    isPlaying: Boolean,
    mediaMetadata: MediaMetadata?,
    coroutineScope: CoroutineScope,
    modifier: Modifier = Modifier,
    menuState: MenuState = LocalMenuState.current,
    haptics: YumaHaptics = rememberYumaHaptics(),
) {
    val context = LocalContext.current
    val useBlurredBackground = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val hasBlurredBackground = useBlurredBackground && !item.thumbnail.isNullOrBlank()
    val isArtist = item is ArtistItem
    val fallbackGlow = MaterialTheme.colorScheme.primary
    var extractedGlow by remember(item.thumbnail) { mutableStateOf<Color?>(null) }

    LaunchedEffect(item.thumbnail, useBlurredBackground) {
        extractedGlow =
            if (useBlurredBackground) {
                null
            } else {
                extractTopResultGlowColor(context, item.thumbnail)
            }
    }

    val blurredBackgroundEffect =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                android.graphics.RenderEffect
                    .createBlurEffect(70f, 70f, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            } else {
                null
            }
        }
    val blurredBackgroundRequest =
        remember(context, item.thumbnail) {
            val thumbnailUrl = item.thumbnail?.resize(256, 256)
            ImageRequest
                .Builder(context)
                .data(thumbnailUrl)
                .size(256, 256)
                .allowHardware(true)
                .build()
        }
    val titleColor =
        if (hasBlurredBackground) Color.White else MaterialTheme.colorScheme.onSurface
    val subtitleColor =
        if (hasBlurredBackground) {
            Color.White.copy(alpha = 0.82f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val overflowTint =
        if (hasBlurredBackground) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    val glowColor by animateColorAsState(
        targetValue = extractedGlow ?: fallbackGlow,
        animationSpec = tween(durationMillis = 320),
        label = "topResultGlow",
    )

    val longClick: () -> Unit = {
        haptics.longPress()
        menuState.show {
            when (item) {
                is SongItem -> {
                    YouTubeSongMenu(
                        song = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }

                is AlbumItem -> {
                    YouTubeAlbumMenu(
                        albumItem = item,
                        navController = navController,
                        onDismiss = menuState::dismiss,
                    )
                }

                is ArtistItem -> {
                    YouTubeArtistMenu(
                        artist = item,
                        onDismiss = menuState::dismiss,
                    )
                }

                is PlaylistItem -> {
                    YouTubePlaylistMenu(
                        playlist = item,
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss,
                    )
                }
            }
        }
    }

    val onClick: () -> Unit = {
        when (item) {
            is SongItem -> {
                if (item.id == mediaMetadata?.id) {
                    playerConnection.player.togglePlayPause()
                } else {
                    playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                }
            }

            is AlbumItem -> {
                navController.navigate("album/${item.id}")
            }

            is ArtistItem -> {
                navController.navigate("artist/${item.id}")
            }

            is PlaylistItem -> {
                navController.navigate("online_playlist/${item.id}")
            }
        }
    }

    val subtitle =
        when (item) {
            is SongItem -> {
                joinByBullet(
                    item.artists.joinToString { it.name },
                    makeTimeString(item.duration?.times(1000L), context),
                    item.viewCountText,
                )
            }

            is AlbumItem -> {
                joinByBullet(item.artists?.joinToString { it.name }, item.year?.toString())
            }

            is ArtistItem -> null

            is PlaylistItem -> {
                joinByBullet(item.author?.name, item.songCountText)
            }
        }

    val isActive =
        when (item) {
            is SongItem -> mediaMetadata?.id == item.id
            is AlbumItem -> mediaMetadata?.album?.id == item.id
            else -> false
        }

    val cardShape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge)
    val thumbShape = if (isArtist) CircleShape else RoundedCornerShape(YumaThumbnailCornerRadius)
    val thumbSize = if (isArtist) 72.dp else 64.dp

    val paletteGlowModifier =
        if (useBlurredBackground) {
            Modifier
        } else {
            Modifier.drawWithCache {
                val radialGlow =
                    Brush.radialGradient(
                        colors =
                            listOf(
                                glowColor.copy(alpha = 0.28f),
                                glowColor.copy(alpha = 0.10f),
                                Color.Transparent,
                            ),
                        center = Offset(size.width * 0.16f, size.height * 0.5f),
                        radius = size.maxDimension * 0.8f,
                    )
                val ambientWash =
                    Brush.horizontalGradient(
                        colors =
                            listOf(
                                glowColor.copy(alpha = 0.12f),
                                Color.Transparent,
                            ),
                    )
                onDrawBehind {
                    drawRect(brush = ambientWash)
                    drawRect(brush = radialGlow)
                }
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .containerTransformSource(
                    key =
                        when (item) {
                            is AlbumItem -> "album-${item.id}"
                            is ArtistItem -> "artist-${item.id}"
                            is PlaylistItem -> "playlist-${item.id}"
                            else -> null
                        },
                    cornerRadius = SettingsDimensions.SegmentedCornerLarge,
                    coverUrl = item.thumbnail,
                )
                .yumaClickable(
                    onClick = onClick,
                    onLongClick = longClick,
                )
                .yumaGlassCard(shape = cardShape)
                .clip(cardShape)
                .then(paletteGlowModifier),
    ) {
        if (hasBlurredBackground) {
            AsyncImage(
                model = blurredBackgroundRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = 0.55f
                            renderEffect = blurredBackgroundEffect
                        },
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.35f),
                                0.55f to Color.Black.copy(alpha = 0.62f),
                                1f to Color.Black.copy(alpha = 0.88f),
                            ),
                        ),
            )
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .border(
                            width = SettingsDimensions.GlassBorderThickness,
                            color = LocalYumaColors.current.glassBorder,
                            shape = cardShape,
                        ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            ItemThumbnail(
                thumbnailUrl = item.thumbnail,
                isActive = isActive,
                isPlaying = isPlaying,
                shape = thumbShape,
                modifier = Modifier.size(thumbSize),
            )
            Spacer(Modifier.width(14.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank() || item.explicit) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (item.explicit) {
                            CompositionLocalProvider(LocalContentColor provides subtitleColor) {
                                ItemExplicitBadge()
                            }
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = subtitleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            IconButton(onClick = longClick) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                    tint = overflowTint,
                )
            }
        }
    }
}

private suspend fun extractTopResultGlowColor(
    context: Context,
    url: String?,
): Color? {
    if (url.isNullOrBlank()) return null
    val bitmap =
        withContext(Dispatchers.IO) {
            val request =
                ImageRequest.Builder(context)
                    .data(url)
                    .size(64)
                    .allowHardware(false)
                    .build()
            context.imageLoader.execute(request).image?.toBitmap()
        } ?: return null

    return withContext(Dispatchers.Default) {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
        val swatch =
            palette.vibrantSwatch
                ?: palette.lightVibrantSwatch
                ?: palette.dominantSwatch
                ?: palette.mutedSwatch
                ?: return@withContext null
        Color(swatch.rgb)
    }
}
