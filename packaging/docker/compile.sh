#!/usr/bin/env bash
# 在编译镜像内运行：生成 Linux、Windows 与 Android 发布程序，输出到 dist/。
set -euo pipefail
cd /src

version="$(sed -n 's/^version = "\(.*\)"/\1/p' Cargo.toml | head -n1)"
apk="dist/IOT_Power-${version}-android-arm64.apk"

cargo build --release --locked -p iot-power
cargo build --release --locked --target x86_64-pc-windows-gnu -p iot-power
bash scripts/build-android.sh

rm -rf dist/linux dist/windows
mkdir -p dist/linux dist/windows
cp -f target/release/iot-power dist/linux/
cp -f target/x86_64-pc-windows-gnu/release/iot-power.exe dist/windows/
# 便携版附带图标（Linux 桌面快捷方式可用；Windows 图标已嵌入 exe）
mkdir -p dist/linux/icons
cp -f packaging/icons/iot-power.svg packaging/icons/png/256x256.png dist/linux/icons/
cp -f packaging/linux/iot-power.desktop dist/linux/
cp -f packaging/linux/iot-power-portable.desktop dist/linux/iot-power.desktop.portable

skill_src=".cursor/skills/iot-power-remote"
if [[ ! -f "${skill_src}/SKILL.md" ]]; then
  echo "missing remote-control skill: ${skill_src}/SKILL.md" >&2
  exit 1
fi
rm -rf dist/linux/cursor-skill dist/windows/cursor-skill
mkdir -p dist/linux/cursor-skill dist/windows/cursor-skill
cp -a "$skill_src" dist/linux/cursor-skill/
cp -a "$skill_src" dist/windows/cursor-skill/

linux_pkg="dist/IOT_Power-${version}-linux-x86_64.tar.gz"
win_pkg="dist/IOT_Power-${version}-windows-x64.zip"
skill_pkg="dist/IOT_Power-${version}-cursor-skill.zip"
rm -f "$linux_pkg" "$win_pkg" "$skill_pkg"
tar -C dist/linux -czf "$linux_pkg" .
(cd dist/windows && zip -qr "../$(basename "$win_pkg")" .)
(cd .cursor/skills && zip -qr "../../${skill_pkg}" iot-power-remote)

deb_pkg=""
if command -v cargo-deb >/dev/null 2>&1; then
  rm -f target/debian/*.deb
  cargo deb -p iot-power --no-build
  deb_pkg="$(ls target/debian/*.deb | head -n1)"
  cp -f "$deb_pkg" dist/
  deb_pkg="dist/$(basename "$deb_pkg")"
else
  echo "cargo-deb not installed, skipping .deb" >&2
fi
(cd dist && sha256sum ./*.tar.gz ./*.zip ./*.deb ./*.apk 2>/dev/null > SHA256SUMS || true)

if [[ -n "${HOST_UID:-}" && -n "${HOST_GID:-}" ]]; then
  chown -R "${HOST_UID}:${HOST_GID}" dist
fi

echo "Linux:   dist/linux/iot-power, $linux_pkg"
echo "Windows: dist/windows/iot-power.exe, $win_pkg"
echo "Android: $apk"
echo "Skill:   $skill_pkg"
[[ -n "$deb_pkg" ]] && echo "Deb:     $deb_pkg"
echo "SHA256:  dist/SHA256SUMS"
