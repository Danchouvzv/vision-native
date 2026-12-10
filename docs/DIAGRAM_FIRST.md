# Geometry 0.7.0: drawing first, then solution

Vision Native receives declarative data from the model, not executable code. `construction` describes a named figure and known parameters; `diagram` describes validated points, edges, arcs and labels. Native `GeometryDiagramView` renders these locally with Android Canvas. There is no image-generation call, script evaluation or external renderer request.

## Result flow

1. Capture one or more readable views of the exercise and diagram.
2. Select Geometry → Analyze All and explicitly confirm the upload.
3. After the response, the selected question opens on **DIAGRAM** when it has a validated scene.
4. One forward swipe selects **STEPS**; tap opens the first solution step. Existing PREVIOUS/NEXT STEP actions navigate the working.
5. **ANSWER** shows the concise final result. **DRAW** shows progressive construction; **PROBLEM** contains the recognized condition, full scene description, warnings and usage.
6. Each new question opens its own drawing. Original/revised history and the existing input gate remain in use.

The tab/action order for native mathematical panels starts DIAGRAM → STEPS → ANSWER. Enum ordinals remain unchanged; InputRouter and NavigationGate are not remapped. Non-geometric questions without a scene open their answer normally. Long scene descriptions are kept off the diagram header to leave space for the drawing.

## Approximate stereometry

Exact constructions use the existing deterministic engine where known dimensions and shape hypotheses are sufficient. A known solid with incomplete dimensions can use an explicitly unscaled topology drawing. These drawings contain no invented numerical dimensions, equality/right-angle marks or derived measurements. Vertex labels and corresponding edge-highlight aliases are included only when explicitly supplied.

Supported unscaled solids: cube, rectangular prism, right triangular prism, rhombus prism, ordinary triangular prism, ordinary prism with a known triangular/quadrilateral base, ordinary or regular pyramid with a known triangular/quadrilateral base, cylinder, cone, sphere and conical frustum. Ordinary prism/pyramid requests do not imply regularity or perpendicular lateral edges. Conical-frustum proportions are illustrative, not measurements.

Example request fragment inside a math question (not a standalone API response):

```json
{
  "construction": {
    "template": "prism",
    "parameters": [
      {"name": "sides", "value": "4"},
      {"name": "vertices", "value": "K,L,M,N"}
    ]
  },
  "diagram": null
}
```

If the shape or base topology cannot be recognized, the app must explain the missing information instead of choosing an unrelated figure. Inconsistent supplied dimensions are not repaired by replacing the problem with a generic solid. A valid drawing is not proof that the model read or solved the photograph correctly.

## Local response recovery

Received math responses are saved before parsing in `Context.noBackupFilesDir` using AtomicFile, after the existing client credential redaction. The receipt contains the actual answer, model and photo-ID binding; it is not logged, uploaded or included in app backups. It uses the existing Keystore credential only for the original network request; no second key is added.

If a later parse fails, **REOPEN RECEIVED MATH — NO API REQUEST** is available on the error screen and in Settings. It reuses the same response, also after a parser update, without resending photos. It does not magically repair an irrecoverably malformed answer: the error remains visible and the receipt stays private for diagnosis. Older versions that discarded a response cannot recover it retroactively.

Retaking/deleting a photo or restarting the collection clears the old binding/receipt. A response from another photo set cannot be replayed. Process restart restores only a matching receipt; unknown or corrupt receipts are ignored. Token usage not retained in a restored receipt is shown as unavailable rather than inferred.

## Installation and physical verification

Current APK: `/Users/mac/Documents/Vision Native/vision-native-apk/dist/vision-native-debug.apk`. Update over the existing app; do not uninstall to update.

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"
adb -s 1906092626100848 install -r dist/vision-native-debug.apk
adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity
```

If the glasses reject ADB installation, use an officially available APK-management route for that device; no restriction bypass is implemented. A phone-only installation route has not been verified here.

On the glasses:

1. Settings must identify **VISION NATIVE 0.7.0**.
2. Select **STEREOMETRY CHECK — OFFLINE**. The local demo opens on DIAGRAM and contains a rectangular prism, pyramid, cylinder and triangular prism. It is labelled as a local demo, not AI output. Navigate with NEXT QUESTION; check the solid outline and dashed rear edges.
3. Swipe forward once and tap STEPS. Confirm selection moves one action at a time; return to the same diagram.
4. Capture a real geometry exercise, analyze with explicit confirmation and compare PROBLEM, DIAGRAM, STEPS and ANSWER against the original photo.
5. Check retained photos/results after navigation, then camera, non-math subjects, key settings, voice and Listening.
6. If parsing fails, keep the collection and note the complete reason/FIELD plus installed version. Use local replay rather than another paid Analyze All merely to reproduce the same formatting failure. `./scripts/collect-logs.sh` collects sanitized app diagnostics into `evidence/private/`; it does not export the private response receipt.

The exact recurring user-reported response has not been supplied, so its original parser failure is not claimed as reproduced. Native Canvas instrumentation and storage instrumentation compile here but require a real Android target to execute. Current optical HUD readability, live recognition/solution accuracy and installation remain pending hardware acceptance.

## Engineering evidence

437 local behavioral cases passed: 407 Kotlin, 22 bundled KaTeX/DOM and 8 mocked key-helper cases. Exact arithmetic/construction tests are separate from model-recognition claims. APK package, signature, byte-matched local rendering assets and credential scan pass. Core camera/photo/input/key sources retain their pinned hashes.

Successful build: `python3 scripts/rebuild-offline-sdk.py` using real Kotlin/D8/AAPT2/zipalign/apksigner and qualified original Gradle resources/runtime. Full Gradle/lint and connected tests remain blocked in this sandbox; outside it use `./scripts/build.sh`. See [TEST_RESULTS.md](TEST_RESULTS.md) for checksums, artifact details and the distinction between automated and physical results.

## One-command connected-device inspection

From ordinary macOS Terminal, outside the agent sandbox:

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
python3 scripts/verify-rokid.py --install --screenshot
```

The script checks the supplied serial, reads model/API/ABI/display data, inspects package version, updates an absent/older APK with `-r` only, launches the app, checks its process and records its sanitized app logs. It saves a private actual screenshot when requested. A newer installed build is preserved. No permission bypass, uninstall, paid API request or extraction of keys/photos/audio/response receipts is performed. Screenshots can contain personal screen content and remain under ignored `evidence/private/`.

After exercising Settings → STEREOMETRY CHECK — OFFLINE and a real capture/analysis, preserve the current screen and collect again:

```bash
python3 scripts/verify-rokid.py --collect-only --screenshot
```

Each run prints an absolute `report.json` path. Every hardware claim is based on returned device data; screenshot capture is not optical readability, launch success is not a camera/AI pass, and unexercised hardware milestones remain BLOCKED. Six mocked helper tests pass via `python3 scripts/test-verify-rokid.py`; they do not establish device access.

### Actual installation restriction observed

The user-run2026-12-08 attempt reached the RG-glasses, but `adb install -r` returned `not allow package install!`. That run did not install0.7.0. Run `python3 scripts/verify-rokid.py --collect-only --screenshot` to inspect the existing build without another installation attempt. The helper now records display stderr and continues collection after a policy rejection;11 mocked tests pass. No official alternate installation path for this specific RG/iPhone configuration has yet been verified here; use a supported Hi Rokid/Toolbox app-management option if available. No firmware/security restriction bypass is implemented.
