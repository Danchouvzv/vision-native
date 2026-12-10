# Test results — diagram-first geometry 0.7.0 (16)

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

**437 executed application behavioral cases = 407 Kotlin + 22 Node + 8 Python.** Eight JUnit wrapper methods expose the Kotlin suites. Case counts are not JUnit method counts. Backend remains unchanged and unused; historical backend fixture passes are not counted here.

Evidence: `evidence/diagram-first-release-build.txt`, `diagram-first-renderer-tests.txt`, `diagram-first-key-tests.txt`, `diagram-first-*-apk-validation.txt`. The final APK also has explicit DEX checks for the new diagram-first HUD, conical frustum, solid schematics and private response replay.

## Real artifact

- Package `com.visionnative.glasses`, version0.7.0/code16, minSDK26/targetSDK34.
- `dist/vision-native-debug.apk`: **3,747,622 bytes**.
- SHA256: `e6dc1f0231c6e0969d8bf9d88f2639090eda23bf5e1a33950276b074fcfd2b31`.
- Original certificate SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc`, apksigner v2/v3 verification passes.
- Successful command: `python3 scripts/rebuild-offline-sdk.py`; actual Kotlin, D8, AAPT2, zipalign and original signing key using qualified original Gradle resources/runtime. Normal full build outside sandbox: `./scripts/build.sh`.
- Prior artifact retained locally: `dist/vision-native-0.6.2-backup.apk`.

## Limits of the evidence

A real on-device PARSING_MATH error was reported, but its response body was not supplied. This release does not claim to have replayed or proven the exact original failure. It preserves subsequent received math responses before parsing so they can be reopened locally, including after a future parser update. Earlier failed responses cannot be recovered retroactively.

Native panels now lead with DIAGRAM when the selected question has a validated scene; one forward selection opens STEPS, followed by ANSWER. Non-geometric answers still open normally. GeometryRequests supports exact constructions and explicitly unscaled solid topology without inventing dimensions or labels. Unknown topology, invalid references and contradictory givens do not justify an invented picture. Scene validation does not prove that the model recognized the photograph correctly.

All current-release physical checks remain **BLOCKED** here: installation/update retaining photos/key; native Canvas pixel appearance; real optical viewport; one-swipe navigation; photographed solid recognition; real solution/diagram consistency; malformed actual API response recovery; app-process interruption; voice/Listening regression. Android Canvas and MathReceiptStore instrumentation methods compile only. See [DIAGRAM_FIRST.md](DIAGRAM_FIRST.md) for the user verification sequence.
