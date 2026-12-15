/*
 * Yuma Player (2026)
 * © Rukamori — github.com/rukamori
 * © MuwMix — github.com/muwmx
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.download

import android.content.Context
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.EnableLosslessKey
import re.muwmix.yuma.constants.FlacDownloadQualityKey
import re.muwmix.yuma.constants.FlacQuality
import re.muwmix.yuma.constants.PlaybackSource
import re.muwmix.yuma.constants.PlaybackSourceKey
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.playback.ExoDownloadService
import re.muwmix.yuma.playback.resolvers.LosslessStreamResolver
import re.muwmix.yuma.utils.dataStore
import re.muwmix.yuma.utils.getAsync
import timber.log.Timber
import java.util.Calendar
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NightlyUpgradeEntryPoint {
    fun database(): MusicDatabase
    fun downloadUtil(): DownloadUtil
    fun losslessStreamResolver(): LosslessStreamResolver
}

class NightlyDownloadUpgradeWorker(
    private val context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val enableLossless = context.dataStore.getAsync(EnableLosslessKey, false)
        val playbackSource =
            context.dataStore.getAsync(PlaybackSourceKey, PlaybackSource.YT_MUSIC.name)
                .toEnum(PlaybackSource.YT_MUSIC)
        if (!enableLossless && playbackSource != PlaybackSource.FLAC) {
            return@withContext Result.success()
        }

        val entryPoint =
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                NightlyUpgradeEntryPoint::class.java,
            )
        val downloadUtil = entryPoint.downloadUtil()
        val database = entryPoint.database()
        val losslessResolver = entryPoint.losslessStreamResolver()
        val quality =
            context.dataStore.getAsync(FlacDownloadQualityKey, FlacQuality.HI_RES.name)
                .toEnum(FlacQuality.HI_RES)

        val completedDownloads =
            downloadUtil.downloads.value.values.filter { it.state == Download.STATE_COMPLETED }
        if (completedDownloads.isEmpty()) return@withContext Result.success()

        var upgradedCount = 0
        for (download in completedDownloads) {
            val mediaId = download.request.id
            if (isCachedDownloadFlac(downloadUtil, mediaId)) continue

            val song = database.song(mediaId).firstOrNull() ?: continue
            // Only replace existing lossy download if a FLAC stream resolves cleanly first
            val resolved =
                runCatching { losslessResolver.resolve(song, quality) }
                    .onFailure { Timber.tag(TAG).w(it, "Failed to probe FLAC upgrade for %s", mediaId) }
                    .getOrNull()
            if (resolved != null && resolved.url.isNotBlank()) {
                Timber.tag(TAG).i("Upgrading downloaded track %s (%s) from lossy to FLAC", song.song.title, mediaId)
                runCatching {
                    DownloadService.sendRemoveDownload(
                        context,
                        ExoDownloadService::class.java,
                        mediaId,
                        false,
                    )
                    delay(300L)
                    val request =
                        DownloadRequest
                            .Builder(mediaId, mediaId.toUri())
                            .setCustomCacheKey(mediaId)
                            .setData(song.song.title.toByteArray())
                            .build()
                    DownloadService.sendAddDownload(
                        context,
                        ExoDownloadService::class.java,
                        request,
                        false,
                    )
                    upgradedCount++
                }.onFailure {
                    Timber.tag(TAG).w(it, "Failed to re-queue upgraded FLAC for %s", mediaId)
                }
            }
            delay(600L)
        }

        Timber.tag(TAG).i("Nightly download quality upgrade check finished: upgraded=%d", upgradedCount)
        Result.success()
    }

    private fun isCachedDownloadFlac(
        downloadUtil: DownloadUtil,
        mediaId: String,
    ): Boolean {
        val spans =
            runCatching {
                downloadUtil.downloadCache
                    .getCachedSpans(mediaId)
                    .filter { it.isCached && it.file != null }
                    .sortedBy { it.position }
            }.getOrNull().orEmpty()
        val firstFile = spans.firstOrNull()?.file ?: return false
        val header = ByteArray(4)
        val read = runCatching { firstFile.inputStream().use { it.read(header) } }.getOrDefault(0)
        return read >= 4 &&
            header[0] == 'f'.code.toByte() &&
            header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() &&
            header[3] == 'C'.code.toByte()
    }

    companion object {
        private const val TAG = "NightlyDownloadUpgrade"
        private const val UNIQUE_WORK_NAME = "yuma_nightly_download_flac_upgrade"

        fun schedule(context: Context) {
            val now = Calendar.getInstance()
            val nextRun =
                Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 2)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (!after(now)) {
                        add(Calendar.DAY_OF_MONTH, 1)
                    }
                }
            val initialDelayMs = (nextRun.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)

            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresBatteryNotLow(true)
                    .build()

            val workRequest =
                PeriodicWorkRequestBuilder<NightlyDownloadUpgradeWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .build()

            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    workRequest,
                )
            }.onFailure {
                Timber.tag(TAG).w(it, "Failed to schedule nightly download upgrade worker")
            }
        }
    }
}
