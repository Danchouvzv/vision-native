# Test results — geometry recovery 0.5.1 (9)

## Executed checks

| Check | Status | Evidence |
|---|---|---|
| Core / input / confirmation, 32 cases | PASS — AUTOMATED TEST | `evidence/geometry-release-build.txt` |
| Responses / keys / protocol, 36 cases | PASS — AUTOMATED TEST | same; mocked HTTP fixtures, no live API |
| Mathematics / geometry / navigation, 79 cases | PASS — AUTOMATED TEST | same; validated local scenes and structured fixtures |
| Voice / context, 59 cases | PASS — AUTOMATED TEST | same; no microphone execution |
| Listening, 56 cases | PASS — AUTOMATED TEST | same; synthetic PCM/files/context |
| New geometry recovery, 30 cases | PASS — AUTOMATED TEST | same; deliberate context/disk/UI-callback failures |
| Bundled KaTeX / renderer DOM, 22 cases | PASS — AUTOMATED TEST | `evidence/geometry-renderer-tests.txt`; real local KaTeX, simulated DOM, not Android WebView |
| Key provisioning helper, 8 cases | PASS — AUTOMATED TEST | `evidence/geometry-provision-tests.txt`; mocked peer, not USB |
| Production Android Kotlin + instrumentation source compilation | PASS — AUTOMATED TEST | `evidence/geometry-release-build.txt`; instrumentation not executed |
| Signed APK / package / minSDK / offline assets / secret scan | PASS — AUTOMATED TEST | `evidence/geometry-*-apk-validation.txt` |
| Camera / photos / input / vault / native geometry / recorder preservation | PASS — AUTOMATED TEST | exact source hashes; MathFormulaView intentionally changed |
| Gradle / lint / JUnit wrapper / connected instrumentation | BLOCKED | Existing sandbox Gradle restrictions; SDK build is not an AGP/lint run |
| Current APK on physical Rokid, authenticated model request | BLOCKED | ADB inaccessible here; fresh credential provisioned only by user |

**322 executed application behavioral checks: 292 Kotlin JVM + 22 Node renderer + 8 Python.** Six JUnit wrapper methods expose the suites for normal Gradle execution; counts are behavioral cases, not JUnit methods. Android instrumentation sources compile, but no connected tests ran. The unchanged legacy backend was not rerun; its earlier 37 fixture passes remain historical evidence in [0.5.0 results](TEST_RESULTS_0.5.0.md).

## Actual artifact

- Version 0.5.1 / versionCode9; `com.visionnative.glasses`, minSDK26 / targetSDK34.
- `dist/vision-native-debug.apk`: 3,620,646 bytes.
- SHA256: `72d2e154ca1bfa1c121d4f27eed4fc82631bf074fac6952c9188fc2181aba0c2`.
- Certificate SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc` (original debug identity; apksigner verified).
- Successful build: `python3 scripts/rebuild-offline-sdk.py`, real Kotlin / D8 / AAPT2 / zipalign / apksigner using qualified original Gradle resources/runtime. This is an incremental SDK build, not a clean Gradle build.
- Previous signed version retained locally as `dist/vision-native-0.5.0-backup.apk`.

## Device acceptance still needed

All these current-release device checks are **BLOCKED** until run on the physical glasses: install/launch; original photos/key retained; local math demo; four-tab touchpad navigation without skips; triangle/prism/pyramid/cylinder readability; real Capture → Geometry → Analyze confirmation → response; same photos retry after an actual API error; voice/Listening camera regression. The previously supplied unauthenticated connectivity proof is historical and does not prove current model access or a geometry answer.

The old generic error did not identify its origin. Code defects are corrected and recovery is automated-tested, but the cause of that exact on-device incident remains unconfirmed without logs. Use [GEOMETRY_RECOVERY.md](GEOMETRY_RECOVERY.md) for the device procedure and safe stage diagnostics.
