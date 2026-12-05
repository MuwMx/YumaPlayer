# Yuma Player - CLAUDE.md

## Project Overview

**Yuma Player** is a cross-platform (Android + Windows) high-fidelity music player that combines:
- **Spotify** integration (catalog browsing, playlists, recommendations)
- **TIDAL** integration (Hi-Res FLAC streaming & download)
- **YouTube Music** integration (via InnerTube API)
- **Qobuz** integration (via QBDLX for Hi-Res FLAC)
- **Local playback** (FLAC, MP3, AAC, OGG, WAV)
- **Advanced audio engine**: dual-deck crossfade, Smart Automix, DJ filters, 24-bit PCM
- **ZeroMusic migration**: TIDAL download, Spotify→TIDAL playlist conversion, FLAC tagging

## Architecture

### Module Structure (Gradle Multi-Project)

```
YumaPlayer/
├── app/                          # Android app (main entry point)
├── desktopApp/                   # Windows desktop app (Compose Multiplatform + jpackage)
├── kmp-shared/                   # KMP shared modules
│   ├── yuma-domain/              # Domain models & repository interfaces
│   ├── yuma-data/                # Data layer implementations (Room, SQLDelight, DataStore)
│   ├── yuma-network/             # Network layer (Ktor, APIs: Spotify, TIDAL, Qobuz, YouTube)
│   ├── yuma-audio-core/          # Audio DSP (crossfade, Automix, DJ filters)
│   ├── yuma-flac-core/           # FLAC streaming/download (QBDLX, Monochrome, Addons)
│   ├── yuma-spotify-core/        # Spotify API (Pathfinder GraphQL, Web API)
│   ├── yuma-tidal-core/          # TIDAL API (OAuth2 Device Flow, streaming, download)
│   ├── yuma-download-core/       # Download management (queue, progress, retry)
│   ├── yuma-db/                  # SQLDelight cross-platform database
│   └── yuma-data/                # Data layer implementations
├── core/                         # Core utilities
├── core:innertube/               # YouTube Music InnerTube API
├── core:audio-dsp/               # Audio DSP engine (C++ via JNI)
├── database/                     # Room database (Android)
├── designsystem/                 # YDS 2.1 design system (Compose)
├── spotifycore/                  # Legacy Spotify integration (GraphQL)
├── flaccore/                     # Legacy FLAC core (QBDLX, Monochrome)
├── addons/                       # JavaScript addon system (QuickJS)
├── canvas/                       # Video backgrounds (TIDAL, Apple Music)
├── lyrics/                       # Lyrics providers (6+ sources)
├── lastfm/                       # Last.fm scrobbling
├── shazamkit/                    # Shazam integration
├── lastfm/                       # Last.fm scrobbling
├── moriextractor/                # Media extraction engine
├── morideobfuscator/             # Signature decryption engine
├── cipher-api/                   # YouTube signature decryption
└── desktopApp/                   # Windows desktop app (Compose + jpackage)
```

### Key Technologies

- **Language**: Kotlin 2.0.20 (JVM 21)
- **Build**: Gradle 9.6.1 (Kotlin DSL, Version Catalogs)
- **Android**: Min SDK 26, Target SDK 37, Compile SDK 37
- **Desktop**: Compose Multiplatform, jpackage (Windows EXE installer)
- **Database**: Room (Android), SQLDelight (KMP), SQLDelight JDBC (Desktop)
- **Network**: Ktor Client (multiplatform), OkHttp
- **Audio**: Media3/ExoPlayer (Android), JavaFX MediaPlayer / libmpv (Desktop)
- **DI**: Hilt (Android), Manual (Desktop/KMP)
- **Database**: Room (Android), SQLDelight (KMP), SQLite (Desktop)
- **Serialization**: Kotlinx Serialization
- **Coroutines**: Kotlinx Coroutines
- **DI**: Hilt (Android), Koin/Manual (Desktop/KMP)

## How to Run

### Android (Debug)
```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Android (Release)
```bash
./gradlew :app:assembleRelease
# APK at: app/build/outputs/apk/release/app-release.apk
```

### Windows Desktop (Development)
```bash
./gradlew :desktopApp:run
```

### Windows Desktop (Installer)
```bash
./gradlew :desktopApp:jpackage
# Output: desktopApp/build/jpackage/Yuma Player-2.0.0.exe
```

### All Tests
```bash
./gradlew test
```

### Lint/Static Analysis
```bash
./gradlew lint
./gradlew detekt
```

## How to Build

### Android APK
```bash
# Debug
./gradlew :app:assembleDebug

# Release (requires keystore in local.properties)
./gradlew :app:assembleRelease
```

### Windows EXE
```bash
# Development run
./gradlew :desktopApp:run

# Production installer (requires WiX Toolset)
./gradlew :desktopApp:jpackage
```

### GitHub Actions (CI/CD)
- Push to `main` branch → triggers `build-release.yml`
- Artifacts uploaded as artifacts
- Release created on successful build

## Dependencies

### Version Catalog (`gradle/libs.versions.toml`)
All versions managed centrally. Key versions:
- Kotlin: 2.0.20
- KSP: 2.0.20-1.0.25
- AGP: 8.5.0
- Kotlin Coroutines: 1.8.1
- Ktor: 3.0.3
- SQLDelight: 2.1.0
- Room: 2.6.1
- Media3: 1.6.0
- Compose: 1.6.1
- Ktor: 3.0.3
- SQLDelight: 2.1.0

### Key External Dependencies
- **Android**: Media3/ExoPlayer, Room, Hilt, DataStore, WorkManager, Media3
- **Desktop**: Compose Multiplatform, jpackage, JavaFX MediaPlayer, WiX Toolset
- **KMP**: Ktor, SQLDelight, Kotlinx Serialization/Coroutines/Datetime
- **Audio**: Media3/ExoPlayer, libmpv (JNI), JavaFX MediaPlayer
- **Network**: Ktor, OkHttp
- **Database**: Room (Android), SQLDelight (KMP), SQLite JDBC (Desktop)
- **DI**: Hilt (Android), Manual (Desktop/KMP)

## Configuration

### Required `local.properties` (for local development)
```properties
# Android SDK
sdk.dir=/path/to/android/sdk

# Signing (for release builds)
STORE_PASSWORD=your_keystore_password
KEY_PASSWORD=your_key_password
ALIAS=your_key_alias

# API Keys (optional for development)
LASTFM_API_KEY=your_key
LASTFM_SECRET=your_secret
TOGETHER_BEARER_TOKEN=your_token
CANVAS_BEARER_TOKEN=your_token
CANVAS_TIDAL_TOKEN=your_token
EXTRACTOR_BEARER=your_token
LASTFM_API_KEY=your_key
LASTFM_SECRET=your_secret
```

### GitHub Secrets (for CI/CD)
- `STORE_PASSWORD`, `KEY_PASSWORD`, `ALIAS` - Android signing
- `LASTFM_API_KEY`, `LASTFM_SECRET` - Last.fm integration
- `TOGETHER_BEARER_TOKEN` - AI lyrics translation
- `CANVAS_BEARER_TOKEN`, `CANVAS_TIDAL_TOKEN` - Canvas video backgrounds
- `EXTRACTOR_BEARER` - YouTube extractor

## Security Rules

### NEVER commit:
- Keystore files (*.jks, *.keystore)
- `local.properties` with real credentials
- API keys/tokens in code
- `google-services.json`
- `google-services.json` equivalents

### Use GitHub Secrets for:
- All API keys
- Signing credentials
- Service account keys

### Encryption:
- Credentials stored in `EncryptedSharedPreferences` (Android) / AES-GCM (Desktop)
- TIDAL OAuth tokens encrypted at rest
- Spotify `sp_dc` cookie encrypted

## Development Rules

### Code Style
- Kotlin official coding conventions
- `ktlint` + `detekt` for linting
- `ktfmt` for formatting
- No wildcard imports
- Explicit type declarations for public APIs

### Git Workflow
- Feature branches from `main`
- PR required for all changes
- Squash merge to `main`
- Conventional commits: `feat:`, `fix:`, `ci:`, `docs:`, `refactor:`

### Testing
- Unit tests: `./gradlew test`
- Instrumented tests: `./gradlew connectedAndroidTest`
- Test coverage: `./gradlew jacocoTestReport`

### Build Performance
- Use `--no-configuration-cache` for CI
- Use `--no-daemon` for CI
- `--max-workers=4` for CI
- Gradle configuration cache enabled locally

## Known Issues / Limitations

### Current Limitations
1. **Windows**: libmpv JNI not fully integrated (JavaFX MediaPlayer fallback)
2. **TIDAL**: Requires valid OAuth device flow credentials (device code flow)
3. **Spotify**: Requires `sp_dc` cookie for full catalog access
4. **Qobuz**: Requires valid Qobuz account + app credentials
5. **Windows Installer**: Requires WiX Toolset 3.14+ (installed via Chocolatey in CI)

### Platform Differences
| Feature | Android | Windows |
|---------|---------|---------|
| Audio Backend | Media3/ExoPlayer | JavaFX MediaPlayer / libmpv (planned) |
| Database | Room | SQLDelight + SQLite JDBC |
| File System | SAF / MediaStore | java.nio.file / File IO |
| Background | WorkManager | Custom Service / ScheduledExecutor |
| Notifications | NotificationCompat | System Tray / Toast |
| Media Keys | MediaControllerCompat | JNA Global Hotkeys |
| File Watcher | FileObserver | NIO.2 WatchService |

## Troubleshooting

### Build Failures
| Error | Solution |
|-------|----------|
| `KSP plugin not found` | Check KSP version matches Kotlin version (2.0.20 → 2.0.20-1.0.25) |
| `sdkmanager not found` | Use `android-actions/setup-android@v3` with `api-level`, `ndk-version`, `packages` |
| `WiX Toolset not found` | Run `choco install wixtoolset -y` on Windows runner |
| `KSP version not found` | Update to `2.0.20-1.0.25` (matches Kotlin 2.0.20) |
| `sqlDelight-gradle-plugin` not found | Add `sqlDelight-gradle-plugin` to libs.versions.toml |

### Common Fixes
```bash
# Clean build
./gradlew clean

# Refresh dependencies
./gradlew --refresh-dependencies

# Stop daemons
./gradlew --stop

# Reset Gradle
rm -rf ~/.gradle/caches
```

## Useful Commands

```bash
# Full clean build
./gradlew clean :app:assembleRelease :desktopApp:jpackage --no-daemon --no-configuration-cache

# Run specific test
./gradlew :app:test --tests "com.yuma.domain.*"

# Generate SQLDelight code
./gradlew :kmp-shared:yuma-db:generateSqlDelight

# Update dependencies
./gradlew dependencyUpdates

# Check for outdated deps
./gradlew dependencyUpdates -Drevision=release
```

## Architecture Decisions (ADR)

### ADR-001: KMP for Shared Logic
**Decision**: Use Kotlin Multiplatform for shared business logic
**Rationale**: Single source of truth for domain models, repositories, network layer

### ADR-002: SQLDelight over Room for KMP
**Decision**: Use SQLDelight for cross-platform database
**Rationale**: Room is Android-only; SQLDelight supports JVM/Android/iOS

### ADR-003: Ktor for Network Layer
**Decision**: Use Ktor Client for multiplatform HTTP
**Rationale**: Native Kotlin, multiplatform, coroutines-native

### ADR-004: Compose Multiplatform for Desktop
**Decision**: Use Compose Multiplatform for Windows UI
**Rationale**: Shared UI code with Android, Kotlin-first, hardware accelerated

### ADR-005: jpackage for Windows Installer
**Decision**: Use `jpackage` for native Windows EXE
**Rationale**: Native installer, no JRE required, Start Menu integration

### ADR-006: SQLDelight over Room for KMP
**Decision**: SQLDelight for cross-platform persistence
**Rationale**: Room is Android-only

## References

- [Kotlin Multiplatform Documentation](https://kotlinlang.org/docs/multiplatform.html)
- [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)
- [SQLDelight](https://github.com/cashapp/sqldelight)
- [Ktor Client](https://ktor.io/docs/client.html)
- [Media3/ExoPlayer](https://developer.android.com/media/media3/getting-started)
- [jpackage](https://docs.oracle.com/en/java/javase/21/jpackage/)
- [WiX Toolset](https://wixtoolset.org/)
- [KSP](https://github.com/google/ksp)
- [SQLDelight](https://github.com/cashapp/sqldelight)