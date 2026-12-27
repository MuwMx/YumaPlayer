/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.ui.theme

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import android.graphics.Typeface as AndroidTypeface


object CustomFontLoader {

    fun displayName(
        context: Context,
        uri: Uri,
    ): String {
        val resolvedName =
            runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                    }
            }.getOrNull()

        return resolvedName
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringBefore('?')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: uri.toString()
    }

    private fun hasValidFontHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF

        val isTtf = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
                (b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65)
        val isOtf = (b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F)
        val isTtc = (b0 == 0x74 && b1 == 0x74 && b2 == 0x63 && b3 == 0x66)
        return isTtf || isOtf || isTtc
    }

    suspend fun importFontToPrivateDir(
        context: Context,
        uri: Uri,
    ): File? =
        withContext(Dispatchers.IO) {
            try {
                copyToPrivateFontFile(context, uri, uri.toString())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CustomFontLoader", "Failed to import font: $uri", e)
                null
            }
        }

    suspend fun loadFontFamily(
        context: Context,
        uriString: String,
    ): FontFamily? =
        withContext(Dispatchers.IO) {
            if (uriString.isBlank()) return@withContext null

            try {
                val parsedUri = runCatching { Uri.parse(uriString) }.getOrNull()
                val isFileUri = parsedUri?.scheme.equals("file", ignoreCase = true)
                val directFile =
                    if (isFileUri && !parsedUri?.path.isNullOrBlank()) {
                        File(parsedUri.path!!)
                    } else {
                        File(uriString)
                    }
                val fontFile =
                    when {
                        directFile.exists() && directFile.isFile -> directFile
                        isFileUri -> return@withContext null
                        else -> copyToPrivateFontFile(context, Uri.parse(uriString), uriString)
                    }
                val androidTypeface = AndroidTypeface.createFromFile(fontFile)
                FontFamily(Typeface(androidTypeface))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CustomFontLoader", "Failed to load custom font: $uriString", e)
                null
            }
        }

    private fun copyToPrivateFontFile(
        context: Context,
        uri: Uri,
        key: String,
    ): File {
        val fontDirectory = File(context.filesDir, "custom_fonts")
        if (!fontDirectory.exists()) fontDirectory.mkdirs()

        val fontFile = File(fontDirectory, "${Integer.toHexString(key.hashCode())}.font")
        context.contentResolver.openInputStream(uri).use { inputStream ->
            requireNotNull(inputStream)
            val allBytes = inputStream.readBytes()
            require(hasValidFontHeader(allBytes)) { "Invalid font header for $uri" }
            fontFile.writeBytes(allBytes)
        }
        return fontFile
    }
}
