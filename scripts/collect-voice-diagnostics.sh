#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-1906092626100848}"
mkdir -p evidence/private
output="evidence/private/voice-diagnostics-$(date +%Y%m%d-%H%M%S).txt"
{
  adb -s "$serial" shell getprop ro.product.model
  adb -s "$serial" shell getprop ro.build.version.sdk
  adb -s "$serial" shell dumpsys package com.visionnative.glasses
  adb -s "$serial" logcat -d -v threadtime VisionNative:I AndroidRuntime:E '*:S'
} > "$output"
echo "$PWD/$output"
