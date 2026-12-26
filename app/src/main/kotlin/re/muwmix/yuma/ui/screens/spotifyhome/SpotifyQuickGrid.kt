/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.spotifyhome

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import re.muwmix.yuma.ui.navigation.containerTransformSource
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.scrollCurveItem
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaCoverBorder
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil3.request.ImageRequest
import coil3.request.allowHardware

@Composable
internal fun <T> SpotifyQuickGrid(
    items: List<T>,
    maxItems: Int = 8,
    columns: Int = 2,
    itemContent: @Composable (T) -> Unit
) {
    val displayItems = items.take(maxItems)
    if (displayItems.isEmpty()) return

    val rows = displayItems.chunked(columns)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        rows.forEachIndexed { rowIndex, rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowItems.forEach { item ->
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        itemContent(item)
                    }
                }
                val emptyCells = columns - rowItems.size
                repeat(emptyCells) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            if (rowIndex < rows.lastIndex) {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
internal fun SpotifyQuickGridCell(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    isArtist: Boolean,
    transformKey: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val tokens = LocalYumaDesignTokens.current
    val yumaColors = LocalYumaColors.current
    val cardRadius = (tokens.cornerRadiusDp * (SettingsDimensions.BadgeCornerRadius.value / 16f)).coerceAtMost(32f)
    val cardShape = rememberYumaCardShape(tokens = tokens, radiusOverrideDp = cardRadius)

    val imageRequest = remember(imageUrl) {
        val sizePx = with(density) { 56.dp.roundToPx() }
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(sizePx, sizePx)
            .allowHardware(true)
            .build()
    }

    val artworkShape =
        when {
            isArtist -> CircleShape
            tokens.pixelCornersEnabled -> RectangleShape
            else -> RoundedCornerShape(
                topStart = SettingsDimensions.BadgeCornerRadius,
                bottomStart = SettingsDimensions.BadgeCornerRadius,
            )
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .scrollCurveItem()
            .yumaClickable(
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .yumaHardShadow(shape = cardShape, enabled = tokens.hardShadowEnabled)
            .yumaGlassCard(
                shape = cardShape,
                backgroundColor = if (tokens.pixelCornersEnabled) {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 1f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                },
                borderColor = yumaColors.glassBorder,
                strokeWidth = SettingsDimensions.GlassBorderThickness,
            )
            .then(if (tokens.pixelCornersEnabled) Modifier else Modifier.clip(cardShape)),
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(56.dp)
                .containerTransformSource(
                    key = transformKey,
                    cornerRadius = cardRadius.dp,
                    coverUrl = imageUrl,
                    isCircle = isArtist,
                )
                .then(
                    if (tokens.pixelCornersEnabled && !isArtist) {
                        Modifier.yumaCoverBorder(
                            shape = RectangleShape,
                            tokens = tokens,
                            cornerRadiusDp = 0f,
                        )
                    } else {
                        Modifier.clip(artworkShape)
                    },
                ),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}