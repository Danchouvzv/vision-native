# Camera qualification and debugging

Camera code is source-compiled, not tested on a camera device. Prove capture before enabling live AI tests. Build without backendUrl for Phase A–D if desired.

1. Install and open the APK. Verify menu edges through the optics; take a screenshot separately.
2. Open Input Diagnostics and record one swipe each way, one tap and one Back. Map actual vendor keys if necessary. Confirm one tap emits one ACTION_TRIGGERED; do not infer events from a phone emulator.
3. Select Capture Photo; grant the standard CAMERA prompt. Check `CAMERA_CAPABILITIES` and `VN_CAMERA_OPEN_SUCCESS`. Verify READY and the advertised JPEG size.
4. Frame using preview when supported; tap once. If preview is rejected, logs contain CAMERA_PREVIEW_FALLBACK and the ready status explicitly says NO PREVIEW: AIM GLASSES. JPEG-only output can also be rejected on some firmware; this is an error, not a success.
5. Require all events in order: VN_CAPTURE_START, VN_CAPTURE_JPEG_RECEIVED, VN_CAPTURE_VALIDATED, VN_CAPTURE_SAVED, CAPTURE_SUCCESS and PHOTO_COUNT_CHANGED. A camera callback without saved/reopened JPEG and thumbnail does not increase count.
6. Repeat three captures. Open every photo, verify order and dimensions, retake the middle one, then deliberately interrupt/deny permission during another retake. Original photos must remain if replacement fails.
7. Repeat 20 open/capture/close cycles. Pause/resume during open and capture. Check no buffer exhaustion, ANR, lingering camera indicator or infinite spinner.
8. Restart after confirmation; ordinary navigation/recreation must preserve photos; explicit restart must clear them.

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
./scripts/collect-logs.sh
./scripts/capture-screen.sh
adb -s 1906092626100848 shell dumpsys media.camera
adb -s 1906092626100848 shell dumpsys package com.visionnative.glasses
adb -s 1906092626100848 shell run-as com.visionnative.glasses ls -l files/photos
# List first, then substitute the actual UUID filename to inspect a private test capture:
adb -s 1906092626100848 exec-out run-as com.visionnative.glasses cat files/photos/PHOTO_UUID.jpg > /tmp/vision-native-capture.jpg
sips -g pixelWidth -g pixelHeight /tmp/vision-native-capture.jpg
```

Keep extracted photographs private. Never use a test fixture as evidence of real hardware capture. `run-as` is available only for a normal debuggable package when the firmware permits it; it is not required by the application.

Failure classification: absent camera IDs means no exposed Camera2 camera; permission denial means user/firmware permission issue; onError/onDisconnected means driver/service/device error; rejected outputs trigger the documented JPEG-only retry; JPEG timeout (12s) means completion and image delivery did not both arrive; decode/reopen/index failures are storage errors. Correct one observed cause at a time. Autofocus, exposure, orientation/EXIF behavior, preview framing and text readability remain hardware qualification items.
