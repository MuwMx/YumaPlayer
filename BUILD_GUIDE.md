# Yuma Player - Build Guide

Complete guide to building Yuma Player for Android and Windows.

---

## Prerequisites

### System Requirements
- **OS**: Windows 10/11, macOS 12+, or Linux (Ubuntu 22.04+)
- **RAM**: 8 GB minimum (16 GB recommended)
- **Disk**: 20 GB free space
- **CPU**: x64, 4+ cores recommended

### Required Software

| Tool | Version | Purpose |
|------|---------|---------|
| **JDK** | 21 (Temurin/OpenJDK) | Build & Runtime |
| **Gradle** | 9.6.1 (via wrapper) | Build System |
| **Android SDK** | API 34, Build Tools 34.0.0, NDK r27c | Android Build |
| **Git** | 2.40+ | Version Control |
| **WiX Toolset** | 3.14+ | Windows Installer (Windows only) |
| **Chocolatey** | Latest | Windows package manager (Windows only) |

---

## Android Build

### Prerequisites
1. **Android SDK** installed with:
   - Platform SDK 34
   - Build Tools 34.0.0
   - NDK r27c (27.2.12479018)
   - CMake 3.22.1
   - Platform Tools
   - Android Emulator (for testing)

2. **local.properties** in project root:
```properties
sdk.dir=/path/to/android/sdk

# For Release builds only:
STORE_PASSWORD=your_keystore_password
KEY_PASSWORD=your_key_password
ALIAS=your_key_alias
```

### Build Commands

#### Debug APK (Development)
```bash
# Clean build
./gradlew clean :app:assembleDebug

# With verbose output
./gradlew :app:assembleDebug --info

# Skip tests
./gradlew :app:assembleDebug -x test
```

**Output**: `app/build/outputs/apk/debug/app-debug.apk`

#### Release APK (Distribution)
```bash
# Requires local.properties with signing config
./gradlew clean :app:assembleRelease

# Or specific variant
./gradlew :app:assembleGmsRelease
```

**Output**: `app/build/outputs/apk/release/app-release.apk`

### Build Variants

| Variant | Description | Use Case |
|---------|-------------|----------|
| `gmsMobileUniversalDebug` | Google Play Services, all ABIs | Development |
| `gmsMobileArm64Release` | Google Play Services, arm64 | Production (modern devices) |
| `gmsMobileUniversalRelease` | Google Play Services, all ABIs | Production (all devices) |
| `fossMobileUniversalRelease` | No Google Play Services | F-Droid / Open Source |

### Troubleshooting Android Build

| Error | Solution |
|-------|----------|
| `SDK location not found` | Set `sdk.dir` in `local.properties` |
| `KSP version not found` | Update KSP to `2.0.20-1.0.25` in `gradle/libs.versions.toml` |
| `SDK license not accepted` | Run `yes | sdkmanager --licenses` |
| `NDK not found` | Install NDK r27c via SDK Manager |
| `KSP version mismatch` | KSP version must match Kotlin version (2.0.20 → 2.0.20-1.0.25) |
| `OutOfMemoryError` | Increase heap: `GRADLE_OPTS="-Xmx4g"` |

---

## Windows Build

### Prerequisites

1. **Windows 10/11** (Build 19041+)
2. **WiX Toolset 3.14+** (for .exe installer)
   ```powershell
   choco install wixtoolset -y
   ```
3. **Visual Studio 2022** (optional, for C++ dependencies)
   - Workload: "Desktop development with C++"
3. **JDK 21** (Temurin recommended)
4. **Git** with line endings: `git config --global core.autocrlf true`

### Build Commands

#### Development Run (Hot Reload)
```powershell
./gradlew :desktopApp:run
```

#### Production Installer (MSIX/EXE)
```powershell
# Full build with installer
./gradlew :desktopApp:jpackage

# Skip tests
./gradlew :desktopApp:jpackage -x test
```

**Output**: `desktopApp/build/jpackage/Yuma Player-2.0.0.exe`

### Build Variants

| Task | Output | Description |
|------|--------|-------------|
| `:desktopApp:run` | Running app | Development with hot reload |
| `:desktopApp:jpackage` | `.exe` installer | Windows Installer (NSIS) |
| `:desktopApp:jpackageImage` | App image | Unpacked app directory |
| `:desktopApp:packageMsi` | `.msi` | Windows Installer (MSI) |

### Troubleshooting Windows Build

| Error | Solution |
|-------|----------|
| `WiX Toolset not found` | `choco install wixtoolset -y` |
| `candle.exe not found` | Add WiX to PATH: `C:\Program Files (x86)\WiX Toolset v3.14\bin` |
| `light.exe failed` | Check WiX version compatibility (3.14+ required) |
| `jpackage: command not found` | Ensure JDK 21+ with jpackage module |
| `javafx.media not found` | Add `--add-modules=javafx.media` to jpackage args |
| `KSP not found` | Update to `2.0.20-1.0.25` in `libs.versions.toml` |

---

## GitHub Actions CI/CD

### Automatic Builds

The workflow `.github/workflows/build-release.yml` runs on:
- Push to `main` branch
- Manual trigger via Actions tab

### Artifacts Produced

| Artifact | Name | Retention |
|----------|------|-----------|
| Android APK | `yuma-android-apk` | 30 days |
| Windows EXE | `yuma-windows-exe` | 30 days |

### Automatic Release

On successful build of `main` branch:
- Creates GitHub Release `v2.0.{run_number}`
- Uploads APK and EXE as release assets
- Generates release notes automatically

### Manual Trigger

```bash
# Via GitHub CLI
gh workflow run build-release.yml --ref main

# Or via web UI: Actions → Build & Release → Run workflow
```

---

## Local Development Setup

### Initial Setup

```bash
# Clone repository
git clone https://github.com/zeromage94-del/YumaPlayer.git
cd YumaPlayer

# Configure Git
git config user.name "Your Name"
git config user.email "your@email.com"

# Initialize Gradle
./gradlew --version

# First build (downloads dependencies)
./gradlew :app:assembleDebug
```

### IDE Setup

#### Android Studio (Recommended for Android)
1. Open project root folder
2. Wait for Gradle sync
3. Select `gmsMobileUniversalDebug` build variant
4. Run on device/emulator

#### IntelliJ IDEA (Recommended for KMP/Desktop)
1. Open project root folder
2. Enable Kotlin Multiplatform plugin
3. Run `:desktopApp:run` for desktop development

#### VS Code
1. Install Kotlin extension
2. Install Gradle extension
3. Use terminal for Gradle commands

---

## Git Workflow

### Branch Strategy
```
main (protected) ← PR ← feature/feature-name
```

### Commit Convention
```
type(scope): description

feat(audio): add crossfade support
fix(download): handle network timeout
ci(workflow): fix Android SDK setup
docs(readme): update build instructions
refactor(audio): simplify crossfade logic
```

### Commit Process

```bash
# 1. Create feature branch
git checkout -b feat/new-feature

# 2. Make changes, test locally
./gradlew :app:assembleDebug
./gradlew :desktopApp:run

# 3. Stage changes
git add -A

# 4. Commit with conventional message
git commit -m "feat(download): add playlist download progress UI"

# 5. Push and create PR
git push origin feat/new-feature
# Create PR on GitHub
```

### Push to Trigger CI
```bash
# After PR merged to main, or direct push to main
git push origin main

# Or trigger manually
git commit --allow-empty -m "ci: trigger build"
git push origin main
```

---

## Artifact Locations

| Build | Location |
|-------|----------|
| Android Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Android Release APK | `app/build/outputs/apk/release/app-release.apk` |
| Android Release Bundle | `app/build/outputs/bundle/release/app-release.aab` |
| Windows EXE Installer | `desktopApp/build/jpackage/Yuma Player-2.0.0.exe` |
| Windows Portable | `desktopApp/build/jpackage/Yuma Player-2.0.0-portable.exe` |

---

## GitHub Actions Configuration

### Required Secrets (Repository Settings → Secrets → Actions)

| Secret | Description | Required |
|--------|-------------|----------|
| `STORE_PASSWORD` | Keystore password | Release builds |
| `KEY_PASSWORD` | Key password | Release builds |
| `ALIAS` | Key alias | Release builds |
| `STORE_FILE_BASE64` | Keystore file (base64) | Release builds |
| `LASTFM_API_KEY` | Last.fm API key | Optional |
| `LASTFM_SECRET` | Last.fm secret | Optional |
| `TOGETHER_BEARER_TOKEN` | Together AI token | Optional |
| `CANVAS_BEARER_TOKEN` | Canvas API token | Optional |
| `CANVAS_TIDAL_TOKEN` | Canvas TIDAL token | Optional |
| `EXTRACTOR_BEARER` | YouTube extractor token | Optional |

### Adding Secrets
1. Go to Repository → Settings → Secrets and variables → Actions
2. Click "New repository secret"
3. Add each secret from the table above

---

## Troubleshooting Quick Reference

| Problem | Quick Fix |
|---------|-----------|
| Build hangs | `./gradlew --stop && ./gradlew clean` |
| Dependencies not downloading | `./gradlew --refresh-dependencies` |
| Gradle daemon issues | `./gradlew --stop` then retry |
| Corrupted cache | `rm -rf ~/.gradle/caches && ./gradlew clean` |
| SDK not found | Check `local.properties` has `sdk.dir` |
| KSP version error | Match KSP to Kotlin: 2.0.20 → 2.0.20-1.0.25 |
| WiX not found on Windows | `choco install wixtoolset -y` |
| jpackage fails | Ensure JDK 21+ with `jpackage` module |

---

## Performance Tips

### Faster Builds
```bash
# Use configuration cache (local only)
./gradlew :app:assembleRelease --configuration-cache

# Parallel execution
./gradlew :app:assembleRelease --max-workers=4

# Offline mode (after first build)
./gradlew :app:assembleRelease --offline
```

### CI Optimization
- Use `--no-daemon --no-configuration-cache` in CI
- Cache Gradle: `actions/cache@v4` with `~/.gradle/caches`
- Cache Android SDK: `android-actions/setup-android@v3` with `cache: gradle`
- Use `--max-workers=4` in CI to limit resource usage

---

## Release Process

### Version Bumping
```bash
# Update version in:
# - app/build.gradle.kts (versionCode, versionName)
# - desktopApp/build.gradle.kts (jpackageVersion)
# - CHANGELOG.md

# Create tag
git tag v2.0.0
git push origin v2.0.0
```

### Automated Release
1. Push to `main` → GitHub Actions builds
2. On success → Creates Release `v2.0.{run_number}`
3. Artifacts attached automatically
4. Release notes generated from template

---

## Support

### Common Issues
- **Build fails**: Check GitHub Actions logs first
- **Dependencies fail**: Run `./gradlew --refresh-dependencies`
- **SDK issues**: Ensure Android SDK 34 + NDK r27c installed
- **Windows build fails**: Ensure WiX Toolset 3.14+ installed

### Getting Help
- Check GitHub Actions logs
- Check `build/reports/problems/problems-report.html`
- Run with `--stacktrace --info` for detailed output
- Open GitHub Issue with logs attached