/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.menu.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.AutoPlayVideoModeKey
import re.muwmix.yuma.constants.VideoQuality
import re.muwmix.yuma.constants.VideoQualityKey
import re.muwmix.yuma.constants.YouTubeVideoEnabledKey
import re.muwmix.yuma.playback.video.YouTubeVideoModeState
import re.muwmix.yuma.playback.video.YouTubeVideoSessions
import re.muwmix.yuma.ui.component.MenuSurfaceSection
import re.muwmix.yuma.ui.component.YumaGooSwitch
import re.muwmix.yuma.ui.component.YumaPopupSheet
import re.muwmix.yuma.ui.player.player_0.sett.SettingsMenuRow
import re.muwmix.yuma.ui.player.player_0.sett.SettingsSwitchRow
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.utils.rememberEnumPreference
import re.muwmix.yuma.utils.rememberPreference

@Composable
internal fun PlayerMenuVideoSection(
    songId: String,
    modifier: Modifier = Modifier,
    onEnterFullscreen: () -> Unit = { YouTubeVideoModeState.enterFullscreen() },
) {
    val (youtubeVideoEnabled) = rememberPreference(YouTubeVideoEnabledKey, defaultValue = true)
    if (!youtubeVideoEnabled || !YouTubeVideoModeState.isOmvAvailable(songId)) return

    val (autoPlayVideoMode) = rememberPreference(AutoPlayVideoModeKey, defaultValue = false)
    val (videoQuality, onVideoQualityChange) = rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val isVideoOn = YouTubeVideoModeState.isVideoEnabledForTrack(songId, autoPlayVideoMode)
    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    var showQualitySheet by remember { mutableStateOf(false) }

    MenuSurfaceSection(modifier = modifier.padding(vertical = 6.dp)) {
        Column {
            ListItem(
                supportingContent = {
                    Text(text = stringResource(if (isVideoOn) R.string.video_mode_on else R.string.video_mode_off))
                },
                leadingContent = {
                    Icon(painter = painterResource(R.drawable.ic_video_play), contentDescription = null)
                },
                trailingContent = {
                    YumaGooSwitch(
                        checked = isVideoOn,
                        onCheckedChange = { YouTubeVideoModeState.toggleTrackVideo(songId, autoPlayVideoMode) },
                    )
                },
                modifier = Modifier.yumaClickable(pressedScale = 0.98f) {
                    YouTubeVideoModeState.toggleTrackVideo(songId, autoPlayVideoMode)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = { Text(text = stringResource(R.string.video_mode_toggle_title)) },
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SpaceXS))

            ListItem(
                supportingContent = { Text(text = videoQualityLabel(videoQuality)) },
                leadingContent = {
                    Icon(painter = painterResource(R.drawable.slow_motion_video), contentDescription = null)
                },
                modifier = Modifier.yumaClickable(pressedScale = 0.98f) {
                    showQualitySheet = true
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = { Text(text = stringResource(R.string.video_quality_title)) },
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SpaceXS))

            ListItem(
                leadingContent = {
                    Icon(painter = painterResource(R.drawable.ic_fullscreen), contentDescription = null)
                },
                modifier = Modifier.yumaClickable(pressedScale = 0.98f) {
                    if (!isVideoOn) YouTubeVideoModeState.toggleTrackVideo(songId, autoPlayVideoMode)
                    onEnterFullscreen()
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = { Text(text = stringResource(R.string.video_fullscreen)) },
            )
        }
    }

    VideoQualityPickerSheet(
        visible = showQualitySheet,
        selectedQuality = videoQuality,
        onSelect = { selected ->
            onVideoQualityChange(selected)
            YouTubeVideoSessions.showing?.setQuality(selected, autoCap)
            showQualitySheet = false
        },
        onDismiss = { showQualitySheet = false },
    )
}

@Composable
internal fun FullPlayerVideoSection(
    songId: String,
    vibrantColor: Color,
    modifier: Modifier = Modifier,
    onEnterFullscreen: () -> Unit = { YouTubeVideoModeState.enterFullscreen() },
) {
    val (youtubeVideoEnabled) = rememberPreference(YouTubeVideoEnabledKey, defaultValue = true)
    if (!youtubeVideoEnabled || !YouTubeVideoModeState.isOmvAvailable(songId)) return

    val (autoPlayVideoMode) = rememberPreference(AutoPlayVideoModeKey, defaultValue = false)
    val (videoQuality, onVideoQualityChange) = rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val isVideoOn = YouTubeVideoModeState.isVideoEnabledForTrack(songId, autoPlayVideoMode)
    val context = LocalContext.current
    val autoCap = remember(context) { YouTubeVideoModeState.computeAutoCap(context) }
    var showQualitySheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.video_mode_toggle_title),
            subtitle = stringResource(if (isVideoOn) R.string.video_mode_on else R.string.video_mode_off),
            checked = isVideoOn,
            onCheckedChange = { YouTubeVideoModeState.toggleTrackVideo(songId, autoPlayVideoMode) },
            vibrantColor = vibrantColor,
            index = 0,
            count = 3,
        )

        SettingsMenuRow(
            title = stringResource(R.string.video_quality_title),
            subtitle = videoQualityLabel(videoQuality),
            iconResId = R.drawable.slow_motion_video,
            onClick = { showQualitySheet = true },
            showArrow = true,
            index = 1,
            count = 3,
        )

        SettingsMenuRow(
            title = stringResource(R.string.video_fullscreen),
            subtitle = "",
            iconResId = R.drawable.ic_fullscreen,
            onClick = {
                if (!isVideoOn) YouTubeVideoModeState.toggleTrackVideo(songId, autoPlayVideoMode)
                onEnterFullscreen()
            },
            showArrow = true,
            index = 2,
            count = 3,
        )
    }

    VideoQualityPickerSheet(
        visible = showQualitySheet,
        selectedQuality = videoQuality,
        onSelect = { selected ->
            onVideoQualityChange(selected)
            YouTubeVideoSessions.showing?.setQuality(selected, autoCap)
            showQualitySheet = false
        },
        onDismiss = { showQualitySheet = false },
    )
}

@Composable
internal fun VideoQualityPickerSheet(
    visible: Boolean,
    selectedQuality: VideoQuality,
    onSelect: (VideoQuality) -> Unit,
    onDismiss: () -> Unit,
) {
    YumaPopupSheet(
        visible = visible,
        onDismiss = onDismiss,
    ) {
        val colors = LocalYumaColors.current
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.SegmentedItemGap),
        ) {
            Text(
                text = stringResource(R.string.video_quality_title),
                color = colors.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
            val entries = VideoQuality.entries
            entries.forEachIndexed { index, quality ->
                SettingsMenuRow(
                    title = videoQualityLabel(quality),
                    subtitle = "",
                    iconResId = if (quality == selectedQuality) R.drawable.check else R.drawable.slow_motion_video,
                    onClick = { onSelect(quality) },
                    index = index,
                    count = entries.size,
                )
            }
        }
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
