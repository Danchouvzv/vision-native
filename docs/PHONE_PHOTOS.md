# Phone-photo retention — 0.7.1 (17)

## Requested behavior

The user wants the photographs in **iPhone Photos**, while RESTART SESSION clears only the working photographs in Vision Native. A permanent private gallery inside the Android app is not the requested feature. PhotoStore's original restart/retake/delete behavior is preserved.

## What this build implements

After a successful private JPEG capture, Vision Native attempts to publish a separate, byte-verified copy in Android MediaStore under `DCIM/VisionNative/`. This applies to ordinary captures and Listening question captures. Android10/API29+ is required for this optional export; the reported RG-glasses/API32 meets the version floor, but its actual MediaStore behavior is not yet tested.

A new item remains pending until writing and readback SHA256/length verification finish. Failure removes only the new partial shared item; the validated private photograph remains usable. Publication and failure do not trigger an AI request or depend on native internet connectivity. No extra Android permissions are introduced. Repeated publication of the same immutable photo ID is suppressed. A prior export is labelled as previous, not as proof that a copy still exists or reached the phone.

RESTART SESSION, retake and deletion operate only on private session files. They do not issue deletion requests for completed MediaStore copies, and cannot delete an already imported iPhone photo. The existing session still has its six-photo analysis limit; these shared copies are outside the session and not counted as submitted images. The extra gallery action `COPY SESSION TO SHARED GALLERY` can prepare photographs captured by older versions or retry a failed export before resetting.

The app never claims `SAVED TO IPHONE`. It displays one of:

- `GALLERY COPY READY — IMPORT IN HI ROKID / IPHONE SAVE NOT VERIFIED`
- `EXPORTED PREVIOUSLY — IPHONE STATUS UNKNOWN`
- `GALLERY COPY FAILED — PRIVATE PHOTO KEPT / RETRY BEFORE RESTARTING SESSION`
- API-version limitation on Android below10.

## What is not yet verified

**This is not a verified automatic iPhone synchronization implementation.** The official normal Hi Rokid media-import workflow sends supported captured media to the phone's Photos app. The documentation does not establish that consumer RG firmware will import third-party Camera2 JPEGs published by Vision Native into this MediaStore folder. If Hi Rokid does not list the test image, the requested phone-save workflow remains BLOCKED and requires a supported transfer integration; a local gallery copy is not a substitute for an iPhone copy.

The Glass3 SDK's documented Android-phone examples are not assumed compatible with this user's RG/iPhone combination. No proprietary relay, undocumented broadcast, hidden phone access or fake receipt confirmation was added. Images are not sent to a Mac, cloud backend or OpenAI merely to archive them.

## iPhone acceptance procedure

1. Update the app without uninstalling it. Confirm Settings shows0.7.1.
2. Capture one non-sensitive test photo. Check for `GALLERY COPY READY` rather than an export error.
3. With the glasses connected to Hi Rokid, open its Gallery and import the pending media. Allow the requested local Wi-Fi connection and Photos permission as appropriate.
4. Independently verify the exact test image in the iPhone **Photos** app. Seeing `GALLERY COPY READY` on the glasses does not satisfy this step.
5. Only after checking that phone copy, use Vision Native → RESTART SESSION → confirmation. The private app counter should become0.
6. Verify that the same image still exists in iPhone Photos, then repeat with two/three captures, retake and Listening. Reboot/reopen both devices to check persistence.
7. If the image never appears among Hi Rokid's pending items, report that result; phone transfer must not be marked successful. Keep the working image until a verified transfer method is available.

APK: `/Users/mac/Documents/Vision Native/vision-native-apk/dist/vision-native-debug.apk`.

## Evidence

448 local behavioral checks pass:418 Kotlin +22 actual local KaTeX/DOM +8 mocked key-helper cases. Eleven new cases inject media begin/write/readback/publication failures, cleanup failure, invalid IDs and status accuracy. They are mocked destinations, not real MediaStore or iPhone tests. Three Android MediaStore instrumentation tests cover private restart/retake independence and duplicate prevention, but **compile only here** and have not been executed. The original PhotoStore/CameraController/InputRouter/CredentialVault hashes remain pinned and verified.

Build: `python3 scripts/rebuild-offline-sdk.py`, actual SDK tools and original signing identity. Gradle/lint, current installed-version qualification, real MediaStore publication, Hi Rokid visibility/import and iPhone persistence remain BLOCKED pending device testing. The previous ADB installation attempt was rejected by the glasses; another APK build does not remove that restriction.

References reviewed:

- [Android shared media](https://developer.android.com/training/data-storage/shared/media): MediaStore, pending publication and shared-media persistence on Android.
- [Rokid official FAQ](https://global.rokid.com/pages/faq): normal Hi Rokid Gallery import and phone Photos behavior. This is not confirmation of third-party JPEG import.
- [Glass3 FAQ](https://x-docs.rokid.com/docs/en/faq/%E5%B8%B8%E8%A7%81%E9%97%AE%E9%A2%98.html): platform scope and Android SDK transfer behavior; compatibility with this RG/iPhone workflow is not assumed.
