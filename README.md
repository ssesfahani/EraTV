# EraTV for NVIDIA Shield TV

EraTV is a native Android TV app (Kotlin + Jetpack Compose for TV + Media3 ExoPlayer) that simulates 24/7 live TV channels across six decades (**1970s – 2020s**) with genre filtering, deterministic broadcast scheduling, and direct TorBox playback via the Stremio Addon protocol.

## Key Features

- **6 Decades, 54 Virtual Channels**: Switch between the **70s, 80s, 90s, 00s, 10s, and 20s**, each with era-themed networks (Kids & Toons, Anime, Sitcoms, Primetime Drama, Sci-Fi, Action, Horror, Blockbuster Movies, and Classics Mix).
- **Genre Filtering**: Filter any decade's lineup by `All`, `Kids`, `Anime`, `Sitcoms & Comedy`, `Drama`, `Sci-Fi & Fantasy`, `Action`, `Horror & Thriller`, or `Movies`.
- **100% Deterministic Broadcasts & Live Seeking**:
  - Anchored to a fixed UTC epoch (`2020-01-01T00:00:00Z`) using a stable FNV-1a 64-bit seed and SplitMix64 shuffle.
  - Every launch produces the exact same TV guide at the exact same times, and ExoPlayer seeks directly to `now - slot.startTimeMs` (accounting for stream resolution latency) and auto-advances when a show ends.
- **TMDB + Cinemeta Metadata**:
  - Enter a free TMDB API key (v3 key or v4 Bearer token) for full decade/genre discovery, Japanese anime filtering, and exact episode runtimes.
  - Works out of the box with zero API keys via Stremio's public **Cinemeta** fallback.
- **Stremio + TorBox Playback**:
  - Paste your TorBox official Stremio addon URL (`https://stremio.torbox.app/...`) or a Torrentio/Comet addon URL configured with TorBox.
  - Automatically prefers cached/instant TorBox streams (`TB+`, `⚡`, `Instant`) matching your chosen resolution (`Auto`, `4K`, `1080p`, `720p`) and falls back across alternate streams if playback fails.

## Shield TV Remote Controls

| Button | Action (While Watching Live) |
| --- | --- |
| **D-Pad Up / Ch+** | Flip to next channel |
| **D-Pad Down / Ch-** | Flip to previous channel |
| **Center / OK** | Show Channel Info OSD & Up Next |
| **Left / Right / Menu / Guide** | Open Classic EPG TV Guide (Era & Genre filters) |
| **Back** | Close overlay / return to live video |

## Building & Sideloading to NVIDIA Shield TV

### Option A: Build Locally (macOS)
1. Install JDK 17 and Android Studio (or Android command-line tools + `ANDROID_HOME` with Platform 35 & Build Tools).
2. Open the `EraTV` folder in Android Studio or run:
   ```bash
   gradle assembleDebug
   ```
   The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: Build via GitHub Actions (No Local SDK Needed)
Push this directory to a GitHub repository and run the included `.github/workflows/build-apk.yml` workflow to download `EraTV-debug-apk`.

### Sideload to NVIDIA Shield TV via `adb`
1. On your Shield TV: **Settings → Device Preferences → About → Build** (click 7 times to enable Developer Options), then enable **Network Debugging**.
2. Connect and install from your Mac:
   ```bash
   adb connect <SHIELD_IP>:5555
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. **Tip for entering your Stremio/TorBox URL on Shield TV**: Focus the text field in EraTV Settings and either use the **NVIDIA Shield TV** mobile app keyboard or run:
   ```bash
   adb shell input text "https://stremio.torbox.app/YOUR_TOKEN/manifest.json"
   ```
