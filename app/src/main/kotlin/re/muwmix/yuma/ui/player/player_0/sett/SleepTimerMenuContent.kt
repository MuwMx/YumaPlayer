/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.player.player_0.sett

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.player.player_0.buttons.PlayerAction
import re.muwmix.yuma.ui.settings.SettingsDimensions
import re.muwmix.yuma.ui.state.PlayerUiState
import re.muwmix.yuma.ui.theme.LocalAccentFontFamily
import re.muwmix.yuma.ui.theme.LocalYumaColors
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.yumaClickable
import re.muwmix.yuma.ui.theme.yumaGlassCard
import re.muwmix.yuma.ui.theme.yumaHardShadow

@Composable
fun SleepTimerMenuContent(
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    onBackClick: () -> Unit
) {
    val sleepTimerSecs = state.sleepTimerRemainingSeconds
    val isTimerActive = sleepTimerSecs != null

    var selectedMinutes by remember { mutableIntStateOf(15) }
    val displayMinutes = if (sleepTimerSecs != null) {
        (sleepTimerSecs + 59) / 60
    } else {
        selectedMinutes
    }
    val colors = LocalYumaColors.current
    val tokens = LocalYumaDesignTokens.current
    val shadowPad = if (tokens.pixelCornersEnabled && tokens.hardShadowEnabled) 3.dp else 0.dp
    val stepButtonShape = RoundedCornerShape(50)
    val actionButtonShape = RoundedCornerShape(SettingsDimensions.RadiusL)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sleep_timer_title),
            color = colors.textPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = SettingsDimensions.SpaceXS, bottom = SettingsDimensions.SpaceXL)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SettingsDimensions.SpaceM),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .padding(end = shadowPad, bottom = shadowPad)
                    .yumaClickable(pressedScale = 0.96f) {
                        if (isTimerActive) {
                            onAction(PlayerAction.AdjustSleepTimer(-5))
                        } else {
                            if (selectedMinutes > 5) selectedMinutes -= 5
                        }
                    }
                    .yumaHardShadow(
                        shape = stepButtonShape,
                        enabled = tokens.hardShadowEnabled,
                        offsetX = 2.dp,
                        offsetY = 2.dp,
                    )
                    .yumaGlassCard(
                        shape = stepButtonShape,
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        borderColor = colors.glassBorder.copy(alpha = 0.35f),
                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("-5", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Column(
                modifier = Modifier.width(140.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "$displayMinutes",
                    color = colors.textPrimary,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = LocalAccentFontFamily.current
                )
                Text(
                    text = stringResource(R.string.minutes_unit),
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .padding(end = shadowPad, bottom = shadowPad)
                    .yumaClickable(pressedScale = 0.96f) {
                        if (isTimerActive) {
                            onAction(PlayerAction.AdjustSleepTimer(5))
                        } else {
                            if (selectedMinutes < 120) selectedMinutes += 5
                        }
                    }
                    .yumaHardShadow(
                        shape = stepButtonShape,
                        enabled = tokens.hardShadowEnabled,
                        offsetX = 2.dp,
                        offsetY = 2.dp,
                    )
                    .yumaGlassCard(
                        shape = stepButtonShape,
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        borderColor = colors.glassBorder.copy(alpha = 0.35f),
                        strokeWidth = SettingsDimensions.GlassBorderThickness,
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("+5", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        val actionColor = if (isTimerActive) Color(0xFFB33A3A).copy(alpha = 0.8f) else MaterialTheme.colorScheme.surfaceContainerHighest
        val actionBorderColor = if (isTimerActive) Color.Transparent else colors.glassBorder.copy(alpha = 0.35f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(end = shadowPad, bottom = shadowPad)
                .yumaClickable(pressedScale = 0.96f) {
                    if (isTimerActive) {
                        onAction(PlayerAction.StopSleepTimer)
                    } else {
                        onAction(PlayerAction.StartSleepTimer(selectedMinutes))
                    }
                    onBackClick()
                }
                .yumaHardShadow(
                    shape = actionButtonShape,
                    enabled = tokens.hardShadowEnabled,
                    offsetX = 2.dp,
                    offsetY = 2.dp,
                )
                .yumaGlassCard(
                    shape = actionButtonShape,
                    backgroundColor = actionColor,
                    borderColor = actionBorderColor,
                    strokeWidth = SettingsDimensions.GlassBorderThickness,
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isTimerActive) stringResource(R.string.stop_timer) else stringResource(R.string.start_timer),
                color = if (isTimerActive) Color.White else colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
