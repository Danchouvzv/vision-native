package com.visionnative.glasses

import com.google.gson.*
import com.visionnative.glasses.geometry.*
import com.visionnative.glasses.math.*
import kotlin.math.*

/** Deterministic construction engine and worksheet regressions. Expected values are recomputed here by plain arithmetic. */
object GeometryConstructionChecks {
    private var count = 0
    private fun test(name: String, body: () -> Unit) { body(); count++; println("PASS construction: $name") }
    private fun near(a: Double, b: Double, tol: Double = 1e-9) = abs(a - b) <= tol * max(1.0, abs(b))
    private fun build(t: String, vararg p: Pair<String, String>, lang: String = "ru") = GeometryConstructions.build(t, p.toList(), lang)
    private fun rejects(reason: String, body: () -> Unit) { try { body(); error("accepted: expected $reason") } catch (e: ConstructionError) { check(e.reason.startsWith(reason)) { "got ${e.reason}, expected $reason" } } }
    private fun edges(c: Construction) = c.scene.objects.filterIsInstance<GeometryObject.Edge>()
    private fun edge(c: Construction, id: String) = edges(c).first { it.id == id }
    private fun has(c: Construction, id: String) = c.scene.objects.any { it.id == id }
    private fun okCheck(c: Construction, answer: String) = AnswerCheck.compare(c.derived, answer).let { r -> r.isNotEmpty() && r.all { it.startsWith("LOCAL CHECK ✓") } }
    /** Every progressive step is itself a valid scene and the last step shows everything. */
    private fun stepsConsistent(c: Construction) {
        check(c.steps.isNotEmpty() && c.steps.all { it.text.isNotBlank() && it.ids.isNotEmpty() })
        c.steps.indices.forEach { GeometryValidation.validate(DrawSteps.reveal(c.scene, c.steps, it)) }
        val all = DrawSteps.reveal(c.scene, c.steps, c.steps.lastIndex).objects.map { it.id }.toSet()
        check(all == c.scene.objects.map { it.id }.toSet()) { "objects never revealed: ${c.scene.objects.map { it.id }.toSet() - all}" }
    }

    @JvmStatic fun main(args: Array<String>) {
        // ---------- exact values ----------
        test("exact values parse radicals, fractions, π, degrees and units") {
            check(near(ExactValue.parse("2√3")!!, 2 * sqrt(3.0))); check(near(ExactValue.parse("4\\sqrt{5}")!!, 4 * sqrt(5.0)))
            check(near(ExactValue.parse("\\frac{6}{\\sqrt{3}}")!!, 6 / sqrt(3.0))); check(near(ExactValue.parse("336π")!!, 336 * PI))
            check(ExactValue.parse("60°") == 60.0 && ExactValue.parse("13 см") == 13.0 && ExactValue.parse("12,5") == 12.5)
            check(near(ExactValue.parse("√(2^2+(2√3)^2)")!!, 4.0)); check(ExactValue.parse("abc") == null && ExactValue.parse("") == null)
        }
        test("exact labels stay symbolic") { check(ExactValue.pretty(4 * sqrt(5.0)) == "4√5" && ExactValue.pretty(2 * sqrt(3.0)) == "2√3" && ExactValue.pretty(336 * PI) == "336π" && ExactValue.pretty(12.0) == "12" && ExactValue.pretty(sqrt(13.0)) == "√13") }

        // ---------- CASE 1: icosahedron, edge 4 ----------
        test("CASE 1 icosahedron: 20 triangular faces, 30 edges, S = 80√3") {
            val c = build("icosahedron", "edge" to "4")
            check(edges(c).size == 30 && edges(c).any { it.kind == "hidden_edge" } && edges(c).any { it.kind == "segment" })
            check(c.scene.objects.filterIsInstance<GeometryObject.Point>().size == 12)
            check(near(c.derived.getValue("S_face"), sqrt(3.0) / 4 * 16) && near(c.derived.getValue("S"), 20 * 4 * sqrt(3.0)) && c.derived["faces"] == 20.0)
            check(okCheck(c, "S = 80√3 см²")); stepsConsistent(c)
        }
        test("CASE 1 icosahedron net: 20 equilateral triangles, connected, no pentagons") {
            val c = build("icosahedron_net", "edge" to "4")
            val pts = c.scene.objects.filterIsInstance<GeometryObject.Point>().associateBy { it.id }
            val lengths = edges(c).map { hypot(pts.getValue(it.to).x - pts.getValue(it.from).x, pts.getValue(it.to).y - pts.getValue(it.from).y) }
            check(lengths.all { near(it, lengths.first(), 1e-9) })
            // Triangles = edge triples that close; a net of 20 triangles has 20 + 22 - 1 = 41 edges (Euler for a planar tree of faces).
            check(edges(c).size == 41 && pts.size == 22); stepsConsistent(c)
        }

        // ---------- CASE 2: cylinder, lateral = 2 base, axial diagonal 4√5 ----------
        test("CASE 2 cylinder: h = r, 5r² = 80 → r = h = 4; axial section rectangle and diagonal 4√5") {
            val r = sqrt(80.0 / 5); val h = r; check(near(r, 4.0) && near(2 * PI * r * h, 2 * PI * r * r))
            val c = build("cylinder", "radius" to "4", "height" to "4", "axial_diagonal" to "4√5", "axial_section" to "true")
            listOf("A_A1", "B_B1", "AB", "A1_B1", "A_B1", "OB").forEach { check(has(c, it)) { it } }
            check(has(c, "r_B_A_B1") && near(c.derived.getValue("d"), 4 * sqrt(5.0)))
            check(c.scene.objects.filterIsInstance<GeometryObject.Arc>().count { it.dashed } == 1)
            check(okCheck(c, "r = 4 см, h = 4 см")); stepsConsistent(c)
        }
        test("CASE 2 inconsistent cylinder data rejected") { rejects("INCONSISTENT") { build("cylinder", "radius" to "4", "height" to "4", "axial_diagonal" to "9") } }

        // ---------- CASE 3: regular triangular pyramid, a = 6, h = 2 ----------
        test("CASE 3 regular triangular pyramid: R = 2√3, SA = 4, SO ⟂ base") {
            val R = 6 / sqrt(3.0); check(near(sqrt(4 + R * R), 4.0))
            val c = build("regular_pyramid", "sides" to "3", "base_side" to "6", "height" to "2")
            check(near(c.derived.getValue("R"), 2 * sqrt(3.0)) && near(c.derived.getValue("SA"), 4.0))
            check(has(c, "SO") && has(c, "OA") && has(c, "r_O_S_A") && edge(c, "SO").kind == "hidden_edge" && edge(c, "OA").kind == "hidden_edge")
            check(listOf("AB", "BC", "CA", "SA", "SB", "SC").all { has(c, it) })
            check(okCheck(c, "SA = 4 см")); check(AnswerCheck.compare(c.derived, "SA = 5 см").single().startsWith("⚠")); stepsConsistent(c)
        }
        test("pyramid from lateral edge matches pyramid from height") {
            val a = build("regular_pyramid", "sides" to "3", "base_side" to "6", "lateral_edge" to "4"); check(near(a.derived.getValue("h"), 2.0))
            rejects("IMPOSSIBLE") { build("regular_pyramid", "sides" to "3", "base_side" to "6", "lateral_edge" to "3") }
        }

        // ---------- CASE 4: right rhombus prism, side 6, 60°, square lateral face ----------
        test("CASE 4 rhombus prism: longer diagonal 6√3, θ = 30° between AC₁ and its projection AC") {
            val longer = 2 * 6 * cos(PI / 6); check(near(longer, 6 * sqrt(3.0)) && near(atan(6 / longer) * 180 / PI, 30.0))
            val c = build("rhombus_prism", "side" to "6", "angle_A" to "60", "height" to "6")
            check(near(c.derived.getValue("AC"), 6 * sqrt(3.0)) && near(c.derived.getValue("theta"), 30.0))
            check(has(c, "A_C1") && has(c, "AC") && has(c, "r_C_A_C1"))
            val theta = c.scene.objects.filterIsInstance<GeometryObject.Angle>().single { it.label == "θ" }
            check(theta.vertex == "A" && theta.from == "C" && theta.to == "C1")
            check(okCheck(c, "θ = 30°")); stepsConsistent(c)
        }

        // ---------- CASE 5: triangle 13-14-15 rotated about AC ----------
        test("CASE 5 rotation about AC: BH = 12, AH = 5, HC = 9, S = 336π, double cone") {
            val ah = (13.0 * 13 - 15.0 * 15 + 14.0 * 14) / (2 * 14); check(near(ah, 5.0) && near(sqrt(169 - ah * ah), 12.0) && near(PI * 12 * (13 + 15), 336 * PI))
            val c = build("triangle_rotation", "AB" to "13", "BC" to "15", "CA" to "14", "axis" to "AC")
            check(near(c.derived.getValue("BH"), 12.0) && near(c.derived.getValue("AH"), 5.0) && near(c.derived.getValue("HC"), 9.0) && near(c.derived.getValue("S"), 336 * PI))
            // Two cones: apexes A and C, common base centred at H through B and its mirror B′.
            listOf("AB", "BC", "A_Bp", "Bp_C", "AH", "HC", "HB").forEach { check(has(c, it)) { it } }
            check(c.scene.objects.filterIsInstance<GeometryObject.Arc>().all { it.center == "H" } && has(c, "r_H_A_B"))
            check(okCheck(c, "S = 336π см²")); stepsConsistent(c)
        }
        test("obtuse rotation (cone with a cavity) is reported, not drawn as a double cone") { rejects("UNSUPPORTED_OBTUSE") { build("triangle_rotation", "AB" to "3", "BC" to "10", "CA" to "8", "axis" to "AC") } }

        // ---------- planar templates ----------
        test("triangle 13-14-15 with altitude from B: BH = 12, AH = 5, perpendicular verified") {
            val c = build("triangle", "AB" to "13", "BC" to "15", "CA" to "14", "altitude_from" to "B")
            check(near(c.derived.getValue("BH"), 12.0) && near(c.derived.getValue("AH"), 5.0) && near(c.derived.getValue("S"), 84.0))
            check(c.scene.constraints.any { it.kind == "perpendicular" }); stepsConsistent(c)
        }
        test("obtuse triangle altitude foot outside: extension drawn dashed") {
            val c = build("triangle", "AB" to "3", "BC" to "10", "CA" to "8", "altitude_from" to "B")
            check(edges(c).any { it.kind == "dashed_line" }); stepsConsistent(c)
        }
        test("SAS, ASA and equilateral triangles solved") {
            check(near(build("triangle", "AB" to "6", "BC" to "8", "angle_B" to "90").derived.getValue("AC"), 10.0))
            check(near(build("triangle", "AB" to "10", "angle_A" to "60", "angle_B" to "60").derived.getValue("BC"), 10.0))
            val e = build("triangle", "side" to "6", "median_from" to "C", "circumcenter" to "O", "incenter" to "I")
            check(near(e.derived.getValue("R"), 2 * sqrt(3.0)) && near(e.derived.getValue("r"), sqrt(3.0)) && near(e.derived.getValue("CM"), 3 * sqrt(3.0))); stepsConsistent(e)
        }
        test("impossible and ambiguous triangles rejected") {
            rejects("IMPOSSIBLE_TRIANGLE") { build("triangle", "AB" to "1", "BC" to "2", "CA" to "5") }
            rejects("UNDERDETERMINED") { build("triangle", "AB" to "5", "BC" to "7", "angle_C" to "30") }
            rejects("ANGLE_SUM") { build("triangle", "AB" to "5", "angle_A" to "100", "angle_B" to "90") }
        }
        test("quadrilaterals: diagonals and areas") {
            val r = build("rhombus", "side" to "6", "angle_A" to "60"); check(near(r.derived.getValue("AC"), 6 * sqrt(3.0)) && near(r.derived.getValue("BD"), 6.0)); stepsConsistent(r)
            val s = build("square", "side" to "5", "diagonals" to "true"); check(near(s.derived.getValue("AC"), 5 * sqrt(2.0)) && near(s.derived.getValue("S"), 25.0))
            val t = build("trapezoid", "AD" to "10", "BC" to "4", "height" to "4"); check(near(t.derived.getValue("AB"), 5.0) && near(t.derived.getValue("S"), 28.0)); stepsConsistent(t)
            check(near(build("rectangle", "AB" to "3", "AD" to "4").derived.getValue("BD"), 5.0) && near(build("parallelogram", "AB" to "4", "AD" to "6", "angle_A" to "30").derived.getValue("S"), 12.0))
        }
        test("circles: chord, tangent, inscribed angle") {
            val c = build("circle_chord", "radius" to "5", "AB" to "8"); check(near(c.derived.getValue("OM"), 3.0)); stepsConsistent(c)
            val t = build("circle_tangent", "radius" to "3", "OP" to "5"); check(near(t.derived.getValue("PA"), 4.0) && has(t, "r_A_O_P")); stepsConsistent(t)
            rejects("POINT_NOT_OUTSIDE") { build("circle_tangent", "radius" to "5", "OP" to "3") }
            check(near(build("circle_inscribed_angle", "radius" to "4", "angle_AOB" to "100").derived.getValue("angle_C"), 50.0))
        }
        test("all solids build, validate and reveal step by step") {
            listOf(build("cube", "edge" to "4"), build("rectangular_prism", "length" to "3", "width" to "4", "height" to "12"), build("right_triangular_prism", "side" to "6", "height" to "5"),
                build("cone", "radius" to "3", "height" to "4"), build("sphere", "radius" to "5"), build("regular_pyramid", "sides" to "4", "base_side" to "6", "apothem" to "5", "apothem_segment" to "true")).forEach(::stepsConsistent)
            check(near(build("rectangular_prism", "length" to "3", "width" to "4", "height" to "12").derived.getValue("d"), 13.0) && near(build("cone", "radius" to "3", "height" to "4").derived.getValue("l"), 5.0))
            check(near(build("regular_pyramid", "sides" to "4", "base_side" to "6", "apothem" to "5").derived.getValue("h"), 4.0))
        }
        test("cube space diagonal: hidden interior, right angle at the base, θ = arctan(1/√2)") {
            val c = build("cube", "edge" to "2"); check(near(c.derived.getValue("theta"), atan(1 / sqrt(2.0)) * 180 / PI)); check(edges(c).count { it.kind == "hidden_edge" } >= 3)
        }
        test("visible/hidden edges come from geometry: a cube shows 9 visible and 3 hidden box edges") {
            val c = build("cube", "edge" to "2", "space_diagonal" to "none")
            val box = edges(c).filter { e -> listOf(e.from, e.to).all { it.length <= 2 } }.take(12)
            check(box.count { it.kind == "segment" } == 9 && box.count { it.kind == "hidden_edge" } == 3)
        }
        test("convex solids: visible edges never cross on screen (visibility derived from 3D faces)") {
            listOf(build("icosahedron", "edge" to "4"), build("cube", "edge" to "4", "space_diagonal" to "none"), build("rhombus_prism", "side" to "6", "angle_A" to "60", "height" to "6", "space_diagonal" to "none"),
                build("regular_pyramid", "base_side" to "6", "height" to "2"), build("regular_pyramid", "sides" to "4", "base_side" to "6", "height" to "4"), build("right_triangular_prism", "side" to "6", "height" to "5")).forEach { c ->
                val p = c.scene.objects.filterIsInstance<GeometryObject.Point>().associateBy { it.id }; val vis = edges(c).filter { it.kind == "segment" }
                fun o(a: GeometryObject.Point, b: GeometryObject.Point, q: GeometryObject.Point) = (b.x - a.x) * (q.y - a.y) - (b.y - a.y) * (q.x - a.x)
                for (i in vis.indices) for (j in i + 1 until vis.size) {
                    val e = vis[i]; val f = vis[j]; if (setOf(e.from, e.to).intersect(setOf(f.from, f.to)).isNotEmpty()) continue
                    val a = p.getValue(e.from); val b = p.getValue(e.to); val x = p.getValue(f.from); val y = p.getValue(f.to)
                    check(!(o(a, b, x) * o(a, b, y) < -1e-9 && o(x, y, a) * o(x, y, b) < -1e-9)) { "${c.template}: ${e.id} crosses ${f.id}" }
                }
            }
        }
        test("drawing steps follow the question language") {
            check(build("regular_pyramid", "base_side" to "6", "height" to "2", lang = "kk").steps.first().text.contains("сызыңыз"))
            check(build("regular_pyramid", "base_side" to "6", "height" to "2", lang = "ru").steps.first().text.contains("Начертите"))
            check(build("regular_pyramid", "base_side" to "6", "height" to "2", lang = "en").steps.first().text.startsWith("Draw"))
        }
        test("unknown template and malformed values rejected") { rejects("UNSUPPORTED_TEMPLATE") { build("dodecahedron", "edge" to "1") }; rejects("VALUE") { build("sphere", "radius" to "five") }; rejects("NOT_POSITIVE") { build("sphere", "radius" to "-2") } }

        // ---------- structured output integration ----------
        fun withConstruction(template: String, vararg p: Pair<String, String>, answer: String = "SA = 4 см", highlight: List<String> = emptyList()): JsonObject {
            val r = MathChecks.fixture(); val q = r.getAsJsonArray("questions")[0].asJsonObject
            q.addProperty("final_answer_text", answer)
            q.add("construction", JsonObject().apply { addProperty("template", template); add("parameters", JsonArray().apply { p.forEach { (k, v) -> add(JsonObject().apply { addProperty("name", k); addProperty("value", v) }) } }) })
            q.getAsJsonArray("steps")[0].asJsonObject.add("diagram_highlight", JsonArray().apply { highlight.forEach { add(it) } })
            return r
        }
        test("construction replaces model coordinates; highlights resolved; answer cross-checked") {
            val q = MathContract.parse(withConstruction("regular_pyramid", "sides" to "3", "base_side" to "6", "height" to "2", highlight = listOf("OS", "AS")).toString()).questions.single()
            check(q.template == "regular_pyramid" && q.scene != null && q.drawSteps.size >= 4 && q.steps.single().highlights == listOf("SO", "SA"))
            check(q.checks.single() == "LOCAL CHECK ✓ SA = 4")
        }
        test("wrong answer flagged by the local construction") { check(MathContract.parse(withConstruction("regular_pyramid", "base_side" to "6", "height" to "2", answer = "SA = 6 см").toString()).questions.single().checks.single().startsWith("⚠")) }
        test("contradictory givens: no diagram, explicit warning, answer kept") {
            val q = MathContract.parse(withConstruction("triangle", "AB" to "1", "BC" to "2", "CA" to "5", answer = "AC = 10 см").toString()).questions.single()
            check(q.scene == null && q.warnings.any { it.contains("impossible") } && q.finalText == "AC = 10 см")
        }
        test("unavailable construction keeps a valid model diagram with warning") {
            val r = withConstruction("regular_pyramid", "base_side" to "6", answer = "AC = 10 см"); r.getAsJsonArray("questions")[0].asJsonObject.add("diagram", MathChecks.sceneJson())
            val q = MathContract.parse(r.toString()).questions.single(); check(q.scene != null && q.template == null && q.warnings.any { it.contains("MISSING") } && q.drawSteps.isNotEmpty())
        }
        test("answers saved before constructions existed still open") { check(MathContract.parse(MathChecks.fixture().toString()).questions.single().drawSteps.isEmpty()) }
        test("schema requires a nullable construction with the template list") {
            val q = MathContract.schema().getAsJsonObject("properties").getAsJsonObject("questions").getAsJsonObject("items")
            check(q.getAsJsonArray("required").any { it.asString == "construction" })
            check(q.toString().contains("triangle_rotation") && q.toString().contains("icosahedron_net"))
        }
        test("geometry prompt documents every template") { GeometryConstructions.templates.forEach { check(MathPrompts.geometry.contains(it)) { it } } }

        // ---------- DRAW navigation ----------
        test("DRAW tab steps forward/back within bounds and resets per question") {
            val doc = MathDocument(listOf(MathContract.parse(withConstruction("regular_pyramid", "base_side" to "6", "height" to "2").toString()).questions.single()))
            val steps = doc.questions.single().drawSteps.size
            val n = MathNavigation(); n.move(MathAction.DRAW.ordinal); n.activate(doc); check(n.tab == MathAction.DRAW)
            n.move(MathAction.NEXT.ordinal - n.selected); repeat(20) { n.activate(doc) }; check(n.drawStep == steps - 1 && n.step == 0)
            n.move(-1); repeat(20) { n.activate(doc) }; check(n.drawStep == 0)
            check(MathAction.values().take(5).map { it.title } == listOf("ANSWER", "STEPS", "DIAGRAM", "DRAW", "PROBLEM"))
        }
        test("offline demo worksheet cases: every formula supported, every highlight exists, every local check passes") {
            val qs = MathDemo.document.questions.filter { it.number.startsWith("W") }; check(qs.size == 6)
            qs.forEach { q ->
                val ids = q.scene!!.objects.map { it.id }.toSet()
                check(q.steps.all { s -> TexSafety.supported(s.latex) && s.highlights.all { it in ids } }) { q.number }
                check(TexSafety.supported(q.finalLatex) && TexSafety.supported(q.essentialLatex)) { q.number }
                check(q.checks.isNotEmpty() && q.checks.all { it.startsWith("LOCAL CHECK ✓") }) { "${q.number}: ${q.checks}" }
                check(q.drawSteps.isNotEmpty())
            }
        }
        println("$count construction checks passed (deterministic geometry; not image recognition, Android Canvas or hardware)")
    }
}
