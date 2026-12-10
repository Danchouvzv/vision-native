# Test results — math contract compatibility 0.5.2 (10)

## Executed checks

| Check | Status | Evidence |
|---|---|---|
| Core / input / confirmation, 32 cases | PASS — AUTOMATED TEST | `evidence/math-contract-release-build.txt` |
| Responses / keys / protocol, 36 cases | PASS — AUTOMATED TEST | same; mocked HTTP fixtures, no live API |
| Mathematics / geometry / navigation, 79 cases | PASS — AUTOMATED TEST | same; validated local scenes and structured fixtures |
| Voice / context, 59 cases | PASS — AUTOMATED TEST | same; no microphone execution |
| Listening, 56 cases | PASS — AUTOMATED TEST | same; synthetic PCM/files/context |
| Geometry recovery and contract compatibility, 40 cases | PASS — AUTOMATED TEST | same; deliberate context/disk/UI-callback failures |
| Bundled KaTeX / renderer DOM, 22 cases | PASS — AUTOMATED TEST | `evidence/math-contract-renderer-tests.txt`; real local KaTeX, simulated DOM, not Android WebView |
| Key provisioning helper, 8 cases | PASS — AUTOMATED TEST | `evidence/math-contract-key-tests.txt`; mocked peer, not USB |
| Production Android Kotlin + instrumentation source compilation | PASS — AUTOMATED TEST | `evidence/math-contract-release-build.txt`; instrumentation not executed |
| Signed APK / package / minSDK / offline assets / secret scan | PASS — AUTOMATED TEST | `evidence/math-contract-*-apk-validation.txt` |
| Camera / photos / input / vault / native geometry / recorder preservation | PASS — AUTOMATED TEST | exact source hashes; MathFormulaView intentionally changed |
| Gradle / lint / JUnit wrapper / connected instrumentation | BLOCKED | Existing sandbox Gradle restrictions; SDK build is not an AGP/lint run |
| Current APK on physical Rokid, authenticated model request | BLOCKED | ADB inaccessible here; fresh credential provisioned only by user |

**332 executed application behavioral checks: 302 Kotlin JVM + 22 Node renderer + 8 Python.** Six JUnit wrapper methods expose the suites for normal Gradle execution; counts are behavioral cases, not JUnit methods. Android instrumentation sources compile, but no connected tests ran. The unchanged legacy backend was not rerun; its earlier 37 fixture passes remain historical evidence in [0.5.0 results](TEST_RESULTS_0.5.0.md).

## Actual artifact

- Version 0.5.2 / versionCode10; `com.visionnative.glasses`, minSDK26 / targetSDK34.
- `dist/vision-native-debug.apk`: 3,628,838 bytes.
- SHA256: `9e4fab506670d18fe92ba062419114074c50c01b1f102abf167e2bf498125737`.
- Certificate SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc` (original debug identity; apksigner verified).
- Successful build: `python3 scripts/rebuild-offline-sdk.py`, real Kotlin / D8 / AAPT2 / zipalign / apksigner using qualified original Gradle resources/runtime. This is an incremental SDK build, not a clean Gradle build.
- Previous signed version retained locally as `dist/vision-native-0.5.1-backup.apk`.

## Device acceptance still needed

All these current-release device checks are **BLOCKED** until run on the physical glasses: install/launch; original photos/key retained; local math demo; four-tab touchpad navigation without skips; triangle/prism/pyramid/cylinder readability; real Capture → Geometry → Analyze confirmation → response; same photos retry after an actual API error; voice/Listening camera regression. The previously supplied unauthenticated connectivity proof is historical and does not prove current model access or a geometry answer.

The old generic error did not identify its origin. Code defects are corrected and recovery is automated-tested, but the cause of that exact on-device incident remains unconfirmed without logs. Use [GEOMETRY_RECOVERY.md](GEOMETRY_RECOVERY.md) for the device procedure and safe stage diagnostics.

## 0.5.2 additional evidence

The user reported a real-device `MATH_FORMAT / PARSING_MATH` error in0.5.1. This establishes the failure stage, not the rejected field or model response contents. The response body is not available here. The previous version did not resolve that reported parse failure.

Code inspection found API-schema/local-validation mismatches: step IDs had no schema rule requiring1-based sequential numbering, while the client rejected gaps/zero-based IDs; partial/unreadable output without warning text was rejected despite being schema-valid; API schema omitted local string/count budgets. The client now normalizes unique nonnegative step IDs in received array order, adds an explicit local readability warning when needed, and includes supported pattern/minItems/maxItems/minimum constraints in the math request. Dangerous content, duplicate/negative step IDs, missing/unknown fields, wrong versions and malformed JSON still fail validation. Safe `reason` and app-owned field path identify remaining failures; no model text/key is included in these diagnostics.

Ten new local cases cover those mismatches, exact safe field errors and the complete mocked Responses HTTP → math parser pipeline. The user-specific failure has not been replayed because its body is unavailable. Current device/authenticated API acceptance remains **BLOCKED**, not a claimed pass.
