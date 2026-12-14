/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.artist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.ArtistEntity
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.innertube.pages.ArtistPage
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.HeaderType
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.utils.resize

@Composable
fun ArtistMorphingHeader(
    imageUrl: String?,
    collapseFraction: Float,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") disableBlur: Boolean = false,
) {
    if (imageUrl != null) {
        val density = LocalDensity.current
        val screenWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
        val screenWidthDp = with(density) { screenWidthPx.toDp() }
        val expandedHeightDp = screenWidthDp * HeaderType.ARTIST.heightRatio
        val backgroundColor = MaterialTheme.colorScheme.background
        val fraction = collapseFraction.coerceIn(0f, 1f)

        Box(
            modifier =
                modifier
                    .fillMaxWidth()
                    .height(expandedHeightDp)
                    .graphicsLayer {
                        alpha = (1f - fraction * 1.15f).coerceIn(0f, 1f)
                        translationY = -fraction * size.height * 0.25f
                    },
        ) {
            AsyncImage(
                model = imageUrl.resize(1080, 1080, smartCrop = false),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to backgroundColor.copy(alpha = 0.20f),
                                0.35f to Color.Transparent,
                                0.62f to backgroundColor.copy(alpha = 0.45f),
                                0.85f to backgroundColor.copy(alpha = 0.88f),
                                1.0f to backgroundColor,
                            ),
                        ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistHeroContent(
    artistPage: ArtistPage?,
    libraryArtist: Artist?,
    librarySongs: List<Song>,
    libraryAlbums: List<Album>,
    showLocal: Boolean,
    expandedHeight: Dp,
    topPadding: Dp,
    playerConnection: PlayerConnection,
    modifier: Modifier = Modifier,
    database: MusicDatabase = LocalDatabase.current,
) {
    val artistName = artistPage?.artist?.title ?: libraryArtist?.artist?.name

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = topPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(expandedHeight * 0.32f))

        // Artist Name
        Text(
            text = artistName ?: stringResource(R.string.unknown_artist),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        // Artist Description (compact expandable card)
        val description = artistPage?.description
        if (!description.isNullOrBlank()) {
            var isExpanded by rememberSaveable { mutableStateOf(false) }
            val yumaColors = LocalYumaColors.current
            val bioShape = RoundedCornerShape(SettingsDimensions.LibraryCardRadius)

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = SettingsDimensions.SpaceS)
                        .yumaClickable(
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = { isExpanded = !isExpanded },
                        )
                        .yumaGlassCard(
                            shape = bioShape,
                            backgroundColor = yumaColors.glassBackground,
                            borderColor = yumaColors.glassBorder,
                            position = YumaSegmentPosition.Single,
                        )
                        .clip(bioShape)
                        .animateContentSize()
                        .padding(horizontal = SettingsDimensions.SpaceM, vertical = SettingsDimensions.SpaceM),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.about),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        painter = painterResource(id = R.drawable.expand_more),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = if (isExpanded) 180f else 0f },
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = description,
                    style = if (isExpanded) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val songsLabel = stringResource(R.string.songs)
        val albumsLabel = stringResource(R.string.albums)
        val monthlyListenersLabel = stringResource(R.string.monthly_listeners)
        val subscribersLabel = stringResource(R.string.subscribers)
        val artistStats =
            remember(
                showLocal,
                artistPage,
                librarySongs.size,
                libraryAlbums.size,
                songsLabel,
                albumsLabel,
                monthlyListenersLabel,
                subscribersLabel,
            ) {
                buildArtistStats(
                    showLocal = showLocal,
                    artistPage = artistPage,
                    librarySongCount = librarySongs.size,
                    libraryAlbumCount = libraryAlbums.size,
                    songsLabel = songsLabel,
                    albumsLabel = albumsLabel,
                    monthlyListenersLabel = monthlyListenersLabel,
                    subscribersLabel = subscribersLabel,
                )
            }

        if (artistStats.isNotEmpty()) {
            ArtistStatsButtonGroup(stats = artistStats)
        }

        // Action Buttons
        val shuffleEnabled = if (showLocal) librarySongs.isNotEmpty() else artistPage?.artist?.shuffleEndpoint != null
        val shuffleLabel = stringResource(R.string.shuffle)

        val playEndpoint = if (!showLocal) artistPage?.artist?.playEndpoint ?: artistPage?.artist?.shuffleEndpoint else null
        val playEnabled = if (showLocal) librarySongs.isNotEmpty() else playEndpoint != null

        val isSubscribed = libraryArtist?.artist?.bookmarkedAt != null
        val subscribeContentDescription =
            stringResource(
                if (isSubscribed) R.string.subscribed else R.string.subscribe,
            )
        val subscribeBg =
            if (isSubscribed) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                Color.White.copy(alpha = 0.08f)
            }
        val subscribeFg =
            if (isSubscribed) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }

        val radioEndpoint = artistPage?.artist?.radioEndpoint
        val radioLabel = stringResource(R.string.radio)
        val defaultArtistName = stringResource(R.string.unknown_artist)
        val queueTitle = libraryArtist?.artist?.name ?: artistName ?: defaultArtistName

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding, vertical = 8.dp)
                    .animateContentSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .yumaClickable(
                            enabled = shuffleEnabled,
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = {
                                if (!showLocal) {
                                    artistPage?.artist?.shuffleEndpoint?.let { shuffleEndpoint ->
                                        playerConnection.playQueue(YouTubeQueue(shuffleEndpoint))
                                    }
                                } else if (librarySongs.isNotEmpty()) {
                                    val shuffledSongs = librarySongs.shuffled()
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = queueTitle,
                                            items = shuffledSongs.map { it.toMediaItem() },
                                        ),
                                    )
                                }
                            },
                        )
                        .yumaGlassCard(
                            shape = CircleShape,
                            backgroundColor = Color.White.copy(alpha = 0.08f),
                            borderColor = Color.White.copy(alpha = 0.12f),
                            strokeWidth = 1.dp,
                        )
                        .clip(CircleShape)
                        .semantics(mergeDescendants = true) {
                            contentDescription = shuffleLabel
                            role = Role.Button
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.shuffle),
                    contentDescription = null,
                    tint =
                        if (shuffleEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }

            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .yumaClickable(
                            enabled = playEnabled,
                            pressedScale = SettingsAnimations.PressScale,
                            onClick = {
                                if (!showLocal) {
                                    playEndpoint?.let {
                                        playerConnection.playQueue(YouTubeQueue(it))
                                    }
                                } else if (librarySongs.isNotEmpty()) {
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = queueTitle,
                                            items = librarySongs.map { it.toMediaItem() },
                                        ),
                                    )
                                }
                            },
                        )
                        .background(
                            color =
                                if (playEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                                },
                            shape = CircleShape,
                        )
                        .clip(CircleShape)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                        },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        tint =
                            if (playEnabled) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.38f)
                            },
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.play),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color =
                            if (playEnabled) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.38f)
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AnimatedVisibility(
                visible = !showLocal,
                enter = fadeIn(tween(150)) + expandHorizontally(tween(150)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(150)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                onClick = {
                                    database.transaction {
                                        val artist = libraryArtist?.artist
                                        if (artist != null) {
                                            update(artist.toggleLike())
                                        } else {
                                            artistPage?.artist?.let {
                                                insert(
                                                    ArtistEntity(
                                                        id = it.id,
                                                        name = it.title,
                                                        channelId = it.channelId,
                                                        thumbnailUrl = it.thumbnail,
                                                    ).toggleLike(),
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                            .yumaGlassCard(
                                shape = CircleShape,
                                backgroundColor = subscribeBg,
                                borderColor = Color.White.copy(alpha = 0.12f),
                                strokeWidth = 1.dp,
                            )
                            .clip(CircleShape)
                            .semantics(mergeDescendants = true) {
                                contentDescription = subscribeContentDescription
                                role = Role.Checkbox
                                toggleableState = ToggleableState(isSubscribed)
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter =
                            painterResource(
                                if (isSubscribed) R.drawable.done else R.drawable.add,
                            ),
                        contentDescription = null,
                        tint = subscribeFg,
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                }
            }

            AnimatedVisibility(
                visible = radioEndpoint != null,
                enter = fadeIn(tween(150)) + expandHorizontally(tween(150)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(150)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                onClick = {
                                    radioEndpoint?.let {
                                        playerConnection.playQueue(YouTubeQueue(it))
                                    }
                                },
                            )
                            .yumaGlassCard(
                                shape = CircleShape,
                                backgroundColor = Color.White.copy(alpha = 0.08f),
                                borderColor = Color.White.copy(alpha = 0.12f),
                                strokeWidth = 1.dp,
                            )
                            .clip(CircleShape)
                            .semantics(mergeDescendants = true) {
                                contentDescription = radioLabel
                                role = Role.Button
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.radio),
                        contentDescription = null,
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
