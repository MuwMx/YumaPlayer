package com.yuma.desktop.platform

import java.io.File

/**
 * Portable Mode Detection and Configuration
 * Supports running from USB/external drive without installation
 */
object PortableMode {

    private const val PORTABLE_MARKER = "portable.flag"
    private const val PORTABLE_DIR_NAME = "yuma-player-data"

    var isPortable: Boolean = false
        private set

    var portableDataDir: File? = null
        private set

    /**
     * Initialize portable mode - call before any other initialization
     */
    fun initialize(): Boolean {
        // Check for portable flag file next to executable
        val exeDir = getExecutableDirectory()
        val markerFile = File(exeDir, PORTABLE_MARKER)

        if (markerFile.exists()) {
            isPortable = true
            portableDataDir = File(exeDir, PORTABLE_DIR_NAME)
            portableDataDir?.mkdirs()

            // Set system properties for portable mode
            System.setProperty("yuma.portable", "true")
            System.setProperty("yuma.data.dir", portableDataDir!!.absolutePath)

            // Redirect user home for Java preferences
            System.setProperty("user.home", portableDataDir!!.absolutePath)

            return true
        }

        // Check for PORTABLE_EXECUTABLE_DIR env var (set by some launchers)
        val envPortable = System.getenv("PORTABLE_EXECUTABLE_DIR")
        if (envPortable != null) {
            isPortable = true
            portableDataDir = File(envPortable, PORTABLE_DIR_NAME)
            portableDataDir?.mkdirs()

            System.setProperty("yuma.portable", "true")
            System.setProperty("yuma.data.dir", portableDataDir!!.absolutePath)
            System.setProperty("user.home", portableDataDir!!.absolutePath)

            return true
        }

        return false
    }

    private fun getExecutableDirectory(): File {
        // Try to get the directory of the running JAR/executable
        val protectionDomain = PortableMode::class.java.protectionDomain
        val codeSource = protectionDomain.codeSource
        val location = codeSource.location

        return try {
            File(location.toURI()).parentFile ?: File(".")
        } catch (e: Exception) {
            File(".")
        }
    }

    fun getDataDir(): File {
        return portableDataDir ?: File(System.getProperty("user.home"), ".yuma-player").also { it.mkdirs() }
    }

    fun getConfigDir(): File {
        return File(getDataDir(), "config").also { it.mkdirs() }
    }

    fun getCacheDir(): File {
        return File(getDataDir(), "cache").also { it.mkdirs() }
    }

    fun getLogsDir(): File {
        return File(getDataDir(), "logs").also { it.mkdirs() }
    }

    fun getMusicDir(): File {
        return File(getDataDir(), "Music").also { it.mkdirs() }
    }

    fun createPortableMarker() {
        val exeDir = getExecutableDirectory()
        File(exeDir, PORTABLE_MARKER).createNewFile()
    }
}