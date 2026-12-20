/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.download

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.DownloadLocationUriKey
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync
import java.io.File

internal fun normalizeFlacArtist(
    context: Context,
    artist: String?,
): String = artist.orEmpty().ifBlank { context.getString(R.string.unknown_artist) }

internal fun normalizeFlacAlbum(
    context: Context,
    album: String?,
): String = album.orEmpty().ifBlank { context.getString(R.string.singles) }

object FlacDownloader {
    fun downloadFlac(
        context: Context,
        songId: String,
        title: String,
        artist: String,
        album: String,
    ) {
        val data =
            Data.Builder()
                .putString("songId", songId)
                .putString("title", title)
                .putString("artist", artist)
                .putString("album", album)
                .build()

        val constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        val request =
            OneTimeWorkRequestBuilder<FlacDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()

        WorkManager.getInstance(context).enqueueUniqueWork("flac_download_$songId", ExistingWorkPolicy.KEEP, request)
    }

    fun deleteFlac(
        context: Context,
        songId: String,
        title: String,
        artist: String,
        album: String,
    ) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork("flac_download_$songId")
        workManager.pruneWork()

        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val normalizedArtist = normalizeFlacArtist(context, artist)
                val normalizedAlbum = normalizeFlacAlbum(context, album)
                val treeUriString = context.dataStore.getAsync(DownloadLocationUriKey, "")
                var deleted = false
                var targetPath = ""
                if (treeUriString.isNotEmpty()) {
                    val treeUri = Uri.parse(treeUriString)
                    val safDirectoryManager = SafDirectoryManager(context)
                    val albumDir = safDirectoryManager.getOrCreateAlbumDirectory(treeUri, normalizedArtist, normalizedAlbum)
                    if (albumDir != null) {
                        val fileName = "${sanitizeFileName(title)}.flac"
                        val existingFile = albumDir.findFile(fileName)
                        if (existingFile != null && existingFile.exists()) {
                            targetPath = existingFile.uri.path ?: fileName
                            deleted = existingFile.delete()
                        }
                    }
                    safDirectoryManager.clearCache()
                } else {
                    val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                    val yumaDir = File(musicDir, "YumaPlayer")
                    val artistDir = File(yumaDir, sanitizeFileName(normalizedArtist))
                    val albumDir = File(artistDir, sanitizeFileName(normalizedAlbum))
                    val file = File(albumDir, "${sanitizeFileName(title)}.flac")
                    if (file.exists()) {
                        targetPath = file.absolutePath
                        deleted = file.delete()
                    }
                }
                if (deleted) {
                    runCatching {
                        val database =
                            EntryPointAccessors.fromApplication(
                                context.applicationContext,
                                FlacDownloaderEntryPoint::class.java,
                            ).database()
                        database.query {
                            val existing = getSongByIdBlocking(songId)?.song
                            if (existing != null && existing.dateDownload != null) {
                                upsert(existing.copy(dateDownload = null))
                            }
                        }
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, context.getString(R.string.flac_download_deleted, targetPath), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}
