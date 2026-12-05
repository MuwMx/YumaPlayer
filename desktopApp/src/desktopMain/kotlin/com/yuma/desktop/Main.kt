package com.yuma.desktop

import androidx.compose.desktop.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.singleWindowApplication
import com.yuma.desktop.platform.DesktopAudioPlayer
import com.yuma.desktop.platform.DesktopFileWatcher
import com.yuma.desktop.platform.DesktopFolderPicker
import com.yuma.desktop.platform.DesktopSystemTray
import com.yuma.desktop.platform.PortableMode
import com.yuma.domain.model.*
import com.yuma.domain.repository.*
import com.yuma.download.DownloadManager
import com.yuma.download.PlaylistConverter
import com.yuma.flac.FlacTagger
import com.yuma.network.ApiClients
import com.yuma.network.spotify.SpotifyApi
import com.yuma.network.tidal.TidalApi
import com.yuma.tidal.download.TidalDownloader
import com.yuma.tidal.matching.TidalTrackMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import java.io.File

/**
 * Yuma Player Desktop - Main Entry Point
 * Compose Multiplatform desktop application with platform integrations
 */

fun main() {
    // Initialize portable mode FIRST before anything else
    PortableMode.initialize()

    singleWindowApplication(
        title = "Yuma Player",
        width = 1360,
        height = 860,
        minWidth = 1024,
        minHeight = 680,
    ) {
        val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main) }
        val appState = remember { AppState(scope) }

        // Initialize platform services
        val audioPlayer = remember { DesktopAudioPlayer(scope) }
        val fileWatcher = remember { DesktopFileWatcher(scope) }
        val systemTray = remember { DesktopSystemTray(
            scope = scope,
            onPlayPause = { audioPlayer.pause(); audioPlayer.resume() },
            onNext = { /* skip next */ },
            onPrevious = { /* skip previous */ },
            onShowWindow = { /* Window is already shown */ },
            onQuit = { System.exit(0) },
        ) }

        Window(onCloseRequest = {
            // Minimize to tray instead of closing
            audioPlayer.shutdown()
            fileWatcher.shutdown()
            systemTray.shutdown()
            System.exit(0)
        }) {
            YumaDesktopApp(appState = appState, audioPlayer = audioPlayer)
        }
    }
}

@Composable
fun YumaDesktopApp(
    appState: AppState,
    audioPlayer: DesktopAudioPlayer,
) {
    var selectedTab by remember { mutableStateOf(Tab.LIBRARY) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Top
        ) {
            // Top App Bar
            TopAppBar(
                title = { Text("Yuma Player", fontSize = 20.sp) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF050506),
                    titleContentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Tab navigation
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Tab.values().forEach { tab ->
                        Text(
                            text = tab.label,
                            color = if (selectedTab == tab) Color(0xFF00E5FF) else Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Content
            when (selectedTab) {
                Tab.LIBRARY -> LibraryScreen(appState, audioPlayer)
                Tab.SPOTIFY -> SpotifyScreen(appState)
                Tab.TIDAL -> TidalScreen(appState)
                Tab.CONVERTER -> ConverterScreen(appState)
                Tab.DOWNLOADS -> DownloadsScreen(appState)
                Tab.SETTINGS -> SettingsScreen(appState)
            }
        }
    }
}

enum class Tab(val label: String) {
    LIBRARY("Biblioteca"),
    SPOTIFY("Spotify"),
    TIDAL("TIDAL"),
    CONVERTER("Conversor"),
    DOWNLOADS("Downloads"),
    SETTINGS("Configurações")
}

class AppState(private val scope: CoroutineScope) {
    // Repositories (initialized lazily)
    private val configDir = PortableMode.getConfigDir()

    val settingsRepo: SettingsRepository by lazy {
        com.yuma.data.DesktopSettingsRepository(configDir, Dispatchers.IO)
    }

    val secureRepo: SecureStorageRepository by lazy {
        com.yuma.data.DesktopSecureStorageRepository(configDir, Dispatchers.IO)
    }

    val db by lazy {
        com.yuma.data.DesktopDatabaseDriver.createDatabase(configDir)
    }

    val apiClients = ApiClients
    val tidalApi = TidalApi(Dispatchers.IO, { getTidalTokens()?.accessToken?.let { TidalAuthTokens(accessToken = it) } })
    val spotifyApi = SpotifyApi(Dispatchers.IO, { getSpotifyToken() })
    val flacTagger = FlacTagger()
    val tidalMatcher = TidalTrackMatcher(tidalApi, Dispatchers.IO)
    val tidalDownloader = TidalDownloader(tidalApi, flacTagger, Dispatchers.IO)

    val downloadManager: DownloadManager by lazy {
        DownloadManager(tidalDownloader, flacTagger, TODO("DownloadRepository"), settingsRepo)
    }

    val playlistConverter: PlaylistConverter by lazy {
        PlaylistConverter(spotifyApi, tidalMatcher, tidalDownloader, downloadManager)
    }

    private fun getTidalTokens(): TidalAuthTokens? = runBlocking {
        secureRepo.get("tidal_tokens").getOrNull()?.let { json ->
            kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<TidalAuthTokens>(json)
        }
    }

    private fun getSpotifyToken(): SpotifyAuthToken? = runBlocking {
        secureRepo.get("spotify_token").getOrNull()?.let { json ->
            kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString<SpotifyAuthToken>(json)
        }
    }
}

@Composable
fun LibraryScreen(appState: AppState, audioPlayer: DesktopAudioPlayer) {
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
            Text("Biblioteca Local", fontSize = 24.sp, color = Color.White, modifier = Modifier.fillMaxWidth())

            // TODO: Implement library UI with file watcher integration
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(painterResource("ic_music_note.xml"), contentDescription = "Music", tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(64.dp))
                    Text("Selecione uma pasta de música para começar", fontSize = 16.sp, color = Color.White.copy(alpha = 0.7f))
                    Button(onClick = { pickMusicFolder(appState) }) {
                        Text("Escolher Pasta", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SpotifyScreen(appState: AppState) {
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
            Text("Spotify Integration", fontSize = 24.sp, color = Color.White, modifier = Modifier.fillMaxWidth())

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Conecte sua conta Spotify nas configurações", fontSize = 16.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun TidalScreen(appState: AppState) {
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
            Text("TIDAL Integration", fontSize = 24.sp, color = Color.White, modifier = Modifier.fillMaxWidth())

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Conecte sua conta TIDAL nas configurações", fontSize = 16.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun ConverterScreen(appState: AppState) {
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
            Text("Conversor Spotify → TIDAL", fontSize = 24.sp, color = Color.White, modifier = Modifier.fillMaxWidth())

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Cole um link de playlist do Spotify para converter para FLAC", fontSize = 16.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun DownloadsScreen(appState: AppState) {
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
            Text("Gerenciador de Downloads", fontSize = 24.sp, color = Color.White, modifier = Modifier.fillMaxWidth())

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Downloads aparecerão aqui", fontSize = 16.sp, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun SettingsScreen(appState: AppState) {
    Box(Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp).fillMaxSize()) {
            Text("Configurações", fontSize = 24.sp, color = Color.White, modifier = Modifier.fillMaxWidth())

            // TODO: Implement settings UI
        }
    }
}

private fun pickMusicFolder(appState: AppState) {
    val picker = DesktopFolderPicker()
    val folder = picker.pickFolder("Escolher pasta de música")
    folder?.let {
        // Start file watcher
        // TODO: Implement
    }
}