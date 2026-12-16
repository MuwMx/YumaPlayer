/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.VideoModeWholeVideoKey
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.constants.VideoQualityKey
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSession
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.menu.player.VideoQualityPickerSheet
import re.muwmix.yuma.ui.player.player_0.sett.SettingsMenuRow
import re.muwmix.yuma.ui.player.player_0.sett.SettingsSwitchRow
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference
import re.muwmix.yuma.ui.utils.resize

@Composable
internal fun VideoModeMenu(
    visible: Boolean,
    title: String,
    artist: String,
    thumbnailUrl: String,
    vibrantColor: androidx.compose.ui.graphics.Color,
    session: YouTubeVideoSession?,
    onDismiss: () -> Unit,
    onExitVideoMode: () -> Unit,
    onOpenPane: (VideoPane) -> Unit,
) {
    val colors = LocalYumaColors.current
    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    val (quality, setQuality) = rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val (wholeVideo, setWholeVideo) = rememberPreference(VideoModeWholeVideoKey, defaultValue = false)
    var showQuality by remember { mutableStateOf(false) }

    YumaPopupSheet(
        visible = visible,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            ) {
                AsyncImage(
                    model = thumbnailUrl.takeIf { it.isNotBlank() }?.resize(240, 240),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artist,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            SettingsMenuRow(
                title = stringResource(R.string.video_quality),
                subtitle = qualityLabel(quality, session),
                iconResId = R.drawable.slow_motion_video,
                onClick = { showQuality = true },
                showArrow = true,
                index = 0,
                count = 5,
            )
            SettingsSwitchRow(
                title = stringResource(R.string.video_mode_whole_video),
                subtitle = "",
                checked = wholeVideo,
                onCheckedChange = setWholeVideo,
                vibrantColor = vibrantColor,
                index = 1,
                count = 5,
            )
            SettingsMenuRow(
                title = stringResource(R.string.video_mode_lyrics),
                subtitle = "",
                iconResId = R.drawable.lyrics,
                onClick = {
                    onDismiss()
                    onOpenPane(VideoPane.LYRICS)
                },
                showArrow = true,
                index = 2,
                count = 5,
            )
            SettingsMenuRow(
                title = stringResource(R.string.video_mode_queue),
                subtitle = "",
                iconResId = R.drawable.queue_music,
                onClick = {
                    onDismiss()
                    onOpenPane(VideoPane.QUEUE)
                },
                showArrow = true,
                index = 3,
                count = 5,
            )
            SettingsMenuRow(
                title = stringResource(R.string.video_exit_fullscreen),
                subtitle = "",
                iconResId = R.drawable.fullscreen_exit,
                onClick = {
                    onDismiss()
                    onExitVideoMode()
                },
                showArrow = false,
                index = 4,
                count = 5,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    VideoQualityPickerSheet(
        visible = showQuality,
        selectedQuality = quality,
        onSelect = { selected ->
            setQuality(selected)
            session?.setQuality(selected, autoCap)
            showQuality = false
        },
        onDismiss = { showQuality = false },
    )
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
