package com.yuma.desktop.platform

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.*
import java.nio.file.StandardWatchEventKinds.*
import java.util.concurrent.Executors

/**
 * Desktop File System Watcher using NIO.2 WatchService
 * Monitors music folders for changes (add, delete, modify)
 */
class DesktopFileWatcher(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + Job())
) {

    private val watchService = FileSystems.getDefault().newWatchService()
    private val watchedPaths = mutableMapOf<Path, WatchKey>()
    private val eventChannel = Channel<FileEvent>(100)

    private val _events = MutableStateFlow<List<FileEvent>>(emptyList())
    val events = _events.asStateFlow()

    data class FileEvent(
        val path: String,
        val eventType: EventType,
        val timestamp: Long = System.currentTimeMillis()
    )

    enum class EventType {
        CREATED, MODIFIED, DELETED, OVERFLOW
    }

    fun watch(folder: File, recursive: Boolean = true): Boolean {
        return try {
            val path = folder.toPath()
            if (!Files.exists(path) || !Files.isDirectory(path)) return false

            val key = path.register(watchService,
                ENTRY_CREATE,
                ENTRY_MODIFY,
                ENTRY_DELETE,
                ENTRY_OVERFLOW
            )
            watchedPaths[path] = key

            if (recursive) {
                Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
                    override fun preVisitDirectory(dir: Path, attrs: java.nio.file.attribute.BasicFileAttributes): FileVisitResult {
                        if (dir != path) {
                            dir.register(watchService,
                                ENTRY_CREATE,
                                ENTRY_MODIFY,
                                ENTRY_DELETE,
                                ENTRY_OVERFLOW
                            )
                        }
                        return FileVisitResult.CONTINUE
                    }
                })
            }

            scope.launch { processEvents() }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun unwatch(folder: File) {
        val path = folder.toPath()
        watchedPaths[path]?.cancel()
        watchedPaths.remove(path)
    }

    fun unwatchAll() {
        watchedPaths.values.forEach { it.cancel() }
        watchedPaths.clear()
    }

    private fun processEvents() {
        while (true) {
            val key = watchService.take()
            val path = watchedPaths.entries.find { it.value == key }?.key ?: continue

            key.pollEvents().forEach { event ->
                val childPath = path.resolve(event.context() as Path)
                val eventType = when (event.kind()) {
                    ENTRY_CREATE -> FileEvent.EventType.CREATED
                    ENTRY_MODIFY -> FileEvent.EventType.MODIFIED
                    ENTRY_DELETE -> FileEvent.EventType.DELETED
                    ENTRY_OVERFLOW -> FileEvent.EventType.OVERFLOW
                    else -> null
                }

                if (eventType != null) {
                    val fileEvent = FileEvent(childPath.toString(), eventType)
                    eventChannel.trySend(fileEvent)
                    _events.value = _events.value + fileEvent
                }
            }

            key.reset()
        }
    }

    fun observeEvents(): kotlinx.coroutines.flow.Flow<FileEvent> = eventChannel.receiveAsFlow()

    fun shutdown() {
        unwatchAll()
        try {
            watchService.close()
        } catch (e: Exception) {
            // Ignore
        }
        scope.cancel()
    }
}