#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-1906092626100848}"
mkdir -p evidence/private
output="evidence/private/logcat-$(date +%Y%m%d-%H%M%S).txt"
adb -s "$serial" logcat -d -v threadtime VisionNative:I AndroidRuntime:E '*:S' > "$output"
echo "$PWD/$output"
