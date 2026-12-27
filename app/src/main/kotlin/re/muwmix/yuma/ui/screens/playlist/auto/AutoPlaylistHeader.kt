/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.screens.playlist.auto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastSumBy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AppBarHeight
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.extensions.togglePlayPause
import re.muwmix.yuma.playback.PlayerConnection
import re.muwmix.yuma.playback.queues.ListQueue
import re.muwmix.yuma.ui.component.ImmersiveArtworkTokens
import re.muwmix.yuma.ui.component.LocalArtworkAccentColor
import re.muwmix.yuma.ui.component.YumaImmersiveArtworkHeader
import re.muwmix.yuma.ui.component.YumaPlayActionButton
import re.muwmix.yuma.ui.component.rememberArtworkPlayButtonColors
import re.muwmix.yuma.ui.screens.playlist.MetadataChip
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.HeaderDownloadProgressIndicator
import re.muwmix.yuma.ui.utils.HeaderDownloadState
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun AutoPlaylistHeader(
    playlist: String,
    songs: List<Song>,
    downloadState: HeaderDownloadState,
    globalProgress: Float?,
    onDownloadToggle: () -> Unit,
    onRemoveConfirm: () -> Unit,
    onProgressNavigate: () -> Unit,
    playerConnection: PlayerConnection,
    headerProgress: () -> Float,
    disableBlur: Boolean = false,
    modifier: Modifier = Modifier,
    systemBarsTopPadding: Dp = WindowInsets.systemBars.asPaddingValues().calculateTopPadding(),
    likeLength: Int = songs.fastSumBy { it.song.duration },
    globalPaused: Boolean = false,
) {
    val thumbnailUrl = songs.firstOrNull()?.song?.thumbnailUrl
    val hasArtwork = !thumbnailUrl.isNullOrBlank()
    val tokens = LocalYumaDesignTokens.current
    val coverShape = rememberYumaCardShape(tokens, radiusOverrideDp = 16f)
    val actionButtonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hasArtwork) {
                    Modifier.heightIn(min = ImmersiveArtworkTokens.HeaderMinHeight)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (hasArtwork) {
            YumaImmersiveArtworkHeader(
                thumbnailUrl = thumbnailUrl,
                progress = headerProgress,
                disableBlur = disableBlur,
                modifier = Modifier.matchParentSize(),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (hasArtwork) systemBarsTopPadding + AppBarHeight else 16.dp,
                    bottom = 16.dp,
                ),
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (!hasArtwork) {
                Surface(
                    modifier = Modifier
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
                text = playlist,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 32.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetadataChip(
                    icon = R.drawable.music_note,
                    text =
                        pluralStringResource(
                            R.plurals.n_song,
                            songs.size,
                            songs.size,
                        ),
                    useRollingAccent = true,
                    modifier = Modifier.weight(1f, fill = false),
                )

                val context = LocalContext.current
                MetadataChip(
                    icon = R.drawable.timer,
                    text = makeTimeString(likeLength * 1000L, context),
                    useRollingAccent = true,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            val shuffleLabel = stringResource(R.string.shuffle)
            val downloadLabel = stringResource(R.string.download)
            val downloadsLabel = stringResource(R.string.downloads)
            val queueLabel = stringResource(R.string.add_to_queue)

            val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
            val queueTitle by playerConnection.queueTitle.collectAsStateWithLifecycle()
            val isThisPlaylistActive = queueTitle != null && queueTitle == playlist && songs.isNotEmpty()
            val isThisPlaylistPlaying = isThisPlaylistActive && isPlaying

            val yumaColors = LocalYumaColors.current
            val artworkAccent = LocalArtworkAccentColor.current?.value
            val (playBg, playFg) = rememberArtworkPlayButtonColors()

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                onClick = {
                                    when (downloadState) {
                                        HeaderDownloadState.Completed -> onRemoveConfirm()
                                        else -> onDownloadToggle()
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
                                contentDescription = downloadLabel
                                role = Role.Button
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    when (val state = downloadState) {
                        HeaderDownloadState.Completed -> {
                            Icon(
                                painter = painterResource(R.drawable.offline),
                                contentDescription = null,
                                tint = artworkAccent ?: MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                            )
                        }

                        is HeaderDownloadState.Partial -> {
                            HeaderDownloadProgressIndicator(
                                progress = state.progress,
                                icon = R.drawable.download,
                            )
                        }

                        else -> {
                            Icon(
                                painter = painterResource(R.drawable.download),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                            )
                        }
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                onClick = onProgressNavigate,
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
                                contentDescription = downloadsLabel
                                role = Role.Button
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    if (globalProgress != null && globalProgress > 0f) {
                        HeaderDownloadProgressIndicator(
                            progress = globalProgress,
                            paused = globalPaused,
                            icon = R.drawable.list,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.list),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                        )
                    }
                }

                YumaPlayActionButton(
                    onClick = {
                        if (isThisPlaylistActive) {
                            playerConnection.player.togglePlayPause()
                        } else {
                            playerConnection.playQueue(
                                ListQueue(
                                    title = playlist,
                                    items = songs.map { it.toMediaItem() },
                                ),
                            )
                        }
                    },
                    containerColor = playBg,
                    contentColor = playFg,
                    isPlaying = isThisPlaylistPlaying,
                    modifier = Modifier.weight(1f),
                )

                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                onClick = {
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = playlist,
                                            items = songs.shuffled().map { it.toMediaItem() },
                                        ),
                                    )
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
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .yumaClickable(
                                pressedScale = SettingsAnimations.PressScale,
                                onClick = {
                                    playerConnection.addToQueue(
                                        items = songs.map { it.toMediaItem() },
                                    )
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
                                contentDescription = queueLabel
                                role = Role.Button
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.playlist_add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
