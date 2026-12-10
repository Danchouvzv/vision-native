# English Listening — 0.8.0 live screen

Subjects → English → Listening now opens one live screen:

* **Top:** `● REC 3:42` timer (or idle duration), mic level `MIC [####....]`, `TEXT done/parts`, `PHOTOS n/6`, last status.
* **Middle:** the newest recognized text (running text, auto-scrolls; ~20 s delay per part).
* **Bottom, fixed tiles:** idle — `● REC` · `PHOTO n/6` · `TEXT` · `MORE`; recording — `STOP` · `PHOTO n/6` · `TEXT`. Swipe moves between tiles, tap opens; the selected tile is inverted (filled).
* While recording the **PHOTO** tile is selected by default, so a stray tap snaps the task sheet instead of ending the recording. Task photos can be taken **while recording continues**; the camera returns to the live screen.
* BACK on the live screen stops recording; BACK on TEXT/other sub-screens returns to the live screen and keeps recording.
* **MORE** holds answers + feedback, delete last photo, transcription status/retry, sessions, key settings and microphone tests.

Device checks still needed: mic + camera at the same time on RG glasses, and that the camera-permission prompt is granted once before an exam (the prompt pauses the app, which stops recording).

# English Listening — personal MVP 0.5.0 (8)

## Scope and navigation

The feature is available only through **Main Menu → SUBJECTS → ENGLISH → LISTENING**. No Listening item was added to the main menu. Inspection found GENERAL/MATHEMATICS/GEOMETRY in the previous subject enum, with English exercises handled by GENERAL. The new English submenu retains that existing photo-analysis behavior as **PHOTO PRACTICE — EXISTING FLOW**, using the original general-subject prompt and direct API path. Mathematics, geometry, ordinary gallery and voice follow-up remain available.

The final architecture follows the user's latest personal-MVP decision: **Rokid → OpenAI directly**, using the existing encrypted OpenAI key and fixed HTTPS client. No Railway/Render, local Mac server, Backend URL, second key or deployment is required. The older backend directory remains unchanged and unused by this feature. It can be reconsidered separately if the app is distributed; no Listening server or fabricated endpoint was left in this build.

## Workflow on glasses

1. Open Subjects → English → Listening. The last selected session is restored; new sessions have their own UUID.
2. Select **START / CONTINUE RECORDING**, grant normal microphone permission if needed, then select Start again. This explicitly consents to recording and sending ready audio parts for transcription while this section is active.
3. The screen shows a persistent recording indicator, captured duration, actual PCM peak level, saved WAV count and pending transcription count. Duration is calculated from captured sample bytes, not an invented elapsed-audio value. A zero peak is signal information, not proof of speech.
4. Keep the app visible. Select **STOP RECORDING / FINALIZE** or Back to stop. Leaving/pausing the app also stops and seals the recorded tail. Recording never starts automatically on launch, resume or network reconnection.
5. **TRANSCRIPTION STATUS** shows pending/failed parts. **TRANSCRIBE SAVED AUDIO / RETRY** uses the retained WAV files after stop, network recovery, error or process restart; completed parts are skipped.
6. **VIEW TRANSCRIPT** displays five chronological segments per page. Swipe reads; tap switches to action selection for previous/next page or Back. Pending/error/uncertainty labels are UI metadata, not words inserted into transcript data.
7. **CAPTURE QUESTIONS** reuses the existing Camera2 permission/preview/shutter flow. Save up to6 valid JPEGs in this Listening session. Taking another question photo does not clear audio, transcript, attempts or feedback. Delete Last Question allows replacement by recapturing. Existing ordinary-session gallery/retake remain unchanged.
8. Open **REVIEW PRACTICE ANSWERS → ADD ATTEMPT BY VOICE**. Dictate your own answers (for example, “Question one: A. Question two: six.”), review the actual transcript and explicitly confirm Save. Multiple short attempts append in order; Clear My Attempts preserves the transcript and prior feedback.
9. **GET FEEDBACK — CONFIRM FIRST** displays exactly what will be sent: complete transcript, saved question images, actual attempts and history. CANCEL is selected initially. Confirm starts a bounded Responses request. Missing/unfinished transcript, photos or attempts prevents submission. The app does not generate a demonstration answer.
10. **VIEW FEEDBACK** supports scrolling and previous/next feedback. **ASK FOLLOW-UP BY VOICE** preserves the session and the exact feedback version currently viewed, with its original attempted answers. The confirmation discloses reuse of transcript, saved question images and prior feedback. A follow-up never captures a new photo automatically.
11. **NEW SESSION — KEEP THIS ONE** archives the current session. **SAVED LISTENING SESSIONS** reviews/continues older sessions. **CLEAR / DELETE THIS SESSION → CONFIRM DELETE** removes that session's audio, transcript, question photos, attempts and feedback; other sessions/subjects/key stay intact.

The existing InputRouter, NavigationGate and SWIPE FILTER source is unchanged. New screens reuse NEXT/PREVIOUS/ACTIVATE/BACK. Camera shutter dispatch is active only in camera states. A short microphone diagnostic/voice task cannot overlap a new long recording.

## Continuous audio and durable backup

`ContinuousRecorder` owns one foreground Android AudioRecord across all file rollovers; it does not reopen the microphone every segment. It tries documented MIC/VOICE_RECOGNITION sources and the existing 16000/48000/44100 Hz PCM16-mono formats. Initialization/recording state is checked, and nonblocking reads keep cancellation responsive. No foreground/background service or proprietary Rokid microphone method was added. The existing keep-screen-on HUD supports an attended long session; actual power/thermal/optical behavior needs hardware qualification.

Audio streams to app-private **noBackupFilesDir/listening/<UUID>/audio/chunk-NNNNNN.wav** files. A new file is finalized every20 seconds, or on explicit stop/interruption. Memory holds only small sample buffers, not a40-minute recording. At16kHz,40 minutes is about76.8MB of PCM;48kHz uses about230.4MB, plus photos/metadata. The recorder stops if usable space falls below25MB.

Headers are checkpointed/fsynced approximately once per second. Finalization seals the header, closes the file, then atomically renames `.part` to `.wav` before index insertion. A crash between file finalization and index update is recovered by scanning owned orphan files. Partial headers are repaired using actual complete PCM samples; an odd incomplete byte is discarded at the sample boundary. Zero-audio partial files are removed. Invalid nonempty files are retained for recovery, not replaced with invented audio/transcripts. Missing/corrupt backups block a new complete-transcript/feedback claim and remain available for explicit session deletion. Absolute protection against storage failure/power loss is not claimed.

This local backup is the complete ordered WAV-file collection plus session index, rather than a single oversized audio file. The same files provide the file-based transcription fallback. Resume can select a different supported sample rate; each file retains its own rate and chronology instead of concatenating incompatible PCM blindly.

Practical limits:60 recorded minutes per session,400 parts,20 saved sessions,6 question photos,250000 transcript characters for feedback,6000 attempted-answer characters and20 successful feedback turns. A30–40-minute session fits these limits. These limits do not constitute a real40-minute microphone endurance pass.

## Direct transcription and recovery

Ready20-second WAV files are sent sequentially to the existing OpenAI `/v1/audio/transcriptions` endpoint with the currently documented **gpt-transcribe** model and an English-practice verbatim-transcription prompt. Each file stays below2.5MB, within the existing client's upload bound and the documented API input limit. Transcription is near-continuous in completed20-second batches plus request latency, **not word-by-word Realtime streaming**. The source is microphone input, not internal system-playback capture.

The application does not summarize, translate, reorder or manufacture transcript content. Actual text is stored against its stable segment index. Empty API text is allowed only for this long-listening path and is explicitly marked uncertain/no speech; short voice follow-up retains its existing empty-transcript error behavior. A previously completed transcript cannot be overwritten by a different retry. Exact configured-credential matches are redacted by the established client before display/storage. No raw audio, transcripts, images, answers, keys or authorization headers are logged.

The durable queue resumes on returning to Listening. Offline/key-missing states preserve files without making requests. Transient failures use persisted bounded delays and at most5 automatic attempts per part; after exhaustion, manual Retry resets only unfinished parts. Authentication/access/quota/model errors pause the queue until corrected and manually retried. A retry never overwrites a completed part or increases the saved-photo counter. If a request was accepted upstream but its response was lost, a retry can incur another charge; exactly-once upstream billing is not claimed. HTTP automatic retries and redirects remain disabled.

Client deadlines remain bounded: transcription HTTP45s (queue/voice wrapper65s), feedback HTTP150s / whole operation180s. Partial audio and previous feedback survive cancellation/errors. Pausing the Activity cancels queue/network work and stops recording; returning may resume queued uploads but never microphone capture. Unconfirmed voice drafts are not persisted. The selected session UUID is saved privately so a restart does not silently choose an unrelated newer recording.

## Practice feedback contract

`ListeningFeedback` uses Responses `text.format` strict JSON schema `vision_native_listening_v1`, exported as [listening-feedback-schema-v1.json](listening-feedback-schema-v1.json). It supports multiple choice, gap filling, matching, sentence completion, short answer and unknown-type cases. The developer prompt requires the learner's actual attempts, short feedback/explanations, original question numbering, literal transcript evidence and explicit uncertainty when audio/images are unclear. It does not promise marks or correctness.

Every returned evidence quotation must be a nonempty exact substring of its referenced, completed transcript segment. Wrong session IDs, unknown/missing fields, undefined segments, invented/paraphrased “quotes”, unsupported item types and empty feedback fail without adding a successful history turn. UI renders readable native text, never raw JSON. API output can still be substantively wrong; validating literal quotations does not prove an exercise interpretation.

The request includes the complete transcript (no silent truncation), all current saved question images, actual attempted answers, up to6 recent feedback records, and the currently viewed feedback/attempt snapshot even if older than that window. Requests above the declared limits fail locally before upload. History stores the response, photo-ID snapshot, transcript hash, model, learner follow-up and attempt snapshot. New photos/transcript extensions do not delete earlier feedback. Explicit deletion of an image removes its file; old feedback text remains, but cannot reconstruct a deleted photo.

The existing OpenAiClient prepares sampled JPEG copies sequentially; original photos stay unchanged. Models and encrypted credentials are those already configurable in Settings. An actual API refusal/incomplete/invalid response is not labeled successful practice feedback. No automatic formatting-repair request or fake success is used.

## Implementation and verification

New Kotlin components: `ListeningSession/ListeningRules/ListeningCodec`, `AudioBackup`, `ContinuousRecorder`, `ListeningStore`, `ListeningFeedback`, `ListeningClient` and `ListeningViewModel`. Existing changes are limited to English/navigation screens, external question-capture routing, shared OpenAI request/transcription options and a read-only VoiceCapture active-state check. CameraController, PhotoStore, InputRouter, WaveRecorder, CredentialVault, MathFormulaView, GeometryDiagramView and backend source are preserved byte-for-byte. No new dependency or permission was required.

**PASS — AUTOMATED TEST:**56 new Listening checks, including an actual temporary120-file/76.8MB synthetic-PCM40-minute backup/recovery fixture, chronological/duplicate handling, partial-file repair, bounded retries, process-restart codecs, exact evidence validation, no silent request truncation, question-photo preservation and selected-feedback/session context. The data is synthetic; this is not real captured speech.

**PASS — AUTOMATED TEST:** all206 earlier Kotlin cases,19 offline KaTeX cases and8 mocked USB-helper cases. Total289 application behavioral checks. The unused legacy backend's37 existing fixture tests also pass separately.

**PASS — AUTOMATED TEST:** production Android Kotlin and22 instrumentation methods compile. Six new Android methods cover isolated real-JPEG/session storage, orphan/partial recovery, completed-state persistence, path bounds and deletion isolation. Instrumentation was **not executed** here.

**BLOCKED:** new APK installation/optical navigation, actual RG microphone formats/signal, actual English transcription, authenticated image+transcript feedback, network recovery on device and continuous30–40-minute endurance. Sandbox ADB is unavailable; no fresh live credential was provided to the agent. The earlier user-reported RG-glasses API32/WIFI/DNS/TLS/HTTP401 test establishes only unauthenticated native transport. No physical/API success is inferred from compilation, fixtures or file-duration arithmetic.

## Physical-device checkpoint

Install without uninstalling, from normal macOS Terminal:

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
adb -s 1906092626100848 install -r dist/vision-native-debug.apk
adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity
```

1. Confirm existing photos/key/settings remain. Open Subjects → English → Listening → MICROPHONE DIAGNOSTICS, then TEST MICROPHONE —2 SECONDS / DELETE. Grant permission and repeat the test if requested. Require actual captured bytes/duration, nonzero signal and deletion confirmation; buffer support alone is not a pass.
2. Record one minute of authorized English practice audio with a known reference transcript. Observe duration/activity, STOP, await real segment text and compare it literally to the recording. Require no automatic translation/summary and no automatic microphone restart.
3. Repeat while offline, stop, reopen the session and verify the local WAV count/duration. Restore internet and retry saved audio without recapture. Verify chronological text and completed segments skipped. Test Back/Activity pause and process restart.
4. Capture two practice-question photos, dictation-confirm your attempted answers and confirm Get Feedback. Check actual API explanations and each referenced transcript segment/quote. Capture another photo and verify the previous transcript is unchanged.
5. View an earlier feedback entry and ask a follow-up. Verify its selected version/attempts are used. Test API timeout/error/cancel and retry without discarding files.
6. Only after the short check passes, run an attended30–40-minute recording on the actual glasses. Measure continuity, dropped speech at rollovers, heat/battery, disk use, upload backlog and complete recovery; compare against a separate authorized reference. Synthetic tests cannot replace this step.
7. Test New/Continue/Delete session and ordinary camera/gallery, math/geometry, voice follow-up, other subjects and one-swipe navigation regressions. Collect safe logs with `scripts/collect-voice-diagnostics.sh` or `collect-logs.sh`.

A valid existing encrypted key needs no re-provisioning. If necessary, use the existing private `scripts/provision-api-key.py` USB flow. Never paste credentials into source, screenshots or chat. No Mac/server is required during normal practice.

Official API reference checked: [OpenAI recorded-speech transcription](https://developers.openai.com/api/docs/guides/speech-to-text.md). The shipped code uses the documented model/endpoint and WAV format; account access and hardware quality remain actual-test prerequisites.
