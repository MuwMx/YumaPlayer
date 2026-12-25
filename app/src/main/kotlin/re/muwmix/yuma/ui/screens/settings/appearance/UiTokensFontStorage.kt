// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package re.muwmix.yuma.ui.screens.settings

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import android.graphics.Typeface as AndroidTypeface

internal object UiTokensFontStorage {
    private const val FONTS_DIR_NAME = "fonts"
    private val SAFE_NAME_REGEX = Regex("[^A-Za-z0-9._-]")

    fun fontsDir(context: Context): File =
        File(context.filesDir, FONTS_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun sanitizeFileName(rawName: String): String {
        val baseName = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = SAFE_NAME_REGEX.replace(baseName, "_").trim('_', '.')
        val candidate = cleaned.ifBlank { "custom_font.ttf" }
        val lower = candidate.lowercase()
        return if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
            candidate
        } else {
            "$candidate.ttf"
        }
    }

    suspend fun copyAndValidateFont(
        context: Context,
        uri: Uri,
        displayName: String,
    ): Result<File> =
        withContext(Dispatchers.IO) {
            val safeName = sanitizeFileName(displayName)
            val destFile = File(fontsDir(context), safeName)
            try {
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "Unable to open font stream" }
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                val typefaceResult = runCatching { AndroidTypeface.createFromFile(destFile) }
                if (typefaceResult.isFailure || typefaceResult.getOrNull() == null) {
                    destFile.delete()
                    Result.failure(typefaceResult.exceptionOrNull() ?: IllegalArgumentException("Invalid typeface"))
                } else {
                    Result.success(destFile)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                destFile.delete()
                Result.failure(e)
            }
        }

    fun resolveFontFile(
        context: Context,
        fontId: String,
    ): File? {
        val trimmed = fontId.trim()
        if (trimmed.isBlank()) return null
        val fileName = File(trimmed).name
        if (fileName != trimmed) return null
        val file = File(fontsDir(context), fileName)
        return file.takeIf { it.exists() && it.isFile }
    }
}
