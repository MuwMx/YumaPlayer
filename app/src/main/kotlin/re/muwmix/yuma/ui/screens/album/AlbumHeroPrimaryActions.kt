/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.album

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import re.muwmix.yuma.ui.utils.HeaderDownloadProgressIndicator
import re.muwmix.yuma.ui.utils.HeaderDownloadState
import re.muwmix.yuma.utils.makeTimeString

@Composable
internal fun AlbumHeroLikeButton(
    albumWithSongs: AlbumWithSongs,
    actions: AlbumActions,
    modifier: Modifier = Modifier,
) {
    val isBookmarked = albumWithSongs.album.bookmarkedAt != null
    val likeContentDescription =
        stringResource(
            if (isBookmarked) R.string.subscribed else R.string.subscribe,
        )
    val yumaColors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val buttonShape = rememberYumaCardShape(tokens, radiusOverrideDp = 24f)
    val artworkAccent = LocalArtworkAccentColor.current?.value
    val likeBg =
        if (isBookmarked) {
            artworkAccent?.copy(alpha = 0.24f) ?: MaterialTheme.colorScheme.primaryContainer
        } else {
            yumaColors.artworkGlassBackground
        }
    val likeFg =
        if (isBookmarked) {
            artworkAccent ?: MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    Box(
        modifier =
            modifier
                .size(48.dp)
                .yumaClickable(
                    pressedScale = SettingsAnimations.PressScale,
                    onClick = { actions.onLike() },
                )
                .yumaHardShadow(
                    shape = buttonShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(
                    shape = buttonShape,
                    backgroundColor = likeBg,
                    borderColor = yumaColors.artworkGlassBorder,
                )
                .clip(buttonShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = likeContentDescription
                    role = Role.Checkbox
                    toggleableState = ToggleableState(isBookmarked)
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter =
                painterResource(
                    if (isBookmarked) R.drawable.favorite else R.drawable.favorite_border,
                ),
            contentDescription = null,
            tint = likeFg,
            modifier = Modifier.size(SettingsDimensions.RowIconInnerSize),
        )
    }
}

@Composable
internal fun RowScope.AlbumHeroPlayButton(
    actions: AlbumActions,
    isCollectionPlaying: Boolean = false,
    onPlayClick: () -> Unit = actions.onPlay,
    modifier: Modifier = Modifier,
) {
    val (playBg, playFg) = rememberArtworkPlayButtonColors()
    YumaPlayActionButton(
        onClick = onPlayClick,
        containerColor = playBg,
        contentColor = playFg,
        isPlaying = isCollectionPlaying,
        modifier = modifier.weight(1f),
    )
}
