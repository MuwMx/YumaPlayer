# Windows Installer Configuration for Yuma Player

## JPackage Configuration (build.gradle.kts)

The project uses `jpackage` (JDK 21) to create a native Windows `.exe` installer.

### Key Settings:
```kotlin
jpackage {
    jpackageName = "Yuma Player"
    jpackageVersion = "2.0.0"
    jpackageVendor = "MuwMix"
    jpackageDescription = "Yuma Player - Multiplatform Hi-Res Music Player"
    jpackageCopyright = "Copyright © 2026 MuwMix"
    jpackageAppImage = false
    jpackageInstallerType = "exe"
    jpackageMainJar = "desktopApp.jar"
    jpackageMainClass = "com.yuma.desktop.MainKt"
    jpackageIcon = file("src/desktopMain/resources/icon.ico")
    jpackageWinMenu = true
    jpackageWinShortcut = true
    jpackageWinDirChooser = true
    jpackageWinPerUserInstall = false
    jpackageJvmArgs = listOf("--enable-preview", "-Xmx1g", "--add-modules=javafx.media")
    jpackageAdditionalJPackageArgs = listOf(
        "--win-console",
        "--win-per-user-install=false",
        "--java-options=-Dprism.order=sw",
    )
}
```

## Portable Mode Support

### Creating Portable Version:
1. Build the installer
2. Create `portable.flag` file next to `Yuma Player.exe`
3. Run once to create data directory structure
4. Distribute the entire folder

### Directory Structure (Portable):
```
Yuma Player/
├── Yuma Player.exe
├── portable.flag
├── yuma-player-data/
│   ├── config/
│   ├── cache/
│   ├── logs/
│   ├── Music/
│   └── yuma.db
└── runtime/ (JRE)
```

## Windows-Specific Features Implemented

### 1. System Tray Integration
- Minimize to tray on close
- Context menu: Show, Play/Pause, Next, Previous, Quit
- Double-click to restore
- Notifications for track changes

### 2. Global Media Keys
- Play/Pause (VK_MEDIA_PLAY_PAUSE - 0xB3)
- Next Track (VK_MEDIA_NEXT_TRACK - 0xB0)
- Previous Track (VK_MEDIA_PREV_TRACK - 0xB1)
- Uses JNA to call `RegisterHotKey` Windows API

### 3. File System Watcher
- Uses NIO.2 `WatchService`
- Monitors music folders for changes
- Auto-syncs library on file add/remove/modify

### 4. Audio Backend
- Primary: libmpv via JNI (gapless, crossfade, FLAC 24-bit)
- Fallback: JavaFX MediaPlayer
- Volume control, seeking, crossfade

### 5. Secure Storage
- AES-256-GCM encryption
- Master key stored in `.master_key` file
- Encrypted secrets in `secrets.enc`

## Build Commands

```bash
# Build desktop app
./gradlew :desktopApp:build

# Create installer
./gradlew :desktopApp:jpackage

# Run in development mode
./gradlew :desktopApp:run

# Create portable version
./gradlew :desktopApp:jpackage
# Then copy portable.flag to output directory
```

## Installer Output

The installer creates:
- `Yuma Player-2.0.0.exe` - Main installer
- Installs to `C:\Program Files\Yuma Player\` (per-machine) or `%LOCALAPPDATA%\Yuma Player\` (per-user)
- Creates Start Menu shortcut
- Creates Desktop shortcut (optional)
- Registers file associations for `.flac`, `.mp3`, `.m4a` (optional)
- Auto-update via GitHub Releases (future)

## Requirements

- Windows 10/11 (x64)
- JDK 21 runtime included (no separate JRE needed)
- Visual C++ Redistributable (for libmpv) - included in installer
- ~150-200 MB installed size

## File Associations (Optional)

Add to JPackage config:
```kotlin
jpackageAdditionalJPackageArgs = listOf(
    "--win-file-associations=src/desktopMain/resources/file-associations.yaml"
)
```

file-associations.yaml:
```yaml
- extension: ".flac"
  mimeType: "audio/flac"
  description: "FLAC Audio File"
  icon: "src/desktopMain/resources/flac-icon.ico"
- extension: ".mp3"
  mimeType: "audio/mpeg"
  description: "MP3 Audio File"
  icon: "src/desktopMain/resources/mp3-icon.ico"
```

## Auto-Update Strategy

1. Check GitHub Releases on startup
2. Download new installer silently
3. Launch installer with `/SILENT /CLOSEAPPLICATIONS`
4. Restart application

## Signing (Production)

For production distribution:
1. Obtain code signing certificate (EV preferred)
2. Sign installer: `signtool sign /f cert.pfx /p password /tr http://timestamp.digicert.com /td sha256 Yuma Player-2.0.0.exe`
3. Verify signature: `signtool verify /pa /v Yuma Player-2.0.0.exe`

## MSIX Alternative (Windows Store)

For Microsoft Store distribution:
```bash
jpackage --type msix --name "Yuma Player" ...
```
Requires:
- MSIX packaging certificate
- AppxManifest.xml configuration
- Windows App SDK integration