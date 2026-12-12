/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 * Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import moe.rukamori.archivetune.constants.ListThumbnailSize
import moe.rukamori.archivetune.constants.ThumbnailCornerRadius
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyLibraryRepository
import moe.rukamori.archivetune.spotify.auth.SpotifyAuthManager
import moe.rukamori.archivetune.ui.component.ItemThumbnail
import moe.rukamori.archivetune.ui.component.ListItem
import moe.rukamori.archivetune.ui.utils.resize


@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface SpotifyMenusEntryPoint {
    fun spotifyLibraryRepository(): SpotifyLibraryRepository
}

internal suspend fun <T> spotifyResultWithTokenRetry(
    context: Context,
    block: suspend () -> Result<T>,
): Result<T> {
    val first = block()
    val error = first.exceptionOrNull()
    if ((error as? Spotify.SpotifyException)?.statusCode != 401) return first
    val refreshed = SpotifyAuthManager.get(context).refreshAccessToken()
    return if (refreshed.isSuccess) block() else first
}


@Composable
internal fun SpotifyMenuHeader(
    title: String,
    subtitle: String?,
    thumbnailUrl: String?,
    placeholderIconRes: Int,
    isCircular: Boolean = false,
    trailingContent: @Composable () -> Unit = {},
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            title = title,
            subtitle = subtitle,
            thumbnailContent = {
                ItemThumbnail(
                    thumbnailUrl = thumbnailUrl?.resize(200, 200),
                    isActive = false,
                    isPlaying = false,
                    shape = if (isCircular) CircleShape else RoundedCornerShape(ThumbnailCornerRadius),
                    placeholderIconRes = placeholderIconRes,
                    modifier = Modifier.size(ListThumbnailSize),
                )
            },
            trailingContent = { trailingContent() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        )
    }
}

@Composable
internal fun MenuActionIcon(resId: Int) {
    Icon(
        painter = painterResource(resId),
        contentDescription = null,
        modifier = Modifier.size(28.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun spotifyMenuContentPadding(): PaddingValues =
    PaddingValues(
        start = 0.dp,
        top = 0.dp,
        end = 0.dp,
        bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
    )

internal fun shareUrl(context: Context, url: String) {
    val intent = Intent().apply {
        action = Intent.ACTION_SEND
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
