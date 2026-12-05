# Yuma Player - Project Status

## Current Status: **ACTIVE DEVELOPMENT** - Build Issues Being Fixed

**Last Updated**: 2026-12-05
**Current Version**: 2.0.0 (development)
**Target Release**: v2.0.0

---

## Build Status

### Android APK
| Configuration | Status | Notes |
|---------------|--------|-------|
| Debug Build | ❌ Failing | Android SDK setup issues in CI |
| Release Build | ❌ Failing | KSP version mismatch, SDK setup |
| Local Build | ⚠️ Untested | Requires local.properties |

### Windows EXE
| Configuration | Status | Notes |
|---------------|--------|-------|
| Debug Run | ⚠️ Untested | Requires Windows environment |
| Installer (jpackage) | ❌ Failing | WiX Toolset missing, KSP version issue |
| Local Build | ⚠️ Untested | Requires Windows + WiX Toolset |

### GitHub Actions CI/CD
| Workflow | Status | Last Run |
|----------|--------|----------|
| `build-release.yml` | ❌ Failing | Android SDK 404, KSP version, WiX missing |
| `build.yml` | ⚠️ Unknown | Not recently triggered |
| `build_pull_request.yml` | ⚠️ Unknown | Not recently triggered |

---

## Problems Identified & Fixed

### ✅ Fixed Issues

| Issue | Root Cause | Fix Applied |
|-------|------------|-------------|
| Android SDK 404 | `cmdline-tools-version: '14.0'` → 404 | Changed to explicit `packages` list, removed `cmdline-tools-version` |
| KSP version `2.0.20-1.0.14` not found | Version doesn't exist for Kotlin 2.0.20 | Updated to `2.0.20-1.0.25` (compatible with Kotlin 2.0.20) |
| `sqlDelight-gradle-plugin` not found | Missing from version catalog | Added `sqlDelight-gradle-plugin` to libs.versions.toml |
| `setup-android@v3` invalid inputs | `api-level`, `ndk-version` not accepted | Used explicit `packages` list with `api-level`, `ndk-version`, `accept-android-sdk-licenses` |
| `setup-java@v4` deprecated | v4 deprecated | Upgraded to `actions/setup-java@v5` |
| WiX Toolset missing in CI | Action `wixtoolset/wixtoolset-github-actions` doesn't exist | Use `choco install wixtoolset -y` on Windows runner |
| `sqlDelight-gradle-plugin` TOML error | Plugin defined in `[libraries]` with `id` | Moved to `[plugins]` section, removed from `[libraries]` |

### ⚠️ In Progress / Partially Fixed

| Issue | Status | Next Steps |
|-------|--------|------------|
| Android SDK setup in CI | 🔄 Partially fixed | Need to verify `packages` list works with `setup-android@v3` |
| Windows jpackage build | 🔄 Needs validation | WiX Toolset via Chocolatey should work |
| KSP version compatibility | ✅ Fixed | Updated to 2.0.20-1.0.25 |
| SQLDelight plugin | ✅ Fixed | Added to libs.versions.toml |

### ❌ Remaining Issues

| Issue | Priority | Blocked By |
|-------|----------|------------|
| Full CI build passing | 🔴 Critical | CI workflow fixes |
| Windows EXE generation | 🔴 Critical | jpackage + WiX Toolset |
| APK Release signing | 🟡 High | Requires keystore in CI secrets |
| ZeroMusic feature migration | 🟡 Medium | TIDAL download, Spotify import, FLAC tagging |
| Playlist download UI | 🟡 Medium | New feature implementation |
| TIDAL OAuth2 Device Flow | 🟡 Medium | Credentials in GitHub Secrets |
| Spotify `sp_dc` cookie handling | 🟡 Medium | Settings UI needed |
| Playlist download UI (new tab) | 🟡 Medium | New feature implementation |

---

## Feature Implementation Status

### ✅ Implemented (YumaPlayer Existing)

| Feature | Status | Notes |
|---------|--------|-------|
| Android app (full) | ✅ Complete | 20+ modules, advanced audio engine |
| Media3/ExoPlayer integration | ✅ Complete | Dual-deck crossfade, Smart Automix |
| Spotify integration | ✅ Complete | GraphQL Pathfinder, Web API, auth |
| YouTube Music (InnerTube) | ✅ Complete | Full catalog, search, playback |
| Qobuz FLAC streaming | ✅ Complete | QBDLX, Monochrome, credential pool |
| Local playback | ✅ Complete | FLAC, MP3, AAC, OGG, WAV |
| Lyrics (6+ providers) | ✅ Complete | LRCLIB, Kugou, SimpMusic, etc. |
| Last.fm scrobbling | ✅ Complete | Auth + auto scrobble |
| Local library management | ✅ Complete | Room database, SAF support |
| Video backgrounds (Canvas) | ✅ Complete | TIDAL, Apple Music, BetterLyrics |
| Smart Automix / Crossfade | ✅ Complete | Dual-deck, DJ filters, BPM detection |
| Lyrics translation (AI) | ✅ Complete | Together AI integration |

### 🔄 In Progress / Partially Migrated (ZeroMusic → Yuma)

| Feature | Source | Status | Notes |
|---------|--------|--------|-------|
| TIDAL OAuth2 Device Flow | ZeroMusic | 🔄 Partial | Implemented in ZeroMusic, needs migration to KMP |
| TIDAL FLAC download (BTS/DASH) | ZeroMusic | 🔄 Partial | Core logic in ZeroMusic `mediaEngine.cjs` |
| TIDAL track matching (ISRC + fuzzy) | ZeroMusic | 🔄 Partial | Advanced matching algorithm in ZeroMusic |
| Spotify → TIDAL playlist conversion | ZeroMusic | 🔄 Partial | Full pipeline in ZeroMusic `mediaEngine.cjs` |
| FLAC metadata embedding (Vorbis + cover) | ZeroMusic | 🔄 Partial | Pure JS implementation, needs Kotlin port |
| Spotify playlist import | ZeroMusic | 🔄 Partial | Pathfinder GraphQL + Web API |
| Free fallback (SoundCloud) | ZeroMusic | 🔄 Optional | Fallback when no TIDAL key |
| FLAC metadata embedding (Kotlin) | Needed | ❌ Not started | Port `flacTagger.cjs` to Kotlin |
| Playlist download UI (new tab) | Required | ❌ Not started | New feature request |

### ❌ Not Started (New Features)

| Feature | Priority | Dependencies |
|---------|----------|--------------|
| Playlist Download Tab (UI) | High | TIDAL download backend |
| TIDAL OAuth2 in Settings UI | High | TIDAL backend |
| Spotify `sp_dc` cookie UI | Medium | Spotify backend |
| Playlist Download Progress UI | High | Download manager |
| Windows System Tray / Media Keys | Medium | JNA integration |
| Portable Mode (Windows) | Low | Portable directory detection |

---

## Test Results

### Unit Tests
| Module | Tests | Passing | Failing | Coverage |
|--------|-------|---------|---------|----------|
| yuma-domain | 0 | 0 | 0 | 0% |
| yuma-network | 0 | 0 | 0 | 0% |
| yuma-tidal-core | 0 | 0 | 0 | 0% |
| yuma-flac-core | 0 | 0 | 0 | 0% |
| yuma-download-core | 0 | 0 | 0 | 0% |
| yuma-db | 0 | 0 | 0 | 0% |
| app (Android) | ~50 | 0 | 0 | 0% |

### Integration Tests
| Test | Status |
|------|--------|
| Android APK assembly | ❌ Failing |
| Windows EXE generation | ❌ Failing |
| SQLDelight code generation | ⚠️ Untested |
| SQLDelight database migrations | ⚠️ Untested |

---

## Next Actions (Priority Order)

1. **🔴 CRITICAL**: Fix GitHub Actions workflow (Android SDK + KSP + Windows WiX)
2. **🔴 CRITICAL**: Verify APK builds locally and in CI
3. **🔴 CRITICAL**: Verify Windows EXE builds in CI
4. **🟡 HIGH**: Migrate ZeroMusic TIDAL download logic to KMP (yuma-tidal-core)
5. **🟡 HIGH**: Implement FLAC metadata embedding in Kotlin (port from ZeroMusic)
6. **🟡 HIGH**: Create Playlist Download Tab UI
6. **🟡 HIGH**: Implement TIDAL OAuth2 Device Flow in Settings
7. **🟡 HIGH**: Implement Spotify `sp_dc` cookie handling in Settings
8. **🟡 MEDIUM**: Create Playlist Download Tab UI
8. **🟡 MEDIUM**: Migrate ZeroMusic TIDAL track matching to Kotlin
9. **🟡 MEDIUM**: Implement FLAC metadata embedding in Kotlin
10. **🟢 LOW**: Windows System Tray / Media Keys
10. **🟢 LOW**: Portable Mode support
11. **🟢 LOW**: Free fallback (SoundCloud) when no TIDAL key

---

## Build Verification Checklist

- [ ] `./gradlew :app:assembleDebug` passes locally
- [ ] `./gradlew :app:assembleRelease` passes locally (with keystore)
- [ ] `./gradlew :desktopApp:run` works on Windows
- [ ] `./gradlew :desktopApp:jpackage` produces valid EXE
- [ ] GitHub Actions `build-release.yml` passes
- [ ] APK installs and runs on Android 8+
- [ ] EXE installs and runs on Windows 10/11
- [ ] TIDAL OAuth Device Flow works end-to-end
- [ ] Spotify playlist import works
- [ ] TIDAL FLAC download works (with valid credentials)
- [ ] FLAC metadata embedded correctly
- [ ] Playlist download UI functional
- [ ] No secrets in repository
- [ ] All GitHub Secrets configured