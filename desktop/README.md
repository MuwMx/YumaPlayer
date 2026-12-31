# YumaPlayer Desktop

Standalone desktop music player for Linux and Windows, built with Kotlin, Compose Multiplatform and Material 3. This is the desktop-first edition of YumaPlayer: it shares the pure-JVM library code with the upstream project, but it runs independently and does not require the Android app, an emulator or a phone.

- **Platforms:** Linux (X11 or Wayland) and Windows 10 or newer.
- **Interface:** the mobile language of Yuma, adapted to desktop: sidebar navigation, onboarding, login and guest mode, Home, Search, Library, Stats, full player, bottom player bar and a Settings hub with detail screens. Dynamic artwork accents, dark/light/system themes and an animations toggle are included.
- **Playback:** streams are resolved by the shared InnerTube and FLAC stack with automatic `yt-dlp` fallback, then played through `mpv` over JSON IPC. Queue, shuffle, repeat, seek, volume, sleep timer and the 10-band equalizer with bass boost, preamp and limiter apply to real playback.
- **Library:** YouTube Music liked songs, playlists, history, home feed and search; local playlists; grid/list layouts; playlist sorting by default order, recency, title, artist, album or duration; live search inside playlists; add-to-playlist and rename/delete flows.
- **Accounts:** multiple saved YouTube Music accounts with browser-based sign-in (Chromium remote debugging with JavaFX WebView fallback) and manual cookie paste; Spotify email-code sign-in and playlist import with track matching; full guest mode.
- **Sync and backup:** optional Android `.backup` import (accounts, cookies, liked songs, playlists, history, Spotify session, equalizer and onboarding), watched backup folder auto-import, two-way library/settings/equalizer sync through a shared folder, WebDAV, or LAN HTTP peer sync on port 47832. YouTube Music library sync runs against the signed-in account.
- **Data:** playlists, liked songs, history, settings, equalizer, cached FLAC provider tokens and Spotify session are stored locally in JSON files. See the data locations below.

## Requirements

### Linux

Runtime dependencies (not bundled in the app image):

```bash
# Arch
sudo pacman -S mpv yt-dlp ffmpeg
# Debian / Ubuntu
sudo apt install mpv yt-dlp ffmpeg
```

The packaged app image ships its own Java runtime. GTK 3, X11/Wayland libraries, OpenGL/Mesa, ALSA or PulseAudio/PipeWire and fontconfig come from the desktop environment.

### Windows

- Put `mpv.exe`, `yt-dlp.exe` and `ffmpeg.exe` on `PATH`.
- Building needs JDK 21 for `jpackage` MSI/EXE output.
- Build the app image with `.\gradlew.bat -p desktop createDistributable`, or MSI/EXE with `packageMsi` / `packageExe` (the latter requires [WiX Toolset 3](https://wixtoolset.org/)).
- The GitHub Actions workflow [`.github/workflows/desktop.yml`](../.github/workflows/desktop.yml) builds and uploads Linux (tarball and `.deb`) and Windows (portable `.zip` and optional `.msi`) artifacts on pushes that touch the desktop app, shared modules, Gradle files or workflow, and can also be run manually with `workflow_dispatch`.

## Build and test

From the repository root:

```bash
./gradlew -p desktop :test --console=plain
./gradlew -p desktop createDistributable --console=plain
```

The output app image is written to `desktop/build/compose/binaries/main/app/YumaPlayer`:

- Linux: `desktop/build/compose/binaries/main/app/YumaPlayer/bin/YumaPlayer`
- Windows: `desktop/build/compose/binaries/main/app/YumaPlayer/YumaPlayer.exe`

Java 21 is used as the toolchain; Gradle can provision it if it is not installed locally. The tests run headless. Playback tests need a working audio socket and a display or compositor; on headless Linux use a Wayland compositor such as `cage` with `PULSE_SERVER` pointed at your PulseAudio/PipeWire socket.

## Install on Linux

### User-local install (no root, adds app menu entry)

```bash
./gradlew -p desktop createDistributable --console=plain
desktop/packaging/linux/install-local.sh
```

This copies the app image to `~/.local/lib/yumaplayer`, creates `~/.local/bin/yumaplayer`, installs hicolor icons into `~/.local/share/icons/hicolor`, and installs `~/.local/share/applications/yumaplayer.desktop` so **YumaPlayer** appears in the application menu. Use `PREFIX=/some/prefix` to install elsewhere. Remove it with:

```bash
desktop/packaging/linux/install-local.sh --uninstall
```

### Tarball and `.deb`

```bash
desktop/packaging/linux/build-packages.sh
```

Outputs:

- `desktop/build/packages/YumaPlayer-1.3.0-linux-x86_64.tar.gz`: portable app image; extract and run `YumaPlayer/bin/YumaPlayer`.
- `desktop/build/packages/YumaPlayer_1.3.0_amd64.deb`: installs `/usr/lib/yumaplayer`, `/usr/bin/yumaplayer`, icons and a desktop entry. The script builds the `.deb` with `ar`/`tar`, so it does not require `dpkg-deb` on the build host.

### Arch packaging files

`desktop/packaging/aur/PKGBUILD` and `.SRCINFO` build the app image from the tagged source release and install it under `/usr/lib/yumaplayer` with `/usr/bin/yumaplayer`, icons and `/usr/share/applications/yumaplayer.desktop`. These files are kept in the repository; the package is not uploaded to the AUR automatically.

## Accounts and first run

The onboarding flow covers appearance, permissions note, playback quality, community links and optional backup restore. You can continue in guest mode and sign in later from **Settings > Account & integrations**.

### YouTube Music

- **Browser sign-in:** open **Settings > Account & integrations**, choose **Sign in**, then **Continue with YouTube Music**. The app tries an external Chromium-based browser profile for cookie capture and falls back to a JavaFX WebView window. Your password stays in the sign-in page; only session cookies are saved to `accounts.json`.
- **Manual cookies:** choose **Paste cookies manually** and provide the YouTube/YouTube Music cookie string with a login cookie (`SAPISID`, `__Secure-3PAPISID` or `SID`). Visitor data, data sync ID and a PO token can be filled in or resolved automatically.
- **Multiple accounts:** add accounts from the Account settings screen and switch between them; each account keeps its own session and library sync state.
- **Automatic sync:** after sign-in, Yuma pulls liked songs and YouTube Music playlists, filters explicit content and music videos according to settings, and keeps local edits in step. Manual sync is available from the same screen.

### Spotify

- Open **Settings > Account & integrations > Spotify > Connect** and enter your Spotify account email. Yuma sends a verification code using Spotify's login flow; enter the code to finish connecting.
- Use **Import from Spotify** to list playlists, import one as a local playlist, and match its tracks against YouTube Music search results.
- Spotify interactive login depends on Spotify's current client hashes and may need an updated build when Spotify rotates them. Importing an Android backup can restore an existing Spotify session without another code.

### Guest mode

Guest mode still supports search, Home feed, streaming, local playlists, liked songs, listening history and all playback features. Account sync and remote playlist sync need a signed-in session.

## Sync and backup

Open **Settings > Sync & backup** to configure sync:

- **Automatic sync** periodically syncs while the app runs; adjust the interval in minutes.
- **Android backup import:** import a YumaPlayer/ArchiveTune `.backup` file manually, or enable **Auto-import Android backup** and point **Android backup folder** at the folder where backups appear. The importer reads `settings.xml`, `song.db` and `spotify_login5.json` from the archive and merges accounts, cookies, liked songs, playlists, history, equalizer, Spotify session and onboarding state.
- **Folder sync:** point **Sync folder** at a shared folder (Syncthing, Nextcloud, Dropbox, Drive). Yuma reads and writes `yuma-sync.json` there.
- **WebDAV:** set the WebDAV URL, username and password; Yuma syncs `yuma-sync.json` at that base URL.
- **LAN sync:** enable the LAN sync server and optionally set a peer URL such as `http://phone:47832`. The desktop server binds all interfaces on port 47832 by default and serves `/yuma/sync` and `/yuma/sync.json` without authentication. Anyone who can reach that port can read the sync payload or post a replacement payload that gets merged into your library. Enable it only on a network you trust, and never expose the port to the internet.
- **Backup scanning:** when **Auto-import Android backup** is enabled (the default), the app scans the configured backup folder and sync folder, or otherwise recent files in `Downloads`, `Sync`, common cloud folders and your home directory, for `.zip`, `.json` or `.backup` files whose names contain `yuma`, `archivetune` or `backup`. Imported backups can contain account cookies and Spotify credentials, so keep those folders private.
- The sync payload contains liked songs, playlists, history, equalizer and a small subset of library/playback settings, plus a device ID and timestamp. Account cookies and the Spotify session are only merged when you import an Android backup archive. Treat sync destinations and backup files as sensitive storage.

There is no proprietary cloud relay; live phone-to-desktop transfer needs a shared folder, WebDAV server or LAN peer endpoint.

## Data locations

| OS | Config | Data | Cache |
| --- | --- | --- | --- |
| Linux | `~/.config/yuma-desktop` (or `$XDG_CONFIG_HOME/yuma-desktop`) | `~/.local/share/yuma-desktop` (or `$XDG_DATA_HOME/yuma-desktop`) | `~/.cache/yuma-desktop` (or `$XDG_CACHE_HOME/yuma-desktop`) |
| Windows | `%APPDATA%\YumaPlayer` | `%LOCALAPPDATA%\YumaPlayer` | `%LOCALAPPDATA%\YumaPlayer\Cache` |

Override the locations with `YUMA_DESKTOP_CONFIG_DIR`, `YUMA_DESKTOP_DATA_DIR` and `YUMA_DESKTOP_CACHE_DIR`.

Files stored in the config directory include `settings.json`, `accounts.json` (YouTube sessions), `spotify.json` (Spotify session), `device_id.txt` and `last_android_import.txt` when backup import is used. The data directory contains `library.json`, `history.json` and `flac_kv.json`; artwork and cipher caches live in the cache directory. A `downloads` path is reserved but not used by the current desktop build.

## Keyboard shortcuts

| Shortcut | Action |
| --- | --- |
| `Ctrl+F` | Open Search |
| `Ctrl+Space` | Play or pause |
| `Ctrl+Left` / `Ctrl+Right` | Previous / next track |
| `Space` | Play or pause when no dialog or player overlay is open |
| `Esc` | Close the full player, dialog or detail view |

## Notes and current limitations

- `mpv` and `yt-dlp` are external runtime dependencies. InnerTube playback can occasionally return no usable audio format; the resolver then falls back to `yt-dlp` and prefers an HLS `m3u8` stream when available.
- Lossless providers are configured in **Settings > Playback & library > Lossless providers** (Monochrome servers, Qobuz credentials/token pool, provider order). If a provider fails or is unavailable, playback falls back to the next provider and then to YouTube Music.
- Equalizer, bass boost, preamp, limiter, volume and lyrics visibility live under **Settings > Playback & library** and the full player's Equalizer tab.
- Spotify and YouTube Music login flows depend on third-party web endpoints and can break when those services change; updating the shared modules or using backup import is the usual fix.
- Settings, accounts and library data are stored as plain JSON without custom encryption at rest. Protect your OS account and filesystem permissions, and do not share screenshots or logs containing `accounts.json`, `spotify.json`, `settings.json` secrets or real library data.
- No automatic update checker is built in.

## License

GPL-3.0. See [LICENSE](../LICENSE). YumaPlayer Desktop is a modified work based on YumaPlayer by MuwMix and is not affiliated with Google LLC, YouTube Music or Spotify AB.
