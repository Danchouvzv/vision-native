> Current build: **0.7.1 (17)** — prepares separate shared-gallery copies while RESTART SESSION still clears private working photos. **448 local behavioral checks pass. Hi Rokid import of these third-party images and iPhone Photos retention are not yet verified.** [Phone-photo acceptance guide](docs/PHONE_PHOTOS.md) · [test evidence](docs/TEST_RESULTS.md).

# Vision Native — personal direct OpenAI build

Native Kotlin Android app for Rokid Glasses, application ID `com.visionnative.glasses`. Current release: **0.5.0, versionCode 8**. Camera2 capture, internal photo sessions, retake/delete, NavigationGate and SWIPE FILTER are preserved. Daily analysis goes directly to `https://api.openai.com/v1/responses`. No custom backend, tunnel or running Mac is required.

The user confirmed native connectivity on real RG-glasses: Android API 32, Wi-Fi, validated internet, DNS/TLS successful, HTTP 401 without credentials in 872ms. **Authenticated Responses, USB provisioning and Capture → Analyze → Answer still require physical-device verification with a fresh key.** Automated tests use fixtures and do not establish live AI success.

## Install the APK

Project: `/Users/mac/Documents/Vision Native/vision-native-apk`.

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
adb -s 1906092626100848 install -r dist/vision-native-debug.apk
adb -s 1906092626100848 shell am start -W -n com.visionnative.glasses/.ui.MainActivity
```

The debug APK has the original Android debug signing identity, allowing a normal update over the earlier versions. Installation restrictions imposed by firmware remain separate from APK compilation/signature validity. See [INSTALLATION.md](docs/INSTALLATION.md). `dist/SHA256SUMS`, `dist/apk-signature.txt` and `dist/apk-badging.txt` contain the current verified metadata.

## Как добавить API-ключ — один раз по USB

Создайте **новый** API-ключ. Ранее опубликованные ключи не используются. Ключ не отправляйте в чат, не вставляйте в команды и не записывайте в исходники.

1. На очках: **Settings / Exit → API Key Settings → USB: Add / Replace Key**.
2. На экране появится шестизначный **USB-код**, действующий 120 секунд.
3. В обычном Терминале Mac выполните:

```bash
cd "/Users/mac/Documents/Vision Native/vision-native-apk"
python3 scripts/provision-api-key.py
```

4. Введите USB-код с очков, затем новый OpenAI API key. Оба ввода скрыты. Полный ключ не показывается и не сохраняется на Mac.
5. Дождитесь сообщения **KEY SAVED — ENCRYPTED ON THIS DEVICE** на очках и подтверждения в Терминале.
6. На очках: **Settings → AI Connection Test — With Key → Run Text-Only AI Test**. Это реальный короткий Responses-запрос с ключом, без фотографий; он расходует API-квоту. Успех показывается только после действительного ответа API.

После настройки USB можно отключить, Mac закрыть. Ключ хранится как AES-GCM-шифротекст в app-private `noBackupFilesDir`, ключ шифрования управляется Android Keystore. Это защита хранения, не обещание невозможности извлечения секрета из работающего приложения. Экран настройки защищен FLAG_SECURE и никогда не показывает значение API-ключа.

**Замена:** откройте USB: Add / Replace Key еще раз и запустите тот же скрипт. Неверный формат/неудачная запись не заменяют прежнюю сохраненную запись. **Удаление:** API Key Settings → Delete Saved Key → Confirm Delete Key; фотографии и результаты сохраняются.

USB-настройка использует временное ADB forwarding к локальному IPC-сокету приложения. Android допускает только peer UID shell/root, проверяет код, а Mac проверяет HMAC-подтверждение сервера до отправки ключа. Окно закрывается после импорта, ухода с экрана, паузы или 120 секунд. Обычная работа приложения не использует этот канал. Если прошивка блокирует стандартный ADB forwarding/localabstract IPC, provisioning остается отдельным аппаратным блокером; скрытого обхода нет.

## Capture → Analyze All → Answer

* Main menu: Capture Photo → grant ordinary CAMERA permission → READY → tap to capture. Capture works offline.
* Save 1–6 photos. View Photos supports numbered review, previous/next, retake and delete. A retake commits only after a valid replacement JPEG/thumbnail/index; failed replacement retains the original.
* Select Analyze All. The app displays photo count/model and asks for confirmation. **Only Confirm / Send to OpenAI uploads the photos.** Cancel is the initial selection.
* The request contains all session photos in order as JPEG Base64 data URLs. Each prepared bitmap is released before preparing the next image. The client uses documented `input_text` / `input_image`, `store:false`, `stream:false` and bounded output.
* A valid completed response is read from `output[].content[]`, persisted with the session and displayed on the existing result screen. No canned answer, automatic upload, automatic AI retry or backend health check is used.
* Error/timeout retains photos. Retry reopens confirmation, so recapture is unnecessary. Back cancels the active HTTP call, including response-body reading.

Result: swipe to scroll; tap to enter action selection; swipe/tap for Back to Photos, Analyze Again or New Session. Camera/gallery key mappings and SWIPE FILTER remain available. Settings → AI Model chooses `gpt-6.2-astra` (default), `gpt-6.2-sol` or `gpt-5.4`. Model availability/billing depend on your API project.

The model list is restricted to the approved full models. Previously saved GPT-4 choices resolve automatically to the new default; saved credentials/photos are untouched. No automatic fallback below this list is used. The official GPT-5 page marks the original model deprecated, so the supported minimum option here is GPT-5.4.

The task prompt follows visible questions/rubrics, required working, language, units/rounding and word limits, without unrelated commentary. Unreadable information is identified rather than guessed; marks/accuracy are not guaranteed. High reasoning has a 16384-token combined output budget, while visible verbosity is low. Answers use 19sp (previously21), default controls18sp (previously19), and header19sp (previously20); button bounds and navigation stay unchanged. See [TASK_PROMPT.md](docs/TASK_PROMPT.md).

Settings also retains **Network Test — No Key**, the separate unauthenticated DNS/TLS/HTTP probe. Its expected 401 is connectivity evidence, not an authenticated AI result.

## English Writing (0.8.0)

**Subjects → English → WRITING — ARTICLE.** Photograph the writing task (1–6 photos), then **Analyze All → Confirm**. The class article rubric (10 × 1 point: 250–290 words, content, title/introduction/subheadings/conclusion, ≥5 less common topic words, ≥4 complex grammar structures, accuracy, spelling, neat handwriting, word formation, register) and the unit vocabulary bank (Time and time travel; AI and the perception of time) are built into `ai/WritingKit.kt`; criteria or a word list visible in the photos take precedence. Output: `TASK`, the article (`# title`, `## subheadings`, bank words marked `*like this*`), then `VOCABULARY`, `GRAMMAR` and `CRITERIA` lines. The device then appends a `DEVICE CHECK` with its own word count (with and without headings) and the bank words it found. ASK BY VOICE works for edits ("make it shorter", "more formal").

**Subjects → COMPUTER SCIENCE / ICT.** Photograph the task (1–6 photos), then **Analyze All → Confirm**. The answer uses the strict JSON contract `ai/CsContract.kt` (blocks: text, table, sql, pseudocode, flowchart, dfd, erd) and is drawn natively by `ui/CsBlockView.kt` at the screen width: tables with wrapped cells (cards when more than ~5 columns), SQL with bold keywords and indented wrapping, flowcharts top-to-bottom with numbered steps and side rails for loops/skips, DFDs as a symbol legend plus one data flow per row (Gane–Sarson symbols), ERDs as entity boxes (PK underlined) plus one crow's-foot relationship per row. Footer shows QUESTION n/m; TAP → TEXT SIZE S/M/L. If drawing fails, the same answer is shown as plain text.

**Subjects → PHYSICS.** Grade 11 term 2 (deformation, Hooke's law, stress/strain/Young modulus and its experiment, gravitation, potential φ = −GM/r, field analogy, satellites, cosmic velocities, geostationary orbits, momentum and 1D collisions). Uses the mathematics contract and feed with `MathPrompts.physics`: GIVEN in SI (one quantity per line, constants listed) → formula → rearrange → substitution with units → result → sanity check; multiple choice puts the letter first. Feed: GIVEN before SOLUTION for all math subjects, Unicode powers (10⁻⁴, m²) rendered as inline KaTeX (`MathFeed.sup`), scientific numbers grouped so lines wrap only at = / ≈ (`MathFeed.keepNumbers`). Offline preview: Settings → PHYSICS SAMPLE — OFFLINE.

## English Listening (0.5.0)

Open **Main Menu → SUBJECTS → ENGLISH → LISTENING**. There is no new main-menu Listening item. English photo practice retains the previous native/general-task behavior.

Start/stop an attended recording explicitly; one continuous AudioRecord saves20-second app-private WAV parts and submits ready parts directly to OpenAI using the existing encrypted key. Duration and microphone activity stay visible. The queue retains audio offline and can transcribe the saved files after recovery/restart. No server, Railway deployment or extra key is needed. Recording stops when the app leaves the foreground; it resumes only after another explicit Start.

View the chronological transcript, capture1–6 question photos, dictate and confirm your own attempts, then explicitly confirm Get Feedback. Feedback supports English listening exercise types and validates exact transcript quotations. Photos do not reset transcript/history. Review/follow-up, new/continue/delete sessions and retained local audio backups are implemented. Limits include60 recorded minutes,20 saved sessions and20 feedback turns. Transcription is near-live completed20-second batches, not word-level Realtime streaming.

**Physical test first:** use Listening's MICROPHONE DIAGNOSTICS and2-second test, then a one-minute reference exercise. Actual mic/transcription/feedback and30–40-minute endurance remain unverified here. The40-minute automated test uses synthetic PCM, not real speech. See [LISTENING.md](docs/LISTENING.md) for implementation, limits and exact acceptance steps.

## Voice follow-up (0.4.0)

After a real answer, select **ASK BY VOICE**. On the mathematics screen it follows ANSWER / STEPS / DIAGRAM / PROBLEM. Grant the normal microphone permission, tap to speak and stop when finished. Review the transcript: swipe reads long text, tap opens actions; CANCEL is initially selected. Select **SEND — ASK AI** explicitly. The tutor receives the selected exercise, original/current solution and branch history. No new photo is required and photos are not resent by default.

Available Android on-device/system recognition is preferred; choose Russian, Kazakh or English in the voice screen. If unavailable/unreliable, enable **OPENAI AUDIO**: short AudioRecord PCM16 WAV → documented **gpt-transcribe**, directly with the existing encrypted key. Recording/transcription does not itself submit a tutor question. All recordings are short, foreground-only and cleaned after completion/cancel; there is no background microphone service. A system recognizer may use its provider; AUTO uses its language defaults.

**Settings → MICROPHONE DIAGNOSTICS → TEST MICROPHONE — 2 SECONDS / DELETE** is the first physical test. Buffer/service availability is not proof of actual microphone capture. This build's microphone and live speech/tutor flow remain unverified on real RG-glasses. See [VOICE_FOLLOW_UP.md](docs/VOICE_FOLLOW_UP.md) for the exact device sequence, usage/privacy limits, context/diagram versioning and implementation map.

**SESSION HISTORY**, **ORIGINAL ANSWER / DIAGRAM**, **PREVIOUS ANSWER** and **NEXT ANSWER** preserve originals and revised versions separately. Up to12 successful follow-ups are stored atomically in app-private no-backup storage and restored after process restart. Delete Conversation / Audio keeps original photos/answer/key; confirmed Restart Session clears the photo session. An optional transcript-confirmation toggle explicitly reattaches sampled copies of the saved photos when visual details are needed.

## Mathematics / geometry (0.3.0)

HOME → **SUBJECTS** selects GENERAL, MATHEMATICS or MATHEMATICS / GEOMETRY. Geometry defaults to **GPT-6.2 Sol**, independently configurable in Settings. The mathematical response uses a validated versioned JSON schema in the same direct OpenAI request. ANSWER / STEPS / DIAGRAM / PROBLEM show large locally typeset equations, individual solution steps, a native Canvas diagram and the recognized question. Swipe selects one action; tap activates it. Step/question navigation, formula panning, vertical scrolling, readable text and retake are explicit actions. General subjects keep the ordinary native answer screen.

**Settings → LOCAL MATH DEMO — OFFLINE** verifies bundled KaTeX and triangle/prism/pyramid/cylinder fixtures without a key or network. This is explicitly a local demo, not an AI response. It preserves the actual saved result. Math, parsed answers and diagrams render locally after the one AI response; no backend or image generation is used. Read [MATHEMATICS_ENGINE.md](docs/MATHEMATICS_ENGINE.md) for supported primitives, validation, security, file map and physical acceptance steps. New mathematical output on actual glasses remains unverified until the user runs those steps.

## Error handling

| Visible error | Meaning / next step |
|---|---|
| API KEY NOT SET | Complete the USB key setup |
| SAVED KEY UNREADABLE / KEY STORAGE FAILED | Keystore/ciphertext issue; replace key or collect safe logs |
| API KEY REJECTED (401) | Replace with a valid fresh API key |
| OPENAI ACCESS DENIED (403) | Check project access/region |
| OPENAI RATE LIMIT (429) | Retry later |
| OPENAI QUOTA / BILLING | Check API billing/balance/limits; distinct from rate limit |
| MODEL UNAVAILABLE | Choose a model your project can access |
| DNS / TLS / connection / network error | Check the glasses' actual network and device clock |
| ANALYSIS TIMEOUT | Retry/back; photos remain saved |
| EMPTY / INVALID / INCOMPLETE response | No fabricated success; retry or use fewer photos |

No raw upstream error message/body, authorization header, API key or photo/answer contents are logged. Exceptions shown to users are app-owned messages. The configured credential is also redacted if an answer unexpectedly contains its exact value.

Timeouts: connect 8s, write 30s, read 150s, call 150s, complete analysis 180s. Credential test call 35s / workflow 45s. The unauthenticated probe has separate 12s/15s limits. Redirects and automatic connection retries are disabled for authenticated calls.

## Build and tests

JDK 17, SDK 34/build-tools 34.0.0, Gradle 8.6, AGP 8.4.0, Kotlin 1.9.24. Runtime: native Views, AndroidX lifecycle, coroutines 1.8.0, OkHttp 4.12.0 and Gson 2.10.1. Minimum API 26; real device API 32. No vendor SDK, root or ABI-specific native library. Only mathematical formula cards use a restricted offline WebView; the application remains native.

```bash
export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./scripts/build.sh
# Meaningful isolated checks using the cached compiler/dependencies:
python3 scripts/check-kotlin.py
python3 scripts/test-provision-api-key.py
node scripts/test-math-renderer.cjs
# Outside the sandbox, on an authorized device/emulator:
./gradlew connectedDebugAndroidTest
```

The normal wrapper build remains available. In this sandbox Gradle cache/daemon sockets are prohibited. The actual delivered APK is built using `python3 scripts/rebuild-offline-sdk.py`: a clean Kotlin compilation, D8, AAPT2, zipalign and apksigner against the original verified Gradle resources/external dependencies, adding the declared pure-Java Gson JAR. This fallback requires existing baseline intermediates and is explicitly not a successful full Gradle/lint/JUnit run. The voice update uses existing Android APIs and adds RECORD_AUDIO, an optional microphone feature and the documented speech-service visibility query; the SDK fallback explicitly synchronizes these declarations while preserving original resources/merged application attributes. Use normal Gradle for clean reproduction or future Android resource/library-manifest changes.

262 Kotlin cases, 19 offline KaTeX/DOM-contract cases and 8 mocked USB helper tests run here; Android JPEG/Keystore instrumentation sources compile but require a device for execution. See [TEST_RESULTS.md](docs/TEST_RESULTS.md), [ARCHITECTURE.md](docs/ARCHITECTURE.md), [DEVICE_COMPATIBILITY.md](docs/DEVICE_COMPATIBILITY.md) and [KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md).

For diagnosis: `scripts/collect-logs.sh`, `scripts/capture-screen.sh`, `scripts/collect-openai-probe.sh`. Key-settings screenshots are protected. Private logs/screenshots stay under ignored `evidence/private/`.

The `backend/` folder and its old helper scripts are historical artifacts from the earlier architecture; they are not used by this Android release. Do not follow the superseded server/tunnel guides to configure the personal direct build.

Official references: [Responses API](https://developers.openai.com/api/reference/resources/responses/methods/create), [image inputs](https://developers.openai.com/api/docs/guides/images-vision), [current model catalog](https://developers.openai.com/api/docs/models), [Android Keystore](https://developer.android.com/privacy-and-security/keystore).
