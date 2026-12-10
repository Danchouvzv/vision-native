> Current APK: **0.7.1 / versionCode17**, same package/signature. Install with `-r`; do not uninstall to update. [Geometry verification and commands](GEOMETRY_RECOVERY.md).

# Installation and signing — personal build 0.2.1 (5)

Application ID stays `com.visionnative.glasses`; minimum Android API 26, target/compile 34. User-reported real glasses API is 32. Debug signing identity stays the original certificate (SHA256 `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc`).

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
adb -s 1906092626100848 install -r dist/vision-native-debug.apk
adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity
```

`-r` is a normal update, preserving private photos, encrypted credential and model settings when the signing identity matches. Do not uninstall to update; uninstall deletes app data/Keystore keys. If firmware denies package installation, record it separately from build/validation errors and use the manufacturer-supported package management route available on your model/account. No restriction bypass is supplied.

One-time credential provisioning: on glasses Settings → API Key Settings → USB: Add / Replace Key; then in normal Terminal run `python3 scripts/provision-api-key.py`. Enter the displayed USB code and a newly generated API key using hidden prompts. The script confirms only after the app encrypts/commits the key. It writes no credential file on the Mac and closes forwarding afterward. If the two-minute window expires, reopen it and use the new displayed code. Current standard adbd shell/root peers are accepted; vendor-specific IPC restrictions still need actual qualification.

Afterward run the separate authenticated AI Connection Test, then a real Capture → Analyze All → Confirm → Answer flow. Disconnecting the Mac does not remove the saved credential. Replace/delete are under API Key Settings. For privacy and migration details see ARCHITECTURE.md.

## Reproduce and validate

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./scripts/build.sh
"$ANDROID_HOME/build-tools/34.0.0/aapt" dump badging dist/vision-native-debug.apk
"$ANDROID_HOME/build-tools/34.0.0/apksigner" verify --verbose --print-certs dist/vision-native-debug.apk
shasum -a 256 dist/vision-native-debug.apk
```

SDK34/build-tools34.0.0, JDK17, AGP8.4.0 and Gradle8.6 are required. No backendUrl or key build property is used. For a new Mac without Java install a compatible JDK17 (for example the official Temurin17 macOS installer), then configure JAVA_HOME. Keep the real debug keystore if reproducing an update for this installed build; a different generated keystore will not match its identity.

Sandbox Gradle sockets remain blocked. The delivered artifact uses the documented SDK fallback `python3 scripts/rebuild-offline-sdk.py`, requiring the original verified Gradle resources, R.jar and external dependency DEX. It recompiles app sources, adds the explicitly declared cached Gson2.10.1 pure-Java JAR, links the higher-version manifest, aligns and signs, then verifies before copying to dist. This is a real SDK-built APK, not a successful sandbox Gradle/lint run. Source/manifest permissions and Android resources were unchanged by the direct integration.

The earlier probe APK is preserved at `dist/vision-native-debug-0.1.2.apk`. Downgrading a debug build, if deliberately needed, uses standard Android debug downgrade options and the matching certificate; no downgrade was executed here.

## Release signing

Release configuration is included and remains unsigned without your real signing credentials. No production key was invented. Run `./gradlew assembleRelease`, then zipalign and sign `app/build/outputs/apk/release/app-release-unsigned.apk` using your own protected keystore, entering passwords interactively. Verify with apksigner. A production certificate different from the installed debug certificate requires the normal Android migration procedure; preserve needed photos before any destructive uninstall.

## Mathematics update 0.3.0 / versionCode6

The delivered `dist/vision-native-debug.apk` keeps the existing Android debug signing certificate. Install with `adb -s 1906092626100848 install -r dist/vision-native-debug.apk`, then `adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity` from the project directory. Keep `-r` and do not uninstall if you want to retain photos, saved answers and encrypted credentials. Version 0.2.1 is retained in dist as an earlier artifact; installing a lower version over 0.3.0 may be rejected by Android. No downgrade bypass is required for this update.

First open Settings → LOCAL MATH DEMO — OFFLINE. Then SUBJECTS → MATHEMATICS / GEOMETRY, capture a real exercise and confirm Analyze All. Follow [MATHEMATICS_ENGINE.md](MATHEMATICS_ENGINE.md) and report whether the formula, diagram, one-step selection and Back work on the physical optical display. The APK signature/package/assets are verified here; installation/runtime remain unverified without physical access.

## Voice update 0.4.0 / versionCode7

Use the same normal Terminal install -r and launch commands above. The certificate/application ID are unchanged; the existing encrypted key remains in place. First test Settings → MICROPHONE DIAGNOSTICS → TEST MICROPHONE — 2 SECONDS / DELETE. After granting the normal permission, tap again to start the test. Then obtain a real geometry answer, choose its question and ASK BY VOICE → TAP TO SPEAK → STOP / TRANSCRIBE. Read the transcript with swipes; tap for actions, swipe from the initially selected CANCEL to SEND, then tap. Verify the exact second-step context and original/revised versions, following [VOICE_FOLLOW_UP.md](VOICE_FOLLOW_UP.md).

An earlier 0.3.0 APK is retained in dist. Downgrading may be rejected by Android; no downgrade or security bypass is needed for this update. Actual new-build installation/microphone/AI verification is pending physical-device testing.

## English Listening update 0.5.0 / versionCode8

Use the same install -r/launch commands above. No backend, new key or extra permission beyond existing RECORD_AUDIO/CAMERA/INTERNET/network state is required. Navigate Main Menu → Subjects → English → Listening. Run the2-second microphone test first, then one minute of reference English audio, then capture practice-question images, confirm attempted answers and Get Feedback. Only after that passes should you test30–40 minutes. Follow [LISTENING.md](LISTENING.md); no physical-device/real-API result is claimed from the local PCM fixture tests. The0.4.0 APK remains in dist as a historical artifact; no downgrade bypass is required.
