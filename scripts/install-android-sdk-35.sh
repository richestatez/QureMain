#!/usr/bin/env bash
set -euo pipefail

# Install Android SDK Platform 35 and Build Tools 35.0.0.
# Requires Android command-line tools (sdkmanager) and an accepted SDK license.

if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
  SDK_ROOT="$ANDROID_SDK_ROOT"
elif [[ -n "${ANDROID_HOME:-}" ]]; then
  SDK_ROOT="$ANDROID_HOME"
else
  echo "Set ANDROID_SDK_ROOT (or ANDROID_HOME) to your Android SDK directory first." >&2
  exit 1
fi

SDKMANAGER="${SDK_ROOT}/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$SDKMANAGER" ]]; then
  echo "sdkmanager not found at: $SDKMANAGER" >&2
  echo "Install Android SDK Command-line Tools (latest) into cmdline-tools/latest first." >&2
  exit 1
fi

yes | "$SDKMANAGER" --licenses >/dev/null || true
"$SDKMANAGER" \
  "platform-tools" \
  "platforms;android-35" \
  "build-tools;35.0.0"

echo "Android SDK 35 platform and Build Tools 35.0.0 installed."
echo "Build Qure with: ./gradlew assembleDebug (or gradle assembleDebug)"
