# Scroll correction — 0.1.1 (version code 2)

User report: one swipe skips the adjacent item. No raw physical input trace was available to establish whether the firmware sends multiple key pairs or duplicates navigation across key and touch paths.

Both paths now pass navigation through one `NavigationGate`. The first NEXT/PREVIOUS acts immediately. Same-direction events within the configured quiet interval are folded into that step; each repeat extends the burst rather than periodically advancing during a long swipe. Opposite direction acts immediately. ACTIVATE and BACK are never throttled. Resetting after pause preserves the first new input.

Default interval: 180ms. Settings / SWIPE FILTER cycles off, 100, 180, 250 and 350ms. This is a provisional tuning value, not a measured Rokid constant. If adjacent items still skip, try 250ms and collect raw logs; if intentional fast swipes merge, choose 100ms or off. Input logs now include key downTime and NAVIGATION_REPEAT_IGNORED.

Eight new regression cases pass, including the exact 0→1 instead of 0→2 menu selection case, long repeat bursts, immediate direction reversal, successive taps/back, filter calibration and resume reset. Total core checks: 22. No physical-device success is claimed for the correction.

## Actual APK build

The normal Gradle wrapper retry failed at a sandbox-prohibited cache coordination socket (`evidence/gradle-scroll-fix.txt`). To deliver a real updated APK, `python3 scripts/rebuild-offline-sdk.py` used the installed Kotlin compiler, Android D8, AAPT2, zipalign and apksigner. This is explicitly an incremental SDK build, not a successful Gradle run.

It recompiles production Kotlin from clean output directories, generates version-2 BuildConfig, reuses the original Gradle resource IDs and external-library DEX, links a version-2 binary manifest, packages DEX/resources, aligns the APK and signs with the same existing Android debug certificate. Package ID/version, certificate, navigation markers and ZIP integrity are checked before replacing `dist/vision-native-debug.apk`. The old APK remains at `dist/vision-native-debug-0.1.0.apk`.

The fallback requires original Gradle intermediates and a matching baseline checksum. It is only for this Kotlin-only input change; dependency/resource/source-manifest changes require the normal full Gradle build. The normal clean source project remains reproducible with `./scripts/build.sh` outside this sandbox.

Current APK version/size/checksum are in `dist/apk-badging.txt` and `dist/SHA256SUMS`. Build output is in `evidence/sdk-scroll-build.txt`; runtime-class and unchanged-resource comparison is in `evidence/scroll-apk-validation.txt`.

Update from normal Terminal:

```bash
adb -s 1906092626100848 install -r "/Users/mac/Documents/Vision Native/vision-native-apk/dist/vision-native-debug.apk"
adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity
```

Verify repeated individual forward swipes select CAPTURE PHOTO → VIEW PHOTOS → RETAKE LAST, then reverse one at a time. Verify two deliberate taps still activate twice when appropriate, Back works immediately, and result scrolling makes one movement per swipe. Collect `scripts/collect-logs.sh` if any skipped selection remains.
