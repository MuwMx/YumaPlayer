// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel
import re.muwmix.yuma.LocalAnimationsDisabled
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.SwipeLeftActionKey
import re.muwmix.yuma.constants.SwipeRightActionKey
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.playback.ExoDownloadService
import re.muwmix.yuma.ui.main.LocalDatabase
import re.muwmix.yuma.ui.main.LocalDownloadUtil
import re.muwmix.yuma.ui.main.LocalPlayerConnection
import re.muwmix.yuma.ui.main.LocalSyncUtils
import re.muwmix.yuma.ui.menu.AddToPlaylistDialog
import re.muwmix.yuma.utils.LikeSourceResolver
import re.muwmix.yuma.utils.isLocalMediaId
import re.muwmix.yuma.utils.rememberPreference
import kotlin.math.abs
import kotlin.math.sign

private const val SWIPE_RESISTANCE_FACTOR = 0.35f
private const val SWIPE_WASH_HOLD_MS = 180L
private const val SWIPE_WASH_FADE_MS = 420
private const val SWIPE_WASH_PEAK_ALPHA = 0.28f
private val SwipeThresholdDp = 84.dp
private val SwipeMaxDragDp = 148.dp
private val SwipePillShape = RoundedCornerShape(100.dp)

enum class SongSwipeAction(
    @DrawableRes val iconRes: Int,
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
) {
    PLAY_NEXT(
        iconRes = R.drawable.playlist_play,
        labelRes = R.string.play_next,
        shortLabelRes = R.string.swipe_action_play_next_short,
    ),
    QUEUE(
        iconRes = R.drawable.queue_music,
        labelRes = R.string.add_to_queue,
        shortLabelRes = R.string.swipe_action_queue_short,
    ),
    ADD_TO_PLAYLIST(
        iconRes = R.drawable.playlist_add,
        labelRes = R.string.add_to_playlist,
        shortLabelRes = R.string.swipe_action_playlist_short,
    ),
    LIBRARY(
        iconRes = R.drawable.favorite_border,
        labelRes = R.string.action_like,
        shortLabelRes = R.string.swipe_action_like_short,
    ),
    DOWNLOAD(
        iconRes = R.drawable.download,
        labelRes = R.string.action_download,
        shortLabelRes = R.string.swipe_action_download_short,
    ),
    ;

    fun containerColor(colorScheme: ColorScheme): Color =
        when (this) {
            PLAY_NEXT -> colorScheme.secondaryContainer
            QUEUE -> colorScheme.primaryContainer
            ADD_TO_PLAYLIST -> colorScheme.tertiaryContainer
            LIBRARY -> colorScheme.errorContainer
            DOWNLOAD -> colorScheme.secondaryContainer
        }

    fun onContainerColor(colorScheme: ColorScheme): Color =
        when (this) {
            PLAY_NEXT -> colorScheme.onSecondaryContainer
            QUEUE -> colorScheme.onPrimaryContainer
            ADD_TO_PLAYLIST -> colorScheme.onTertiaryContainer
            LIBRARY -> colorScheme.onErrorContainer
            DOWNLOAD -> colorScheme.onSecondaryContainer
        }

    fun accentColor(colorScheme: ColorScheme): Color =
        when (this) {
            PLAY_NEXT -> colorScheme.secondary
            QUEUE -> colorScheme.primary
            ADD_TO_PLAYLIST -> colorScheme.tertiary
            LIBRARY -> colorScheme.error
            DOWNLOAD -> colorScheme.secondary
        }

    @DrawableRes
    fun resolvedIconRes(
        isLiked: Boolean = false,
        isDownloaded: Boolean = false,
    ): Int =
        when (this) {
            LIBRARY -> if (isLiked) R.drawable.favorite else R.drawable.favorite_border
            DOWNLOAD -> if (isDownloaded) R.drawable.offline else R.drawable.download
            else -> iconRes
        }

    @StringRes
    fun resolvedShortLabelRes(
        isLiked: Boolean = false,
        isDownloaded: Boolean = false,
    ): Int =
        when (this) {
            LIBRARY -> if (isLiked) R.string.swipe_action_unlike_short else R.string.swipe_action_like_short
            DOWNLOAD -> if (isDownloaded) R.string.swipe_action_remove_download_short else R.string.swipe_action_download_short
            else -> shortLabelRes
        }

    companion object {
        val DefaultRight = PLAY_NEXT
        val DefaultLeft = QUEUE

        fun parseOrDefault(
            raw: String?,
            default: SongSwipeAction,
        ): SongSwipeAction = entries.firstOrNull { it.name == raw } ?: default
    }
}

private class SwipeDragHolder {
    var rawOffset: Float = 0f
    var crossedThreshold: Boolean = false
    val displayOffset = Animatable(0f)
    val washProgress = Animatable(0f)
    val washAlpha = Animatable(0f)
    var washColor: Color = Color.Transparent
    var washFromLeft: Boolean = true
}

private fun applyResistance(
    raw: Float,
    threshold: Float,
    maxDrag: Float,
): Float {
    val magnitude = abs(raw)
    if (magnitude <= threshold) return raw
    val excess = (magnitude - threshold) * SWIPE_RESISTANCE_FACTOR
    return (threshold + excess).coerceAtMost(maxDrag) * raw.sign
}

@Composable
internal fun SongSwipeMediaBox(
    modifier: Modifier = Modifier,
    mediaItem: MediaItem,
    contentBackgroundColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val player = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val syncUtils = LocalSyncUtils.current
    val downloadUtil = LocalDownloadUtil.current

    val (rightRaw) = rememberPreference(SwipeRightActionKey, defaultValue = SongSwipeAction.DefaultRight.name)
    val (leftRaw) = rememberPreference(SwipeLeftActionKey, defaultValue = SongSwipeAction.DefaultLeft.name)
    val rightAction = SongSwipeAction.parseOrDefault(rightRaw, SongSwipeAction.DefaultRight)
    val leftAction = SongSwipeAction.parseOrDefault(leftRaw, SongSwipeAction.DefaultLeft)

    val mediaId = mediaItem.mediaId
    val needsLikeState = rightAction == SongSwipeAction.LIBRARY || leftAction == SongSwipeAction.LIBRARY
    val needsDownloadState = rightAction == SongSwipeAction.DOWNLOAD || leftAction == SongSwipeAction.DOWNLOAD

    val songFlow =
        remember(database, mediaId, needsLikeState) {
            if (needsLikeState) database.song(mediaId) else null
        }
    val song by songFlow?.collectAsState(initial = null) ?: remember { mutableStateOf(null) }
    val isLiked = song?.song?.liked == true

    val downloadFlow =
        remember(downloadUtil, mediaId, needsDownloadState) {
            if (needsDownloadState) downloadUtil.getDownload(mediaId) else null
        }
    val download by downloadFlow?.collectAsState(initial = null) ?: remember { mutableStateOf(null) }
    val isDownloaded =
        download?.state == Download.STATE_COMPLETED ||
            download?.state == Download.STATE_QUEUED ||
            download?.state == Download.STATE_DOWNLOADING

    var showAddToPlaylist by remember { mutableStateOf(false) }

    val executeAction: (SongSwipeAction) -> Unit = { action ->
        when (action) {
            SongSwipeAction.PLAY_NEXT -> {
                player?.playNext(listOf(mediaItem))
            }

            SongSwipeAction.QUEUE -> {
                player?.addToQueue(listOf(mediaItem))
            }

            SongSwipeAction.ADD_TO_PLAYLIST -> {
                showAddToPlaylist = true
            }

            SongSwipeAction.LIBRARY -> {
                val mediaMetadata = mediaItem.metadata
                val likeSource =
                    LikeSourceResolver.resolve(
                        mediaId = mediaId,
                        spotifyTrackId = mediaMetadata?.spotifyTrackId,
                        isLocal = song?.song?.isLocal ?: mediaId.isLocalMediaId(),
                    )
                val existing = song
                if (existing != null) {
                    val toggled = existing.song.localToggleLike(likeSource)
                    database.query { update(toggled) }
                    val spotifyId = if (LikeSourceResolver.isSpotifyId(toggled.id, toggled.isLocal)) toggled.id else null
                    syncUtils.likeSong(toggled, likeSource, spotifyId)
                } else if (mediaMetadata != null) {
                    val toggled = mediaMetadata.toSongEntity().localToggleLike(likeSource)
                    database.query {
                        insert(mediaMetadata) { it.localToggleLike(likeSource) }
                    }
                    val spotifyId = if (LikeSourceResolver.isSpotifyId(toggled.id, toggled.isLocal)) toggled.id else null
                    syncUtils.likeSong(toggled, likeSource, spotifyId)
                }
            }

            SongSwipeAction.DOWNLOAD -> {
                if (isDownloaded) {
                    DownloadService.sendRemoveDownload(
                        context,
                        ExoDownloadService::class.java,
                        mediaId,
                        false,
                    )
                } else {
                    val title = mediaItem.metadata?.title ?: mediaItem.mediaMetadata.title?.toString().orEmpty()
                    val request =
                        DownloadRequest
                            .Builder(mediaId, mediaId.toUri())
                            .setCustomCacheKey(mediaId)
                            .setData(title.toByteArray())
                            .build()
                    DownloadService.sendAddDownload(
                        context,
                        ExoDownloadService::class.java,
                        request,
                        false,
                    )
                }
            }
        }
    }

    if (showAddToPlaylist) {
        val spotifyId =
            mediaItem.metadata?.spotifyTrackId
                ?: mediaId.takeIf { LikeSourceResolver.isSpotifyId(it, song?.song?.isLocal ?: mediaId.isLocalMediaId()) }
                    ?.let { LikeSourceResolver.extractCleanSpotifyId(it) }
        AddToPlaylistDialog(
            isVisible = true,
            onGetSong = {
                mediaItem.metadata?.let { meta ->
                    database.withTransaction { insert(meta) }
                }
                listOf(mediaId)
            },
            spotifyTrackIdsOverride = spotifyId?.let(::listOf),
            onDismiss = { showAddToPlaylist = false },
        )
    }

    SongSwipeContainer(
        modifier = modifier,
        rightAction = rightAction,
        leftAction = leftAction,
        isLiked = isLiked,
        isDownloaded = isDownloaded,
        onTriggerRight = { executeAction(rightAction) },
        onTriggerLeft = { executeAction(leftAction) },
        contentBackgroundColor = contentBackgroundColor ?: Color.Transparent,
        content = content,
    )
}

@Composable
internal fun SongSwipeContainer(
    modifier: Modifier = Modifier,
    rightAction: SongSwipeAction,
    leftAction: SongSwipeAction,
    isLiked: Boolean = false,
    isDownloaded: Boolean = false,
    onTriggerRight: () -> Unit,
    onTriggerLeft: () -> Unit,
    contentBackgroundColor: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val animationLevel = LocalAnimationLevel.current
    val animationsDisabled = LocalAnimationsDisabled.current
    val allowMotion = animationLevel != AnimationLevel.OFF && !animationsDisabled

    val thresholdPx = with(density) { SwipeThresholdDp.toPx() }
    val maxDragPx = with(density) { SwipeMaxDragDp.toPx() }

    val holder = remember { SwipeDragHolder() }
    val currentOnTriggerRight by rememberUpdatedState(onTriggerRight)
    val currentOnTriggerLeft by rememberUpdatedState(onTriggerLeft)
    val rightWashColor = rightAction.accentColor(colorScheme)
    val leftWashColor = leftAction.accentColor(colorScheme)

    val dragState =
        rememberDraggableState { delta ->
            val maxRaw = thresholdPx + (maxDragPx - thresholdPx) / SWIPE_RESISTANCE_FACTOR
            holder.rawOffset = (holder.rawOffset + delta).coerceIn(-maxRaw, maxRaw)
            val resisted = applyResistance(holder.rawOffset, thresholdPx, maxDragPx)
            val crossedNow = abs(resisted) >= thresholdPx
            if (crossedNow && !holder.crossedThreshold) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            holder.crossedThreshold = crossedNow
            scope.launch {
                holder.displayOffset.snapTo(resisted)
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clipToBounds()
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = dragState,
                    onDragStopped = {
                        val finalOffset = holder.displayOffset.value
                        val triggeredRight = finalOffset >= thresholdPx
                        val triggeredLeft = finalOffset <= -thresholdPx
                        holder.rawOffset = 0f
                        holder.crossedThreshold = false

                        if (triggeredRight) {
                            currentOnTriggerRight()
                        } else if (triggeredLeft) {
                            currentOnTriggerLeft()
                        }

                        if (allowMotion) {
                            scope.launch {
                                holder.displayOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                                )
                            }
                            if (triggeredRight || triggeredLeft) {
                                holder.washColor = if (triggeredRight) rightWashColor else leftWashColor
                                holder.washFromLeft = triggeredRight
                                scope.launch {
                                    holder.washProgress.snapTo(0f)
                                    holder.washAlpha.snapTo(SWIPE_WASH_PEAK_ALPHA)
                                    holder.washProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 300f),
                                    )
                                    delay(SWIPE_WASH_HOLD_MS)
                                    holder.washAlpha.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(durationMillis = SWIPE_WASH_FADE_MS),
                                    )
                                }
                            }
                        } else {
                            scope.launch {
                                holder.displayOffset.snapTo(0f)
                            }
                        }
                    },
                ),
    ) {
        SwipeActionPill(
            action = rightAction,
            isLiked = isLiked,
            isDownloaded = isDownloaded,
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    .graphicsLayer {
                        val progress = (holder.displayOffset.value / thresholdPx).coerceIn(0f, 1f)
                        alpha = progress
                        val scale = 0.78f + 0.22f * progress
                        scaleX = scale
                        scaleY = scale
                    },
        )

        SwipeActionPill(
            action = leftAction,
            isLiked = isLiked,
            isDownloaded = isDownloaded,
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .graphicsLayer {
                        val progress = (-holder.displayOffset.value / thresholdPx).coerceIn(0f, 1f)
                        alpha = progress
                        val scale = 0.78f + 0.22f * progress
                        scaleX = scale
                        scaleY = scale
                    },
        )

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = holder.displayOffset.value
                    }
                    .background(contentBackgroundColor)
                    .drawWithContent {
                        drawContent()
                        val alpha = holder.washAlpha.value
                        if (alpha > 0.001f) {
                            val washWidth = size.width * holder.washProgress.value.coerceIn(0f, 1f)
                            val startX = if (holder.washFromLeft) 0f else size.width - washWidth
                            drawRect(
                                color = holder.washColor.copy(alpha = alpha),
                                topLeft = Offset(startX, 0f),
                                size = Size(washWidth, size.height),
                            )
                        }
                    },
            content = content,
        )
    }
}

@Composable
private fun SwipeActionPill(
    action: SongSwipeAction,
    isLiked: Boolean,
    isDownloaded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = action.containerColor(colorScheme)
    val contentColor = action.onContainerColor(colorScheme)

    Row(
        modifier =
            modifier
                .background(containerColor, SwipePillShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(action.resolvedIconRes(isLiked = isLiked, isDownloaded = isDownloaded)),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(action.resolvedShortLabelRes(isLiked = isLiked, isDownloaded = isDownloaded)),
            color = contentColor,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}
