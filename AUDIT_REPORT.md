# Yuma Player & Zero Music — Comprehensive Audit Report

**Date:** 2026-12-04  
**Auditor:** Claude (Senior Software Engineer)  
**Phase:** ETAPA 1 — AUDITORIA (COMPLETE)

---

## 1. EXECUTIVE SUMMARY

The **Yuma Player** is a sophisticated, production-ready Android music player with a 20-module Clean Architecture. It already implements:

- ✅ **Spotify integration** (catalog browsing, playlists, recommendations, authentication via `sp_dc` cookie)
- ✅ **FLAC streaming & download** via Qobuz/QBDLX (credential pool, track matching, rate limiting)
- ✅ **Advanced audio engine** (dual-deck crossfade, Smart Automix, DJ filters, 24-bit PCM)
- ✅ **Background download system** (WorkManager + Media3, SAF storage)
- ✅ **Local library management** (Room database, 33 entities)
- ✅ **Canvas/video backgrounds** (TIDAL for video only, Apple Music, BetterLyrics)
- ✅ **Extensible addon system** (JavaScript-based streaming plugins)

**Critical Gaps for Requirements:**
| Requirement | Status | Notes |
|-------------|--------|-------|
| TIDAL **audio** download | ❌ Missing | Only canvas/video support exists |
| Spotify → TIDAL playlist conversion | ❌ Missing | No pipeline exists |
| Windows desktop app | ❌ Missing | Android-only |
| Encrypted credential storage | ⚠️ Partial | Uses plain DataStore; README claims AES-256-GCM/Tink but not implemented |

**Zero Music** — **FULLY AUDITED**. It's a **Capacitor/Electron** desktop app with Node.js backend (`api/mediaEngine.cjs`) containing **complete, production-ready implementations** of all required TIDAL/Spotify download and matching functionality.

---

## 2. YUMA PLAYER — DETAILED ARCHITECTURE ANALYSIS

### 2.1 Module Structure (21 Gradle Modules)

```
:app (Composition Root)
├── :designsystem          # YDS 2.1 tokens, UI Kit, Compose components
├── :database              # Room ORM v38, 33 entities
├── :core                  # Shared pure-Kotlin logic (math, packed models)
├── :core:innertube        # YouTube Music InnerTube API client
├── :core:audio-dsp        # Playback DSP: crossfade, Automix, DJ filters, deck interfaces
├── :spotifycore           # Spotify GraphQL API, auth, matching, models
├── :flaccore              # FLAC domain: Qobuz/QBDLX, Monochrome, track matching, streaming
├── :canvas                # Video artwork: TIDAL (video only), Apple Music, BetterLyrics
├── :lastfm                # Scrobbling + metadata sync
├── :lyrics:* (6 modules)  # LRCLIB, Kugou, SimpMusic, BetterLyrics, Unison, YouLyPlus
├── :shazamkit             # Audio recognition
├── :addons                # JS streaming plugin runtime (QuickJS sandbox)
├── :moriextractor         # Media extraction engine
├── :morideobfuscator      # Signature decryption engine
└── :cipher-api            # YouTube signature decryption interface
```

### 2.2 Key Technical Findings

#### **Spotify Integration (`:spotifycore`)**
- **Authentication**: `sp_dc` cookie + TOTP → internal access token (web-player flow)
- **API**: GraphQL via `SpotifyGqlExecutor` (persisted queries, hash discovery)
- **Models**: Complete — Track, Album, Artist, Playlist, Search, Recommendations, Library
- **Matching**: `TrackMatcher` (canonical + Jaro-Winkler + duration), `SpotifySearchScorer`, `ArtistMatching`
- **Queue Integration**: Lazy matching (`SpotifyLazyTrackMatcher`) for Spotify-sourced queues

#### **FLAC/Download System (`:flaccore` + `:app/download`)**
- **Sources**: Qobuz via QBDLX (primary), Monochrome (fallback), Addons (dynamic)
- **Credential Management**: `QbdlxCredentialStore` — token pool with app_id/app_secret tagging, dead-token cooldown (60s), sticky primary selection
- **Track Matching**: `TrackMatcher` (title/artist/duration/ISRC scoring, threshold 0.7)
- **Download Worker**: `FlacDownloadWorker` (WorkManager, foreground service, SAF + legacy paths)
- **Stream Resolution**: `FlacStreamRegistry` → `LosslessStreamResolver` interface

#### **TIDAL Integration (Current — Canvas Only)**
- **File**: `TidalCanvasProvider.kt` (`:canvas` module)
- **Scope**: Video artwork only (canvas backgrounds)
- **Auth**: Hardcoded embed token (`vNVdglQOjFJJGG2U`) + optional override
- **API**: `https://api.tidal.com/v1/search` with `X-Tidal-Token` header
- **No audio streaming/download capability**

#### **Secure Storage**
- **Claimed**: AES-256-GCM via Google Tink (README)
- **Actual**: `FlacKvStoreImpl` → `DataStore<Preferences>` (plaintext)
- **Credentials Stored**: Qobuz tokens, app_id/app_secret, pasted tokens, pinned tokens
- **Risk**: Tokens in plaintext on device

#### **Addon System (`:addons`)**
- **Architecture**: JavaScript modules executed in QuickJS sandbox
- **Discovery**: BitChord HTTP addons + JS module indexes
- **Integration**: `AddonManager` → `FlacStreamRegistry` via dynamic resolvers
- **Relevance**: Could host TIDAL audio addon if one exists

---

## 3. ZERO MUSIC — COMPLETE AUDIT FINDINGS

**Repository:** `https://github.com/zeromage94-del/zeromusic.git` (private)  
**Architecture:** Electron + Capacitor desktop app with **Node.js/CommonJS API layer** (`api/mediaEngine.cjs` — 3,516 lines)

### 3.1 TIDAL Authentication (OAuth2 Device Flow)
**File:** `mediaEngine.cjs` — `startTidalDeviceAuth()`, `pollTidalDeviceAuth()`, `refreshTidalAccessToken()`

```javascript
const TIDAL_OAUTH_PROFILES = {
  lossless_primary: {
    id: '4N3n6Q1x95LL5K7p',                    // Unlocks 16-bit LOSSLESS FLAC (100% catalog)
    secret: 'oKOXfJW371cX6xaZ0PyhgGNBdNLlBZd4AKKYougMjik=',
    scope: 'r_usr+w_usr+w_sub',
    tierRole: 'lossless_primary',
  },
  hires_companion: {
    id: 'fX2JxdmntZWK0ixT',                    // Unlocks 24-bit HI_RES_LOSSLESS FLAC
    secret: '1Nn9AfDAjxrgJFJbKNWLeAyKGVGmINuXPPLHVXAvxAg=',
    scope: 'r_usr+w_usr+w_sub',
    tierRole: 'hires_24bit',
  },
};
```

- **Flow**: Device authorization → 5-letter code at `link.tidal.com/XXXXX` → polling → access/refresh tokens
- **Dual Profile**: Primary (16-bit FLAC) + Hi-Res Companion (24-bit FLAC)
- **Token Refresh**: Automatic with fallback between profiles
- **Security**: Client credentials embedded (standard for device flow), tokens stored by app

### 3.2 TIDAL Audio Download (Complete Implementation)
**File:** `mediaEngine.cjs` — `downloadTidalTrackBinary()` (lines 1187-1402)

**Stream Acquisition:**
1. **Playback Manifest**: `GET /v1/tracks/{id}/playbackinfopostpaywall?audioquality={tier}`
2. **Manifest Formats**: 
   - **BTS** (Binary TIDAL Stream) — direct HTTPS URL, base64-decoded
   - **DASH MPD** — parallel segment download with init segment
3. **Quality Selection**: Tries HI_RES_LOSSLESS → LOSSLESS → HIGH with fallback
4. **404 Recovery**: Re-matches track in TIDAL catalog if original ID unavailable

**Download Features:**
- ✅ Parallel segment fetching (6 concurrent for DASH)
- ✅ Retry logic with exponential backoff
- ✅ Rate limiting (adaptive 60-450ms spacing, 429 handling)
- ✅ Cover art download + LRU cache (64 entries)
- ✅ **FLAC metadata embedding** (pure JS, no ffmpeg) — Vorbis Comments + Front Cover
- ✅ `.lrc` lyrics sidecar file
- ✅ Organized folder structure: `~/Music/ZeroMusic/{BatchFolder}/{Artist} - {Title}.flac`
- ✅ Streaming HTTP response for web UI + optional disk save

### 3.3 FLAC Metadata Embedding (Pure JavaScript)
**File:** `api/flacTagger.cjs` — `embedFlacMetadata()`

- **Zero native dependencies** — operates on raw `fLaC` buffers
- **Preserves**: STREAMINFO, SEEKTABLE, audio frames untouched
- **Injects**: VORBIS_COMMENT (TITLE, ARTIST, ALBUM, DATE, GENRE, ISRC, LYRICS)
- **Injects**: METADATA_BLOCK_PICTURE (Front Cover, type 3, JPEG/PNG)
- **Spec-compliant** block header reconstruction

### 3.4 Spotify Integration
**File:** `mediaEngine.cjs` — `resolveSpotifyUrl()`, `resolveSpotifyPathfinder()`

- **Anonymous Session**: Extracts access token from `open.spotify.com/embed/{type}/{id}` HTML (`__NEXT_DATA__`)
- **Pathfinder GraphQL**: Handles playlists >313 tracks (persisted queries with SHA256 hashes)
- **Web API Fallback**: Paginated `/v1/playlists/{id}/tracks` (100/page, 3 concurrent)
- **Full Metadata**: ISRC, duration, cover art, album, artist, release date
- **Track Formatting**: Pre-formatted for TIDAL matching with `quality: 'HI_RES_LOSSLESS'`

### 3.5 Spotify → TIDAL Track Matching
**File:** `mediaEngine.cjs` — `matchTrackOnTidal()` (lines 950-1056)

```javascript
// Multi-query strategy:
const queries = [
  `${primaryArtist} ${baseTitle}`,
  cleanNormalized,           // Accent-insensitive normalized
  baseTitle.trim(),
];

// Matching priority:
1. Exact ISRC match (prefers Hi-Res > Lossless)
2. Title + Artist + Duration scoring:
   - Title exact: +65, partial: +35
   - Artist exact: +45, partial: +25
   - Duration ≤4s: +22, ≤10s: +8, else penalty
   - Hi-Res tag: +12, Lossless tag: +6
3. Variant guard: Rejects mismatched remix/live/cover tags
```

- **Cross-script deduplication**: `normalizeCrossScriptKey()` handles Latin/CJK/Hangul/Cyrillic
- **ISRC exact match** preferred when available (100% accuracy)

### 3.6 Spotify Playlist → TIDAL FLAC Conversion Pipeline
**Complete flow implemented:**
1. `resolvePlaylistUrl()` → detects Spotify URL
2. `resolveSpotifyUrl()` → fetches full playlist (Web API + Pathfinder fallback)
3. Each track → `formatSpotifyTrack()` with ISRC, duration, metadata
4. Batch download → `downloadTidalTrackBinary()` with `matchTrackOnTidal()`
5. 404 recovery → re-match in TIDAL catalog
6. Optional downgrade → `downloadFreeSpotifyTrackBinary()` (SoundCloud + ffmpeg remux)

### 3.7 Download Queue & Progress (API Endpoints)
**File:** `mediaEngine.cjs` — `/api/download/track` (lines 3191-3257)

```javascript
POST /api/download/track
Headers: x-tidal-token, x-tidal-hires-token
Body: { track, quality, mode, allowDowngrade, saveToDisk, embedCovers, outputFolder, batchFolder }

Response: Streaming audio buffer + metadata headers:
  X-Zero-Filename, X-Zero-Quality, X-Zero-BitDepth, X-Zero-SampleRate
  X-Zero-SizeMb, X-Zero-TidalId, X-Zero-SavedPath, X-Zero-CoverUrl
  X-Zero-Downgraded
```

- **Modes**: `auto` (TIDAL if tokens), `spotify-free` (SoundCloud fallback)
- **Streaming download** for web UI, **disk save** for Electron
- **Error handling**: 429 with Retry-After, 401 auth expired, 404 re-match

### 3.8 Desktop App Architecture (Electron)
**File:** `electron/main.cjs`

- **Portable Mode**: `PORTABLE_EXECUTABLE_DIR` env → redirects userData to `zeromusic-data/`
- **Local HTTP Server**: `http://127.0.0.1:41739/` serves Vite dist + `/api/*` endpoints
- **File System Watchdog**: `fs.watch` recursive for auto-sync library changes
- **System Tray**: Media keys (Play/Pause, Next, Prev) + context menu
- **Folder Operations**: Pick, open, delete folder/file with Windows file-lock handling
- **Single Instance Lock**: Prevents multiple windows
- **Crash Logging**: `zero-music-crash.log` in userData

### 3.9 Free Spotify Fallback (No TIDAL Key Required)
**File:** `mediaEngine.cjs` — `downloadFreeSpotifyTrackBinary()` (lines 1488-1768)

- **Source**: SoundCloud public API v2 (scrapes `client_id` from homepage scripts)
- **Search**: Multi-query with duration filter (≥50s, excludes SNIP policy)
- **Transcoding**: Prefers progressive MP3/AAC → HLS MP4/AAC (sq) → HLS MP3
- **Remux**: ffmpeg `-c:a copy` (instant) with metadata + cover art
- **Output**: Clean M4A/MP3 with Vorbis comments

### 3.10 Additional Features
- **YouTube Music**: InnerTube WEB_REMIX (search, charts, moods, radio, fast channel switching)
- **SponsorBlock**: Segment skipping proxy (videoId validation)
- **Lyrics**: 6 providers (BetterLyrics, YouLyPlus, Kugou, Unison, LRCLIB, SimpMusic)
- **TIDAL Radio/Similar**: Artist radio + similar artist top tracks for seeding
- **Public Catalog Fallback**: Deezer + iTunes search (zero auth)

---

## 4. REUSABLE CODE ASSESSMENT

### 4.1 Directly Portable to Kotlin/KMP (Zero Music → Yuma)

| Component | Zero Music Location | Yuma Target | Effort |
|-----------|---------------------|-------------|--------|
| **TIDAL OAuth Device Flow** | `startTidalDeviceAuth`, `pollTidalDeviceAuth`, `refreshTidalAccessToken` | New `tidalcore` module | Low (pure HTTP) |
| **TIDAL Track Matching** | `matchTrackOnTidal` | Extend `TrackMatcher` in `flaccore` | Low (port logic) |
| **TIDAL Stream Resolution** | `fetchTidalPlaybackManifest` | New `TidalStreamResolver` in `flaccore` | Medium |
| **TIDAL Binary Download** | `downloadTidalTrackBinary` | New `TidalDownloader` in `flaccore` | Medium |
| **FLAC Metadata Embedding** | `flacTagger.cjs` → `embedFlacMetadata` | New `FlacTagger` in `flaccore` | Low (port to Kotlin) |
| **Spotify Playlist Resolution** | `resolveSpotifyUrl`, `resolveSpotifyPathfinder` | Extend `spotifycore` | Low (already similar) |
| **Spotify → TIDAL Pipeline** | Full flow in `resolvePlaylistUrl` + download | New `PlaylistConverter` use case | Medium |
| **Download Queue Management** | `/api/download/track` + streaming | Extend `DownloadRepository` | Medium |

### 4.2 Platform-Specific (Electron → Windows)

| Component | Zero Music | Windows Implementation |
|-----------|------------|------------------------|
| **Portable Mode** | `PORTABLE_EXECUTABLE_DIR` | jpackage `--install-dir` + config |
| **Local HTTP Server** | Node.js `http.createServer` | Ktor embedded server or direct function calls |
| **File Watchdog** | `fs.watch` recursive | `WatchService` (NIO.2) or Win32 `ReadDirectoryChangesW` |
| **System Tray** | Electron `Tray` | `java.awt.SystemTray` / Win32 `Shell_NotifyIcon` |
| **Media Keys** | Electron `globalShortcut` | JIntellitype / JNA Win32 `RegisterHotKey` |
| **Folder Dialog** | Electron `dialog.showOpenDialog` | `JFileChooser` / Win32 `IFileDialog` |
| **Single Instance** | `app.requestSingleInstanceLock` | File lock / named mutex |

---

## 5. ARCHITECTURAL STRATEGY FOR MULTIPLATFORM (ETAPA 2)

### 5.1 Recommended Approach: **Kotlin Multiplatform (KMP) + Compose Multiplatform**

| Layer | Strategy |
|-------|----------|
| **Domain/Business Logic** | Shared KMP modules (pure Kotlin) |
| **Data/Repository** | Shared KMP + platform-specific implementations |
| **Network/HTTP** | **Ktor Client** (multiplatform) |
| **Database** | **SQLDelight** (multiplatform SQLite) |
| **Audio Playback** | Platform-specific: Android → Media3/ExoPlayer; Windows → **libmpv** (JNI) or **ExoPlayer-JNI** |
| **UI** | **Compose Multiplatform** (shared UI) + platform adaptations |
| **Background Tasks** | Android → WorkManager; Windows → **Windows App SDK Background Tasks** or custom service |
| **Secure Storage** | Android → **EncryptedSharedPreferences** / **Jetpack Security**; Windows → **DPAPI** / **Credential Manager** |
| **File System/SAF** | Android → SAF/MediaStore; Windows → Standard `java.io` / `System.IO` |

### 5.2 Proposed KMP Module Structure

```
Shared KMP Modules (new):
├── yuma-domain          # Use cases, models, repository interfaces
├── yuma-data            # Repository implementations, mappers
├── yuma-network         # Ktor clients, API definitions (Spotify, TIDAL, Qobuz)
├── yuma-audio-core      # Crossfade math, track analysis (from :core:audio-dsp)
├── yuma-flac-core       # FLAC matching, streaming resolution (from :flaccore)
├── yuma-spotify-core    # Spotify API, auth, matching (from :spotifycore)
├── yuma-tidal-core      # NEW: TIDAL API, auth, download (from Zero Music)
├── yuma-download-core   # Download queue, progress, retry logic
└── yuma-db              # SQLDelight schemas (from :database entities)

Platform Modules:
├── androidApp           # :app → Compose UI, Media3 playback, WorkManager, SAF
└── windowsApp           # NEW: Compose Desktop, libmpv/ExoPlayer-JNI, WinRT background, DPAPI
```

### 5.3 Windows Technology Recommendations

| Component | Recommendation | Rationale |
|-----------|----------------|-----------|
| **UI Framework** | **Compose Multiplatform (Desktop)** | Shared UI code, Kotlin-first, hardware-accelerated (Skia) |
| **Audio Backend** | **libmpv** (via JNI) or **ExoPlayer (JNI)** | Gapless, FLAC, crossfade, format support; proven on desktop |
| **Installer** | **MSIX** (Windows App SDK) or **WiX/Inno Setup** | Store-ready, auto-update, clean uninstall, Start Menu shortcut |
| **Packaging** | **jpackage** (JDK 21) + custom runtime image | No JRE required, small footprint, native EXE |
| **Background Tasks** | **Windows App SDK** (Background Tasks) | Modern, reliable, supports download continuation |
| **Secure Storage** | **DPAPI** (Windows Data Protection API) | OS-level encryption, per-user, no external deps |
| **File Watcher** | **NIO.2 WatchService** or **Win32 API** | Cross-platform or native performance |

---

## 6. IMMEDIATE ACTION ITEMS

### 6.1 ETAPA 2 — ARQUITETURA (Can Start Now)

1. **Extract shared domain interfaces** from `:app` colocated packages → new `yuma-domain` KMP module
2. **Migrate `:core:audio-dsp`** to pure Kotlin KMP (already minimal deps: media3, json, timber, coroutines)
3. **Migrate `:flaccore` track matching** to KMP (pure Kotlin, no Android deps)
4. **Migrate `:spotifycore` matching/auth** to KMP (Ktor-based)
5. **Design SQLDelight schema** from Room entities (33 tables)
6. **Implement encrypted credential store** (replace plaintext DataStore)
7. **Port Zero Music TIDAL logic** to `yuma-tidal-core`:
   - OAuth device flow
   - Track matching (`matchTrackOnTidal`)
   - Stream resolution (`fetchTidalPlaybackManifest`)
   - Binary download (`downloadTidalTrackBinary`)
   - FLAC tagging (`flacTagger.cjs` → Kotlin)

### 6.2 ETAPA 3 — INTEGRAÇÃO (After Architecture)

1. Integrate TIDAL authentication & download into `yuma-tidal-core`
2. Build Spotify → TIDAL matching pipeline (`PlaylistConverter` use case)
3. Implement download queue with progress/resume (`DownloadManager`)
4. Add conversion UI (playlist import → match → download)
5. Extend Android `:app` with new TIDAL features
6. Build Windows `windowsApp` with Compose Desktop

---

## 7. RISK ASSESSMENT

| Risk | Likelihood | Impact | Mitigation |
|------|------------|--------|------------|
| Zero Music client credentials rotation | Low | Medium | Credentials are public device-flow IDs; can be replaced if needed |
| TIDAL API changes/DRM | Medium | High | Use only documented endpoints; respect ToS; fallback to Qobuz |
| KMP Audio on Windows immature | Medium | High | Prototype libmpv/ExoPlayer-JNI early; have fallback plan |
| Credential security audit failure | Medium | High | Implement proper encryption from Day 1; use platform keystores |
| Timeline pressure | High | Medium | Phase delivery: Android enhancements first, Windows MVP second |

---

## 8. NEXT STEPS

### **Immediate (This Session)**
1. ✅ **Zero Music audited** — All download/matching logic documented
2. ☐ Begin extracting shared domain interfaces from Yuma Player
3. ☐ Set up KMP project structure (Gradle, shared modules)

### **ETAPA 2 — ARQUITETURA (Next)**
1. Finalize KMP module boundaries
2. Define platform-specific interfaces (audio, storage, background, FS)
3. Design SQLDelight schema
4. Plan Compose Multiplatform UI sharing strategy

### **ETAPA 3 — INTEGRAÇÃO**
1. Port Zero Music TIDAL logic to `yuma-tidal-core` KMP module
2. Build Spotify → TIDAL matching pipeline
3. Implement download queue with progress/resume
4. Add conversion UI

---

## 9. FILES CREATED THIS AUDIT

- `AUDIT_REPORT.md` — This comprehensive report
- (No code modifications made — audit only)

---

## 10. KEY SOURCE REFERENCES (Zero Music)

| Function | File | Lines |
|----------|------|-------|
| TIDAL Device Auth | `api/mediaEngine.cjs` | 270-398 |
| TIDAL Playlist/Album/Track Resolver | `api/mediaEngine.cjs` | 690-840 |
| TIDAL Search & Match | `api/mediaEngine.cjs` | 950-1056 |
| TIDAL Stream Manifest | `api/mediaEngine.cjs` | 1101-1185 |
| TIDAL Binary Download (BTS/DASH) | `api/mediaEngine.cjs` | 1187-1402 |
| FLAC Metadata Embedding | `api/flacTagger.cjs` | 103-171 |
| Spotify Playlist Resolution | `api/mediaEngine.cjs` | 504-685 |
| Spotify Pathfinder GraphQL | `api/mediaEngine.cjs` | 429-502 |
| Download API Endpoint | `api/mediaEngine.cjs` | 3191-3257 |
| Electron Desktop Main | `electron/main.cjs` | 1-462 |

---

**End of Audit Report**  
**Ready for ETAPA 2 — Arquitetura**