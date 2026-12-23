/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import re.muwmix.yuma.designsystem.R

enum class YumaMood(@DrawableRes val drawableRes: Int) {
    Chill(R.drawable.yuma_chill),
    Alert(R.drawable.yuma_alert),
    Stress(R.drawable.yuma_stress),
    Panic(R.drawable.yuma_panic),
    Oops(R.drawable.yuma_oops),
    Search(R.drawable.yuma_search),
    NoInternet(R.drawable.yuma_no_internet),
    NoMusic(R.drawable.yuma_nmusic),
    Thinking(R.drawable.yuma_thinking),
    Welcome(R.drawable.yuma_welcome)
}

@Composable
fun YumaMascot(
    mood: YumaMood,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
) {
    Image(
        painter = painterResource(mood.drawableRes),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
    )
}
