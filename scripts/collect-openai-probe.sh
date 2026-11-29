#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-1906092626100848}"
mkdir -p evidence/private
output="evidence/private/openai-probe-$(date +%Y%m%d-%H%M%S).json"
adb -s "$serial" exec-out run-as com.visionnative.glasses cat files/openai-connectivity-latest.json > "$output"
python3 -m json.tool "$output"
echo "$PWD/$output"
