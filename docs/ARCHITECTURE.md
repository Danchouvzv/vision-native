# Architecture — personal direct OpenAI, version 0.5.0

Native Views / SessionViewModel / Camera2 / PhotoStore / OpenAiClient. Existing CameraController, PhotoStore and InputRouter/NavigationGate source hashes are unchanged from the earlier working checkpoint. The photo index format remains version 1, preserving stored photos/results across normal updates.

## Direct API path

HOME/GALLERY/RESULT/ANALYSIS_ERROR → ANALYSIS_CONFIRMATION → NETWORK_CHECK → ANALYZING → RESULT or ANALYSIS_ERROR. Selecting Analyze All itself sends nothing. The snapshot includes every saved session photo (1–6), ordered by the persistent index. Confirm checks that the session still matches the snapshot. Cancel/back sends nothing before submission. Failed network/API/parse requests do not mutate the photos.

OpenAiClient makes HTTPS POST only to `https://api.openai.com/v1/responses`, with standard platform TLS validation, no redirects, no automatic retries and no HTTP logging interceptor. Android network capability/key presence are checked, then actual stored JPEGs are decoded/validated. Photos are sampled, JPEG-compressed and streamed sequentially through ResponsesProtocol into the request. The selected model is validated and encoded as JSON.

ResponsesProtocol parses the actual REST `output` array, ignores reasoning/non-message items, joins assistant output_text/refusal contents in order, and requires a completed response with ID/object/status. Empty, malformed, incomplete or excessive responses fail. No SDK-only top-level output_text shortcut is assumed. Error messages are selected from app-owned strings using HTTP/code/type, never raw upstream text. Quota/billing and rate limits are separate.

The coroutine remains suspended until response-body parsing completes, so Back/timeout cancels the call even after headers arrive. The response is always closed. A short result-index commit blocks navigation/mutations and completes atomically, preventing a canceled request from persisting an answer against subsequently changed photos. Actual result text is redacted for an exact credential match before persistence/display.

## Credential lifecycle

CredentialVault encrypts UTF-8 API-key bytes with Android Keystore AES-256/GCM/NoPadding, random provider IV and fixed app/version AAD. A versioned bounded binary envelope contains IV and authenticated ciphertext, written via AtomicFile under noBackupFilesDir. The encryption alias is stable across signed app updates. No software/plaintext fallback is used. Invalid replacement input or failed atomic write preserves the prior file. Delete removes the file and Keystore alias; photos/results stay intact.

API_KEY_SETTINGS is explicitly opened from Settings. It displays only stored/not-set status and an ephemeral six-digit provisioning code. FLAG_SECURE protects this screen and KEY_DELETE_CONFIRMATION. No API-key text-entry widget, display/reveal option, clipboard, broadcast extra, resource or BuildConfig field contains the key.

CredentialProvisioner binds a device-local abstract IPC socket only during an explicitly requested 120-second USB window. Authorized adbd shell/root peer UIDs are required. The desktop sends a random nonce first; the app proves knowledge of the displayed PIN using HMAC-SHA256. The desktop verifies the proof before sending the framed JSON credential. The app also checks the PIN, frame size and key format. At most three connections are accepted per window. Accepted sockets have a read timeout; cancellation closes both accepted/server sockets. Leaving/pausing the screen, expiry or completion closes the window. Credential bytes are cleared where practical, but managed runtime strings are not claimed to be unextractable.

The Mac helper uses hidden terminal prompts, stdin/in-memory framing and transient ADB forwarding. The key is absent from process arguments, shell history, temporary files, environment files, stdout/stderr and command logs. Only public serial/port/socket names are passed to adb. No transfer or model request starts automatically at application startup.

## Other states

Camera states and cleanup remain as in CAMERA_DEBUGGING.md. Photo capture never opens OpenAiClient or uploads images. Gallery, retake, delete, restart confirmation and selection rules are preserved. Settings adds AI_MODEL_SETTINGS, API_KEY_SETTINGS, KEY_DELETE_CONFIRMATION and AI_CONNECTION_TEST. The latter sends a user-initiated short text-only authenticated Responses call; it does not upload photos or overwrite the photo-analysis result. OPENAI_DIAGNOSTICS remains a separate unauthenticated GET probe.

StateMachine.edges is authoritative. In-flight analysis can cancel to HOME; errors retry through confirmation. Credential/model/test screens can return to Settings/Home, and ordinary settings navigation never starts analysis. Model selection persists privately without containing secrets. No external backend/pairing/health URL remains in Android workflow.

## Resource limits

Six photos maximum (configurable 1–6 at build time), private original JPEG ≤8 MiB / 24 MP validated by PhotoStore; upload JPEG ≤4 MiB, sampled toward longest edge 2048 with JPEG quality 90. Only one prepared bitmap/JPEG is handled at a time. Response body ≤512 KiB and ordinary displayed answer ≤60000 characters; structured math JSON ≤120000 characters. Request has store:false, stream:false, max_output_tokens:16384 with reasoning.effort:high and text.verbosity:low. HTTP/whole-operation and test deadlines are bounded as listed in README.

## Mathematics upgrade

See [MATHEMATICS_ENGINE.md](MATHEMATICS_ENGINE.md). New SUBJECTS/MATH_RESULT states preserve manual confirmation before any API call. MathContract + GeometryValidation parse on Dispatchers.IO, storing one validated result through the existing atomic answer transaction. MathResultPanel uses native tabs/actions and GeometryDiagramView; MathFormulaView alone uses bundled offline KaTeX, no credential bridge/network. General-subject requests retain their original protocol. CameraController, PhotoStore, InputRouter and CredentialVault source are preserved.

## Contextual voice tutor

See [VOICE_FOLLOW_UP.md](VOICE_FOLLOW_UP.md). Activity-owned VoiceCapture selects available standard recognizers or an explicit short AudioRecord/WAV transcription route. TranscriptGate separates recognition from confirmed tutor submission. New voice screens never route Camera2 shutter actions. Pause/cancel closes the microphone and cancels audio/network work.

ConversationSession/ConversationStore preserve the immutable original answer and photo binding plus a bounded parent-linked history in no-backup AtomicFile storage. FollowUpProtocol replays local selected-exercise/current-solution context with store:false; previous_response_id is intentionally not assumed usable for the existing stateless original responses. FollowUpContract validates a closed versioned result and reuses MathContract/GeometryValidation. Revised diagrams create new turns; original data is never overwritten. Last selected exercise/view is restored independently. OpenAiClient reuses the encrypted vault and cancellable HTTPS infrastructure for both transcription and follow-up, with no backend or new permanent key.

## Independent English Listening session

See [LISTENING.md](LISTENING.md). English routes through its native submenu; Listening does not add a main-menu action. ContinuousRecorder owns one foreground AudioRecord and rolls durable PCM16 WAV parts without reopening the mic. AudioBackup checkpoints/seals/recovers files; ListeningStore atomically persists a separate session and dedicated PhotoStore root under noBackupFilesDir. Primary capture/state is preserved through explicit external-capture routing, so Listening questions never overwrite the ordinary photo session or reset its own transcript.

ListeningViewModel coordinates an explicit recording lifecycle, selected session, bounded chronological transcription queue, attempts, strict feedback and history. The shared fixed OpenAI client/Keystore key is reused directly, without the earlier backend proposal. Completed segments are immutable; feedback waits for a complete transcript and actual attempts. Literal evidence/session IDs/selected-feedback context are checked. Recording pauses on Activity pause; queue recovery never restarts the mic. No new permissions, Android service or third-party dependency were added.
