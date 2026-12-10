> 0.5.2 compatibility update: schema count/string budgets mirror the native reader; unique nonnegative model step IDs are normalized to array order. Partial/unreadable status always receives an explicit warning. `InvalidMathOutput` carries a safe reason and owned field path. See [current parse-error investigation](GEOMETRY_RECOVERY.md).

# Mathematics and geometry — 0.3.0 (6)

## Implementation

The main application stays native. `MathFormulaView` is a formula-only WebView using **KaTeX 0.18.10**, its MIT license, CSS, JavaScript and 60 font files bundled in `app/src/main/assets/math/`. The pinned genuine distribution was obtained from the existing npm cache, not a CDN. Native explanations use larger formulas (27 CSS px) separately from explanatory text (20 px). Inline `$...$`, `\(...\)` and block `\[...\]` math in explanations is supported; dedicated schema formulas have no delimiters. Long formulas retain their size and expose FORMULA LEFT / RIGHT controls. CONTENT UP / DOWN handles vertical content.

KaTeX is used only after the API response arrives; rendering needs no further network request. The synthetic HTTPS asset origin is intercepted locally. A pure allowlist rejects remote hosts, alternate ports, methods, query strings, traversal, percent-encoded paths and nonasset resources. Network loads, file/content access, cookies, DOM storage, popup windows and geolocation are disabled. No JavaScript bridge exists; no credential or image is given to the WebView. Model text uses DOM text nodes. Only locally generated KaTeX output enters innerHTML, with trust:false, bounded expansion/size, fresh macros and strict native command checks. CSP forbids connections, images, frames/objects and foreign scripts. Render process loss or unsupported expressions leave the native readable fallback and READABLE TEXT action available. Browser/API error source text is not logged.

`MathContract` is the shared, versioned response schema and parser. Mathematics and Geometry use Responses `text.format` with `type:json_schema`, `strict:true`. Every object is closed and every declared field required; nullable diagram is explicit. The parser rejects duplicate/trailing JSON, missing/extra fields, unknown versions/types, excessive size/depth/counts, dangerous content, invalid step order and malformed primitives. A shape-valid but geometrically inconsistent scene is omitted with a warning; the justified answer remains. Unsupported formulas use readable fallback. Refusals returned by the API use the existing native text screen. Invalid structured output produces MATH RESPONSE INVALID, retaining photos and previous saved result. No automatic repair request is issued.

See [mathematics-schema-v1.json](mathematics-schema-v1.json) and [mathematics-example-v1.json](mathematics-example-v1.json), exported from the actual implementation/test fixture. A document holds 1–12 ordered questions, each with original language (kk/ru/en/other), recognized statement, givens, find, 0–24 sequential steps, final LaTeX/plain answer, essential formula, warnings, readability and optional diagram. Partially readable output must carry warnings. All coordinate content is treated as an illustration, never as proof of photographed measurements.

## Geometry

`GeometryScene` is a bounded declarative display list; `GeometryDiagramView` uses native Android Canvas and caches its bitmap until the scene, highlights or viewport change. Geometry validation runs before drawing. Supported primitives: point, segment, infinite line, ray with arrow, polygon, circle, elliptical/circular arc, angle/right-angle marker, hidden/dashed/highlighted edge, vertex/dimension/general label, equal-length and parallel marker, coordinate axes.

All references/IDs, finite bounded coordinates, nonzero segments, nondegenerate polygons, radii/arcs, right angles, drawing-plane constraints and complexity are checked. Equal/parallel marker groups are checked in 2D. Maximum: 160 objects, 64 points, 64 constraints, 48 characters per label. Uniform viewport transformation preserves aspect ratio; a bounded candidate-placement algorithm reduces label overlaps, clamps labels within bounds and ellipsizes excessively long labels. It does not solve arbitrary label placement; dense scenes can still overlap. Coordinates and labels do not establish that the recognized mathematics is correct.

`GeometryExamples` provides explicit educational fixtures/templates for 6–8–10 triangles, rectangular/triangular prisms, cubes, 3–8 sided pyramids, cylinders, cones, circular frustums, spheres, circle/chord and icosahedra. Polyhedron fixtures use orthographic projection, outward face normals and edge visibility; cylinder/cone fixtures use dashed rear arcs. These templates are never substituted for missing photographed information. The real API must supply its own valid scene. Other 2D constructions (altitudes, medians, bisectors, tangents, inscribed figures) can use the primitives. Projected 3D scenes are explicitly schematic/approximate. No image-generation API, arbitrary drawing code or extra AI call is used.

## Subject, models, persistence and usage

HOME → SUBJECTS selects GENERAL, MATHEMATICS or MATHEMATICS / GEOMETRY. General retains its original text prompt/response flow. Geometry defaults to `gpt-6.2-sol` with a separate persisted model preference; other subject model choices are preserved. The existing configurable flagship choices remain. High reasoning is requested, without claiming guaranteed correctness or API-project access. Geometry's specialized developer prompt requires complete conditions, justified theorems/calculations, visible labels, units, concise final answer and explicit unreadability; it forbids invented measurements and diagram conditions.

One explicit Analyze → Confirm submits all 1–6 session photos once. Existing 150-second HTTP / 180-second workflow deadlines remain. Parsed math is cached in ViewModel; the raw validated JSON is stored with a `VN_MATH_V1` prefix in the existing atomic session answer field. Ordinary saved text and photo index stay compatible. Navigation reuses the parsed object and WebView/cache; restarting the Activity restores and parses the saved answer once. Original JPEG files are never overwritten by upload preprocessing. Existing non-destructive sampled JPEG upload copies remain; no automatic crop, perspective/OCR correction or confidence claim was added without reliable recognition evidence.

PROBLEM shows actual API input/output/total tokens only when returned and valid. Standard token-cost estimates use a dated explicit price table for exact known model IDs and <=272k input tokens; absent cache details, unknown model IDs and restored answers show unavailable. These estimates exclude other charges and are not billing statements. Demo mode has no API usage. No fabricated zero usage is displayed.

## Navigation and on-device verification

1. Update with `adb install -r`; do not uninstall, which would remove local data/credential.
2. Settings → LOCAL MATH DEMO — OFFLINE. This is clearly labeled LOCAL DEMO — NOT AI, does not upload or overwrite the saved answer, and works without internet.
3. A swipe changes the selected action by one through the existing NavigationGate/SWIPE FILTER. Tap opens ANSWER, STEPS, DIAGRAM or PROBLEM. PREVIOUS/NEXT STEP and PREVIOUS/NEXT QUESTION select content; FORMULA LEFT/RIGHT pans, CONTENT UP/DOWN scrolls. Back returns to photos. READABLE TEXT exposes the original native answer screen. RETAKE LAST PHOTO opens the existing camera flow.
4. Check the local fraction/quadratic/nested radical/aligned fixtures and triangle/prism/pyramid/cylinder figures. Verify labels and brightness in the optical display, not only an Android screenshot.
5. SUBJECTS → MATHEMATICS / GEOMETRY; verify model in Settings. Capture a full exercise and optional diagram close-up. Analyze All → confirm. Verify actual recognized statement, givens, solution and diagram against the source.
6. Repeat with Russian, Kazakh and English, multiple questions, unreadable labels and no diagram. Check bounded errors/retained photos and manual retry; disconnect internet after receiving an answer to verify rendering/navigation remain local.
7. Repeat 3 captures, review, retake, delete and restart confirmation, plus a GENERAL-subject task. Check one swipe/one selection, formula panning and Back recovery.

Physical inspection, actual OpenAI structured responses, optical readability and Canvas output on RG-glasses are **BLOCKED pending user-run testing**. No accessible original user worksheet files were available here. Test fixtures are explicitly local and independently check the 6²+8²=10² relation/topologies; they are not claims of AI accuracy on the user's photographs.

## Official references checked

- [Responses structured outputs](https://developers.openai.com/api/docs/guides/structured-outputs)
- [GPT-6.2 Sol capabilities and standard token pricing](https://developers.openai.com/api/docs/models/gpt-6.2-sol)
- [GPT-6.2 Astra](https://developers.openai.com/api/docs/models/gpt-6.2-astra), [GPT-5.4](https://developers.openai.com/api/docs/models/gpt-5.4)
- [KaTeX security](https://katex.org/docs/security), [options](https://katex.org/docs/options)

The locally bundled KaTeX version is pinned independently of the newest upstream release.

## Files changed

| Area | Files |
|---|---|
| New offline math engine | `math/MathContract.kt`, `TexSafety.kt`, `MathAssetPolicy.kt`, `MathFormulaView.kt`, `MathResultPanel.kt`, `MathPrompts.kt`, `MathSavedResult.kt`, `MathUsage.kt`, `MathDemo.kt` |
| New native geometry | `geometry/GeometryScene.kt`, `GeometryDiagramView.kt`, `GeometryExamples.kt` |
| Existing integration | `ai/ResponsesProtocol.kt`, `AiSettings.kt`, `network/OpenAiClient.kt`, `model/StateMachine.kt`, `session/SessionViewModel.kt`, `ui/MainActivity.kt`, `app/build.gradle.kts` |
| Assets | `app/src/main/assets/math/` (66 files including pinned KaTeX license and fonts) |
| Tests/build | `MathChecks.kt`, `CoreTest.kt`, `GeometryCanvasTest.kt`, `scripts/check-kotlin.py`, `rebuild-offline-sdk.py`, `test-math-renderer.cjs`, `verify-math-apk.py` |
| Documentation/evidence | This guide, exported schema/example JSON, README, architecture, limitations, installation, test results, engineering log, `evidence/math-*`, source preservation hashes |

`CameraController.kt`, `PhotoStore.kt`, `InputRouter.kt` (NavigationGate/SWIPE FILTER), `CredentialVault.kt`, manifest, resource IDs and application ID were not changed for this upgrade. No dependency or Android permission was added.
