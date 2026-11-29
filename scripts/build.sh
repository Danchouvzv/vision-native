#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -z "${JAVA_HOME:-}" ]]; then
  for candidate in "/Applications/Android Studio.app/Contents/jbr/Contents/Home" "/Users/mac/Applications/Android Studio.app/Contents/jbr/Contents/Home"; do
    if [[ -x "$candidate/bin/java" ]]; then export JAVA_HOME="$candidate"; break; fi
  done
  if [[ -z "${JAVA_HOME:-}" ]]; then export JAVA_HOME="$(/usr/libexec/java_home -v 17)"; fi
fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug "$@"
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/vision-native-debug.apk
"$ANDROID_HOME/build-tools/34.0.0/aapt" dump badging dist/vision-native-debug.apk > dist/apk-badging.txt
"$ANDROID_HOME/build-tools/34.0.0/apksigner" verify --verbose dist/vision-native-debug.apk > dist/apk-signature.txt
shasum -a 256 dist/vision-native-debug.apk | tee dist/SHA256SUMS
stat -f 'APK size: %z bytes' dist/vision-native-debug.apk
