#!/bin/bash
# Compile an Android 14 test APK using only an installed Android SDK and JDK 17.
# The temporary debug key is deliberately not published or suitable for release builds.
set -euo pipefail
cd "$(dirname "$0")"
root="$PWD"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[[ -n "$SDK" ]] || { echo "ANDROID_HOME or ANDROID_SDK_ROOT is required" >&2; exit 1; }
tools="$SDK/build-tools/34.0.0"
platform="$SDK/platforms/android-34/android.jar"
test -s "$platform"
for tool in aapt2 d8 zipalign apksigner; do test -x "$tools/$tool"; done
command -v javac >/dev/null
command -v jar >/dev/null
command -v keytool >/dev/null
command -v zip >/dev/null
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/gen" "$work/classes" "$work/dex" "$root/dist"
target="$root/dist/IOPTUM_IOink_v003_debug.apk"
[[ ! -e "$target" ]] || { echo "Refusing to overwrite existing APK: $target" >&2; exit 1; }
# Build-only manifest: AGP normally adds the package name during manifest merge.
python3 - "$root/app/src/main/AndroidManifest.xml" "$work/AndroidManifest.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
tree=ET.parse(sys.argv[1]);root=tree.getroot()
android='http://schemas.android.com/apk/res/android'
ET.register_namespace('android', android)
root.set('package','uk.co.ioptum.ioink')
root.find('application').set('{'+android+'}debuggable','true')
tree.write(sys.argv[2],encoding='utf-8',xml_declaration=True)
PY
"$tools/aapt2" compile --dir "$root/app/src/main/res" -o "$work/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest "$work/AndroidManifest.xml" \
  --java "$work/gen" --min-sdk-version 34 --target-sdk-version 34 \
  --version-code 3 --version-name 0.3.0 -o "$work/base.apk" "$work/resources.zip"
sources=()
while IFS= read -r -d '' f; do sources+=("$f"); done < <(find "$root/app/src/main/java" "$work/gen" -name '*.java' -type f -print0)
javac --release 17 -encoding UTF-8 -classpath "$platform" -d "$work/classes" "${sources[@]}"
jar cf "$work/classes.jar" -C "$work/classes" .
"$tools/d8" --release --min-api 34 --lib "$platform" --output "$work/dex" "$work/classes.jar"
test -s "$work/dex/classes.dex"
(cd "$work/dex" && zip -q "$work/base.apk" classes*.dex)
"$tools/zipalign" -f -p 4 "$work/base.apk" "$work/aligned.apk"
keytool -genkeypair -keystore "$work/debug.jks" -storetype JKS \
  -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 \
  -validity 10000 -dname 'CN=Android Debug,O=Android,C=US'
"$tools/apksigner" sign --ks "$work/debug.jks" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out "$target" "$work/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs "$target"
"$tools/zipalign" -c -p 4 "$target"
badging="$("$tools/aapt2" dump badging "$target")"
printf '%s\n' "$badging"
grep -Fq "package: name='uk.co.ioptum.ioink' versionCode='3' versionName='0.3.0'" <<< "$badging"
grep -Fq "application-label:'IOink'" <<< "$badging"
grep -Fq "launchable-activity: name='uk.co.plainleaf.writer.MainActivity'" <<< "$badging"
(cd "$root/dist" && sha256sum IOPTUM_IOink_v003_debug.apk > SHA256SUMS.txt)
cat "$root/dist/SHA256SUMS.txt"
echo "SDK-only APK build PASS: $target"
