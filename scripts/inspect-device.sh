#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-1906092626100848}"
mkdir -p evidence/private
output="evidence/private/device-$(date +%Y%m%d-%H%M%S).txt"
{
  date -u
  adb devices -l
  for prop in ro.build.version.sdk ro.build.version.release ro.product.model ro.product.manufacturer ro.product.cpu.abilist; do
    echo "$prop"; adb -s "$serial" shell getprop "$prop"
  done
  adb -s "$serial" shell wm size
  adb -s "$serial" shell wm density
  adb -s "$serial" shell dumpsys display
  adb -s "$serial" shell dumpsys media.camera
  adb -s "$serial" shell dumpsys input
  adb -s "$serial" shell getevent -lp || true
  adb -s "$serial" shell ip addr || true
  adb -s "$serial" shell ip route || true
  adb -s "$serial" shell dumpsys connectivity
  adb -s "$serial" shell dumpsys user
  adb -s "$serial" shell dumpsys package com.visionnative.glasses || true
} > "$output" 2>&1
echo "$PWD/$output"
