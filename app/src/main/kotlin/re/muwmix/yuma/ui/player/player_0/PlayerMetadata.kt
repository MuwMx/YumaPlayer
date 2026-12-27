/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.component.yumaFavoritePainter
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction

import re.muwmix.yuma.ui.component.LikeBurstState
import re.muwmix.yuma.ui.component.LikeSlot
import re.muwmix.yuma.ui.component.likeButtonTarget
import re.muwmix.yuma.ui.component.MarqueeText
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalArchiveTuneFontFamily
import re.muwmix.yuma.ui.theme.SoftTextShadow
import re.muwmix.yuma.ui.theme.yumaClickable

@Composable
fun PlayerMetadata(
    title: String,
    artist: String,
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    modifier: Modifier = Modifier,
    onMoreClick: () -> Unit = {},
    isVisible: Boolean = true,
    enabled: Boolean = true,
    likeFractionProvider: (() -> Float)? = null,
    likeEnabled: Boolean = true,
    likeBurst: LikeBurstState? = null,
    onMoreButtonBoundsChanged: (Rect) -> Unit = {},
) {
    val gradientEdgeColor = Color.Black
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // Клик по треку -> Открыть альбом
            var lastTrackClickTime by remember { mutableLongStateOf(0L) }

            Box(
                modifier = Modifier
                    .yumaClickable(enabled = enabled, pressedScale = 0.97f) {
                        val now = System.currentTimeMillis()
                        if (now - lastTrackClickTime > 450L) {
                            lastTrackClickTime = now
                            onAction(PlayerAction.OpenAlbum)
                        }
                    }
                    .clip(RoundedCornerShape(4.dp))
            ) {
                MarqueeText(
                    text = title,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = LocalAccentFontFamily.current,
                        shadow = SoftTextShadow
                    ),
                    maxLines = 1,
                    modifier = Modifier,
                    isVisible = isVisible
                )
            }

            // Клик по артисту -> Открыть артиста
            var lastArtistClickTime by remember { mutableLongStateOf(0L) }

            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .yumaClickable(enabled = enabled, pressedScale = 0.97f) {
                        val now = System.currentTimeMillis()
                        if (now - lastArtistClickTime > 450L) {
                            lastArtistClickTime = now
                            onAction(PlayerAction.OpenArtist)
                        }
                    }
                    .clip(RoundedCornerShape(4.dp))
            ) {
                MarqueeText(
                    text = artist,
                    style = TextStyle(
                        color = Color(0xF2FFFFFF),
                        fontSize = 16.sp,
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        shadow = SoftTextShadow
                    ),
                    maxLines = 1,
                    modifier = Modifier,
                    isVisible = isVisible
                )
            }

        }

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Кнопка лайка
            var lastLikeClickTime by remember { mutableLongStateOf(0L) }

            val heartColor by animateColorAsState(
                targetValue = if (state.isLiked) Color(state.vibrantColor) else Color.White.copy(alpha = 0.6f),
                animationSpec = tween(300),
                label = "MetadataHeartColor"
            )

            val resolvedLikeEnabled = enabled && likeEnabled

            Box(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(48.dp)
                    .likeButtonTarget(likeBurst, LikeSlot.PLAYER)
                    .graphicsLayer {
                        if (likeFractionProvider != null) {
                            val p = (likeFractionProvider.invoke() / 0.45f).coerceIn(0f, 1f)
                            alpha = (1f - p).coerceIn(0f, 1f)
                        }
                    }
                    .yumaClickable(enabled = resolvedLikeEnabled, pressedScale = 0.85f) {
                        val now = System.currentTimeMillis()
                        if (now - lastLikeClickTime > 450L) {
                            lastLikeClickTime = now
                            if (likeBurst != null) {
                                likeBurst.likeFromButton(LikeSlot.PLAYER, state.isLiked) {
                                    onAction(PlayerAction.Like)
                                }
                            } else {
                                onAction(PlayerAction.Like)
                            }
                        }
                    }
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = yumaFavoritePainter(isLiked = state.isLiked, usePlayerStyle = true),
                    contentDescription = null,
                    tint = heartColor,
                    modifier = Modifier.size(30.dp)
                )
            }

            if (state.isImmersiveEnabled) {
                var lastMoreClickTime by remember { mutableLongStateOf(0L) }

                Box(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(48.dp)
                        .onGloballyPositioned {
                            if (it.isAttached) onMoreButtonBoundsChanged(it.boundsInRoot())
                        }
                        .yumaClickable(enabled = enabled, pressedScale = 0.85f) {
                            val now = System.currentTimeMillis()
                            if (now - lastMoreClickTime > 450L) {
                                lastMoreClickTime = now
                                onMoreClick()
                            }
                        }
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_more),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
