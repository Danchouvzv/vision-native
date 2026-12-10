# Geometry Engine (0.6.0)

## How a geometry answer becomes a drawing

1. The model returns the usual version-1 mathematics JSON. Each question has a new nullable field
   `construction = { template, parameters: [{name, value}] }`. Values are exact strings ("6", "2√3", "4√5", "60").
2. `GeometryConstructions.build` (geometry/GeometryConstructions.kt) computes every coordinate locally:
   - planar figures are solved from the givens (SSS / SAS / ASA / AAS, quadrilaterals, circles);
   - solids are built in 3D; right angles (SO ⟂ base, AB ⟂ BB₁, HB ⟂ AC, CC₁ ⟂ AC…) are checked on 3D vectors **before** projection;
   - visible / hidden edges come from the 3D faces (outward normal vs. view direction), not from the model;
   - horizontal circles (cylinder, cone, sphere, double cone) are drawn as ellipses, near half solid, far half dashed.
3. Impossible or contradictory givens (triangle inequality, angle sum, point inside circle, inconsistent cylinder diagonal) produce **no diagram** and an explicit warning; the received answer text is still shown.
4. The construction's derived values are compared with `NAME = value` pairs of `final_answer_text`
   (`AnswerCheck`). The ANSWER tab shows `LOCAL CHECK ✓ SA = 4` or `⚠ LOCAL CHECK: construction gives …`.
5. The DRAW tab shows numbered hand-drawing steps (Kazakh / Russian / English, from the question language) and the
   figure revealed step by step at a fixed scale. Model-drawn diagrams without a template get generic steps.
6. If `construction` is null or the template cannot be built, the previous behaviour remains: a validated
   model `diagram` is shown with a warning, or no diagram.

Answers saved before 0.6.0 (no `construction` key) still open.

## Templates

| Template | Parameters |
|---|---|
| triangle | AB, BC, CA and/or angle_A/B/C; `side` (equilateral); altitude_from + altitude_foot, median_from + median_foot, bisector_from + bisector_foot, circumcenter, incenter; find |
| rectangle / square / rhombus / parallelogram / trapezoid | AB, AD / side / side, angle_A / AB, AD, angle_A / AD, BC, height (+ leg AB); diagonals |
| circle_chord / circle_tangent / circle_inscribed_angle | radius + AB or central_angle / radius + OP / radius + angle_AOB |
| cube / rectangular_prism / right_triangular_prism / rhombus_prism | edge / length, width, height / AB, BC, CA or side, height / side, angle_A, height; space_diagonal (e.g. AC1, or none) |
| regular_pyramid | sides (3–6), base_side, height or lateral_edge or apothem; apothem_segment |
| cylinder / cone / sphere | radius, height, axial_section, axial_diagonal / radius, height or slant / radius |
| triangle_rotation | AB, BC, CA, axis (two cones with a common base; an obtuse foot is reported as unsupported) |
| icosahedron / icosahedron_net | edge (topology 12 / 30 / 20 checked; net: 20 equilateral faces, connected) |

Highlight ids: point names and segment names (`SO`, `AB`; multi-character names joined with `_`, e.g. `A_C1`, `Bp_C`
for B′C). Reversed names (`OS`) are accepted.

## Tests

`app/src/test/java/com/visionnative/glasses/GeometryConstructionChecks.kt` — worksheet cases 1–5 with expected values
recomputed by plain arithmetic, all templates, impossible inputs, visibility (visible edges of convex solids never cross),
progressive steps, structured-output integration, DRAW navigation, offline demo. Run with `python3 scripts/check-kotlin.py`.

These are deterministic geometry checks. They do **not** test photo recognition, the model's interpretation, Android
Canvas pixels or the Rokid display.

## Adding the real worksheet photos later

No worksheet photographs are in the workspace, so image recognition of these cases is untested.
To add them: put the photos (without personal data) in `evidence/private/worksheet/`, run Analyze All on the glasses
with GEOMETRY selected, and compare the ANSWER tab's `LOCAL CHECK` lines and the DIAGRAM/DRAW tabs with the expected
values in `GeometryConstructionChecks` (W1–W5 in the offline demo show the reference drawings).
