<div align="center">

<img src="assets/yuma_logo.png" width="240" height="240" alt="YumaPlayer Icon" style="border-radius: 28px; box-shadow: 0 8px 24px rgba(0,0,0,0.3);" />

  <h1>YumaPlayer (Yuma)</h1>

  <p>
    <strong>An open-source Android music player combining YouTube Music, Spotify discovery, lossless FLAC playback, and smart automix.</strong>
  </p>

  <p>
    <a href="#-showcase">Showcase</a> •
    <a href="#-features">Features</a> •
    <a href="#-flavors">Flavors</a> •
    <a href="#-download">Download</a> •
    <a href="#-building-from-source">Build</a> •
    <a href="#-contributing">Contributing</a> •
    <a href="#-support">Support</a>
  </p>

  <div>
    <img src="https://img.shields.io/github/v/release/MuwMx/YumaPlayer?style=for-the-badge&color=6366f1&labelColor=1e1e2e&logo=github" alt="Latest Release" />
    <img src="https://img.shields.io/github/stars/MuwMx/YumaPlayer?style=for-the-badge&color=6366f1&labelColor=1e1e2e&logo=github" alt="GitHub Stars" />
    <img src="https://img.shields.io/github/downloads/MuwMx/YumaPlayer/total?style=for-the-badge&color=6366f1&labelColor=1e1e2e&logo=github" alt="Downloads" />
    <img src="https://img.shields.io/badge/License-GPLv3-6366f1?style=for-the-badge&logo=gnu&logoColor=white&labelColor=1e1e2e" alt="License: GPLv3" />
    <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=1e1e2e" alt="Android 8.0+" />
    <a href="https://t.me/yumaplayer"><img src="https://img.shields.io/badge/Telegram-Community-2CA5E0?style=for-the-badge&logo=telegram&logoColor=white&labelColor=1e1e2e" alt="Telegram" /></a>
    <a href="https://muwmx.github.io/yuma-web/"><img src="https://img.shields.io/badge/Website-Live_Showcase-6366f1?style=for-the-badge&logo=googlechrome&logoColor=white&labelColor=1e1e2e" alt="Live Showcase" /></a>
  </div>

</div>

---

## 🌟 About

YumaPlayer started as a heavy rework of ArchiveTune, picking up ideas along the way from Metrolist, SimpMusic, PixelPlayer, Meld, and Stash. It puts your YouTube Music library, Spotify recommendations, lossless FLAC streams, and local files in one Android app.

There are no ads, no subscriptions, and no analytics SDKs. Credentials stay on your device. Discord Rich Presence is enabled by default, and optional features like Together, Last.fm, and ListenBrainz only talk to external servers when you turn them on. Details are in [PRIVACY.md](PRIVACY.md).

> 🌐 Want to poke at the UI first? There is an interactive web demo of the dual-deck crossfade, synced lyrics, and layout at **[muwmx.github.io/yuma-web](https://muwmx.github.io/yuma-web/)**.

<div align="center">
  <img src="assets/yuma_readme.png" alt="Yuma" width="380" />
</div>

---

## 📸 Showcase

<div align="center">
  <table>
    <tr>
      <td width="33%" align="center">
        <img src="assets/screenshots/fullplayer.png" alt="Full Player" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Player (Card Cover)</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/fullplayer2.png" alt="Full-Bleed Player" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Player (Full-Bleed Cover)</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/lyrics_screen.png" alt="3-Tier Lyrics" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>3-Tier Synced Lyrics</b></sub>
      </td>
    </tr>
    <tr>
      <td width="33%" align="center">
        <img src="assets/screenshots/main_screen.png" alt="Home Screen" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Home &amp; Recap</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/artist_screen.png" alt="Artist Screen" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Artist Page</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/queue.png" alt="Queue" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Queue</b></sub>
      </td>
    </tr>
    <tr>
      <td width="33%" align="center">
        <img src="assets/screenshots/spotify.png" alt="Spotify Home" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Spotify Home</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/spotify_dailymix.png" alt="Spotify Mixes" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Mixes &amp; Recommendations</b></sub>
      </td>
      <td width="33%" align="center">
        <img src="assets/screenshots/spotify_radio.png" alt="Daily Mix Playlist" width="100%" style="border-radius: 16px;" /><br />
        <sub><b>Daily Mix Playlist</b></sub>
      </td>
    </tr>
  </table>
</div>

### 🎬 Quick Walkthrough

https://github.com/user-attachments/assets/b2ccca2e-7772-45c5-a5e8-ce7be90d10a0

---

## ✨ Features

### 🎛️ Audio engine and transitions
- True gapless and overlapping playback running on two synced audio decks.
- Three transition modes: regular Crossfade, beat-aware Crossmix, and Smart Automix with automatic intro/outro cue points, BPM matching, and bass-swap filtering.
- Built-in system equalizer plus a 20-band Parametric EQ, loudness normalization, pitch/tempo controls, and a sleep timer.
- Persistent audio session ID across tracks so external equalizers like Poweramp stay hooked during transitions.
- 24-bit PCM pipeline, custom Opus decoding fallback, native FLAC duration handling, stall recovery, and prefetching for the next track.

### 🔄 Spotify and YouTube Music
- Browse Spotify albums, Daily Mixes, Discover Weekly, and playlists with deduplicated results and localized metadata.
- Full YouTube Music search, charts, moods, genres, radio stations, and fast channel switching.
- Optional SponsorBlock support covering 9 categories, off by default, with a custom API URL option.

### 🎧 Lossless and local files
- Streams and caches FLAC tracks through Monochrome by default, with custom relay URL support. QBDLX is also supported if you supply your own token (see [DECISIONS.md](docs/architecture/DECISIONS.md)).
- When a track is not available in lossless, playback falls back to YouTube Music Opus or AAC.
- Local file playback for FLAC, MP3, AAC, OGG, and WAV.

### 🎬 Video and visuals
- YouTube video mode with fullscreen playback, inline video in the player sheet, and optional auto-play.
- Prefers Official Music Videos over Canvas loops when available, with cached loops up to 4K.
- Adaptive artwork glow around the active album cover.

### 🎤 Lyrics and translation
- Three-tier live lyrics showing original script, romanization, and translation at the same time.
- Word-by-word and line-by-line sync pulled from LRCLIB, Kugou, BetterLyrics, SimpMusic, Unison, and YouLyPlus.
- On-the-fly AI translation inside the player and shareable quote cards.

### 🧭 Discovery, social, and setup
- Built-in ShazamKit song recognition with saved history.
- Last.fm and ListenBrainz scrobbling, plus Discord Rich Presence (enabled by default).
- Together mode for synced listening sessions with friends over an external server when enabled.
- Guided first-run setup with backup restore.

### 🎨 UI and customization
- 14 home background presets, including pixel snow (default), dot grid, and aurora.
- Draggable floating navigation dock that hides on scroll, paired with a gesture-driven player sheet, blur overlays, and a quick swipe tutorial.
- Spoiler particle veil for hiding API keys and tokens on screen, plus dynamic colors pulled from album art.

---

## 📱 Flavors

Requires **Android 8.0+ (`minSdk 26`)**.

| Variant | Notes |
| :--- | :--- |
| **`gms` (default)** | Includes Google Play Services and Google Cast / Chromecast support |
| **`foss`** | No proprietary Google Play Services or Cast dependencies |
| **Form factors** | Phones and tablets, Android Auto, and Glance home screen widgets |
| **ABIs** | `universal`, `arm64`, `armeabi`, `x86`, `x86_64` |

---

## 📥 Download

<div align="center">
  <table>
    <thead>
      <tr>
        <th align="center">GitHub Releases</th>
        <th align="center">Telegram</th>
        <th align="center">Canary</th>
        <th align="center">Obtainium</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td align="center">
          <a href="https://github.com/MuwMx/YumaPlayer/releases/latest">
            <img src="https://img.shields.io/badge/GitHub_Releases-Download_APK-7C4DFF?style=for-the-badge&logo=github" height="40" alt="GitHub Releases">
          </a>
        </td>
        <td align="center">
          <a href="https://t.me/yumaplayer">
            <img src="https://img.shields.io/badge/Telegram-Channel-2CA5E0?style=for-the-badge&logo=telegram&logoColor=white" height="40" alt="Get on Telegram">
          </a>
        </td>
        <td align="center">
          <a href="https://github.com/MuwMx/YumaCanary/releases">
            <img src="https://img.shields.io/badge/YumaCanary-Bleeding_Edge-FF6D00?style=for-the-badge&logo=git" height="40" alt="Canary Channel">
          </a>
        </td>
        <td align="center">
          <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/MuwMx/YumaPlayer">
            <img src="https://img.shields.io/badge/Obtainium-Auto_Updates-purple?style=for-the-badge&logo=android" height="40" alt="Add to Obtainium">
          </a>
        </td>
      </tr>
    </tbody>
  </table>
</div>

---

## ⚙️ Account Setup

You can use YumaPlayer without logging in. Sign in only if you want your playlists, likes, and recommendations synced.

### 🎵 Spotify
1. Open **Settings → Account → Spotify → Log In**.
2. Sign in with Email + OTP, Password, or Google. Old `sp_dc` / `sp_key` sessions are cleared automatically on restore.

### 📺 YouTube Music
- **Google login:** Open **Settings → Account → YouTube** and sign in through the in-app sheet.
- **Manual cookies:** If you prefer pasting cookies directly, go to **Settings → Account → Token Editor**.

---

## 🌍 Translations

Translations are managed on [Hosted Weblate](https://hosted.weblate.org/engage/yumaplayer/). No coding or Git needed, just pick a language and translate in your browser.

<div align="center">
  <a href="https://hosted.weblate.org/engage/yumaplayer/">
    <img src="https://hosted.weblate.org/widgets/yumaplayer/-/multi-auto.svg" alt="Translation status" />
  </a>
</div>

---

## 🛠️ Building from Source

Needs Android Studio with AGP 9.x support, JDK 21, and Android SDK 37 (`compileSdk` / `targetSdk` 37, `minSdk` 26).

```bash
git clone [https://github.com/MuwMx/YumaPlayer.git](https://github.com/MuwMx/YumaPlayer.git)
cd YumaPlayer

# GMS universal APK
./gradlew assembleGmsMobileUniversalRelease

# FOSS universal APK
./gradlew assembleFossMobileUniversalRelease

# Output: app/build/outputs/apk/<flavor>/release/
```

If you are digging into the codebase, it is split into 22 modules using Jetpack Compose, Media3/ExoPlayer, Ktor/OkHttp with SOCKS5 proxy support, Room, and DataStore. All the internal details live in the docs:

- [Architecture overview](docs/architecture/ARCHITECTURE.md)
- [Module catalog](docs/architecture/MODULES.md)
- [Decision records](docs/architecture/DECISIONS.md)
- [Design system](docs/design/YDS.md) and [component guide](docs/design/COMPONENT_GUIDE.md)
- [Coding rules](docs/development/YUMA_RULES.md)
- [Privacy policy](PRIVACY.md)

---

## 💡 Contributing

Bug reports, PRs, and translations are all welcome. Check [CONTRIBUTING.md](CONTRIBUTING.md) before opening a PR, or jump straight into [Weblate](https://hosted.weblate.org/engage/yumaplayer/) to help with localization.

<div align="center">
  <a href="https://github.com/MuwMx/YumaPlayer/graphs/contributors">
    <img src="https://contrib.rocks/image?repo=MuwMx/YumaPlayer" alt="Contributors" />
  </a>
</div>

---

## 🤝 Credits

Built on top of and inspired by a lot of good open-source work:

- [ArchiveTune](https://github.com/rukamori/ArchiveTune) for the playback foundation, settings base, and core layout.
- [Meld](https://github.com/FrancescoGrazioso/Meld) for the Spotify hybrid integration.
- [Mochy Music](https://github.com/realidkroo/Mochy-Music) for UI themes and visual components.
- [Stash](https://github.com/rawnaldclark/Stash) for lossless FLAC streaming and download ideas.
- [Metrolist](https://github.com/mostafaalagamy/Metrolist) and [SimpMusic](https://github.com/maxrave-dev/SimpMusic) for early lyrics parsing and UI ideas.
- [PixelPlayer](https://github.com/theovilardo/PixelPlayer) for swipe mechanics and queue design.
- [QBDLX](https://github.com/ImAiiR/QobuzDownloaderX) for the lossless streaming backend.
- [LRCLIB](https://lrclib.net/) and [BetterLyrics](https://better-lyrics.boidu.dev/) for open synced lyrics databases.

---

## ☕ Support

YumaPlayer is free and open source. If you want to buy me a coffee:

- **Solana (SOL, USDT, USDC):** `DT3ckdbNuiQMR1mrCpBXCMrhLB19GckVv3YfxsLLiF8z`
- **PayPal:** `muwmix.coffee@gmail.com`

---

## 📈 Star History

<p align="center">
  <a href="https://star-history.com/#MuwMx/YumaPlayer&Date">
    <img src="https://api.star-history.com/svg?repos=MuwMx/YumaPlayer&type=Date&theme=dark" alt="Star History Chart" width="100%" />
  </a>
</p>

---

## ⚖️ License

Licensed under **GNU General Public License v3.0 (GPLv3)**. You can copy, modify, and redistribute the code as long as you keep copyright notices and release derivatives under the same license.

YumaPlayer is an independent third-party client and is **not affiliated with, endorsed by, or sponsored by Google LLC, YouTube Music, or Spotify AB**.

---

<div align="center">
    Crafted with ❤️ and attention to every frame. Enjoy the music! 🎵
</div>