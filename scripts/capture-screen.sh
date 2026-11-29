#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-1906092626100848}"
mkdir -p evidence/private
output="evidence/private/screen-$(date +%Y%m%d-%H%M%S).png"
adb -s "$serial" exec-out screencap -p > "$output"
file "$output"
echo "$PWD/$output"
