/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package moe.rukamori.archivetune.ui.component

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
import androidx.compose.runtime.getValue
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
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.constants.SwipeToSongKey
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.screens.settings.components.segmentedSettingsItemShape
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.YumaSegmentPosition
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.utils.resize
import moe.rukamori.archivetune.utils.joinByBullet
import moe.rukamori.archivetune.utils.makeTimeString
import moe.rukamori.archivetune.utils.rememberPreference

enum class YumaTrackRowStyle {
    Flat,
    Segmented,
}

private val TrackThumbnailSize = 52.dp
private val TrackThumbnailCornerRadius = 12.dp
private val TrackFlatCornerRadius = 14.dp
private val TrackMenuButtonSize = 36.dp
private val TrackRowMinHeight = 68.dp
private const val TRACK_ROW_PRESSED_SCALE = 0.985f
private const val TRACK_ACTION_PRESSED_SCALE = 0.88f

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
    isDownloaded: Boolean = false,
    downloadState: Int? = if (isDownloaded) Download.STATE_COMPLETED else null,
    downloadProgress: Float = -1f,
    isFavorite: Boolean = song.song.liked,
    isLiked: Boolean = isFavorite,
    inLibrary: Boolean = song.song.inLibrary != null,
    onToggleLike: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    isSwipeable: Boolean = true,
    swipeContentBackgroundColor: Color? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    val swipeEnabled by rememberPreference(SwipeToSongKey, defaultValue = false)
    val pureBlack by rememberPreference(PureBlackKey, defaultValue = false)

    val subtitle =
        joinByBullet(
            song.artists.joinToString { it.name },
            viewCountText,
        )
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
        val resolvedSwipeBg =
            swipeContentBackgroundColor
                ?: if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface
        SwipeToSongBox(
            mediaItem = song.toMediaItem(),
            modifier = Modifier.fillMaxWidth(),
            contentBackgroundColor = resolvedSwipeBg,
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
    val pureBlack by rememberPreference(PureBlackKey, defaultValue = false)
    val animationsDisabled = LocalAnimationsDisabled.current
    val yumaColors = LocalYumaColors.current
    val context = LocalContext.current
    val haptics = rememberYumaHaptics()

    val durationText =
        if (durationMs > 0L) {
            makeTimeString(durationMs, context)
        } else {
            ""
        }

    val flatShape = RoundedCornerShape(TrackFlatCornerRadius)
    val segmentedShape = segmentedSettingsItemShape(segmentIndex, segmentCount)

    val activeBgColor =
        when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (pureBlack) 0.28f else 0.42f)
            isActive -> yumaColors.glassBorder.copy(alpha = if (pureBlack) 0.22f else 0.16f)
            else -> Color.Transparent
        }

    val segmentedBgColor =
        when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (pureBlack) 0.30f else 0.45f)
            isActive -> yumaColors.glassBorder.copy(alpha = if (pureBlack) 0.26f else 0.22f)
            pureBlack -> Color.Black
            else -> yumaColors.glassBackground
        }

    val containerModifier =
        when (style) {
            YumaTrackRowStyle.Segmented ->
                modifier
                    .fillMaxWidth()
                    .yumaGlassCard(
                        shape = segmentedShape,
                        backgroundColor = segmentedBgColor,
                        borderColor = yumaColors.glassBorder,
                        position = segmentPosition,
                    )
                    .clip(segmentedShape)
            YumaTrackRowStyle.Flat ->
                modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(flatShape)
                    .background(activeBgColor)
        }

    val rowPressedScale = if (animationsDisabled) 1f else TRACK_ROW_PRESSED_SCALE
    val actionPressedScale = if (animationsDisabled) 1f else TRACK_ACTION_PRESSED_SCALE

    val trailingSlotCount =
        (if (onToggleLike != null) 1 else 0) +
            (if (trailingContent != null) 1 else 0) +
            (if (onMenuClick != null) 1 else 0)
    val endPadding =
        when {
            trailingSlotCount >= 2 -> 84.dp
            trailingSlotCount == 1 -> 48.dp
            else -> 12.dp
        }

    Box(
        modifier = containerModifier.heightIn(min = TrackRowMinHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .yumaClickable(
                        enabled = enabled,
                        pressedScale = rowPressedScale,
                        immediatePress = false,
                        onLongClick = onLongClick,
                        onClick = {
                            haptics.click()
                            onClick()
                        },
                    )
                    .clip(flatShape)
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = endPadding),
        ) {
            ItemThumbnail(
                thumbnailUrl = thumbnailUrl?.resize(200, 200),
                albumIndex = albumIndex,
                isSelected = isSelected,
                isActive = isActive,
                isPlaying = isPlaying,
                shape = RoundedCornerShape(TrackThumbnailCornerRadius),
                placeholderIconRes = if (showSongIconPlaceholder) R.drawable.music_note else null,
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
        }

        if (trailingSlotCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp),
            ) {
                if (onToggleLike != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .size(TrackMenuButtonSize)
                                .yumaClickable(
                                    pressedScale = actionPressedScale,
                                    onClick = {
                                        haptics.click()
                                        onToggleLike()
                                    },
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

@Composable
fun YumaTrackMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberYumaHaptics()
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(TrackMenuButtonSize)
                .yumaClickable(
                    pressedScale = 1f,
                    onClick = {
                        haptics.click()
                        onClick()
                    },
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
