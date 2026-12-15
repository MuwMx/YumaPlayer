/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request
import re.muwmix.yuma.innertube.YouTube
import re.muwmix.yuma.utils.ProxyAuth
import re.muwmix.yuma.R
import re.muwmix.yuma.constants.DownloadLocationUriKey
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.FlacDownloadQualityKey
import re.muwmix.yuma.db.entities.ArtistEntity
import re.muwmix.yuma.db.entities.Song
import re.muwmix.yuma.db.entities.SongEntity
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class FlacDownloadWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val safDirectoryManager = SafDirectoryManager(context)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val songId = inputData.getString("songId") ?: return@withContext Result.failure()
        val title = inputData.getString("title") ?: return@withContext Result.failure()
        val artist = inputData.getString("artist").orEmpty().ifBlank { context.getString(R.string.unknown_artist) }
        val album = inputData.getString("album").orEmpty().ifBlank { context.getString(R.string.singles) }

        createNotificationChannel()
        runCatching { setForeground(createForegroundInfo(title)) }
            .onFailure { Timber.tag(TAG).w(it, "Unable to promote FlacDownloadWorker to foreground") }

        val treeUriString = context.dataStore.getAsync(DownloadLocationUriKey, "")

        val entryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, FlacDownloaderEntryPoint::class.java)

        val song =
            entryPoint.database().song(songId).first()
                ?: Song(
                    song = SongEntity(id = songId, title = title, albumName = album),
                    artists = listOf(ArtistEntity(id = artist, name = artist)),
                )

        val quality =
            context.dataStore.getAsync(FlacDownloadQualityKey, FlacQuality.HI_RES.name).toEnum(FlacQuality.HI_RES)

        val streamUrl = entryPoint.losslessStreamResolver().resolve(song, quality)
        if (streamUrl == null) {
            Timber.tag(TAG).w("Lossless resolver returned null for %s (%s)", title, songId)
            showDownloadError(title)
            return@withContext Result.failure()
        }

        val fileName = "${sanitizeFileName(title)}.flac"
        var outputStream: OutputStream? = null
        var deleteFile: () -> Unit = {}
        var savedPath = ""
        var savedLocalFile: File? = null

        if (treeUriString.isNotEmpty()) {
            val treeUri = Uri.parse(treeUriString)
            val albumDir = safDirectoryManager.getOrCreateAlbumDirectory(treeUri, artist, album)
                ?: return@withContext Result.failure()

            val existingFile = albumDir.findFile(fileName)
            if (existingFile != null && existingFile.exists() && existingFile.length() > 0L) {
                entryPoint.database().update(song.song.copy(dateDownload = LocalDateTime.now()))
                return@withContext Result.success()
            }
            existingFile?.delete()

            val file = albumDir.createFile("audio/flac", fileName) ?: return@withContext Result.failure()
            deleteFile = { file.delete() }
            outputStream = context.contentResolver.openOutputStream(file.uri)
            savedPath = file.uri.path ?: fileName
        } else {
            val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            val yumaDir = File(musicDir, "YumaPlayer")
            val artistDir = File(yumaDir, sanitizeFileName(artist))
            val albumDir = File(artistDir, sanitizeFileName(album))
            if (!albumDir.exists()) {
                albumDir.mkdirs()
            }
            val file = File(albumDir, fileName)
            if (file.exists() && file.length() > 0L) {
                entryPoint.database().update(song.song.copy(dateDownload = LocalDateTime.now()))
                return@withContext Result.success()
            }
            file.createNewFile()
            deleteFile = { file.delete() }
            outputStream = FileOutputStream(file)
            savedPath = file.absolutePath
            savedLocalFile = file
        }

        if (outputStream == null) {
            return@withContext Result.failure()
        }

        try {
            val client =
                entryPoint
                    .okHttpClient()
                    .newBuilder()
                    .dns(YouTube.dns)
                    .proxy(YouTube.streamOkHttpProxy)
                    .proxyAuthenticator(ProxyAuth.proxyAuthenticator)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .build()

            val request =
                Request.Builder()
                    .url(streamUrl.url)
                    .header("User-Agent", DownloadUtil.MONOCHROME_BROWSER_USER_AGENT)
                    .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Timber.tag(TAG).w("HTTP %d downloading FLAC for %s", response.code, title)
                    deleteFile()
                    showDownloadError(title)
                    return@withContext Result.failure()
                }
                val bodyStream = response.body?.byteStream()
                if (bodyStream == null) {
                    deleteFile()
                    showDownloadError(title)
                    return@withContext Result.failure()
                }
                outputStream.use { out ->
                    bodyStream.copyTo(out, bufferSize = 64 * 1024)
                }
            }

            savedLocalFile?.let { file ->
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("audio/flac"), null)
            }
            entryPoint.database().update(song.song.copy(dateDownload = LocalDateTime.now()))
            withContext(Dispatchers.Main) {
                Toast.makeText(context, context.getString(R.string.flac_download_saved, savedPath), Toast.LENGTH_SHORT).show()
            }
            Result.success()
        } catch (e: CancellationException) {
            deleteFile()
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "FLAC download failed for %s", title)
            deleteFile()
            showDownloadError(title)
            Result.failure()
        } finally {
            safDirectoryManager.clearCache()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(
                    "download",
                    context.getString(R.string.downloading),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
    }

    private fun showDownloadError(title: String) {
        createNotificationChannel()
        val notification =
            NotificationCompat.Builder(context, "download")
                .setContentTitle(context.getString(R.string.flac_download_failed))
                .setContentText(title)
                .setSmallIcon(R.drawable.error)
                .build()
        try {
            NotificationManagerCompat.from(context).notify(title.hashCode(), notification)
        } catch (e: SecurityException) {
            Timber.tag(TAG).w(e, "Missing notification permission for FLAC error notification")
        }
    }

    private fun createForegroundInfo(title: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, "download")
            .setContentTitle(context.getString(R.string.downloading))
            .setContentText(title)
            .setSmallIcon(R.drawable.download)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                title.hashCode(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(title.hashCode(), notification)
        }
    }

    private companion object {
        const val TAG = "FlacDownloadWorker"
    }
}
