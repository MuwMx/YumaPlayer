// Based on Mochy-Music (GPL-3.0) | Modified by MuwMix for Yuma (2026)

package moe.rukamori.archivetune.ui.screens.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.BlurEffectCache
import moe.rukamori.archivetune.ui.theme.AppFontFamily
import moe.rukamori.archivetune.ui.utils.resize
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Shared bits

internal fun recapBold(
    size: Float,
    lineHeight: Float = size * 1.1f,
    tracking: Float = -0.035f * size,
    weight: FontWeight = FontWeight.Bold,
) = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
    color = Color.White,
)

internal val MonoHint = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = Color.White)

internal fun Modifier.at(
    x: Float,
    y: Float,
): Modifier = offset { IntOffset(x.roundToInt(), y.roundToInt()) }

/** Line [index] of [count]: rises in (or slides in from [enterFromDp]) and slides out to [exitToDp]. */
internal fun Modifier.lineMotion(
    anim: PageAnim,
    index: Int,
    count: Int,
    enterFromDp: Float = 0f,
    exitToDp: Float = -110f,
    riseDp: Float = 26f,
    drag: () -> Float = { 0f },
): Modifier =
    graphicsLayer {
        val e = easeOutCubic(stagger(anim.enter.value, index, count))
        val x = easeInCubic(stagger(anim.exit.value, index, count, length = 0.7f))
        alpha = e * (1f - x)
        translationX = (1f - e) * enterFromDp.dp.toPx() + x * exitToDp.dp.toPx() + drag()
        translationY = (1f - e) * riseDp.dp.toPx()
    }

/** A page group that slides away to the left, fading as it goes, as [exit] rises. */
internal fun Modifier.slideAway(exit: () -> Float): Modifier =
    graphicsLayer {
        val x = exit()
        if (x <= 0f) return@graphicsLayer
        translationX = -easeInCubic(x) * size.width * 0.6f
        alpha = 1f - easeInCubic(((x - 0.1f) / 0.9f).coerceIn(0f, 1f))
    }

/** A page group that zooms out, blurs and fades as [exit] rises. */
internal fun Modifier.zoomBlurOut(exit: () -> Float): Modifier =
    graphicsLayer {
        val x = exit()
        if (x <= 0f) return@graphicsLayer
        val e = easeInOutCubic(x)
        scaleX = 1f - 0.2f * e
        scaleY = 1f - 0.2f * e
        alpha = 1f - e
        renderEffect = BlurEffectCache.get(e * 70f)
    }

@Composable
internal fun visible(vararg anims: PageAnim): Boolean {
    val state = remember(*anims) { derivedStateOf { anims.any { it.enter.value > 0f && it.exit.value < 1f } } }
    return state.value
}

@Composable
internal fun Picture(
    url: String?,
    size: Int,
    modifier: Modifier,
    shape: Shape,
) {
    AsyncImage(
        model = url?.resize(size, size),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        placeholder = ColorPainter(Color(0x33FFFFFF)),
        error = ColorPainter(Color(0x33FFFFFF)),
        modifier =
            modifier
                .clip(shape)
                .background(Color(0x22FFFFFF)),
    )
}

private val SpotlightCardShape = RoundedCornerShape(26.dp)
private val SpotlightCoverShape = RoundedCornerShape(20.dp)

@Composable
internal fun RecapSpotlightCard(
    coverUrl: String?,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    coverModifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    subtitleModifier: Modifier = Modifier,
    titleAlignment: TextAlign = TextAlign.Start,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    maxCoverHeight: Dp = 280.dp,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = horizontalAlignment,
        modifier = modifier
            .clip(SpotlightCardShape)
            .background(Color.Black.copy(alpha = 0.34f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), SpotlightCardShape)
            .padding(22.dp),
    ) {
        if (header != null) {
            header()
            Spacer(Modifier.height(16.dp))
        }
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val side = minOf(maxWidth, maxCoverHeight)
            Picture(
                url = coverUrl,
                size = 544,
                shape = SpotlightCoverShape,
                modifier = Modifier
                    .size(side)
                    .then(coverModifier),
            )
        }
        Spacer(Modifier.height(18.dp))
        BasicText(
            text = title,
            style = recapBold(34f, lineHeight = 38f, tracking = -1.2f).copy(textAlign = titleAlignment),
            maxLines = 2,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 34.sp),
            modifier = Modifier
                .fillMaxWidth()
                .then(titleModifier),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = recapBold(17f, lineHeight = 21f).copy(color = Color.White.copy(alpha = 0.72f)),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = titleAlignment,
            modifier = Modifier
                .fillMaxWidth()
                .then(subtitleModifier),
        )
        if (footer != null) {
            Spacer(Modifier.height(14.dp))
            footer()
        }
    }
}

@Composable
internal fun SharePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val contentColor = Color(0xFF141414)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.92f))
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 7.dp else 9.dp,
            ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
        )
        Text(
            text = stringResource(R.string.rc_story_share),
            style = recapBold(if (compact) 13f else 14f, lineHeight = if (compact) 15f else 16f)
                .copy(color = contentColor),
            maxLines = 1,
            softWrap = false,
        )
    }
}

// the top song's cover on the artist page leans like the song grid that follows it
internal const val CoverTilt = -30f
