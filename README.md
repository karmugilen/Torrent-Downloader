<p align="center">
  <img src="docs/images/icon.png" width="96" height="96" alt="Torrent Downloader icon" />
</p>

<h1 align="center">Torrent Downloader</h1>

<p align="center">
  <strong>A fast, private BitTorrent downloader for Android, powered by a native Rust engine.</strong>
</p>

<p align="center">
  <a href="https://github.com/karmugilen/Torrent-Downloader/releases/latest"><img src="https://img.shields.io/github/v/release/karmugilen/Torrent-Downloader?style=flat-square&color=orange" alt="Latest release"></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+"></a>
  <a href="engine-rs"><img src="https://img.shields.io/badge/Engine-Rust-B7410E?style=flat-square&logo=rust&logoColor=white" alt="Rust engine"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT%20%2B%20MPL--2.0-blue.svg?style=flat-square" alt="License: MIT, engine MPL-2.0"></a>
</p>

<p align="center">
  <a href="#help-test-it-on-google-play">Test on Google Play</a> ·
  <a href="#features">Features</a> ·
  <a href="#install">Install</a> ·
  <a href="#building-from-source">Build</a> ·
  <a href="#faq">FAQ</a>
</p>

<p align="center">
  <img src="docs/images/screenshot-downloads.png" width="30%" alt="Downloads screen: paste a magnet or open a .torrent file" />
  &nbsp;
  <img src="docs/images/screenshot-settings.png" width="30%" alt="Settings: appearance, storage, connections, seeding" />
</p>

---

## Status

| | |
| --- | --- |
| Version | **1.0.0** (versionCode 1), released 2026-12-20 |
| Google Play | **Closed testing** (approved 2026-12-21). Production comes after the 14-day closed test. |
| GitHub | [v1.0.0 APK](https://github.com/karmugilen/Torrent-Downloader/releases/latest) |
| Platforms | Android only (phones, tablets, Android TV), arm64-v8a |

### Help test it on Google Play

Google needs **12 testers for 14 days** before the app can go public. You can help in two minutes. Use the **same Google account** for both steps:

1. Join the tester group: **https://groups.google.com/g/torrent-downloader-testers**
2. Opt in and install: **https://play.google.com/apps/testing/com.karmugilen.torrentdownloader**

Please keep the app installed for 14 days and open it now and then. Report bugs in [Issues](https://github.com/karmugilen/Torrent-Downloader/issues).

---

## Features

### Adding torrents
- Paste a magnet link or an `http(s)` link to a `.torrent` file, open a `.torrent` from your phone, or share one in from another app.
- Pick exactly which files to download from a multi-file torrent before anything downloads.
- Set a **peer limit** for each torrent, and turn on **Download in order** when you want pieces downloaded sequentially. It is off by default, so the swarm downloads rarest-first.

### Downloading and storage
- Files are saved to `Downloads/TorrentDownloader` or any folder you choose, including an SD card. The app does not need "All files access".
- A live progress bar and piece map, plus swipeable detail tabs (overview, files, peers, trackers) and an **Open folder** button.
- **Pause / Resume**, with **Resume all** skipping finished downloads.

### Network and seeding
- On first launch the app asks whether to use **Wi-Fi only**. You can change this anytime in Settings → Connections, along with speed limits, peers and battery options.
- Seeding has limits: by default a **2× share ratio or 3 hours**, on Wi-Fi only. Pausing a finished download stops seeding, and Play starts it again.
- Optional **Tracker DNS**: use your device's DNS, DNS-over-HTTPS, or a custom resolver for tracker lookups.

### Engine and swarm
- A native Rust engine (`engine-rs`) running inside the app, with no extra server or Go/Node runtime.
- Supports BitTorrent v2 (hybrid and pure), BEP 55 hole punching over IPv4 and IPv6, WebTorrent/WebRTC peers, DHT, PEX, LSD, uTP and encryption.
- An offline **peer world map** built from a bundled DB-IP Lite database. No lookups leave the phone.

### Look and feel
- Material 3 with **Material You** colours from your wallpaper (on by default), plus light, dark and AMOLED themes.
- A floating pill bottom bar, a compact overview page, and layouts for tablets and Android TV.

### Privacy
- No ads, no accounts, no analytics, no telemetry. Torrent Downloader has no built-in torrent search; you bring your own magnets and `.torrent` files.
- The only connections the app makes besides the swarm itself:
  - a daily refresh of a public tracker list from [ngosang/trackerslist](https://github.com/ngosang/trackerslist), which sends no torrent hashes;
  - public STUN servers for WebRTC peers.
- Full policy: [PRIVACY.md](PRIVACY.md).

---

## Install

| Source | Link |
| --- | --- |
| Google Play (closed test) | Join using the [two steps above](#help-test-it-on-google-play) |
| GitHub | [Latest release APK](https://github.com/karmugilen/Torrent-Downloader/releases/latest) |
| Obtainium | [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/karmugilen/Torrent-Downloader) for automatic updates from GitHub |

```bash
adb install -r torrent-downloader-1.0.0.apk
```

- Package: `com.karmugilen.torrentdownloader`, arm64-v8a.
- Requires Android 8.0 (API 26) or newer, and targets Android 16 (API 36) with 16 KB page support.
- It installs **alongside** Torrent Player; the two apps share no data.
- The Google Play and GitHub builds are signed with different keys. Android can't update one from the other, so stick to one source.

---

## Building from source

### You need

| Tool | Version |
| --- | --- |
| OS | Linux (x86_64) with Git and Bash |
| Java | JDK **21** |
| Android SDK | platform **36**, build-tools 34+ |
| Android NDK | **28.2.13676358** (exact) |
| Rust | stable via rustup (1.85 or newer), target `aarch64-linux-android` |

```bash
rustup target add aarch64-linux-android          # add x86_64-linux-android for the emulator
sdkmanager "platforms;android-36" "build-tools;34.0.0" "ndk;28.2.13676358"
```

### 1. Debug build (quickest way to try it)

```bash
git clone https://github.com/karmugilen/Torrent-Downloader.git
cd Torrent-Downloader/android

export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
export ANDROID_HOME=$HOME/Android/Sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/28.2.13676358
export PATH=$HOME/.cargo/bin:$PATH

./gradlew :app:assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Gradle compiles the Rust engine for you (`engine-rs/build-android.sh` → `libengine.so`) before it packages the APK. The first build takes a few minutes; later builds reuse the cache in `~/.cache/wt-targets`.

The shortcut script builds and installs on a connected phone:

```bash
ADB_SERIAL=<your-device-serial> ./fast-build.sh debug
```

### 2. Release APK for your own phone

`fast-build.sh release` builds an optimised release APK signed with the **debug key**. Use it only for sideloading onto your own devices:

```bash
ADB_SERIAL=<your-device-serial> ./fast-build.sh release
```

### 3. Signed release (APK and Play bundle)

Release signing reads four environment variables, so no keys live in the repo:

```bash
export WEBTOR_KEYSTORE=/path/to/release.jks
export WEBTOR_STORE_PASSWORD=...
export WEBTOR_KEY_ALIAS=...
export WEBTOR_KEY_PASSWORD=...
```

Make your own keystore with `keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias <alias>`. Keep it out of git and back it up.

**Signed APK:**

```bash
cd android && ./gradlew :app:assembleRelease --no-daemon
# → android/app/build/outputs/apk/release/app-release.apk
```

**Google Play App Bundle (`.aab`):**

```bash
TORRENT_DOWNLOADER_CRED=/path/to/credentials.env ./scripts/play-bundle.sh
# → artifacts/torrent-downloader-<version>.aab, prints the signing cert SHA-256
```

`credentials.env` is a plain `KEY=value` file holding the four `WEBTOR_*` variables above.

Publishing scripts (`ship.sh`, `release.sh`, `play-upload.py`, the F-Droid scripts) refuse to run unless `ALLOW_PUBLISH=1` is set, so nothing gets published by accident. Play Store details are in [docs/PLAY_STORE.md](docs/PLAY_STORE.md), and signing details in [docs/SIGNING.md](docs/SIGNING.md).

### 4. Tests

```bash
cd android && ./gradlew :app:testDebugUnitTest :core:test --no-daemon -x buildRustEngine
cd engine-rs && cargo test --workspace
```

A few Kotlin tests are known to fail, and they are listed in [`scripts/known-test-failures.txt`](scripts/known-test-failures.txt). Any other failure is new.

### Changing the version

Edit `versionCode` and `versionName` in [`android/app/build.gradle.kts`](android/app/build.gradle.kts), then add a matching changelog at `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.

---

## Project layout

```
android/app        Kotlin app: Jetpack Compose UI, foreground service, storage (package kar.torrentdownloader)
android/core       Shared Kotlin logic and its tests
engine-rs/         Rust torrent engine (wt-types → wt-meta → wt-wire / wt-discovery → wt-core → wt-engine)
shared/policy.json Settings defaults and tuning, compiled into a Kotlin object at build time
fastlane/metadata  Store listing text and changelogs
art/               Logo sources (art/make_icon.py renders every icon size)
scripts/           Build, test and release scripts
docs/              Play Store, signing and engine notes
```

```
┌─────────────────────────────────────────────────────────────┐
│                     Android app (Kotlin)                    │
│    Jetpack Compose · Material 3 · foreground service        │
│    library · storage · notifications                        │
└──────────────────────────────┬──────────────────────────────┘
                               │ in-process JNI: commands and events
┌──────────────────────────────▼──────────────────────────────┐
│                 Torrent engine (Rust, engine-rs)            │
│   TCP · uTP · WebRTC · DHT · PEX · LSD · BEP 55 · BEP 52    │
└─────────────────────────────────────────────────────────────┘
```

---

## FAQ

<details>
<summary><strong>Can it play videos?</strong></summary>

No. Torrent Downloader is only a downloader. Open the finished files with any video player. If you want to stream while downloading, use its sibling app, [Torrent Player](https://github.com/karmugilen/torrent-player).
</details>

<details>
<summary><strong>Does it use mobile data?</strong></summary>

Only if you allow it. On first launch you choose Wi-Fi only or any network, and you can change it in Settings → Connections. Seeding is Wi-Fi only by default.
</details>

<details>
<summary><strong>Why do transfers stop in the background after a while?</strong></summary>

Recent Android versions limit apps to about 6 hours a day of background data transfer. Open the app to continue.
</details>

<details>
<summary><strong>Is it legal?</strong></summary>

BitTorrent is a legal technology used to share Linux distributions, open films, games and datasets. What you download is your responsibility, so use the app only with content you have the right to share. For a legal test torrent, try an [Ubuntu](https://ubuntu.com/download/alternative-downloads) or [Debian](https://www.debian.org/CD/torrent-cd/) ISO.
</details>

---

## Contributing

- **Bug or idea?** [Open an issue](https://github.com/karmugilen/Torrent-Downloader/issues/new) with your Android version, phone model and, if possible, a legal test magnet.
- **Pull requests are welcome.** Run the [tests](#4-tests) first.

## Credits

Forked from [Torrent Player](https://github.com/karmugilen/torrent-player) 2.8.1 and made into its own download-only app, without the built-in player.

## License

The app is released under the [MIT License](LICENSE). The torrent engine in `engine-rs/` is under the [Mozilla Public License 2.0](engine-rs/LICENSE) because it is derived from [anacrolix/torrent](https://github.com/anacrolix/torrent); see [engine-rs/NOTICE.md](engine-rs/NOTICE.md). Third-party notices are in [NOTICE.md](NOTICE.md). The peer map uses [DB-IP Lite](https://db-ip.com) (CC BY 4.0).
