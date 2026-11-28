#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

for tool in cargo-ndk gradle; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "missing Android build tool: $tool" >&2
    exit 1
  fi
done

version="$(sed -n '/^\[workspace\.package\]/,/^\[/{ s/^version = "\([^"]*\)"/\1/p; }' Cargo.toml)"
if [[ ! "$version" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]]; then
  echo "Android version must be MAJOR.MINOR.PATCH: $version" >&2
  exit 1
fi
major="${BASH_REMATCH[1]}"
minor="${BASH_REMATCH[2]}"
patch="${BASH_REMATCH[3]}"
if (( minor >= 1000 || patch >= 1000 )); then
  echo "Android versionCode requires MINOR and PATCH below 1000: $version" >&2
  exit 1
fi
version_code=$((major * 1000000 + minor * 1000 + patch))

cargo ndk -t arm64-v8a -o android/app/src/main/jniLibs build --release --locked --lib -p iot-power
gradle --no-daemon --console plain -p android :app:assembleDebug \
  -PappVersionName="$version" \
  -PappVersionCode="$version_code"

mkdir -p dist
apk="dist/IOT_Power-${version}-android-arm64.apk"
cp -f android/app/build/outputs/apk/debug/app-debug.apk "$apk"
echo "Android APK: $apk"
