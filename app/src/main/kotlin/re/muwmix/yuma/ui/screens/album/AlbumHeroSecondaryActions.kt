/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.album

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import re.muwmix.yuma.R
import re.muwmix.yuma.db.entities.AlbumWithSongs
import re.muwmix.yuma.ui.component.LocalArtworkAccentColor
import re.muwmix.yuma.ui.settings.SettingsAnimations
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.utils.HeaderDownloadProgressIndicator
import re.muwmix.yuma.ui.utils.HeaderDownloadState
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun AlbumHeroShuffleButton(
    actions: AlbumActions,
    modifier: Modifier = Modifier,
) {
    val shuffleLabel = stringResource(R.string.shuffle)
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val buttonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
    Box(
        modifier =
            modifier
                .size(48.dp)
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = { actions.onShuffle() },
                )
                .yumaHardShadow(
                    shape = buttonShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(
                    shape = buttonShape,
                    backgroundColor = yumaColors.artworkGlassBackground,
                    borderColor = yumaColors.artworkGlassBorder,
                )
                .clip(buttonShape)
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

@Composable
internal fun AlbumHeroDownloadButton(
    downloadState: HeaderDownloadState,
    actions: AlbumActions,
    modifier: Modifier = Modifier,
) {
    val isDownloaded = downloadState == HeaderDownloadState.Completed
    val downloadContentDescription = stringResource(R.string.download)
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val buttonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
    val artworkAccent = LocalArtworkAccentColor.current?.value
    Box(
        modifier =
            modifier
                .size(48.dp)
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = { actions.onDownload() },
                )
                .yumaHardShadow(
                    shape = buttonShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(
                    shape = buttonShape,
                    backgroundColor =
                        if (isDownloaded) {
                            artworkAccent?.copy(alpha = 0.24f) ?: MaterialTheme.colorScheme.primaryContainer
                        } else {
                            yumaColors.artworkGlassBackground
                        },
                    borderColor = yumaColors.artworkGlassBorder,
                )
                .clip(buttonShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = downloadContentDescription
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        when (val state = downloadState) {
            HeaderDownloadState.Completed -> {
                Icon(
                    painter = painterResource(R.drawable.offline),
                    contentDescription = null,
                    tint = artworkAccent ?: MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }

            is HeaderDownloadState.Partial -> {
                HeaderDownloadProgressIndicator(progress = state.progress)
            }

            else -> {
                Icon(
                    painter = painterResource(R.drawable.download),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
                )
            }
        }
    }
}

@Composable
internal fun AlbumHeroMenuButton(
    actions: AlbumActions,
    modifier: Modifier = Modifier,
) {
    val moreOptionsLabel = stringResource(R.string.more_options)
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val buttonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
    Box(
        modifier =
            modifier
                .size(48.dp)
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = { actions.onMenu() },
                )
                .yumaHardShadow(
                    shape = buttonShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(
                    shape = buttonShape,
                    backgroundColor = yumaColors.artworkGlassBackground,
                    borderColor = yumaColors.artworkGlassBorder,
                )
                .clip(buttonShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = moreOptionsLabel
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.more_vert),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
        )
    }
}
