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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.Album
import re.muwmix.yuma.db.entities.Artist
import re.muwmix.yuma.db.entities.ArtistEntity
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.innertube.pages.ArtistPage
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.playback.queues.YouTubeQueue
import re.muwmix.yuma.ui.component.LocalArtworkAccentColor
import re.muwmix.yuma.ui.component.YumaHeroHeaderContainer
import re.muwmix.yuma.ui.component.YumaPlayActionButton
import re.muwmix.yuma.ui.component.rememberArtworkPlayButtonColors
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.resize

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistHeroContent(
    artistPage: ArtistPage?,
    libraryArtist: Artist?,
    librarySongs: List<Song>,
    libraryAlbums: List<Album>,
    showLocal: Boolean,
    thumbnailUrl: String?,
    systemBarsTopPadding: Dp,
    headerProgress: () -> Float,
    disableBlur: Boolean = false,
    playerConnection: PlayerConnection,
    modifier: Modifier = Modifier,
    database: MusicDatabase = LocalDatabase.current,
) {
    val artistName = artistPage?.artist?.title ?: libraryArtist?.artist?.name

    YumaHeroHeaderContainer(
        systemBarsTopPadding = systemBarsTopPadding,
        headerProgress = headerProgress,
        thumbnailUrl = thumbnailUrl?.resize(1080, 1080, smartCrop = false),
        disableBlur = disableBlur,
        modifier = modifier,
    ) {
        // Artist Name
        Text(
            text = artistName ?: stringResource(R.string.unknown_artist),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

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

        val yumaColors = LocalYumaColors.current
        val tokens = LocalYumaDesignTokens.current
        val actionButtonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
        val artworkAccent = LocalArtworkAccentColor.current?.value
        val isSubscribed = libraryArtist?.artist?.bookmarkedAt != null
        val subscribeContentDescription =
            stringResource(
                if (isSubscribed) R.string.subscribed else R.string.subscribe,
            )
        val subscribeBg = yumaColors.artworkGlassBackground
        val subscribeFg =
            if (isSubscribed) {
                artworkAccent ?: MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        val (playBg, playFg) = rememberArtworkPlayButtonColors(enabled = playEnabled)

        val radioEndpoint = artistPage?.artist?.radioEndpoint
        val radioLabel = stringResource(R.string.radio)
        val defaultArtistName = stringResource(R.string.unknown_artist)
        val queueTitle = libraryArtist?.artist?.name ?: artistName ?: defaultArtistName

        val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
        val currentQueueTitle by playerConnection.queueTitle.collectAsStateWithLifecycle()
        val currentQueueOriginRoute by playerConnection.queueOriginRoute.collectAsStateWithLifecycle()
        val playPlaylistRoute = playEndpoint?.playlistId?.let { "online_playlist/$it" }
        val shufflePlaylistRoute = artistPage?.artist?.shuffleEndpoint?.playlistId?.let { "online_playlist/$it" }
        val isThisArtistActive =
            if (!showLocal) {
                (playPlaylistRoute != null && currentQueueOriginRoute == playPlaylistRoute) ||
                    (shufflePlaylistRoute != null && currentQueueOriginRoute == shufflePlaylistRoute)
            } else {
                currentQueueTitle != null && currentQueueTitle == queueTitle && librarySongs.isNotEmpty()
            }
        val isThisArtistPlaying = isThisArtistActive && isPlaying

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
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
                        .yumaHardShadow(
                            shape = actionButtonShape,
                            enabled = tokens.hardShadowEnabled,
                            offsetX = 2.dp,
                            offsetY = 2.dp,
                        )
                        .yumaGlassCard(
                            shape = actionButtonShape,
                            backgroundColor = yumaColors.artworkGlassBackground,
                            borderColor = yumaColors.artworkGlassBorder,
                        )
                        .clip(actionButtonShape)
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

            YumaPlayActionButton(
                onClick = {
                    if (isThisArtistActive) {
                        playerConnection.player.togglePlayPause()
                    } else if (!showLocal) {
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
                containerColor = playBg,
                contentColor = playFg,
                isPlaying = isThisArtistPlaying,
                enabled = playEnabled,
                modifier = Modifier.weight(1f),
            )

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
                            .yumaHardShadow(
                                shape = actionButtonShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = actionButtonShape,
                                backgroundColor = subscribeBg,
                                borderColor = yumaColors.artworkGlassBorder,
                            )
                            .clip(actionButtonShape)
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
                            .yumaHardShadow(
                                shape = actionButtonShape,
                                enabled = tokens.hardShadowEnabled,
                                offsetX = 2.dp,
                                offsetY = 2.dp,
                            )
                            .yumaGlassCard(
                                shape = actionButtonShape,
                                backgroundColor = yumaColors.artworkGlassBackground,
                                borderColor = yumaColors.artworkGlassBorder,
                            )
                            .clip(actionButtonShape)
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
    }
}
