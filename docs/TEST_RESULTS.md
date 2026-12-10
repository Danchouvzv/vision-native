# Test results — shared-gallery export preparation 0.7.1 (17)

## Executed automated checks

| Check | Status | Scope |
|---|---|---|
| Core/input/state, 32 | PASS — AUTOMATED TEST | JVM domain cases |
| Direct Responses/security, 36 | PASS — AUTOMATED TEST | mocked protocol, not live API |
| Mathematics/geometry, 99 | PASS — AUTOMATED TEST | local math and scene fixtures |
| Voice/context, 59 | PASS — AUTOMATED TEST | fixture context, no real microphone |
| Listening, 56 | PASS — AUTOMATED TEST | synthetic PCM/queue/session cases |
| Response recovery, 51 | PASS — AUTOMATED TEST | injected format/storage/UI callback failures |
| Exact constructions, 32 | PASS — AUTOMATED TEST | independent arithmetic and scene checks |
| Stereometry/diagram-first, 42 | PASS — AUTOMATED TEST | topology, labels, constraints, persistence, navigation and receipt codec |
| Local KaTeX/DOM, 22 | PASS — AUTOMATED TEST | actual bundled KaTeX; simulated DOM, not Android WebView |
| Key-helper, 8 | PASS — AUTOMATED TEST | mocked USB peer |
| Production + instrumentation source compilation | PASS — AUTOMATED TEST | JDK17/Kotlin1.9.24 against SDK34; instrumentation not executed |
| APK/package/signature/assets/no embedded credential scan | PASS — AUTOMATED TEST | three artifact verification scripts |
| Gradle/lint/connected tests | BLOCKED | existing sandbox restrictions; SDK build is not a Gradle or lint run |
| Actual device installation/HUD/current model analysis | BLOCKED | device access and fresh live credentials not available here |

**448 executed application behavioral cases = 418 Kotlin + 22 Node + 8 Python.** Nine JUnit wrapper methods expose the Kotlin suites. Case counts are not JUnit method counts. Backend remains unchanged and unused; historical backend fixture passes are not counted here.

Evidence: `evidence/phone-gallery-release-build.txt`, `phone-gallery-renderer-tests.txt`, `phone-gallery-key-tests.txt`, `phone-gallery-*-apk-validation.txt`. The final APK also has explicit DEX checks for the new diagram-first HUD, conical frustum, solid schematics and private response replay.

## Real artifact

- Package `com.visionnative.glasses`, version0.7.1/code17, minSDK26/targetSDK34.
- `dist/vision-native-debug.apk`: **3,755,814 bytes**.
- SHA256: `2344f337e0ca746911689cc947d3e6f867ddfb4b5d66960f220ee99983898b94`.
- Original certificate SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc`, apksigner v2/v3 verification passes.
- Successful command: `python3 scripts/rebuild-offline-sdk.py`; actual Kotlin, D8, AAPT2, zipalign and original signing key using qualified original Gradle resources/runtime. Normal full build outside sandbox: `./scripts/build.sh`.
- Prior artifact retained locally: `dist/vision-native-0.7.0-backup.apk`.

## Limits of the evidence

A real on-device PARSING_MATH error was reported, but its response body was not supplied. This release does not claim to have replayed or proven the exact original failure. It preserves subsequent received math responses before parsing so they can be reopened locally, including after a future parser update. Earlier failed responses cannot be recovered retroactively.

Native panels now lead with DIAGRAM when the selected question has a validated scene; one forward selection opens STEPS, followed by ANSWER. Non-geometric answers still open normally. GeometryRequests supports exact constructions and explicitly unscaled solid topology without inventing dimensions or labels. Unknown topology, invalid references and contradictory givens do not justify an invented picture. Scene validation does not prove that the model recognized the photograph correctly.

All current-release physical checks remain **BLOCKED** here: installation/update retaining photos/key; native Canvas pixel appearance; real optical viewport; one-swipe navigation; photographed solid recognition; real solution/diagram consistency; malformed actual API response recovery; app-process interruption; voice/Listening regression. Android Canvas and MathReceiptStore instrumentation methods compile only. See [DIAGRAM_FIRST.md](DIAGRAM_FIRST.md) for the user verification sequence.

## Shared-photo export-specific checks

| Check | Status | Evidence |
|---|---|---|
|11 publication/failure/status cases | PASS — AUTOMATED TEST | mocked destination; final SDK build log |
|3 new Android MediaStore tests | BLOCKED for execution | source compilation passes, no connected execution |
|Actual RG MediaStore write and Hi Rokid enumeration | BLOCKED | no device-side export was executed here |
|Actual image retained in iPhone Photos after private restart | BLOCKED | primary acceptance test must be run on RG/iPhone |

The original requested phone workflow is not marked complete. The implemented export publishes outside the private session; it does not establish that Hi Rokid can import these third-party JPEGs. No permanent app gallery was added, no restart deletion logic was changed, and no phone receipt is fabricated. See [PHONE_PHOTOS.md](PHONE_PHOTOS.md).
