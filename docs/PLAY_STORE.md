# Google Play release: Torrent Downloader (`com.karmugilen.torrentdownloader`)

Signed with the dedicated release key at `~/.config/torrent-downloader/torrent-downloader-release.jks`
(SHA-256 `1f47e3831f092f64537b70ac7f374f1d2413748e7f883b7a80f0e50dea315169`).

## What the code meets (1.0.0, versionCode 1)

- Target API 36 (Android 16), `minSdk = 26`.
- 64-bit native code (`arm64-v8a`) with 16 KB page alignment (`engine-rs/build-android.sh` links with `-z max-page-size=16384`).
- Android 15+ `dataSync` foreground service time limit handled in `PlayService.onTimeout`.
- App Bundle: `scripts/play-bundle.sh` builds `artifacts/torrent-downloader-<version>.aab` signed with the release key.
- Privacy policy: [PRIVACY.md](../PRIVACY.md), published publicly at
  `https://gist.github.com/karmugilen/7ed203739819be1a00d5522c58915562` and linked in Settings → About.
- Listing text & icon: `fastlane/metadata/android/en-US/` (`title.txt`, `short_description.txt`, `full_description.txt`, `images/icon.png`).

## Steps only the account owner can do (first release)

1. **Create the app** in Google Play Console: Name "Torrent Downloader", default language English (US), App, Free, package name `com.karmugilen.torrentdownloader`.
2. **App signing:** Let Google Play manage the app signing key (using `torrent-downloader-release.jks` as the upload key) or export/upload the existing key via PEPK.
3. **Closed testing track (personal account):** Upload `artifacts/torrent-downloader-1.0.0.aab`, add 12+ testers (e.g. a Google Group), roll out, and keep them opted in for 14 days before applying for production.
4. **Store listing graphics:** Upload `fastlane/metadata/android/en-US/images/icon.png` (512×512), plus fresh Torrent Downloader phone screenshots (at least 2) and a 1024×500 feature graphic.
5. **Service account (for future automated uploads):** In Play Console → *Users and permissions*, grant the existing service account (`~/.config/webtor/play-service-account.json`) access to Torrent Downloader with *Release to testing tracks*.

## App content answers

- **Privacy policy:** `https://gist.github.com/karmugilen/7ed203739819be1a00d5522c58915562`
- **Ads:** No ads.
- **App access:** All functionality available without login.
- **Content rating (IARC):** Category *Utility, Productivity, Communication or Other*. No violence, sexuality, language, drugs or gambling. Answer Yes to users exchanging content with other users (peer-to-peer). No location sharing, no purchases.
- **Target audience:** 18 and over (not designed for children).
- **News / Government / Financial / Health:** No / None.
- **Data safety:** No data collected, no data shared. No developer server, analytics, or ads.
- **Foreground service permissions:** Type *Data sync*. Description: "Keeps user-started torrent downloads and seeding running while the app is in the background. The ongoing notification shows progress and has a Stop button. Without it, downloads stop when the user leaves the app."
- **Category:** Tools.
