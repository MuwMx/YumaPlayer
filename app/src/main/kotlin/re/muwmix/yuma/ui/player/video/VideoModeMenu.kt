/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.VideoModeWholeVideoKey
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.constants.VideoQualityKey
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSession
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

private val PopupShape = RoundedCornerShape(20.dp)
private val RowShape = RoundedCornerShape(12.dp)

@Composable
internal fun VideoModeMenu(
    visible: Boolean,
    title: String,
    artist: String,
    thumbnailUrl: String,
    vibrantColor: Color,
    session: YouTubeVideoSession?,
    onDismiss: () -> Unit,
    onExitVideoMode: () -> Unit,
    onOpenPane: (VideoPane) -> Unit,
) {
    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    val (quality, setQuality) = rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val (wholeVideo, setWholeVideo) = rememberPreference(VideoModeWholeVideoKey, defaultValue = false)
    var showQuality by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) showQuality = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (visible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onDismiss),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(initialScale = 0.92f, transformOrigin = TransformOrigin(1f, 1f)),
            exit = fadeOut() + scaleOut(targetScale = 0.92f, transformOrigin = TransformOrigin(1f, 1f)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(end = 16.dp, bottom = 112.dp),
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 240.dp, max = 290.dp)
                    .clip(PopupShape)
                    .background(Color.Black.copy(alpha = 0.82f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), PopupShape)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (showQuality) {
                    PopupMenuRow(stringResource(R.string.video_quality_title), null, R.drawable.arrow_back, { showQuality = false })
                    VideoQuality.entries.forEach { entry ->
                        PopupMenuRow(
                            title = videoQualityLabel(entry),
                            subtitle = null,
                            iconResId = if (entry == quality) R.drawable.check else R.drawable.slow_motion_video,
                            iconTint = if (entry == quality) vibrantColor else Color.White.copy(alpha = 0.78f),
                            onClick = {
                                setQuality(entry)
                                session?.setQuality(entry, autoCap)
                                showQuality = false
                            },
                        )
                    }
                } else {
                    PopupMenuRow(stringResource(R.string.video_quality), qualityLabel(quality, session), R.drawable.slow_motion_video, { showQuality = true })
                    PopupSwitchRow(stringResource(R.string.video_mode_whole_video), wholeVideo, setWholeVideo, vibrantColor)
                    PopupMenuRow(stringResource(R.string.video_mode_lyrics), null, R.drawable.lyrics, { onDismiss(); onOpenPane(VideoPane.LYRICS) })
                    PopupMenuRow(stringResource(R.string.video_mode_queue), null, R.drawable.queue_music, { onDismiss(); onOpenPane(VideoPane.QUEUE) })
                    PopupMenuRow(stringResource(R.string.video_exit_fullscreen), null, R.drawable.fullscreen_exit, { onDismiss(); onExitVideoMode() })
                }
            }
        }
    }
}

@Composable
private fun PopupMenuRow(
    title: String,
    subtitle: String?,
    iconResId: Int,
    onClick: () -> Unit,
    iconTint: Color = Color.White.copy(alpha = 0.85f),
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .clip(RowShape)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(
            painter = painterResource(iconResId),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PopupSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    vibrantColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .yumaClickable(pressedScale = 0.96f, onClick = { onCheckedChange(!checked) })
            .clip(RowShape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        YumaGooSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            checkedTrackColor = vibrantColor,
        )
    }
}

@Composable
private fun qualityLabel(quality: VideoQuality, session: YouTubeVideoSession?): String {
    val maxHeight = quality.maxHeight
    if (maxHeight != null) return "${maxHeight}p"
    val playing = session?.playingLines ?: 0
    return if (playing > 0) {
        stringResource(R.string.video_quality_auto_now, "${playing}p")
    } else {
        stringResource(R.string.video_quality_auto)
    }
}

@Composable
private fun videoQualityLabel(quality: VideoQuality): String = when (quality) {
    VideoQuality.AUTO -> stringResource(R.string.video_quality_auto)
    VideoQuality.Q_360P -> stringResource(R.string.video_quality_360p)
    VideoQuality.Q_480P -> stringResource(R.string.video_quality_480p)
    VideoQuality.Q_720P -> stringResource(R.string.video_quality_720p)
    VideoQuality.Q_1080P -> stringResource(R.string.video_quality_1080p)
}
