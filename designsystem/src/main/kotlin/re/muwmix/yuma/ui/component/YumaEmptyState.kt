/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */


package re.muwmix.yuma.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaCardShape
import re.muwmix.yuma.ui.theme.yumaHardShadow
import re.muwmix.yuma.ui.theme.yumaPixelSurface

@Composable
fun YumaEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    mood: YumaMood = YumaMood.Oops,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    useAnimatedMascot: Boolean = false,
) {
    val tokens = LocalYumaDesignTokens.current
    val pixelCorners = tokens.pixelCornersEnabled
    val cardShape = rememberYumaCardShape(tokens)

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 48.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (pixelCorners) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .widthIn(min = 130.dp, max = 180.dp)
                        .aspectRatio(1f)
                        .yumaHardShadow(
                            shape = cardShape,
                            enabled = tokens.hardShadowEnabled,
                            offsetX = 3.dp,
                            offsetY = 3.dp,
                        )
                        .yumaPixelSurface(
                            backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = tokens.surfaceBorderAlpha.coerceIn(0.45f, 1f),
                            ),
                            borderWidth = tokens.borderWidthDp.coerceAtLeast(1f).dp,
                            tokens = tokens,
                        )
                        .padding(12.dp),
                ) {
                    if (useAnimatedMascot) {
                        YumaEmptyMascot(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        )
                    } else {
                        YumaMascot(
                            mood = mood,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        )
                    }
                }
            } else {
                val mascotModifier = Modifier
                    .fillMaxWidth(0.42f)
                    .widthIn(min = 130.dp, max = 180.dp)
                    .aspectRatio(1f)
                if (useAnimatedMascot) {
                    YumaEmptyMascot(modifier = mascotModifier)
                } else {
                    YumaMascot(
                        mood = mood,
                        modifier = mascotModifier,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
            }

            if (action != null) {
                Spacer(modifier = Modifier.height(16.dp))
                action()
            }
        }
    }
}
