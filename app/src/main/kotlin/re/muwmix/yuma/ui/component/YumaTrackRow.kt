/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.LikeSource
import re.muwmix.yuma.constants.SpotifySyncLikesKey
import re.muwmix.yuma.constants.UseSpotifyHomeKey
import re.muwmix.yuma.constants.YumaThumbnailCornerRadius
import re.muwmix.yuma.constants.YumaTrackFlatCornerRadius
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.extensions.toMediaItem
import re.muwmix.yuma.ui.main.LocalPureBlack
import re.muwmix.yuma.ui.main.LocalSwipeToSong
import re.muwmix.yuma.ui.screens.settings.components.segmentedSettingsItemShape
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.LocalYumaSurfaceColor
import re.muwmix.yuma.ui.theme.YumaSegmentPosition
import re.muwmix.yuma.ui.theme.rememberYumaPixelActiveSurfaceColor
import re.muwmix.yuma.ui.theme.scrollCurveItem
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.resize
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.joinByBullet
import re.muwmix.yuma.utils.makeTimeString
import re.muwmix.yuma.utils.rememberPreference

enum class YumaTrackRowStyle {
    Flat,
    Segmented,
}

private val TrackThumbnailSize = 54.dp
private val TrackMenuButtonSize = 36.dp
private val TrackRowMinHeight = 70.dp
private const val TRACK_ROW_PRESSED_SCALE = 0.97f
private const val TRACK_ACTION_PRESSED_SCALE = 0.88f

@Composable
fun rememberEffectiveLiked(
    song: SongEntity,
    source: LikeSource = LikeSourceResolver.resolve(mediaId = song.id, isLocal = song.isLocal),
): Boolean {
    val useSpotifyHome by rememberPreference(UseSpotifyHomeKey, false)
    val syncSpotifyLikes by rememberPreference(SpotifySyncLikesKey, false)
    return song.effectiveLiked(useSpotifyHome, syncSpotifyLikes, source)
}

@Composable
fun YumaTrackRow(
    song: Song,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    style: YumaTrackRowStyle = YumaTrackRowStyle.Flat,
    segmentPosition: YumaSegmentPosition = YumaSegmentPosition.Single,
    segmentIndex: Int = 0,
    segmentCount: Int = 1,
    albumIndex: Int? = null,
    viewCountText: String? = null,
    showBadges: Boolean = true,
    showLikedIcon: Boolean = true,
    showInLibraryIcon: Boolean = false,
    showDownloadIcon: Boolean = true,
    showSongIconPlaceholder: Boolean = false,
    sourceBadge: (@Composable () -> Unit)? = null,
    isDownloaded: Boolean = false,
    downloadState: Int? = if (isDownloaded) Download.STATE_COMPLETED else null,
    downloadProgress: Float = -1f,
    isFavorite: Boolean = rememberEffectiveLiked(song.song),
    isLiked: Boolean = isFavorite,
    inLibrary: Boolean = song.song.inLibrary != null,
    onToggleLike: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    isSwipeable: Boolean = true,
    swipeContentBackgroundColor: Color = Color.Transparent,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    val swipeEnabled = LocalSwipeToSong.current

    val subtitle =
        remember(song.artists, viewCountText) {
            joinByBullet(
                song.artists.joinToString { it.name },
                viewCountText,
            )
        }
    val durationMs = if (song.song.duration > 0) song.song.duration * 1000L else 0L
    val resolvedDownloadState = downloadState ?: if (isDownloaded) Download.STATE_COMPLETED else null

    val rowContent: @Composable () -> Unit = {
        YumaTrackRow(
            title = song.song.title,
            subtitle = subtitle,
            thumbnailUrl = song.song.thumbnailUrl,
            durationMs = durationMs,
            isExplicit = song.song.explicit,
            onClick = onClick,
            onLongClick = onLongClick,
            onMenuClick = onMenuClick,
            isLiked = isLiked,
            onToggleLike = onToggleLike,
            albumIndex = albumIndex,
            showLikedIcon = showLikedIcon,
            showInLibraryIcon = showInLibraryIcon,
            inLibrary = inLibrary,
            showDownloadIcon = showDownloadIcon,
            downloadState = resolvedDownloadState,
            downloadProgress = downloadProgress,
            showSongIconPlaceholder = showSongIconPlaceholder,
            showBadges = showBadges,
            sourceBadge = sourceBadge,
            isSelected = isSelected,
            isActive = isActive,
            isPlaying = isPlaying,
            style = style,
            segmentPosition = segmentPosition,
            segmentIndex = segmentIndex,
            segmentCount = segmentCount,
            trailingContent = trailingContent,
            modifier = modifier,
        )
    }

    if (isSwipeable && swipeEnabled) {
        SwipeToSongBox(
            mediaItem = song.toMediaItem(),
            modifier = Modifier.fillMaxWidth(),
            contentBackgroundColor = swipeContentBackgroundColor,
        ) {
            rowContent()
        }
    } else {
        rowContent()
    }
}

@Composable
fun YumaTrackRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    durationMs: Long,
    isExplicit: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    albumIndex: Int? = null,
    showLikedIcon: Boolean = true,
    showInLibraryIcon: Boolean = false,
    inLibrary: Boolean = false,
    showDownloadIcon: Boolean = false,
    downloadState: Int? = null,
    downloadProgress: Float = -1f,
    showSongIconPlaceholder: Boolean = false,
    showBadges: Boolean = true,
    sourceBadge: (@Composable () -> Unit)? = null,
    isSelected: Boolean = false,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    style: YumaTrackRowStyle = YumaTrackRowStyle.Flat,
    segmentPosition: YumaSegmentPosition = YumaSegmentPosition.Single,
    segmentIndex: Int = 0,
    segmentCount: Int = 1,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val pureBlack = LocalPureBlack.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val context = LocalContext.current

    val durationText =
        remember(durationMs, context) {
            if (durationMs > 0L) {
                makeTimeString(durationMs, context)
            } else {
                ""
            }
        }

    val flatShape = remember { RoundedCornerShape(YumaTrackFlatCornerRadius) }
    val thumbnailShape = remember { RoundedCornerShape(YumaThumbnailCornerRadius) }
    val resizedThumbnailUrl = remember(thumbnailUrl) { thumbnailUrl?.resize(200, 200) }
    val segmentedShape = segmentedSettingsItemShape(segmentIndex, segmentCount)

    val activeBgColor =
        when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (pureBlack) 0.28f else 0.42f)
            isActive -> yumaColors.glassBorder.copy(alpha = if (pureBlack) 0.22f else 0.16f)
            else -> Color.Transparent
        }

    val activePixelBg = if ((isSelected || isActive) && tokens.pixelCornersEnabled) {
        rememberYumaPixelActiveSurfaceColor()
    } else {
        null
    }
    val parentSurfaceColor = LocalYumaSurfaceColor.current
    val effectiveRowSurfaceColor = if (tokens.pixelCornersEnabled) {
        when {
            activePixelBg != null -> activePixelBg
            style == YumaTrackRowStyle.Segmented -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> parentSurfaceColor
        }
    } else {
        parentSurfaceColor
    }

    val segmentedBgColor =
        when {
            activePixelBg != null -> activePixelBg
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (pureBlack) 0.30f else 0.45f)
            isActive -> yumaColors.glassBorder.copy(alpha = if (pureBlack) 0.26f else 0.22f)
            pureBlack -> Color.Black
            else -> yumaColors.glassBackground
        }

    val rowPressedScale = if (animationsDisabled) 1f else TRACK_ROW_PRESSED_SCALE
    val actionPressedScale = if (animationsDisabled) 1f else TRACK_ACTION_PRESSED_SCALE

    val rowSurfaceModifier =
        when (style) {
            YumaTrackRowStyle.Segmented ->
                Modifier
                    .yumaClickable(
                        enabled = enabled,
                        pressedScale = rowPressedScale,
                        immediatePress = true,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    )
                    .yumaHardShadow(
                        shape = segmentedShape,
                        enabled = tokens.hardShadowEnabled,
                        offsetX = 2.dp,
                        offsetY = 2.dp,
                        segmentPosition = segmentPosition,
                    )
                    .yumaGlassCard(
                        shape = segmentedShape,
                        backgroundColor = segmentedBgColor,
                        borderColor = yumaColors.glassBorder,
                        position = segmentPosition,
                    )
                    .clip(segmentedShape)
            YumaTrackRowStyle.Flat ->
                Modifier
                    .padding(horizontal = 8.dp)
                    .yumaClickable(
                        enabled = enabled,
                        pressedScale = rowPressedScale,
                        immediatePress = true,
                        onLongClick = onLongClick,
                        onClick = onClick,
                    )
                    .clip(flatShape)
                    .background(activeBgColor)
        }

    val hasTrailing =
        onToggleLike != null || trailingContent != null || onMenuClick != null
    val endPadding =
        when {
            !hasTrailing -> 12.dp
            style == YumaTrackRowStyle.Flat -> 14.dp
            else -> 8.dp
        }

    Box(
        modifier = modifier.fillMaxWidth().heightIn(min = TrackRowMinHeight).scrollCurveItem(),
    ) {
        CompositionLocalProvider(LocalYumaSurfaceColor provides effectiveRowSurfaceColor) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                rowSurfaceModifier
                    .fillMaxWidth()
                    .heightIn(min = TrackRowMinHeight)
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = endPadding),
        ) {
            ItemThumbnail(
                thumbnailUrl = resizedThumbnailUrl,
                albumIndex = albumIndex,
                isSelected = isSelected,
                isActive = isActive,
                isPlaying = isPlaying,
                shape = thumbnailShape,
                placeholderIconRes = if (showSongIconPlaceholder) R.drawable.music_note else null,
                thumbnailSize = TrackThumbnailSize,
                modifier = Modifier.size(TrackThumbnailSize),
            )

            Spacer(Modifier.width(14.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showBadges) {
                        sourceBadge?.invoke()
                        if (showLikedIcon && isLiked && onToggleLike == null) {
                            ItemFavoriteBadge()
                        }
                        if (isExplicit) {
                            ItemExplicitBadge()
                        }
                        if (showInLibraryIcon && inLibrary) {
                            ItemLibraryBadge()
                        }
                        if (showDownloadIcon && downloadState != null) {
                            ItemDownloadBadge(
                                downloadState,
                                percent = downloadProgress,
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (durationText.isNotEmpty()) {
                        Box(
                            modifier =
                                Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = durationText,
                                fontFamily = LocalAccentFontFamily.current,
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (hasTrailing) {
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onToggleLike != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .size(TrackMenuButtonSize)
                                    .yumaClickable(
                                        pressedScale = actionPressedScale,
                                        onClick = onToggleLike,
                                    )
                                    .clip(CircleShape),
                        ) {
                            Icon(
                                painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                                contentDescription = null,
                                tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    trailingContent?.invoke(this)

                    if (onMenuClick != null) {
                        YumaTrackMenuButton(
                            onClick = onMenuClick,
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
fun YumaTrackMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(TrackMenuButtonSize)
                .yumaClickable(
                    pressedScale = 1f,
                    onClick = onClick,
                )
                .clip(CircleShape),
    ) {
        Icon(
            painter = painterResource(R.drawable.more_vert),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}
