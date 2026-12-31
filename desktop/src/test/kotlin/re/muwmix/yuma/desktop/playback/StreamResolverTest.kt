/*
 * YumaPlayer Desktop (2026) | Modified work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.desktop.playback

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StreamResolverTest {
    @Test
    fun findsYtDlpOnConfiguredPathWhenNotOnDefaultPath() {
        val dir = Files.createTempDirectory("yuma-ytdlp").toFile()
        try {
            val binary = File(dir, "yt-dlp").apply {
                writeText("#!/bin/sh\nexit 0\n")
                setExecutable(true)
            }
            val env = mapOf("PATH" to dir.absolutePath)
            assertEquals(binary.absolutePath, StreamResolver.findYtDlp(env))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun honorsYtDlpOverrideEnv() {
        val dir = Files.createTempDirectory("yuma-ytdlp-override").toFile()
        try {
            val binary = File(dir, "custom-ytdlp").apply {
                writeText("#!/bin/sh\nexit 0\n")
                setExecutable(true)
            }
            val env = mapOf("PATH" to "", "YUMA_YTDLP" to binary.absolutePath)
            assertEquals(binary.absolutePath, StreamResolver.findYtDlp(env))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun fallsBackToUserLocalBinWhenPathIsEmpty() {
        val dir = Files.createTempDirectory("yuma-ytdlp-home").toFile()
        try {
            val home = File(dir, "home").apply { mkdirs() }
            val binary = File(home, ".local/bin/yt-dlp").apply {
                parentFile.mkdirs()
                writeText("#!/bin/sh\nexit 0\n")
                setExecutable(true)
            }
            val env = mapOf(
                "PATH" to "",
                "HOME" to home.absolutePath,
                "LOCALAPPDATA" to File(dir, "local").absolutePath,
                "APPDATA" to File(dir, "roaming").absolutePath,
                "ProgramFiles" to File(dir, "programs").absolutePath,
            )
            assertEquals(binary.absolutePath, StreamResolver.findYtDlp(env))
        } finally {
            dir.deleteRecursively()
        }
    }
}
