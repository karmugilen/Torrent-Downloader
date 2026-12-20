#!/usr/bin/env bash
# Builds the Google Play App Bundle as com.karmugilen.torrentdownloader,
# signed with the dedicated release key; see docs/PLAY_STORE.md.
# Output: artifacts/torrent-downloader-<version>.aab
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CRED="${TORRENT_DOWNLOADER_CRED:-$HOME/.config/torrent-downloader/credentials.env}"
set -a
# shellcheck disable=SC1090
. "$CRED"
set +a
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$HOME/.cargo/bin:$PATH" RUSTC_WRAPPER=
NAME="$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' "$ROOT/android/app/build.gradle.kts")"
mkdir -p "$ROOT/artifacts"
cd "$ROOT/android"
./gradlew -q --no-configuration-cache clean :app:bundleRelease -Pwebtor.applicationId=com.karmugilen.torrentdownloader
OUT="$ROOT/artifacts/torrent-downloader-$NAME.aab"
cp app/build/outputs/bundle/release/app-release.aab "$OUT"
keytool -printcert -jarfile "$OUT" | grep -m1 'SHA256:'
echo "Built $OUT"
