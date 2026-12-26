/*
 * YumaPlayer (2026) | Original work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.screens.settings.account.header

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.ui.theme.LocalYumaDesignTokens
import re.muwmix.yuma.ui.theme.rememberYumaArtistShape
import re.muwmix.yuma.ui.theme.yumaPixelClippedCover
import re.muwmix.yuma.utils.ImageBlurUtils

@Composable
internal fun ProfileHeroAvatar(
    avatarUrl: String?,
    onAvatarBlurred: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    onAvatarPixelsReady: ((IntArray) -> Unit)? = null,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val tokens = LocalYumaDesignTokens.current
    val avatarShape = rememberYumaArtistShape(tokens)
    val borderAlpha = (0.18f * (tokens.surfaceBorderAlpha / 0.22f)).coerceIn(0f, 1f)
    val imageRequest =
        remember(avatarUrl, context) {
            ImageRequest.Builder(context)
                .data(avatarUrl)
                .allowHardware(false)
                .build()
        }

    AsyncImage(
        model = imageRequest,
        placeholder = painterResource(R.drawable.person),
        error = painterResource(R.drawable.person),
        fallback = painterResource(R.drawable.person),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onSuccess = { successResult ->
            val drawable = successResult.result.image
            val bitmap = (drawable as? coil3.BitmapImage)?.bitmap
            if (bitmap != null) {
                coroutineScope.launch(Dispatchers.Default) {
                    val readable =
                        if (bitmap.config == Bitmap.Config.HARDWARE) {
                            bitmap.copy(Bitmap.Config.ARGB_8888, false)
                        } else {
                            bitmap
                        } ?: return@launch

                    if (onAvatarPixelsReady != null && readable.width > 0 && readable.height > 0) {
                        val pixels = IntArray(readable.width * readable.height)
                        readable.getPixels(pixels, 0, readable.width, 0, 0, readable.width, readable.height)
                        withContext(Dispatchers.Main) {
                            onAvatarPixelsReady(pixels)
                        }
                    }

                    val scaled = readable.scale(192, 192)
                    val blurred = ImageBlurUtils.blur(scaled, 8f)
                    withContext(Dispatchers.Main) {
                        onAvatarBlurred(blurred)
                    }
                }
            }
        },
        modifier = modifier
            .size(88.dp)
            .then(
                if (tokens.pixelCornersEnabled) {
                    Modifier
                        .yumaPixelClippedCover(
                            cornerRadiusDp = tokens.artistCornerRadiusDp,
                            borderColor = Color.White.copy(alpha = borderAlpha),
                            borderWidth = tokens.borderWidthDp.dp,
                            tokens = tokens,
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                } else {
                    Modifier
                        .clip(avatarShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(
                            if (tokens.borderWidthDp > 0f && borderAlpha > 0f) {
                                Modifier.border(
                                    width = tokens.borderWidthDp.dp,
                                    color = Color.White.copy(alpha = borderAlpha),
                                    shape = avatarShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                },
            )
    )
}
