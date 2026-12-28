#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/tmp/waxy-android/sdk}}"
TOOLS="$SDK/build-tools/36.0.0"
PLATFORM="$SDK/platforms/android-36/android.jar"
OUT="${1:-build}"
mkdir -p "$OUT"/{gen,classes,dex}
"$TOOLS/aapt2" compile --dir app/src/main/res -o "$OUT/resources.zip"
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest app/src/main/AndroidManifest.xml -A app/src/main/assets --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/resources.zip"
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
if command -v javac >/dev/null 2>&1; then
  javac --release 8 -encoding UTF-8 -cp "$PLATFORM" -d "$OUT/classes" @"$OUT/sources.txt"
else
  : "${ECJ_JAR:?Set ECJ_JAR to an Eclipse Java compiler JAR, or install JDK 17+}"
  java -jar "$ECJ_JAR" -1.8 -encoding UTF-8 -classpath "$PLATFORM" -d "$OUT/classes" @"$OUT/sources.txt"
fi
(cd "$OUT/classes"; zip -qr "../classes.jar" .)
"$TOOLS/d8" --min-api 26 --lib "$PLATFORM" --output "$OUT/dex" "$OUT/classes.jar"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex"; zip -q "../unsigned.apk" classes*.dex)
"$TOOLS/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
: "${WAXY_KEYSTORE:?Set WAXY_KEYSTORE to the path of your signing keystore}"
: "${WAXY_KEYPASS:?Set WAXY_KEYPASS to the keystore/key password}"
"$TOOLS/apksigner" sign --ks "$WAXY_KEYSTORE" --ks-key-alias waxy-manager --ks-pass env:WAXY_KEYPASS --key-pass env:WAXY_KEYPASS --out "$OUT/Waxy-Manager-v0.1.0-alpha.apk" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose --print-certs "$OUT/Waxy-Manager-v0.1.0-alpha.apk"
