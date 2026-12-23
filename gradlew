#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
GRADLE_VERSION="8.9"
GRADLE_HOME_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/sentinel/gradle-${GRADLE_VERSION}"
if [ ! -x "$GRADLE_HOME_DIR/bin/gradle" ]; then
  command -v curl >/dev/null 2>&1 || { echo 'curl is required to bootstrap Gradle.' >&2; exit 1; }
  command -v unzip >/dev/null 2>&1 || { echo 'unzip is required to bootstrap Gradle.' >&2; exit 1; }
  mkdir -p "$(dirname "$GRADLE_HOME_DIR")"
  TMP="${TMPDIR:-/tmp}/sentinel-gradle-${GRADLE_VERSION}-$$.zip"
  echo "Downloading Gradle ${GRADLE_VERSION}..."
  curl -fL --retry 3 "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o "$TMP"
  unzip -q "$TMP" -d "$(dirname "$GRADLE_HOME_DIR")"
  rm -f "$TMP"
  mv "$(dirname "$GRADLE_HOME_DIR")/gradle-${GRADLE_VERSION}" "$GRADLE_HOME_DIR"
fi
exec "$GRADLE_HOME_DIR/bin/gradle" -p "$ROOT" "$@"
