/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.playback.queue

import re.muwmix.yuma.playback.MusicService

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import re.muwmix.yuma.constants.HideExplicitKey
import re.muwmix.yuma.constants.HideVideoKey
import re.muwmix.yuma.constants.PersistentQueueKey
import re.muwmix.yuma.extensions.SilentHandler
import re.muwmix.yuma.extensions.metadata
import re.muwmix.yuma.extensions.toContinuationQueue
import re.muwmix.yuma.extensions.toPersistQueue
import re.muwmix.yuma.extensions.toQueue
import re.muwmix.yuma.models.MediaMetadata
import re.muwmix.yuma.models.PersistPlayerState
import re.muwmix.yuma.models.PersistQueue
import re.muwmix.yuma.db.MusicDatabase
import re.muwmix.yuma.playback.queues.filterBlockedArtists
import re.muwmix.yuma.playback.queues.filterDisliked
import re.muwmix.yuma.playback.queues.Queue
import re.muwmix.yuma.spotify.SpotifyPlaceholders
import re.muwmix.yuma.utils.DislikeStore
import re.muwmix.yuma.utils.get
import re.muwmix.yuma.utils.reportException
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamClass
import java.io.Serializable
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

internal data class QueueSaveSnapshot(
    val currentQueue: Queue,
    val queueTitle: String?,
    val mediaItems: List<MediaItem>,
    val currentMediaItemIndex: Int,
    val currentPosition: Long,
    val playWhenReady: Boolean,
    val repeatMode: Int,
    val shuffleModeEnabled: Boolean,
    val volume: Float,
    val playbackState: Int,
)

internal class QueuePersistenceStore(
    private val filesDir: File,
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val database: MusicDatabase? = null,
    private val dislikeStore: DislikeStore? = null,
    private val delegate: Delegate,
) {
    interface Delegate {
        fun isRestoringPersistentState(): Boolean
        fun getSaveSnapshot(): QueueSaveSnapshot?
        fun applyInitialQueue(
            continuationQueue: Queue,
            title: String?,
            items: List<MediaItem>,
            startIndex: Int,
            positionMs: Long,
        )
        fun applyBackfillItems(leadingItems: List<MediaItem>, trailingItems: List<MediaItem>)
        fun getMediaItemCount(): Int
        fun applyPlayerState(playerState: PersistPlayerState, restoredQueue: Boolean)
    }

    private val persistentStateLock = Any()
    private val persistentSaveGeneration = AtomicLong(0L)
    private val restoredQueueHydrationGeneration = AtomicLong(0L)
    @Volatile
    private var isHydratingRestoredQueue = false
    private var restoredQueueBackfillJob: Job? = null
    private var saveJob: Job? = null
    @Volatile
    private var lastSavedQueueSignature: QueueSignature? = null
    @Volatile
    private var lastSavedPlayerStateSignature: PlayerStateSignature? = null
    @Volatile
    internal var isRestoringPersistentState = false

    private data class QueueSignature(
        val queueClassName: String,
        val queueTitle: String?,
        val currentMediaItemIndex: Int,
        val mediaIds: List<String>,
    )

    private data class PlayerStateSignature(
        val playWhenReady: Boolean,
        val repeatMode: Int,
        val shuffleModeEnabled: Boolean,
        val volume: Float,
        val currentMediaItemIndex: Int,
        val playbackState: Int,
        val positionMs: Long,
    )

    private fun hasPlayerStateChanged(
        previous: PlayerStateSignature?,
        current: PlayerStateSignature,
    ): Boolean {
        if (previous == null) return true
        return previous.playWhenReady != current.playWhenReady ||
            previous.repeatMode != current.repeatMode ||
            previous.shuffleModeEnabled != current.shuffleModeEnabled ||
            previous.volume != current.volume ||
            previous.currentMediaItemIndex != current.currentMediaItemIndex ||
            previous.playbackState != current.playbackState ||
            abs(previous.positionMs - current.positionMs) >= POSITION_CHANGE_THRESHOLD_MS
    }

    inline fun <reified T> readPersistentObject(fileName: String): T? {
        val payload = readPersistentObjectInternal(fileName) ?: return null
        check(payload is T) { "Unexpected persistent payload type for $fileName" }
        return payload
    }

    fun readPersistentObjectInternal(fileName: String): Any? {
        val persistentFile = filesDir.resolve(fileName)
        if (!persistentFile.exists() || !persistentFile.isFile) return null

        return synchronized(persistentStateLock) {
            runCatching {
                persistentFile.inputStream().use { fis ->
                    LegacyPackageObjectInputStream(fis).use { input -> input.readObject() }
                }
            }.onFailure {
                Timber.tag(TAG).w(it, "Failed to read persistent file: $fileName")
            }.getOrNull()
        }
    }

    fun writePersistentObject(fileName: String, payload: Serializable) {
        val persistentFile = filesDir.resolve(fileName)
        val tempFile = filesDir.resolve("$fileName.tmp")

        synchronized(persistentStateLock) {
            runCatching {
                FileOutputStream(tempFile).use { fos ->
                    ObjectOutputStream(fos).use { output ->
                        output.writeObject(payload)
                        output.flush()
                    }
                }
                if (!tempFile.renameTo(persistentFile)) {
                    if (persistentFile.exists() && !persistentFile.delete()) error("Could not replace $fileName")
                    if (!tempFile.renameTo(persistentFile)) error("Could not atomically move $fileName")
                }
            }.onFailure {
                runCatching { tempFile.delete() }
                reportException(it)
            }
        }
    }

    fun clearPersistedQueueFiles() {
        saveJob?.cancel()
        saveJob = null
        persistentSaveGeneration.incrementAndGet()
        lastSavedQueueSignature = null
        lastSavedPlayerStateSignature = null
        synchronized(persistentStateLock) {
            listOf(PERSISTENT_QUEUE_FILE, PERSISTENT_PLAYER_STATE_FILE, PERSISTENT_AUTOMIX_FILE).forEach { fileName ->
                val persistentFile = filesDir.resolve(fileName)
                val tempFile = filesDir.resolve("$fileName.tmp")
                runCatching {
                    if (persistentFile.exists() && !persistentFile.delete()) {
                        Timber.tag(TAG).w("Failed to delete persistent file: $fileName")
                    }
                    if (tempFile.exists() && !tempFile.delete()) {
                        Timber.tag(TAG).w("Failed to delete temporary persistent file: $fileName")
                    }
                }.onFailure {
                    Timber.tag(TAG).w(it, "Failed to clear persistent file: $fileName")
                }
            }
        }
    }

    fun cancelRestoredQueueHydration() {
        restoredQueueHydrationGeneration.incrementAndGet()
        restoredQueueBackfillJob?.cancel()
        restoredQueueBackfillJob = null
        isHydratingRestoredQueue = false
    }

    suspend fun saveQueueToDisk(immediate: Boolean = false) {
        saveJob?.cancel()
        if (immediate) {
            saveJob = null
            performSaveQueueToDisk()
            return
        }
        val job = scope.launch(SilentHandler) {
            delay(SAVE_DEBOUNCE_MS)
            performSaveQueueToDisk()
        }
        saveJob = job
        job.join()
    }

    private data class PreparedSavePayload(
        val saveGeneration: Long,
        val queueToWrite: Pair<QueueSignature, PersistQueue>?,
        val playerStateToWrite: Pair<PlayerStateSignature, PersistPlayerState>?,
    )

    internal fun captureSaveAction(): (suspend () -> Unit)? {
        saveJob?.cancel()
        saveJob = null
        val saveGeneration = persistentSaveGeneration.get()
        val payload = captureSavePayloadOnMain(saveGeneration) ?: return null
        return { writeSavePayloadOnIo(payload) }
    }

    private suspend fun performSaveQueueToDisk() {
        val saveGeneration = persistentSaveGeneration.get()
        val payload = withContext(Dispatchers.Main.immediate) {
            captureSavePayloadOnMain(saveGeneration)
        } ?: return
        writeSavePayloadOnIo(payload)
    }

    private fun captureSavePayloadOnMain(saveGeneration: Long): PreparedSavePayload? {
        if (
            saveGeneration != persistentSaveGeneration.get() ||
            isRestoringPersistentState ||
            delegate.isRestoringPersistentState() ||
            isHydratingRestoredQueue
        ) {
            return null
        }

        val queueSnapshot = delegate.getSaveSnapshot() ?: return null
        if (queueSnapshot.mediaItems.isEmpty()) return null

        val queueSignature = QueueSignature(
            queueClassName = queueSnapshot.currentQueue.javaClass.name,
            queueTitle = queueSnapshot.queueTitle,
            currentMediaItemIndex = queueSnapshot.currentMediaItemIndex,
            mediaIds = queueSnapshot.mediaItems.map { it.mediaId },
        )
        val playerStateSignature = PlayerStateSignature(
            playWhenReady = queueSnapshot.playWhenReady,
            repeatMode = queueSnapshot.repeatMode,
            shuffleModeEnabled = queueSnapshot.shuffleModeEnabled,
            volume = queueSnapshot.volume,
            currentMediaItemIndex = queueSnapshot.currentMediaItemIndex,
            playbackState = queueSnapshot.playbackState,
            positionMs = queueSnapshot.currentPosition,
        )

        val shouldWriteQueue = queueSignature != lastSavedQueueSignature
        val shouldWritePlayerState = hasPlayerStateChanged(lastSavedPlayerStateSignature, playerStateSignature)
        if (!shouldWriteQueue && !shouldWritePlayerState) {
            return null
        }

        val persistQueue =
            if (shouldWriteQueue) {
                val mediaItemsSnapshot = queueSnapshot.mediaItems.mapNotNull { toPersistableMetadata(it) }
                if (mediaItemsSnapshot.isEmpty()) return null
                queueSnapshot.currentQueue.toPersistQueue(
                    title = queueSnapshot.queueTitle,
                    items = mediaItemsSnapshot,
                    mediaItemIndex = queueSnapshot.currentMediaItemIndex,
                    position = queueSnapshot.currentPosition,
                )
            } else {
                null
            }

        val persistPlayerState =
            if (shouldWritePlayerState) {
                PersistPlayerState(
                    playWhenReady = queueSnapshot.playWhenReady,
                    repeatMode = queueSnapshot.repeatMode,
                    shuffleModeEnabled = queueSnapshot.shuffleModeEnabled,
                    volume = queueSnapshot.volume,
                    currentPosition = queueSnapshot.currentPosition,
                    currentMediaItemIndex = queueSnapshot.currentMediaItemIndex,
                    playbackState = queueSnapshot.playbackState,
                )
            } else {
                null
            }

        return PreparedSavePayload(
            saveGeneration = saveGeneration,
            queueToWrite = persistQueue?.let { queueSignature to it },
            playerStateToWrite = persistPlayerState?.let { playerStateSignature to it },
        )
    }

    private suspend fun writeSavePayloadOnIo(payload: PreparedSavePayload) {
        withContext(ioDispatcher) {
            payload.queueToWrite?.let { (queueSignature, persistQueue) ->
                if (payload.saveGeneration != persistentSaveGeneration.get()) return@withContext
                writePersistentObject(PERSISTENT_QUEUE_FILE, persistQueue)
                if (payload.saveGeneration == persistentSaveGeneration.get()) {
                    lastSavedQueueSignature = queueSignature
                }
            }
            payload.playerStateToWrite?.let { (playerStateSignature, persistPlayerState) ->
                if (payload.saveGeneration != persistentSaveGeneration.get()) return@withContext
                writePersistentObject(PERSISTENT_PLAYER_STATE_FILE, persistPlayerState)
                if (payload.saveGeneration == persistentSaveGeneration.get()) {
                    lastSavedPlayerStateSignature = playerStateSignature
                }
            }
        }
    }

    suspend fun restorePersistentQueue(persistedQueue: PersistQueue) {
        cancelRestoredQueueHydration()
        val hydrationGeneration = restoredQueueHydrationGeneration.incrementAndGet()
        isHydratingRestoredQueue = true

        val itemQueue = persistedQueue.toQueue()
        val continuationQueue = persistedQueue.toContinuationQueue()
        val hideExplicit = dataStore.get(HideExplicitKey, false)
        val hideVideo = dataStore.get(HideVideoKey, false)
        val blockedIds = database?.getBlockedArtistIds()?.toSet().orEmpty()
        val blockedNames = database?.getBlockedArtistNames()?.map { it.trim().lowercase() }?.filter { it.isNotBlank() }?.toSet().orEmpty()
        val dislikedIds = withContext(ioDispatcher) {
            dislikeStore?.loadExpandedDislikedIds(database).orEmpty()
        }
        val initialStatus =
            itemQueue
                .getInitialStatus()
                .filterExplicit(hideExplicit)
                .filterVideo(hideVideo)
                .filterBlockedArtists(blockedIds, blockedNames)
                .filterDisliked(dislikedIds)
        SpotifyPlaceholders.register(initialStatus.items.mapNotNull { it.metadata })

        withContext(Dispatchers.Main) {
            if (!isActive || hydrationGeneration != restoredQueueHydrationGeneration.get()) {
                return@withContext
            }
            val items = initialStatus.items
            if (items.isEmpty()) {
                if (hydrationGeneration == restoredQueueHydrationGeneration.get()) {
                    isHydratingRestoredQueue = false
                }
                return@withContext
            }

            val fullIndex = initialStatus.mediaItemIndex.coerceIn(0, items.lastIndex)
            val windowStart = (fullIndex - 20).coerceAtLeast(0)
            val windowEnd = (fullIndex + 50).coerceAtMost(items.size)

            val initialChunk = items.subList(windowStart, windowEnd)
            val relativeIndex = (fullIndex - windowStart).coerceIn(0, initialChunk.lastIndex)

            delegate.applyInitialQueue(
                continuationQueue = continuationQueue,
                title = initialStatus.title,
                items = initialChunk,
                startIndex = relativeIndex,
                positionMs = initialStatus.position,
            )

            if (items.size > initialChunk.size) {
                restoredQueueBackfillJob = scope.launch(SilentHandler) {
                    try {
                        delay(2000)
                        if (!isActive || delegate.getMediaItemCount() == 0) return@launch
                        val leading = if (windowStart > 0) items.subList(0, windowStart) else emptyList()
                        val trailing = if (windowEnd < items.size) items.subList(windowEnd, items.size) else emptyList()
                        delegate.applyBackfillItems(leading, trailing)
                    } finally {
                        if (hydrationGeneration == restoredQueueHydrationGeneration.get()) {
                            isHydratingRestoredQueue = false
                            restoredQueueBackfillJob = null
                            if (isActive && dataStore.get(PersistentQueueKey, true) && delegate.getMediaItemCount() > 0) {
                                saveQueueToDisk()
                            }
                        }
                    }
                }
            } else {
                if (hydrationGeneration == restoredQueueHydrationGeneration.get()) {
                    isHydratingRestoredQueue = false
                }
            }
        }
    }

    suspend fun restorePersistentPlayerState(playerState: PersistPlayerState, restoredQueue: Boolean) {
        withContext(Dispatchers.Main) {
            delegate.applyPlayerState(playerState, restoredQueue)
        }
    }

    fun toPersistableMetadata(mediaItem: MediaItem): MediaMetadata? =
        Companion.toPersistableMetadata(mediaItem)

    companion object {
        private const val TAG = "QueuePersistenceStore"
        private const val SAVE_DEBOUNCE_MS = 500L
        private const val POSITION_CHANGE_THRESHOLD_MS = 1_000L
        private const val LEGACY_PACKAGE_PREFIX = "moe.rukamori.archivetune."
        private const val CURRENT_PACKAGE_PREFIX = "re.muwmix.yuma."
        const val PERSISTENT_QUEUE_FILE = "queue.bin"
        const val PERSISTENT_PLAYER_STATE_FILE = "player_state.bin"
        const val PERSISTENT_AUTOMIX_FILE = "automix.bin"

        fun toPersistableMetadata(mediaItem: MediaItem): MediaMetadata? {
            val tagged = mediaItem.metadata
            if (tagged != null) return tagged

            val id = mediaItem.mediaId.trim().ifBlank {
                mediaItem.localConfiguration?.uri?.toString()?.trim().orEmpty()
            }.takeIf { it.isNotBlank() } ?: return null

            val title = mediaItem.mediaMetadata.title?.toString()?.trim()?.takeIf { !it.isNullOrBlank() } ?: id
            val artistText = mediaItem.mediaMetadata.artist?.toString()?.trim()?.takeIf { !it.isNullOrBlank() }
                ?: mediaItem.mediaMetadata.subtitle?.toString()?.trim()?.takeIf { !it.isNullOrBlank() }
            val artists = artistText?.split(",")?.mapNotNull { it.trim().takeIf(String::isNotBlank) }
                ?.map { MediaMetadata.Artist(id = null, name = it) }.orEmpty()

            val albumTitle = mediaItem.mediaMetadata.albumTitle?.toString()?.trim()?.takeIf { !it.isNullOrBlank() }
            val album = albumTitle?.let { MediaMetadata.Album(id = it, title = it) }

            return MediaMetadata(
                id = id,
                title = title,
                artists = artists,
                duration = -1,
                thumbnailUrl = mediaItem.mediaMetadata.artworkUri?.toString(),
                album = album,
                explicit = false,
                liked = false,
                likedDate = null,
                inLibrary = null,
            )
        }
    }

    private class LegacyPackageObjectInputStream(input: InputStream) : ObjectInputStream(input) {
        override fun resolveClass(desc: ObjectStreamClass): Class<*> {
            val name = desc.name
            if (name.startsWith(LEGACY_PACKAGE_PREFIX)) {
                val mappedName = CURRENT_PACKAGE_PREFIX + name.removePrefix(LEGACY_PACKAGE_PREFIX)
                return Class.forName(mappedName)
            }
            return super.resolveClass(desc)
        }
    }
}
