#!/bin/bash
# Build a debug APK locally using an installed Android SDK.
# If Gradle 8.7 is missing, this script will download the pinned official distribution
# and verify it using the release SHA-256 checksum before executing it.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
if [[ ! -f "$SDK/platforms/android-34/android.jar" || ! -d "$SDK/build-tools/34.0.0" ]]; then
  printf 'Android SDK 34 or Build Tools 34.0.0 missing at %s\nInstall both using Android Studio > SDK Manager, then rerun.\n' "$SDK" >&2
  exit 1
fi
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"
if [[ -z "${JAVA_HOME:-}" ]]; then
  if [[ -x "/Applications/Android Studio.app/Contents/jbr/Contents/Home/bin/java" ]]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
  else
    JAVA_HOME="$(/usr/libexec/java_home -v 17)" || { echo "Install JDK 17 or Android Studio"; exit 1; }
    export JAVA_HOME
  fi
fi
export PATH="$JAVA_HOME/bin:$PATH"
java -version
bash tests/run.sh
GRADLE="$HOME/.local/share/plainleaf/gradle-8.7/bin/gradle"
if [[ ! -x "$GRADLE" ]]; then
  work="$(mktemp -d)"
  trap 'rm -rf "$work"' EXIT
  base="https://services.gradle.org/distributions/gradle-8.7-bin.zip"
  curl --fail --location --silent --show-error "$base.sha256" -o "$work/expected"
  curl --fail --location --silent --show-error "$base" -o "$work/gradle.zip"
  expected="$(tr -d '[:space:]' < "$work/expected")"
  actual="$(shasum -a 256 "$work/gradle.zip" | awk '{print $1}')"
  [[ "$expected" =~ ^[0-9a-fA-F]{64}$ && "$actual" == "$expected" ]] || { echo "Gradle SHA-256 FAIL"; exit 1; }
  echo "Gradle SHA-256 PASS"
  unzip -q "$work/gradle.zip" -d "$work"
  mkdir -p "$HOME/.local/share/plainleaf"
  [[ ! -e "$HOME/.local/share/plainleaf/gradle-8.7" ]] || { echo "Gradle target already exists but is not usable"; exit 1; }
  mv "$work/gradle-8.7" "$HOME/.local/share/plainleaf/"
fi
"$GRADLE" --no-daemon :app:assembleDebug :app:lintDebug
APK="$PWD/app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"
"$SDK/build-tools/34.0.0/apksigner" verify --print-certs "$APK"
shasum -a 256 "$APK"
printf 'BUILD PASS\nAPK: %s\n' "$APK"
