/* YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License */

package re.muwmix.yuma.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import re.muwmix.yuma.AnimationLevel
import re.muwmix.yuma.LocalAnimationLevel

@Composable
fun YumaRollingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    maxLines: Int = 1,
    softWrap: Boolean = false,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val animationLevel = LocalAnimationLevel.current
    if (animationLevel == AnimationLevel.OFF) {
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = overflow,
        )
        return
    }

    val digitStyle = if (style.fontFeatureSettings == null) {
        style.copy(fontFeatureSettings = "tnum")
    } else {
        style
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        text.forEachIndexed { index, char ->
            key(index) {
                if (char.isDigit()) {
                    AnimatedContent(
                        targetState = char,
                        transitionSpec = {
                            if (animationLevel == AnimationLevel.REDUCED) {
                                fadeIn(tween(120)) togetherWith fadeOut(tween(100))
                            } else {
                                val direction = if (targetState > initialState) 1 else -1
                                (slideInVertically(tween(220, easing = FastOutSlowInEasing)) { height ->
                                    direction * height
                                } + fadeIn(tween(180))) togetherWith
                                    (slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { height ->
                                        -direction * height
                                    } + fadeOut(tween(140))) using SizeTransform(clip = true)
                            }
                        },
                        label = "YumaRollingDigit",
                    ) { targetChar ->
                        Text(
                            text = targetChar.toString(),
                            style = digitStyle,
                            color = color,
                            fontSize = fontSize,
                            fontWeight = fontWeight,
                            fontFamily = fontFamily,
                            maxLines = maxLines,
                            softWrap = softWrap,
                            overflow = overflow,
                        )
                    }
                } else {
                    Text(
                        text = char.toString(),
                        style = style,
                        color = color,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        fontFamily = fontFamily,
                        maxLines = maxLines,
                        softWrap = softWrap,
                        overflow = overflow,
                    )
                }
            }
        }
    }
}
