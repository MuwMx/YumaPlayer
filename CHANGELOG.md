# Yuma Player - Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased] - v2.0.0 (Development)

### 🚀 Major Features

#### Cross-Platform Support
- **Windows Desktop App** - Compose Multiplatform + jpackage installer
- **Kotlin Multiplatform (KMP)** shared modules for domain, network, data, audio
- SQLDelight cross-platform database (Android + Desktop)
- Compose Multiplatform UI for Windows

#### TIDAL Integration (ZeroMusic Migration)
- OAuth2 Device Authorization Flow (5-letter code at link.tidal.com)
- Hi-Res FLAC streaming (16-bit/44.1kHz + 24-bit/96kHz+)
- BTS direct streams + DASH MPD parallel segment download
- ISRC exact matching + fuzzy matching (title/artist/duration/variant guard)
- 404 recovery: automatic re-match when track unavailable
- FLAC metadata embedding (Vorbis Comments + Front Cover)

#### Spotify Integration (Enhanced)
- Pathfinder GraphQL for playlists >313 tracks
- Anonymous session via embed page extraction
- Playlist/Album/Track resolution with full metadata
- ISRC extraction for TIDAL matching
- `sp_dc` cookie authentication support

#### FLAC Processing (ZeroMusic Migration)
- Pure Kotlin FLAC metadata embedding (Vorbis Comments + Front Cover)
- BTS direct stream download
- DASH MPD parallel segment download with retry
- Atomic file writes (temp file + atomic rename)
- Windows-safe filename sanitization
- Cover art LRU caching

### 🔧 Build & Infrastructure

#### Build System
- Gradle 9.6.1 with Kotlin DSL
- Kotlin 2.0.20 (JVM 21)
- KSP 2.0.20-1.0.25 (compatible with Kotlin 2.0.20)
- Gradle Version Catalogs (libs.versions.toml)
- Configuration Cache support (local)

#### Android
- AGP 8.5.0
- Compile SDK 37, Target SDK 37, Min SDK 26
- KSP 2.0.20-1.0.25 (compatible with Kotlin 2.0.20)
- Android SDK 34, NDK r27c, Build Tools 34.0.0

#### Windows
- Compose Multiplatform 1.6.1
- jpackage for native Windows EXE installer
- WiX Toolset 3.14+ via Chocolatey
- JavaFX MediaPlayer + libmpv (planned)

#### CI/CD
- GitHub Actions workflow: `build-release.yml`
- Android: Ubuntu latest, API 34, NDK r27c
- Windows: Windows 2025, WiX Toolset via Chocolatey
- Automatic Release creation on main branch push
- Artifacts: APK + EXE uploaded as release assets

### 🐛 Bug Fixes

#### Build System
- Fixed KSP version: `2.0.20-1.0.14` → `2.0.20-1.0.25` (compatible with Kotlin 2.0.20)
- Fixed `sqlDelight-gradle-plugin` TOML definition error
- Fixed Android SDK setup in CI (explicit packages, removed invalid inputs)
- Fixed WiX Toolset installation on Windows (Chocolatey)
- Fixed `setup-java` v4 → v5 migration
- Fixed `android-actions/setup-android@v3` inputs (removed invalid `api-level`, `ndk-version`)

#### Android
- Fixed KSP version compatibility (2.0.20 → 2.0.20-1.0.25)
- Fixed SQLDelight gradle plugin registration
- Fixed Room/SQLDelight coexistence

#### Windows
- Added WiX Toolset installation via Chocolatey
- Fixed jpackage configuration for Windows installer
- Added JavaFX MediaPlayer dependency

### 🏗️ Infrastructure

#### Documentation
- **CLAUDE.md** - Complete project documentation for AI assistance
- **PROJECT_STATUS.md** - Current status, issues, roadmap
- **BUILD_GUIDE.md** - Complete build instructions for Android/Windows
- **CHANGELOG.md** - This file

#### ZeroMusic Migration (In Progress)
- TIDAL OAuth2 Device Authorization Flow
- TIDAL Hi-Res FLAC streaming/download
- Spotify → TIDAL playlist conversion pipeline
- FLAC metadata embedding (Vorbis + Cover)
- Spotify → TIDAL track matching (ISRC + fuzzy)
- Spotify Pathfinder GraphQL integration

---

## [1.2.0-RC.3] - 2024-XX-XX (Current Release)

### Added
- Initial public release of YumaPlayer
- Android app with 20+ modules
- Spotify + YouTube Music integration
- Qobuz Hi-Res FLAC streaming
- Advanced audio engine (crossfade, Automix, DJ filters)
- Lyrics from 6+ providers
- Local library management
- Video backgrounds (Canvas)

### Infrastructure
- Modular architecture (20+ Gradle modules)
- Hilt DI, Room database, Media3/ExoPlayer
- YDS 2.1 Design System
- Smart Automix / Dual-deck crossfade

---

## Migration Notes

### Upgrading from 1.x to 2.0
- **Breaking**: Minimum Android SDK raised to 26 (Android 8.0)
- **Breaking**: Kotlin updated to 2.0.20 (requires KSP 2.0.20-1.0.25)
- **Breaking**: AGP upgraded to 8.5.0
- **New**: Windows Desktop support
- **New**: KMP shared modules
- **New**: SQLDelight cross-platform database

### Dependencies Updated
- Kotlin: 1.9.x → 2.0.20
- KSP: 1.9.x → 2.0.20-1.0.25
- AGP: 8.1.x → 8.5.0
- Kotlin Coroutines: 1.7.x → 1.8.1
- Compose: 1.5.x → 1.6.1
- Media3: 1.4.x → 1.6.0
- Room: 2.6.x → 2.6.1
- SQLDelight: 2.0.x → 2.1.0

---

## Contributors

- **MuwMix** - Original author & maintainer
- **ZeroMusic contributors** - TIDAL/Spotify/FLAC engine
- **ArchiveTune contributors** - Base architecture
- **Community** - Translations, testing, feedback

---

## License

GNU General Public License v3.0 - see [LICENSE](LICENSE) for details.

---

## Links

- **Repository**: https://github.com/zeromage94-del/YumaPlayer
- **Issues**: https://github.com/zeromage94-del/YumaPlayer/issues
- **Releases**: https://github.com/zeromage94-del/YumaPlayer/releases
- **Telegram**: https://t.me/yumaplayer
- **Documentation**: See CLAUDE.md, BUILD_GUIDE.md, PROJECT_STATUS.md