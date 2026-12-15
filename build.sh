#!/usr/bin/env bash
# Builds InstantSpoofer.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
set -euo pipefail
cd "$(dirname "$0")"
P="$(pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/tools/codex/android-sdk}}"
BT="$SDK/build-tools/36.0.0"
[ -d "$BT" ] || BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -n1)"
PLATFORM="$SDK/platforms/android-36/android.jar"
[ -f "$PLATFORM" ] || PLATFORM="$(ls "$SDK"/platforms/*/android.jar | sort -V | tail -n1)"
API_JAR="$P/app/libs/api-82.jar"
OUT="$P/dist"
NAME="InstantSpoofer-1.1.0"
B="$P/build"
rm -rf "$B"; mkdir -p "$B/gen" "$B/classes" "$B/dex" "$OUT"

echo "== aapt2 compile"
"$BT/aapt2" compile --dir "$P/app/src/main/res" -o "$B/res.zip"
echo "== aapt2 link"
"$BT/aapt2" link -o "$B/unsigned.apk" -I "$PLATFORM" \
  --manifest "$P/app/src/main/AndroidManifest.xml" -R "$B/res.zip" \
  --java "$B/gen" --auto-add-overlay -A "$P/app/src/main/assets" \
  --min-sdk-version 29 --target-sdk-version 34 --version-code 2 --version-name 1.1.0

echo "== javac"
find "$P/app/src/main/java" -name '*.java' > "$B/sources.txt"
find "$B/gen" -name '*.java' >> "$B/sources.txt"
javac --release 11 -encoding UTF-8 -nowarn -cp "$PLATFORM:$API_JAR" -d "$B/classes" @"$B/sources.txt"

echo "== d8"
find "$B/classes" -name '*.class' > "$B/classes.txt"
"$BT/d8" --release --min-api 29 --lib "$PLATFORM" --lib "$API_JAR" --output "$B/dex" @"$B/classes.txt"

echo "== package"
cp "$B/unsigned.apk" "$B/withdex.apk"
( cd "$B/dex" && zip -q -j "$B/withdex.apk" classes.dex )
"$BT/zipalign" -f -p 4 "$B/withdex.apk" "$B/aligned.apk"

KS="$P/.signing/debug.keystore"
mkdir -p "$P/.signing"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -v -keystore "$KS" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=InstantSpoofer, OU=Dev, O=samilososami, L=, S=, C=ES" >/dev/null 2>&1
fi
echo "== sign"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --ks-key-alias androiddebugkey \
  --key-pass pass:android --out "$OUT/$NAME.apk" "$B/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT/$NAME.apk" | head -3
ls -la "$OUT/$NAME.apk"
