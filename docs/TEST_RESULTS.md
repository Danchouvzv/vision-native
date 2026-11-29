# Test results — English Listening 0.5.0 (8)

## Executed automated checks

| Check | Status | Scope / evidence |
|---|---|---|
| Existing core/input/confirmation | PASS — AUTOMATED TEST | 32 executable JVM cases |
| Existing Responses/key/protocol | PASS — AUTOMATED TEST | 36 JVM cases, no live API |
| Existing mathematics/geometry/navigation | PASS — AUTOMATED TEST | 79 JVM cases |
| Existing voice/context | PASS — AUTOMATED TEST | 59 JVM cases, local fixtures |
| New English Listening | PASS — AUTOMATED TEST | 56 JVM cases, `evidence/listening-sdk-build.txt` |
| Offline KaTeX regression | PASS — AUTOMATED TEST | 19 Node renderer/DOM cases, `evidence/listening-renderer-regression.txt`; not Android WebView |
| Private USB key-helper regression | PASS — AUTOMATED TEST | 8 mocked-peer Python cases, `evidence/listening-key-regression.txt`; not physical USB |
| Unused legacy backend regression | PASS — AUTOMATED TEST | 37 existing Node fixture cases, `evidence/listening-backend-regression.txt`; not a Listening server or live model |
| Production Android Kotlin compilation | PASS — AUTOMATED TEST | Clean JDK17/Kotlin1.9.24/SDK34 compilation in final SDK build |
| Android instrumentation source compilation | PASS — AUTOMATED TEST | 22 methods compile: earlier16 plus6 Listening storage/JPEG/recovery cases; execution not performed |
| Actual APK package/version/signature | PASS — AUTOMATED TEST | `evidence/listening-sdk-build.txt`, `listening-apk-validation.txt`, `listening-voice-apk-validation.txt`, `dist/apk-*.txt` |
| Main menu/architecture/source preservation | PASS — AUTOMATED TEST | No main-menu Listening; Subjects → English route; no backend endpoints in personal APK. Exact hashes in `listening-preserved-*.json`; CredentialVault/backend unchanged |
| Bundled math/credential/audio scan | PASS — AUTOMATED TEST | Offline assets unchanged; no embedded key-shaped tokens, WAV/PCM/private signing material |
| Full Gradle / lint / JUnit wrapper run | BLOCKED | Wrapper cannot access protected Gradle ZIP lock in sandbox, `evidence/listening-gradle-attempt.txt`; SDK packaging is not Gradle/lint execution |
| Connected Android tests / microphone / live API | BLOCKED | Physical device and fresh live credential not available here |

**289 application behavioral checks passed:262 Kotlin JVM +19 Node KaTeX +8 Python helper.** An additional37 unchanged legacy-backend fixture tests pass separately (**326 executed cases across all suites**). The JVM cases are exposed through5 JUnit wrappers for normal Gradle execution; these are not262 JUnit methods. Instrumentation compilation/artifact assertions are not included in the behavioral count. Earlier voice results: [TEST_RESULTS_0.4.0.md](TEST_RESULTS_0.4.0.md).

The56 new cases cover nested navigation and non-math English compatibility, independent capture return, unique sessions, chunk/rate/PCM bounds, chronological append/completion, no duplicate/changed overwrite, missing-segment/completeness gates, actual blank recognition/uncertainty, verbatim punctuation, persisted delayed retries/manual reset/five-attempt bound, photo/transcript preservation, codecs/restart/version/unknown fields, exact evidence/undefined segment/wrong session/unsupported/empty feedback rejection, history and currently viewed feedback, complete request context, no upload on missing attempts/pending audio, WAV header/short tails/checkpoints, partial/orphan repair, invalid-file retention, no-overwrite and continuation, actual120-file synthetic40-minute backup/recovery, all120 segments in an outgoing context, recording limit and selected-session restoration.

**Synthetic40-minute test details:**120 temporary WAV files contain640000 PCM bytes each at16000Hz mono16-bit;76,800,000 PCM bytes total, representing2,400 seconds. Files are reopened/recovered and the session codec is checked, then fixtures are deleted. This does not run a microphone for40 minutes, measure sound continuity, use speech recognition or establish battery/thermal behavior.

## Actual deliverable

- Project: `/Users/mac/Documents/Vision Native/vision-native-apk`.
- APK: `dist/vision-native-debug.apk`, **3,608,358 bytes**.
- Version: **0.5.0 / versionCode8**, applicationId `com.visionnative.glasses`, minSDK26 / targetSDK34.
- SHA256: `fa71b75beedf1292b6ad3807f58df1faa2ca15c7a593fdc25ca5372aba97255f`.
- Original debug signer SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc`, verified by apksigner; v2/v3.
- Actual successful command: `python3 scripts/rebuild-offline-sdk.py`. Clean application Kotlin + D8 + AAPT2 + zipalign + original-key signing against qualified original Gradle resources/runtime DEX. No new library/resource/manifest permission was needed for Listening.
- Normal Terminal clean build: `./scripts/build.sh`. Current sandbox did not complete Gradle/lint/connected tests. The earlier0.4.0 debug APK is retained at `dist/vision-native-debug-0.4.0.apk`.
- Final architecture: direct OpenAI, existing Keystore credential. Legacy backend directory is unchanged/unused; no Railway/Render/local-server dependency or fake endpoint was introduced.

## Physical and real-API acceptance

| Milestone | Status for0.5.0 | Needed evidence |
|---|---|---|
| Signed update installs, launches, retains photos/key | BLOCKED | User-run normal Terminal install -r / launch |
| Main → Subjects → English → Listening, no main-menu item | PASS — AUTOMATED TEST for route | Actual HUD/touchpad visibility still BLOCKED |
| Actual microphone permission/signal/supported rate | BLOCKED | Explicit2-second diagnostic with captured duration/bytes/nonzero signal/deletion |
| One continuous30–40-minute capture on RG-glasses | BLOCKED | Reference recording, rollover continuity, heat/battery/disk/backlog test; synthetic duration is not a pass |
| Real English gpt-transcribe output | BLOCKED | Actual authenticated API transcript compared with reference speech |
| Temporary network loss and resumed file transcription | PASS — AUTOMATED TEST for queue/files | On-device/API recovery still BLOCKED |
| Full transcript ordering and retained state after photos/restart | PASS — AUTOMATED TEST | Physical lifecycle/camera qualification still BLOCKED |
| Real question-image + attempted-answer feedback | BLOCKED | Explicit confirm, real API result, image interpretation and verified evidence quotations |
| Selected-feedback contextual follow-up | PASS — AUTOMATED TEST | Live utterance/API/HUD qualification still BLOCKED |
| Review/continue/new/delete sessions | PASS — AUTOMATED TEST for storage | Device UI/deletion isolation still BLOCKED |
| Camera/gallery/retake/math/geometry/voice/input regression | PASS — AUTOMATED TEST / preserved source | New-build hardware regression still BLOCKED |
| Native OpenAI internet transport | PASS — REAL DEVICE (earlier user report only) | RG-glasses API32 WIFI/DNS/TLS/unauthenticated401/872ms; does not establish Listening/audio/authenticated success |

No live microphone/audio/API/device success is claimed. No previously disclosed API key was used by this agent. No raw recording, transcript or credential was logged/published. API response accuracy and device microphone availability cannot be inferred from a valid APK. Follow the short-first sequence in [LISTENING.md](LISTENING.md#physical-device-checkpoint).
