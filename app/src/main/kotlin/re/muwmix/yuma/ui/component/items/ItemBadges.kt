/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package re.muwmix.yuma.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.offline.Download.STATE_COMPLETED
import androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING
import androidx.media3.exoplayer.offline.Download.STATE_QUEUED
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.yumaFavoritePainter
import re.muwmix.yuma.constants.SwipeLeftActionKey
import re.muwmix.yuma.constants.SwipeRightActionKey
import re.muwmix.yuma.utils.rememberPreference

@Composable
fun SwipeToSongBox(
    modifier: Modifier = Modifier,
    mediaItem: MediaItem,
    contentBackgroundColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    SongSwipeMediaBox(
        modifier = modifier,
        mediaItem = mediaItem,
        contentBackgroundColor = contentBackgroundColor,
        content = content,
    )
}

@Composable
fun SwipeToSongBox(
    modifier: Modifier = Modifier,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    contentBackgroundColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val (rightRaw) = rememberPreference(SwipeRightActionKey, defaultValue = SongSwipeAction.DefaultRight.name)
    val (leftRaw) = rememberPreference(SwipeLeftActionKey, defaultValue = SongSwipeAction.DefaultLeft.name)
    val rightAction = SongSwipeAction.parseOrDefault(rightRaw, SongSwipeAction.DefaultRight)
    val leftAction = SongSwipeAction.parseOrDefault(leftRaw, SongSwipeAction.DefaultLeft)

    val resolvedRight =
        when (rightAction) {
            SongSwipeAction.PLAY_NEXT, SongSwipeAction.QUEUE -> rightAction
            else -> SongSwipeAction.PLAY_NEXT
        }
    val resolvedLeft =
        when (leftAction) {
            SongSwipeAction.PLAY_NEXT, SongSwipeAction.QUEUE -> leftAction
            else -> SongSwipeAction.QUEUE
        }

    SongSwipeContainer(
        modifier = modifier,
        rightAction = resolvedRight,
        leftAction = resolvedLeft,
        onTriggerRight = {
            if (resolvedRight == SongSwipeAction.QUEUE) onAddToQueue() else onPlayNext()
        },
        onTriggerLeft = {
            if (resolvedLeft == SongSwipeAction.PLAY_NEXT) onPlayNext() else onAddToQueue()
        },
        contentBackgroundColor = contentBackgroundColor ?: Color.Transparent,
        content = content,
    )
}

@Composable
fun ItemFavoriteBadge(modifier: Modifier = Modifier) {
    Icon(
        painter = yumaFavoritePainter(isLiked = true),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier =
            modifier
                .size(18.dp)
                .padding(end = 2.dp),
    )
}

@Composable
fun ItemLibraryBadge(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.library_add_check),
        contentDescription = null,
        modifier =
            modifier
                .size(18.dp)
                .padding(end = 2.dp),
    )
}

@Composable
fun ItemSpotifySourceBadge(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.spotify_icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier =
            modifier
                .size(16.dp)
                .padding(end = 2.dp),
    )
}

@Composable
fun ItemLocalSourceBadge(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.library_music),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            modifier
                .size(16.dp)
                .padding(end = 2.dp),
    )
}

@Composable
fun ItemDownloadBadge(
    state: Int?,
    percent: Float = -1f,
    modifier: Modifier = Modifier,
) {
    when (state) {
        STATE_COMPLETED -> {
            Icon(
                painter = painterResource(R.drawable.offline),
                contentDescription = null,
                modifier =
                    modifier
                        .size(18.dp)
                        .padding(end = 2.dp),
            )
        }

        STATE_QUEUED, STATE_DOWNLOADING -> {
            if (percent > 0f) {
                Box(contentAlignment = Alignment.Center, modifier = modifier) {
                    CircularProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Text(
                        text = "${percent.toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                CircularWavyProgressIndicator(
                    modifier =
                        modifier
                            .size(16.dp)
                            .padding(end = 2.dp),
                )
            }
        }

        else -> { /* no icon */ }
    }
}

@Composable
fun ItemExplicitBadge(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.explicit),
        contentDescription = null,
        modifier =
            modifier
                .size(18.dp)
                .padding(end = 2.dp),
    )
}
