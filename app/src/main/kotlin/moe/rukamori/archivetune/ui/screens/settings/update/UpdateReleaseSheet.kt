/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.MarkdownText
import moe.rukamori.archivetune.ui.component.SineWaveLine
import moe.rukamori.archivetune.ui.component.YumaMascot
import moe.rukamori.archivetune.ui.component.YumaMood
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.yumaClickable

@Composable
fun UpdateReleaseSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    version: String?,
    imageUrl: String?,
    notes: String?,
    useInAppUpdateInstaller: Boolean,
    onDownloadOrInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YumaPopupSheet(
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        UpdateReleaseSheetContent(
            version = version,
            imageUrl = imageUrl,
            notes = notes,
            useInAppUpdateInstaller = useInAppUpdateInstaller,
            onDownloadOrInstall = onDownloadOrInstall,
        )
    }
}

@Composable
internal fun ColumnScope.UpdateReleaseSheetContent(
    version: String?,
    imageUrl: String?,
    notes: String?,
    useInAppUpdateInstaller: Boolean,
    onDownloadOrInstall: () -> Unit,
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            YumaMascot(
                mood = YumaMood.Chill,
                modifier = Modifier
                    .fillMaxWidth(0.44f)
                    .widthIn(min = 130.dp, max = 180.dp)
                    .aspectRatio(1f),
            )
            Spacer(Modifier.height(8.dp))
            SineWaveLine(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .padding(horizontal = 8.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.75f),
                alpha = 0.95f,
                strokeWidth = 4.dp,
                amplitude = 4.dp,
                waves = 7.6f,
                animate = true,
                animationDurationMillis = 2000,
                samples = 400,
            )
        }

        imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
            Spacer(Modifier.height(12.dp))
            AsyncImage(
                model = ImageRequest.Builder(context).data(url).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.new_update_available),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        )

        if (!version.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = version,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (!notes.isNullOrBlank()) {
            MarkdownText(
                markdown = notes,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Text(
                text = stringResource(R.string.release_notes_unavailable),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    Spacer(Modifier.height(16.dp))

    val updateButtonText = if (useInAppUpdateInstaller) {
        stringResource(R.string.update_text)
    } else {
        stringResource(R.string.download)
    }
    val buttonShape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .yumaClickable(pressedScale = 0.96f, onClick = onDownloadOrInstall)
            .clip(buttonShape)
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = updateButtonText,
            fontFamily = LocalArchiveTuneFontFamily.current,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
