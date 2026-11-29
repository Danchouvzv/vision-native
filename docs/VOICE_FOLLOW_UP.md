# Contextual voice tutor — 0.4.0 / versionCode7

## What is implemented

ASK BY VOICE is available on the ordinary native answer screen and the mathematics panel. The four existing math tabs remain first; ASK BY VOICE and SESSION HISTORY follow them in touchpad selection order, before the remaining step/navigation controls. The mathematical panel also keeps visible tutor-action labels. Navigation still uses the existing InputRouter, NavigationGate and SWIPE FILTER; no new physical gestures or Camera2 shutter mappings were introduced.

The foreground Activity owns speech/recording resources. Flow:

`ANSWER READY → TAP TO SPEAK → LISTENING → PROCESSING AUDIO → TRANSCRIPT READY / WAITING FOR CONFIRMATION → SEND → AI THINKING → FOLLOW-UP ANSWER`

Empty/invalid speech, permission denial, interruption and bounded API failures go to an explicit retry screen. A transcript is never submitted to the tutor automatically. The confirmation screen initially selects **CANCEL — DO NOT SEND**; swipe to read the text if needed, tap to enter action selection, swipe once to **SEND — ASK AI**, then tap. A failed follow-up keeps the transcript for REVIEW TRANSCRIPT / RETRY SEND, with another explicit confirmation. There are no automatic analysis retries or unlimited background requests.

## Recognition and recording

The app requests the normal **RECORD_AUDIO** permission only after the user taps to speak or explicitly runs a microphone test. The manifest adds speech-service package visibility and an optional microphone feature; camera/storage/key permissions are unchanged. There is no microphone foreground/background service, continuous listener or Rokid proprietary voice-assistant integration.

AUTO selects an available Android on-device recognizer first (API31+), then a system SpeechRecognizer. Availability does not establish reliability or installed language support. Choose ru-RU, kk-KZ or en-US for the system recognizer; AUTO uses its device/default language behavior rather than claiming automatic multilingual detection. On-device mode requests offline recognition. A system recognizer may use its configured provider/network. Language/service failures show a retry/fallback message instead of silently restarting recording.

When recognition is unavailable, or OPENAI AUDIO is explicitly enabled, AudioRecord records a short **mono PCM16 WAV** and sends it directly to `https://api.openai.com/v1/audio/transcriptions`, **model `gpt-transcribe`**, using the existing encrypted key. The current endpoint/model/WAV contract was checked in the official documentation. No translation endpoint is used, no output language is forced, and transcript text is preserved for confirmation. Actual Kazakh/Russian/English recognition quality and API-project access remain unverified here.

The recorder tries 16000, 48000 and 44100 Hz with documented VOICE_RECOGNITION/MIC sources, checking initialization and actual recording state. The diagnostic screen reports buffer support separately from capture. Recording is capped at 25 seconds; system recognition has a 30-second deadline. STOP / TRANSCRIBE ends recording explicitly. Cancel, Activity pause/destroy, timeout/error and process restart cleanup close resources and remove app-owned temporary WAV files. A partial/no-signal recording is not reported as successful speech. A recording-file cleanup failure can be retried from diagnostics. Flash secure erasure or provider-side audio retention is not claimed.

OpenAI audio mode uploads the short recording for transcription before transcript confirmation; this is disclosed on the voice-ready screen. Confirmation controls the separate tutor request. Transcription HTTP timeout is45s / workflow55s. Follow-up HTTP timeout is150s / workflow180s. Network calls keep cancellation active while reading responses, disable redirects/automatic retries, and use platform TLS. 401,403,429, quota/billing, unavailable transcription model, oversized audio, DNS/TLS, timeout and invalid/empty response errors are categorized. There is no backend or extra key.

## Context and persistence

`ConversationSession` stores a UUID, subject/submode, photo metadata pointing to the actual app-private originals, original saved answer/structured solution, requested model, original response ID, and up to12 successful `FollowUpTurn` records. Each turn contains its selected zero-based exercise index, parent turn, confirmed transcript, structured answer, requested model, actual response ID and separately available transcription/response usage.

`ConversationStore` writes an atomic bounded JSON file under `noBackupFilesDir`. Loading uses strict JSON/closed fields, validates every turn/diagram and verifies that the original saved answer and ordered photos still match the current PhotoStore session. The selected exercise and viewed turn are also restored from app-private preferences bound to the session UUID. A failed/mismatched/corrupt conversation does not prevent photo capture or overwrite an original solution. Successfully replacing/deleting photos, restarting the photo session or analyzing anew invalidates the old conversation binding. Failed photo replacement preserves the old session.

The original PhotoStore answer is never overwritten by a follow-up. Adding a turn atomically writes a new conversation before exposing it in the UI. A brief noncancellable disk commit prevents navigation/mutation halfway through saving; API work remains cancellable. Unconfirmed drafts are intentionally not persisted across process death. Stale temporary audio is cleaned on startup. A failed API request creates no history entry and preserves originals; retry is manual.

### Local replay instead of remote dependency

Existing image analysis uses `store:false`, so its response ID is not assumed to have reusable server-side context. Follow-ups therefore use documented manual context management with `store:false`, rather than relying on `previous_response_id`. IDs are retained as metadata, not treated as proof of available remote state. Expired/unavailable IDs cannot lose the local problem context or cause an automatic paid retry.

Each request includes only the selected mathematical question's recognized statement, givens, steps, formulas and diagram, the currently viewed answer and diagram version, and the selected branch's recent ancestry. Other exercises and future/unrelated branches are excluded. At most6 recent ancestor turns / approximately180k characters of ancestry are included; an omitted-history count is explicit. The current diagram is retained separately even if its creation turn is older. Ambiguous references to omitted turns must be clarified rather than guessed. The prompt explicitly binds “this problem” and “step two” to the selected exercise and currently viewed solution.

For older GENERAL answers, the existing application saved plain answer text rather than a recognized-question schema. That actual answer is replayed as context. If the original condition or a visual detail is missing/ambiguous, the tutor must request review, not invent it. The user can explicitly attach the saved photographs, without recapturing them. Mathematical multi-exercise selection is precise through the structured question index; GENERAL answers may require naming the exercise in speech or reattaching its saved page.

No photos are resent by default. **ATTACH ALL N ORIGINAL PHOTOS** is a separate toggle on the transcript-confirmation screen, initiallyfalse. Only SEND then attaches the existing sampled JPEG copies, preserving original files; this reuses the established sequential upload path. The app never makes a second automatic call to inspect or repair a result.

## Follow-up format and diagrams

The Responses API receives a dedicated strict `vision_native_follow_up_v1` JSON schema, exported as [follow-up-schema-v1.json](follow-up-schema-v1.json). It separates explanation/plain answer, kind (explanation/correction/alternative/hint/diagram_update), exact question index, visual-review requirement/reason and optional mathematics document. A mathematical document contains exactly one question with the original question number and uses the existing LaTeX/geometry contract. Raw JSON/LaTeX is not shown as a normal response. Unknown fields, malformed JSON, wrong exercise, invalid diagrams and unsupported content fail without modifying the original answer.

The tutor prompt requires concise explanations, requested language, justified recalculation/corrections, correct units, specific acknowledgement of an earlier mistake, and hints that do not disclose the complete answer. It does not promise mathematical correctness. Only an explicit drawing request should produce kind:diagram_update and a full validated geometry scene. Other answer kinds cannot silently include a replacement scene.

Each revised diagram lives in its own successful follow-up. **ORIGINAL ANSWER / DIAGRAM**, **PREVIOUS ANSWER**, **NEXT ANSWER** and **SESSION HISTORY** allow switching versions. The DIAGRAM caption identifies the original/revised version. An explanation without a new diagram can display the original or most recent revised diagram from its selected branch, without replacing it. Scene references, finite coordinates, bounds, right angles, constraints and complexity use the existing GeometryValidation. A failed/invalid revised scene is rejected, keeping earlier versions.

The mathematical renderer and native Canvas remain entirely local after the response. Parsed answers are cached. PROBLEM shows actual response-token data and separately available transcription usage. Absent usage is explicitly unavailable; system recognition does not invent OpenAI tokens. Cost estimates remain dated/limited as documented for the existing mathematical engine.

## Controls and physical acceptance

Install in normal macOS Terminal:

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
adb -s 1906092626100848 install -r dist/vision-native-debug.apk
adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity
```

Do not uninstall to update: that would delete local photos and credentials. No new key provisioning is needed if the existing key is valid and readable.

1. **Settings → MICROPHONE DIAGNOSTICS → TEST MICROPHONE — 2 SECONDS / DELETE**. Grant RECORD_AUDIO, then tap the test again. Speak during the visible microphone indicator. Record the actual sample rate, captured bytes/duration, nonzero signal and deletion result. A buffer-size listing alone is not a capture pass.
2. Inspect Recognition service / On-device service. These are availability checks, not speech tests. Do not assume Hi Rokid's assistant exposes a third-party route.
3. Obtain a real structured geometry answer from captured photos. Select its intended question (PREVIOUS/NEXT QUESTION if needed); open STEPS and note the exact second step. Return to ANSWER.
4. Swipe to **ASK BY VOICE** (after the four math tabs), tap; choose speech language if needed, then **TAP TO SPEAK**. Say “Explain the second step”, then STOP / TRANSCRIBE. The system recognizer may complete a phrase itself. Check the recognized text.
5. Confirm that no tutor question was sent yet. Swipe to read the full transcript, then tap to enter actions. CANCEL is selected initially; swipe to SEND and tap. Require a real API response explaining that exact exercise/step without recapture or default photo upload.
6. Ask in Russian and Kazakh; compare transcript and answer language. If system recognition is missing/fails, Retry Voice → OPENAI AUDIO: ON → TAP TO SPEAK. This tests actual WAV capture, direct transcription and confirmation separately.
7. Ask “Draw the height from vertex A” only for a well-defined figure. Verify mathematical correctness against an independent reference, labels/perpendicular marker and version caption. Switch to ORIGINAL and back to the revised follow-up. A local fixture pass is not an AI construction pass.
8. Cancel while listening/transcribing/thinking; leave/pause the app while recording. Require mic shutdown, no frozen loading state, temporary-file removal and original photos/answers intact. Test denied permission, unavailable language, offline mode, timeout, invalid response and explicit retry.
9. Force-close/reopen the app normally, open LAST RESULT / SESSION HISTORY and verify question/branch/version restoration. Re-run camera, gallery, retake/delete, subjects, offline LaTeX/Canvas and one-swipe navigation regressions.
10. SESSION HISTORY → DELETE CONVERSATION / AUDIO → CONFIRM deletes follow-ups/temporary audio, retaining original answer/photos/key. Main-menu confirmed RESTART SESSION clears the photo session too.

Safe diagnostics (run on your Mac, not inside this sandbox):

```bash
./scripts/collect-voice-diagnostics.sh
# Outside the restricted environment, with a connected device/emulator:
./gradlew connectedDebugAndroidTest
```

The diagnostic script collects package/permission metadata and existing safe app logs; it does not pull audio, private photo/answer files or the key. Keep reports private; screenshots can contain your exercise text.

## Verification status and implementation map

- **PASS — AUTOMATED TEST:** 59 new executable JVM voice/context cases, including permission/service route policy, cancellation/confirmation, multilingual transcripts, WAV headers/limits, real temporary-file cleanup, transcript/API errors/usage, exact exercise/step replay, immutable originals, revised geometry, restart codec, history bounds/branches, remote-ID independence and touchpad state transitions. These use local fixtures, not real speech or AI.
- **PASS — AUTOMATED TEST:** all147 previous Kotlin cases,19 offline KaTeX cases and8 mocked USB-helper cases. Total233 behavioral cases.
- **PASS — AUTOMATED TEST:** production Kotlin and16 Android instrumentation methods compile. The5 new instrumentation methods cover isolated atomic conversation storage/deletion, temporary-file boundaries and declared microphone permission; they were not executed.
- **BLOCKED:** actual RG-glasses microphone capture, speech service behavior, live OpenAI transcription/follow-up, optical navigation and mathematically correct AI diagram corrections. Sandbox ADB is unavailable and no fresh live credential was supplied. The earlier user-reported native Wi-Fi/DNS/TLS/HTTP401 result proves only unauthenticated transport.

New production files are in `voice/`: Conversation, ConversationStore, FollowUpProtocol, AudioProtocol, AudioFiles, WaveRecorder and VoiceCapture. Integration changes: SessionViewModel, StateMachine, MainActivity, MathResultPanel/MathPrompts, bounded strict-JSON helper in MathContract, OpenAiClient, manifest and version configuration. Source hashes verify unchanged CameraController, PhotoStore, InputRouter/NavigationGate, CredentialVault, MathFormulaView and GeometryDiagramView. No backend/new dependency/key is introduced.

The real signed APK is built with `python3 scripts/rebuild-offline-sdk.py` using the cached Kotlin compiler, D8, AAPT2, zipalign and the original debug keystore. The script now explicitly synchronizes the added public RECORD_AUDIO permission, optional microphone feature and speech-service query into the linked manifest, retaining original resources/merged application attributes. It refuses unrelated new permissions. Full Gradle/lint/JUnit execution is blocked by the sandbox's Gradle lock restriction; normal Terminal build remains `./scripts/build.sh`. Packaging is not proof of hardware operation.

Official references checked: [recorded speech / gpt-transcribe and WAV](https://developers.openai.com/api/docs/guides/speech-to-text.md), [manual conversation state](https://developers.openai.com/api/docs/guides/conversation-state.md), [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer). The supplied code uses documented Android APIs; model/service availability must still be verified with the user's device/project.
