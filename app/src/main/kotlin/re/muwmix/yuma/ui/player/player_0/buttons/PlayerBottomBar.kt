/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.buttons

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.yumaClickable

private val ButtonClickAreaSize = 48.dp
private val BottomBarIconSize = 28.dp
private val ButtonSpacing= 120.dp

@Composable
fun PlayerBottomBar(
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    onOpenQueue: () -> Unit = {},
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colorScheme: ColorScheme = MaterialTheme.colorScheme
) {
    val inactiveButtonColor = Color.White.copy(alpha = 0.75f)
    val activeColor = Color.White

    val isLyricsActive = state.isLyricsVisible
    val lyricsColor = if (isLyricsActive) activeColor else inactiveButtonColor
    val queueColor = inactiveButtonColor

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonSpacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AiryIconButton(
            iconRes = R.drawable.lyrics,
            tint = lyricsColor,
            size = BottomBarIconSize,
            enabled = enabled
        ) {
            onAction(PlayerAction.Lyrics)
        }
        AiryIconButton(
            iconRes = R.drawable.queue_music,
            tint = queueColor,
            size = BottomBarIconSize,
            enabled = enabled
        ) {
            onOpenQueue()
        }
    }
}

@Composable
private fun AiryIconButton(
    iconRes: Int,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
    isActive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .size(ButtonClickAreaSize)
            .yumaClickable(enabled = enabled, pressedScale = 0.85f, onClick = onClick)
            .clip(CircleShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}
