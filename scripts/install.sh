#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-1906092626100848}"
apk="dist/vision-native-debug.apk"
test -f "$apk"
adb -s "$serial" install -r "$apk"
adb -s "$serial" shell pm path com.visionnative.glasses
adb -s "$serial" shell am start -W -n com.visionnative.glasses/.ui.MainActivity
