# Test results — contextual voice tutor 0.4.0 (7)

## Executed automated checks

| Check | Status | Evidence / exact scope |
|---|---|---|
| Existing domain/input/confirmation | PASS — AUTOMATED TEST | 32 executable JVM cases |
| Existing direct Responses/key/protocol | PASS — AUTOMATED TEST | 36 executable JVM cases, no live API |
| Existing mathematics/geometry/navigation | PASS — AUTOMATED TEST | 79 executable JVM cases |
| New voice/context | PASS — AUTOMATED TEST | 59 executable JVM cases, local fixtures, `evidence/voice-sdk-build.txt` |
| Offline KaTeX and DOM contract | PASS — AUTOMATED TEST | 19 actual local renderer/DOM cases, `evidence/voice-math-regression.txt`; not Android WebView |
| USB key helper | PASS — AUTOMATED TEST | 8 mocked-peer Python cases, `evidence/voice-key-regression.txt`; not physical USB |
| Production Kotlin compilation | PASS — AUTOMATED TEST | Clean cached compiler/JDK17/SDK34/AAR compilation in final SDK build |
| Android instrumentation source compilation | PASS — AUTOMATED TEST | 16 methods compile: 4 PhotoStore, 4 Keystore, 3 Canvas, 5 conversation storage/manifest; not executed |
| Actual signed APK/version/package/manifest | PASS — AUTOMATED TEST | `evidence/voice-sdk-build.txt`, `voice-apk-validation.txt`, `voice-packaged-manifest.txt`, `dist/apk-*.txt` |
| Camera/storage/input/vault/math/Canvas preserved | PASS — AUTOMATED TEST | Exact6 source hashes match `evidence/voice-preserved-before.json` / `voice-preserved-after.json` |
| Offline math assets and credential/audio scan | PASS — AUTOMATED TEST | All66 math assets unchanged; no embedded WAV or credential-shaped token |
| Full Gradle / lint / JUnit wrapper run | BLOCKED | Current wrapper fails on prohibited Gradle ZIP lock, `evidence/voice-gradle-attempt.txt`; no Gradle success inferred from SDK packaging |
| Connected Android instrumentation | BLOCKED | Physical/emulator execution unavailable in sandbox; source compilation is not execution |

**233 behavioral cases passed: 206 Kotlin JVM +19 Node +8 Python.** The Kotlin cases are individually named assertions grouped under4 JUnit wrappers for normal Gradle execution. These are not233 JUnit methods. Instrumentation method compilation and packaging checks are not added to this behavioral count. Older mathematics report: [TEST_RESULTS_0.3.0.md](TEST_RESULTS_0.3.0.md).

The59 new cases cover microphone permission/service routing policy, on-device/system/WAV preference, no submission while listening/transcribing, empty/oversized/control-character transcripts, Kazakh/Russian/English transcript preservation, explicit one-time confirmation, cancellation/retry, actual local WAV-header/file-cleanup fixtures, transcription endpoint/model/error/usage parsing, exact selected exercise/step context, no default photo resend, explicit image reattachment, structured plain/math/hint/correction results, valid/invalid/undeclared revised diagrams, visual uncertainty, original preservation, process-restart codec, session binding, branch isolation, bounded history, diagram retention across omitted old turns, expired remote-ID independence, unknown schema fields and state/touchpad transitions.

## Actual artifact

- Project: `/Users/mac/Documents/Vision Native/vision-native-apk`.
- APK: `dist/vision-native-debug.apk`, **3,542,822 bytes**.
- Version: **0.4.0 / versionCode7**, applicationId `com.visionnative.glasses`, minSDK26 / targetSDK34.
- APK SHA256: `80f484b7ca6d4fb47be5a71cd2f46035af10d3940029a5838680dbd6c153efdd`.
- Original signer SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc`, v2/v3 verified.
- Successful build command: `python3 scripts/rebuild-offline-sdk.py`. Kotlin compiler, D8, AAPT2, zipalign and apksigner created a real update APK using original Gradle resources/runtime DEX and original debug key. New public voice manifest declarations are explicitly synchronized and verified in binary manifest.
- Full normal-Terminal build remains `./scripts/build.sh`. This sandbox did not complete Gradle/lint/JUnit/connected tests.
- The previous0.3.0 debug APK is retained at `dist/vision-native-debug-0.3.0.apk`. Update is signed with the existing debug identity, not an invented production release credential.

## Required separate results

| Requested milestone | Result |
|---|---|
| 1. Automated tests | PASS — AUTOMATED TEST:233 behavioral cases, compilation and verified APK |
| 2. Actual RG-glasses microphone capture | BLOCKED: run explicit2-second AudioRecord diagnostic; no ADB/mic access here |
| 3. Speech recognition | BLOCKED: no real recognizer utterance or live OpenAI transcription performed |
| 4. Follow-up context | PASS — AUTOMATED TEST: selected exercise/step/history/branch/local replay; real API/device flow BLOCKED |
| 5. Geometry corrections | PASS — AUTOMATED TEST: valid altitude/right angle, invalid scene rejection, immutable original/new version; actual AI construction/Canvas on glasses BLOCKED |
| 6. Remaining limitations | Hardware/optical/permission/provider/language/API-project qualification; bounded context/drafts; see VOICE_FOLLOW_UP and KNOWN_LIMITATIONS |

## Physical-device acceptance checklist

| Requirement | Status for0.4.0 | Needed evidence |
|---|---|---|
| APK installs and launches | BLOCKED | User-run install -r / launch |
| Camera, first/second/third JPEG, gallery, retake/delete/restart | BLOCKED | Existing source preserved; new-build physical regression |
| Subjects, selected model and encrypted key survive update | BLOCKED | Physical launch and persisted settings/key status |
| Native OpenAI transport | PASS — REAL DEVICE (earlier user report) | RG-glasses API32 WIFI, DNS/TLS and unauthenticated HTTP401/872ms; does not establish new voice/API success |
| RECORD_AUDIO prompt and AudioRecord microphone signal | BLOCKED | Actual diagnostic sample rate/duration/bytes/nonzero signal/deletion result |
| System/on-device speech recognition and ru/kk/en | BLOCKED | Recognized actual utterances and installed service/language behavior |
| Direct short-WAV gpt-transcribe | BLOCKED | Actual transcript or categorized error using user's valid key |
| Transcript shown fully; explicit SEND/cancel | PASS — AUTOMATED TEST for gate | Physical scrolling/action behavior still BLOCKED |
| Exact geometry second-step voice explanation | BLOCKED | Capture → real answer → select question → ASK BY VOICE → transcript → SEND → actual contextual answer |
| Original/revised scene/history switching | PASS — AUTOMATED TEST for storage/validation | Correct AI geometry and optical rendering still BLOCKED |
| Cancellation/pause/timeout/file cleanup on device | BLOCKED | Observe mic shutdown, retained originals and no frozen status |
| One swipe/one selection, LaTeX/Canvas regressions | BLOCKED | Actual Rokid touchpad/optical viewport test |

No microphone, service availability, language support, transcription or tutor response is claimed from fixtures. No fresh live credential was available to this agent, and no previously disclosed key was reused. No raw audio/transcript/key was logged or built into the APK. The diagnostic script is supplied for normal Terminal but was not run against ADB here.

Follow [VOICE_FOLLOW_UP.md](VOICE_FOLLOW_UP.md#controls-and-physical-acceptance) for the exact primary test and safe diagnostics. The earlier local KaTeX headless-preview limitation remains unrelated to microphone proof; no new screenshot/device observation is invented.
