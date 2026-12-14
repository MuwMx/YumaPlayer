// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.audiolab

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.playback.EqProfile
import re.muwmix.yuma.playback.EqProfilesPayload
import re.muwmix.yuma.playback.EqualizerJson
import java.util.UUID

internal fun decodeEqProfilesPayload(raw: String?): EqProfilesPayload {
    if (raw.isNullOrBlank()) return EqProfilesPayload()
    return runCatching { EqualizerJson.json.decodeFromString<EqProfilesPayload>(raw) }.getOrNull() ?: EqProfilesPayload()
}

internal fun encodeEqProfilesPayload(payload: EqProfilesPayload): String =
    runCatching {
        EqualizerJson.json.encodeToString(payload)
    }.getOrNull().orEmpty()

internal suspend fun exportEqProfileToUri(
    context: Context,
    uri: Uri,
    rawJson: String,
) {
    val success = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(rawJson.toByteArray(Charsets.UTF_8))
            } ?: error("No output stream")
        }.isSuccess
    }
    withContext(Dispatchers.Main) {
        val resId = if (success) R.string.eq_export_success else R.string.eq_export_failed
        Toast.makeText(context, context.getString(resId), Toast.LENGTH_SHORT).show()
    }
}

internal suspend fun importEqProfilesFromUri(
    context: Context,
    uri: Uri,
    existingIds: Set<String> = emptySet(),
): List<EqProfile>? =
    withContext(Dispatchers.IO) {
        val raw =
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()

        if (raw.isNullOrBlank()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, context.getString(R.string.eq_import_failed), Toast.LENGTH_SHORT).show()
            }
            return@withContext null
        }

        val payload =
            decodeEqProfilesPayload(raw).takeIf { it.profiles.isNotEmpty() }
                ?: runCatching {
                    EqProfilesPayload(EqualizerJson.json.decodeFromString<List<EqProfile>>(raw))
                }.getOrNull()
                ?: EqProfilesPayload()

        if (payload.profiles.isEmpty()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, context.getString(R.string.eq_import_failed), Toast.LENGTH_SHORT).show()
            }
            return@withContext null
        }

        val knownIds = existingIds.toMutableSet()
        payload.profiles.map { p ->
            val baseName = p.name.trim().ifBlank { context.getString(R.string.eq_imported_profile) }
            val incomingId = p.id.trim()
            val finalId =
                if (incomingId.isBlank() || !knownIds.add(incomingId)) {
                    generateSequence { UUID.randomUUID().toString() }.first { knownIds.add(it) }
                } else {
                    incomingId
                }
            p.copy(id = finalId, name = baseName)
        }
    }

@Composable
internal fun rememberAudioLabEqExportLauncher(
    pendingJsonProvider: () -> String?,
    onClearPendingJson: () -> Unit,
    coroutineScope: CoroutineScope,
    context: Context,
) = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/json"),
) { uri ->
    val raw = pendingJsonProvider() ?: return@rememberLauncherForActivityResult
    onClearPendingJson()
    if (uri == null) return@rememberLauncherForActivityResult
    coroutineScope.launch {
        exportEqProfileToUri(context, uri, raw)
    }
}

@Composable
internal fun rememberAudioLabEqImportLauncher(
    coroutineScope: CoroutineScope,
    context: Context,
    existingIdsProvider: () -> Set<String> = { emptySet() },
    onImported: (List<EqProfile>) -> Int,
) = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    coroutineScope.launch {
        val profiles = importEqProfilesFromUri(context, uri, existingIdsProvider()) ?: return@launch
        val count = withContext(Dispatchers.Main) { onImported(profiles) }
        if (count > 0) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.eq_import_success, count),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
}
