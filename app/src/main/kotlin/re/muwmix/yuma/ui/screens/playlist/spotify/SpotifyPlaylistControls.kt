/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.playlist.spotify

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.LocalArtworkAccentColor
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

@Composable
internal fun SpotifyPlaylistControls(
    hasTracks: Boolean,
    isCollectionPlaying: Boolean = false,
    isRefreshing: Boolean = false,
    onReload: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syncLabel = stringResource(R.string.spotify_reload_playlist)
    val shuffleLabel = stringResource(R.string.shuffle)
    val rotationAngle =
        if (isRefreshing) {
            val infiniteTransition = rememberInfiniteTransition(label = "playlistRefresh")
            val angle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "playlistRefreshAngle",
            )
            angle
        } else {
            0f
        }

    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val actionButtonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
    val artworkAccent = LocalArtworkAccentColor.current?.value
    val (playBg, playFg) = rememberArtworkPlayButtonColors()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .yumaClickable(
                        pressedScale = SettingsAnimations.PressScale,
                        onClick = onReload,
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
                        contentDescription = syncLabel
                        role = Role.Button
                    },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.sync),
                contentDescription = null,
                tint = if (isRefreshing) (artworkAccent ?: MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .size(SettingsDimensions.RowIconInnerSize)
                        .graphicsLayer {
                            rotationZ = rotationAngle
                        },
            )
        }

        YumaPlayActionButton(
            onClick = onPlay,
            containerColor = playBg,
            contentColor = playFg,
            isPlaying = isCollectionPlaying,
            enabled = hasTracks,
            modifier = Modifier.weight(1f),
        )

        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .yumaClickable(
                        pressedScale = SettingsAnimations.PressScale,
                        enabled = hasTracks,
                        onClick = onShuffle,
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
    }
}
