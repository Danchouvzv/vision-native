# Test results — mathematics / geometry 0.3.0 (6)

## Executed checks

| Check | Status | Evidence and exact scope |
|---|---|---|
| Existing domain/input/confirmation cases | PASS — AUTOMATED TEST | 32 executable JVM cases |
| Existing direct OpenAI protocol/security/error cases | PASS — AUTOMATED TEST | 36 executable JVM cases, fixtures, not live API |
| New mathematics/geometry/parser/navigation/usage cases | PASS — AUTOMATED TEST | 79 executable JVM cases, `evidence/math-sdk-build.txt`, `math-final-compile.txt` |
| Real bundled KaTeX typesetting and DOM contract | PASS — AUTOMATED TEST | 19 Node cases, `evidence/math-renderer-tests.txt`; actual renderToString on the shipped KaTeX, not Android WebView |
| USB provisioning helper | PASS — AUTOMATED TEST | 8 mocked-peer Python cases, `evidence/math-provision-tests.txt`, no physical USB claim |
| Production Android Kotlin compilation | PASS — AUTOMATED TEST | Clean cached Kotlin1.9.24/JDK17/SDK34/AAR compilation |
| Android instrumentation source compilation | PASS — AUTOMATED TEST | 11 methods: 4 PhotoStore, 4 Keystore, 3 native Canvas; execution not performed |
| Real APK DEX/package/signature/version | PASS — AUTOMATED TEST | `evidence/math-sdk-build.txt`, `dist/apk-signature.txt`, `dist/apk-badging.txt` |
| Offline assets packaged unchanged | PASS — AUTOMATED TEST | 66 math assets including all 60 fonts, byte-for-byte APK/source hashes in `evidence/math-asset-manifest.json` |
| Camera/store/input source preserved | PASS — AUTOMATED TEST | Exact original hashes match `evidence/preserved-components-after-math.txt` |
| Embedded credential scan | PASS — AUTOMATED TEST | Source configuration contains no provisioned key; all APK entries scanned for credential-shaped tokens, `evidence/math-apk-validation.txt` |
| Gradle / lint / JUnit wrapper execution | BLOCKED | Current wrapper attempt fails on protected Gradle ZIP lock; `evidence/math-gradle-attempt.txt`. Earlier coordination-socket failures also recorded. SDK packaging is not a full Gradle/lint run |
| Headless browser optical preview | BLOCKED | Chromium exited 133 without producing a PNG. `evidence/math-browser-test.txt`; HTML preview is only a local fixture, not a screenshot |

**174 behavioral cases passed: 147 Kotlin JVM + 19 Node + 8 Python.** These are individually named executable cases, not 174 JUnit methods. JUnit exposes three wrappers for normal Gradle execution. Android instrumentation source compilation is not added to the behavioral-pass count and does not establish device behavior.

Math cases cover fractions/nested fractions, roots/nth roots, exponents/subscripts, Greek/trigonometry, integrals/derivatives, vectors/angles, aligned equations, malformed/unsupported/dangerous TeX; triangle/circle/prism/pyramid/cylinder/cone/frustum/sphere/icosahedron scenes, hidden edges/right angles, undefined references, coordinate/complexity/label bounds, false constraints/markings, label placement; strict JSON missing/extra/duplicate/trailing/version/type fields, multiple questions/languages, unreadable questions, nullable/invalid diagrams, saved result compatibility, specialized single API request, one-action navigation and actual usage/cost handling. No original worksheet images were available; educational fixtures are explicitly local, not model-produced results.

## Artifact

- APK: `dist/vision-native-debug.apk`, **3,489,574 bytes**.
- Version: **0.3.0 / versionCode6**, `com.visionnative.glasses`, minSDK26 / targetSDK34, no ABI-specific library.
- APK SHA256: `fb28f60335c213d197dc408b2e5e5beb6091dca4cb9ef95038f10929dc12625e`.
- Original Android debug signer SHA256: `6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc`.
- Build command actually successful: `python3 scripts/rebuild-offline-sdk.py`. It clean-compiles application Kotlin, runs D8/AAPT2/zipalign/apksigner, preserves original Gradle resources/runtime dependencies and bundles the new offline assets. Full clean reproduction in normal Terminal: `./scripts/build.sh`.
- This is a signed debug update compatible with the prior debug identity, not a new production release-signing identity. Earlier 0.2.1 APK is retained at `dist/vision-native-debug-0.2.1.apk`.

## Physical acceptance for 0.3.0

| Item | Status | Evidence still needed |
|---|---|---|
| APK install and launch | BLOCKED | User-run normal Terminal install/launch; no sandbox ADB access |
| Camera permissions and first/second/third valid JPEG saves | BLOCKED | New-build real-device regression; camera/storage source preserved |
| Photo review, retake, delete, confirmed restart | BLOCKED | New-build real-device test |
| One swipe changes exactly one action / one tap activates | BLOCKED | Existing NavigationGate/SWIPE FILTER preserved; test new mathematical actions on physical touchpad |
| A: typeset equations in optical display | BLOCKED | Local demo on actual Rokid, including fractions/roots/exponents/aligned equations and horizontal pan |
| B: labeled triangle/pyramid/prism/cylinder | BLOCKED | Actual Canvas view, hidden edges, labels and clipping on optical viewport |
| C: ANSWER/STEPS/DIAGRAM/PROBLEM navigation | BLOCKED | Physical swipes/taps, step/question controls and Back |
| D: malformed output fallback | PASS — AUTOMATED TEST | Parser/fallback fixtures; actual WebView crash/failure recovery remains unverified |
| E: general subject/camera/credentials/API regressions | BLOCKED | Existing source and automated protocol cases preserved; hardware/live API regression needed |
| Native OpenAI network reachability | PASS — REAL DEVICE | User-reported RG-glasses API32 WIFI, INTERNET/VALIDATED/DNS/TLS true, HTTP401 unauthenticated, 872ms. This earlier report does not establish new-build analysis |
| Fresh key setup / actual Android Keystore reload | BLOCKED | New key and existing USB helper; no disclosed key reused |
| Authenticated text-only AI Connection Test | BLOCKED | User's project/key, actual Responses output |
| Real 1–6 photo structured mathematics response | BLOCKED | Capture → Analyze → Confirm on physical Rokid with actual photographs |
| Error recovery, manual retry and saved photos | BLOCKED | Offline/timeout/cancel/invalid-result device exercise |

No live AI request or physical install was performed by this agent. No mocked or local-demo answer is counted as real AI output. A model's documented capabilities do not establish project access or mathematical correctness.

Follow [MATHEMATICS_ENGINE.md](MATHEMATICS_ENGINE.md#navigation-and-on-device-verification) for the precise physical sequence. For safe diagnostics use `scripts/collect-logs.sh` and `scripts/capture-screen.sh`; private photos/answers should not be pasted into public logs.
