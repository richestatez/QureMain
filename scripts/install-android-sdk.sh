#!/usr/bin/env bash
set -euo pipefail

# Install Google's official Android Command-line Tools and the Qure API 35 SDK.
# Official Linux/macOS command-line tools package version: 15859902.
: "${ANDROID_SDK_ROOT:=${ANDROID_HOME:-$HOME/Android/Sdk}}"
export ANDROID_SDK_ROOT ANDROID_HOME="$ANDROID_SDK_ROOT"
OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
case "$OS" in
  linux*) SDK_OS=linux; EXPECTED_SHA=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583 ;;
  darwin*)
    SDK_OS=mac
    if [[ "$(uname -m)" == "arm64" ]]; then
      SDK_OS=mac_arm64
      EXPECTED_SHA=835b62a26162b229b441d1f6d4680383815a270809eb33522c0d480fa5002c4e
    else
      SDK_OS=mac_x86_64
      EXPECTED_SHA=c5a6378ab5cf7e0d5701921405115befff13e9ff7417fb588389338f8bd050f3
    fi
    ;;
  *) echo "Unsupported host OS: $OS (use install-android-sdk.ps1 on Windows)." >&2; exit 2 ;;
esac
command -v java >/dev/null || { echo 'Install JDK 17 or newer first.' >&2; exit 1; }
command -v curl >/dev/null || { echo 'curl is required.' >&2; exit 1; }
command -v unzip >/dev/null || { echo 'unzip is required.' >&2; exit 1; }
TOOLS="$ANDROID_SDK_ROOT/cmdline-tools/latest"
if [[ ! -x "$TOOLS/bin/sdkmanager" ]]; then
  mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"
  TMP="$(mktemp -d)"
  trap 'rm -rf "$TMP"' EXIT
  URL="https://dl.google.com/android/repository/commandlinetools-${SDK_OS}-15859902_latest.zip"
  curl -fL "$URL" -o "$TMP/tools.zip"
  if command -v sha256sum >/dev/null; then
    ACTUAL_SHA="$(sha256sum "$TMP/tools.zip" | awk '{print $1}')"
  else
    ACTUAL_SHA="$(shasum -a 256 "$TMP/tools.zip" | awk '{print $1}')"
  fi
  [[ "$ACTUAL_SHA" == "$EXPECTED_SHA" ]] || { echo 'Android Command-line Tools checksum mismatch; refusing installation.' >&2; exit 1; }
  unzip -q "$TMP/tools.zip" -d "$TMP/extract"
  rm -rf "$TOOLS"
  mv "$TMP/extract/cmdline-tools" "$TOOLS"
fi
export PATH="$TOOLS/bin:$ANDROID_SDK_ROOT/platform-tools:$PATH"
"$TOOLS/bin/sdkmanager" --sdk_root="$ANDROID_SDK_ROOT" --licenses
"$TOOLS/bin/sdkmanager" --sdk_root="$ANDROID_SDK_ROOT" \
  "platform-tools" "platforms;android-35" "build-tools;35.0.0"
printf '\nAndroid SDK installed at: %s\n' "$ANDROID_SDK_ROOT"
printf 'For future terminals run: source "%s/scripts/android-sdk-env.sh"\n' "$(cd "$(dirname "$0")/.." && pwd)"
