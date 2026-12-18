package com.visionnative.glasses.geometry

import java.util.Locale
import kotlin.math.*

/**
 * Deterministic geometry constructions. The model names a template and exact parameters; every coordinate,
 * visibility decision, right angle and derived length is computed here. 3D relations are checked on 3D
 * coordinates before projection. Nothing here performs I/O or calls a model.
 */
class ConstructionError(val reason: String) : IllegalArgumentException("Construction rejected: $reason")
data class DrawStep(val text: String, val ids: Set<String>)
data class Construction(val template: String, val scene: GeometryScene, val steps: List<DrawStep>, val derived: Map<String, Double>,
    val aliases: Map<String, String>, val notes: List<String>)

/** Exact-value strings ("2√3", "4\\sqrt{5}", "6/√3", "\\frac{a}{b}", "336π", "60°", "13 см") → number. */
object ExactValue {
    fun parse(raw: String): Double? = runCatching { Parser(normalize(raw)).all() }.getOrNull()?.takeIf { it.isFinite() }
    fun normalize(raw: String): String {
        var s = raw.trim()
        listOf("\\left", "\\right", "\\,", "\\;", "\\!", "\\ ", "$").forEach { s = s.replace(it, "") }
        s = s.replace(Regex("\\\\(?:text|mathrm)\\{[^{}]*\\}"), "")
        listOf("^{\\circ}", "^\\circ", "\\circ", "°", "\\degree").forEach { s = s.replace(it, "") }
        repeat(6) {
            s = s.replace(Regex("\\\\[dt]?frac\\{([^{}]*)\\}\\{([^{}]*)\\}"), "(($1)/($2))")
            s = s.replace(Regex("\\\\sqrt\\{([^{}]*)\\}"), "√($1)")
        }
        s = s.replace("\\sqrt", "√").replace("\\pi", "π").replace("\\cdot", "*").replace("\\times", "*")
            .replace("·", "*").replace("×", "*").replace("−", "-").replace("–", "-")
        s = s.replace(Regex("(?i)sqrt"), "√").replace(Regex("(?i)pi"), "π")
        s = s.replace('{', '(').replace('}', ')').replace(',', '.')
        // Units and stray words (cm, см, м², …) carry no value.
        s = s.replace(Regex("[A-Za-zА-Яа-яЁёӘәҒғҚқҢңӨөҰұҮүҺһІі]+[²³]?"), "")
        return s.replace("²", "^2").replace("³", "^3").replace(" ", "")
    }
    private class Parser(val s: String) {
        var i = 0
        fun all(): Double { val v = expr(); require(i == s.length && s.isNotEmpty()); return v }
        fun expr(): Double { var v = term(); while (i < s.length && (s[i] == '+' || s[i] == '-')) { val op = s[i++]; val t = term(); v = if (op == '+') v + t else v - t }; return v }
        fun term(): Double {
            var v = power()
            while (i < s.length) when {
                s[i] == '*' -> { i++; v *= power() }
                s[i] == '/' -> { i++; v /= power() }
                s[i].isDigit() || s[i] == '.' || s[i] == '(' || s[i] == '√' || s[i] == 'π' -> v *= power()
                else -> return v
            }
            return v
        }
        fun power(): Double { val b = unary(); if (i < s.length && s[i] == '^') { i++; return b.pow(unary()) }; return b }
        fun unary(): Double = when { i < s.length && s[i] == '-' -> { i++; -unary() }; i < s.length && s[i] == '+' -> { i++; unary() }; else -> atom() }
        fun atom(): Double {
            require(i < s.length); val c = s[i]
            return when {
                c == '(' -> { i++; val v = expr(); require(i < s.length && s[i] == ')'); i++; v }
                c == '√' -> { i++; sqrt(atom()) }
                c == 'π' -> { i++; PI }
                c.isDigit() || c == '.' -> { val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++; s.substring(st, i).toDouble() }
                else -> throw IllegalArgumentException("token")
            }
        }
    }
    /** Short exact-looking label: 12, 2√3, 4√5, 336π, otherwise two decimals. */
    fun pretty(x: Double): String {
        fun near(a: Double, b: Double) = abs(a - b) <= 1e-7 * max(1.0, abs(b))
        if (near(x, x.roundToLong().toDouble())) return x.roundToLong().toString()
        val sq = x * x
        if (x > 0 && near(sq, sq.roundToLong().toDouble()) && sq < 1e6) {
            val n = sq.roundToLong(); var a = 1L; var k = 1L
            while (k * k <= n) { if (n % (k * k) == 0L) a = k; k++ }
            val b = n / (a * a); return if (a == 1L) "√$b" else "$a√$b"
        }
        val p = x / PI
        if (near(p, p.roundToLong().toDouble()) && p.roundToLong() != 0L) return "${p.roundToLong()}π"
        return String.format(Locale.US, "%.2f", x)
    }
}

internal data class P3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(b: P3) = P3(x + b.x, y + b.y, z + b.z)
    operator fun minus(b: P3) = P3(x - b.x, y - b.y, z - b.z)
    operator fun times(s: Double) = P3(x * s, y * s, z * s)
    fun dot(b: P3) = x * b.x + y * b.y + z * b.z
    fun cross(b: P3) = P3(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x)
    fun len() = sqrt(dot(this))
    fun norm() = this * (1 / len())
}

internal fun t(lang: String, en: String, ru: String, kk: String) = when (lang) { "ru" -> ru; "kk" -> kk; else -> en }

/** Display label for an internal id: A1 → A₁, Bp → B′. */
internal fun pointLabel(name: String): String =
    name.replace(Regex("p$"), "′").map { if (it.isDigit()) "₀₁₂₃₄₅₆₇₈₉"[it - '0'] else it }.joinToString("")

internal class Params(raw: List<Pair<String, String>>) {
    val map = raw.associate { (k, v) -> k.trim() to v.trim() }
    fun has(name: String) = map[name]?.isNotBlank() == true
    fun opt(vararg names: String): Double? {
        for (n in names) { val v = map[n] ?: continue; if (v.isBlank()) continue; return ExactValue.parse(v) ?: throw ConstructionError("VALUE:$n") }
        return null
    }
    fun num(vararg names: String) = opt(*names) ?: throw ConstructionError("MISSING:${names.first()}")
    fun pos(vararg names: String) = num(*names).also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:${names.first()}") }
    fun text(name: String) = map[name]?.takeIf { it.isNotBlank() }
    fun flag(name: String) = map[name]?.lowercase(Locale.ROOT) in setOf("true", "yes", "1")
    /** Vertex names: "ABC", "A,B,C" or "A B C"; each must be a valid id. */
    fun names(count: Int, default: String, key: String = "vertices"): List<String> {
        val raw = text(key) ?: default
        val parts = if (raw.contains(',') || raw.contains(' ')) raw.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() } else Regex("[A-Z][0-9]*").findAll(raw).map { it.value }.toList()
        if (parts.size != count || parts.distinct().size != count || parts.any { !it.matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}")) }) throw ConstructionError("VERTICES")
        return parts
    }
    fun name(key: String, default: String) = (text(key) ?: default).also { if (!it.matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}"))) throw ConstructionError("NAME:$key") }
}

/** Collects drawing-space geometry (y down) and the ordered construction steps, then scales into a scene. */
internal class Draft(val projection: String, val lang: String) {
    val pts = LinkedHashMap<String, Pair<Double, Double>>()
    val labels = HashMap<String, String?>()
    val objects = mutableListOf<GeometryObject>()
    val constraints = mutableListOf<GeometryConstraint>()
    val steps = mutableListOf<DrawStep>()
    val derived = LinkedHashMap<String, Double>()
    val aliases = HashMap<String, String>()
    val notes = mutableListOf<String>()
    private var current = mutableSetOf<String>()
    private val ids = HashSet<String>()
    fun step(en: String, ru: String, kk: String, block: () -> Unit) { current = mutableSetOf(); block(); if (current.isNotEmpty()) steps.add(DrawStep(t(lang, en, ru, kk), current)) }
    fun point(name: String, x: Double, y: Double, labelled: Boolean = true) {
        if (name in pts) { current.add(name); return }
        pts[name] = x to y; labels[name] = if (labelled) pointLabel(name) else null; current.add(name); ids.add(name)
    }
    fun add(o: GeometryObject) { if (ids.add(o.id)) objects.add(o); current.add(o.id) }
    fun seg(a: String, b: String, kind: String = "segment"): String {
        val id = if (a.length == 1 && b.length == 1) "$a$b" else "${a}_$b"
        (aliases["${a}_$b"])?.takeIf { it in ids }?.let { current.add(it); return it }
        listOf("$a$b", "$b$a", "${a}_$b", "${b}_$a").forEach { aliases.putIfAbsent(it, id) }
        if (id in ids) { current.add(id); return id }
        add(GeometryObject.Edge(id, kind, a, b)); return id
    }
    fun dim(edge: String, text: String) = add(GeometryObject.Label("d_$edge", "dimension_label", edge, text))
    fun right(v: String, a: String, b: String) = add(GeometryObject.Angle("r_${v}_${a}_$b", v, a, b, null, true))
    fun angle(v: String, a: String, b: String, label: String?) = add(GeometryObject.Angle("a_${v}_${a}_$b", v, a, b, label, false))
    fun arc(id: String, c: String, rx: Double, ry: Double, start: Double, sweep: Double, dashed: Boolean) = add(GeometryObject.Arc(id, c, rx, ry, start, sweep, dashed))
    fun circle(id: String, c: String, r: Double) = add(GeometryObject.Circle(id, c, r))
    fun curve(id: String, pts: List<Pair<Double, Double>>, dashed: Boolean = false) = add(GeometryObject.Curve(id, pts.map { it.first }, pts.map { it.second }, dashed))
    fun label(target: String, text: String, dx: Double = 0.0, dy: Double = 0.0) = add(GeometryObject.Label("l_$target", "label", target, text, dx, dy))
    fun rename(point: String, text: String?) { labels[point] = text }
    fun derive(value: Double, vararg names: String) { names.forEach { derived[it] = value } }
    fun dist(a: String, b: String): Double { val p = pts.getValue(a); val q = pts.getValue(b); return hypot(p.first - q.first, p.second - q.second) }

    fun build(template: String, description: String, approximate: Boolean): Construction {
        var minX = Double.MAX_VALUE; var minY = Double.MAX_VALUE; var maxX = -Double.MAX_VALUE; var maxY = -Double.MAX_VALUE
        fun grow(x: Double, y: Double) { minX = min(minX, x); minY = min(minY, y); maxX = max(maxX, x); maxY = max(maxY, y) }
        pts.values.forEach { (x, y) -> grow(x, y) }
        objects.forEach { o -> when (o) {
            is GeometryObject.Circle -> pts.getValue(o.center).let { (x, y) -> grow(x - o.radius, y - o.radius); grow(x + o.radius, y + o.radius) }
            is GeometryObject.Arc -> pts.getValue(o.center).let { (x, y) -> ArcGeometry.samples(x, y, o).forEach { (ax, ay) -> grow(ax, ay) } }
            is GeometryObject.Curve -> o.xs.indices.forEach { grow(o.xs[it], o.ys[it]) }
            else -> Unit
        } }
        val span = max(maxX - minX, maxY - minY).takeIf { it > 1e-9 } ?: throw ConstructionError("DEGENERATE")
        val s = 84.0 / span; val margin = 8.0
        val width = max((maxX - minX) * s + 2 * margin, 20.0); val height = max((maxY - minY) * s + 2 * margin, 20.0)
        val ox = (width - (maxX - minX) * s) / 2 - minX * s; val oy = (height - (maxY - minY) * s) / 2 - minY * s
        val points = pts.map { (id, p) -> GeometryObject.Point(id, ox + p.first * s, oy + p.second * s, labels[id]) }
        val scaled = objects.map { o -> when (o) {
            is GeometryObject.Circle -> o.copy(radius = o.radius * s)
            is GeometryObject.Arc -> o.copy(rx = o.rx * s, ry = o.ry * s)
            is GeometryObject.Curve -> o.copy(xs = o.xs.map { ox + it * s }, ys = o.ys.map { oy + it * s })
            else -> o
        } }
        val scene = GeometryScene(width, height, projection, approximate, description.take(300), points + scaled, constraints)
        try { GeometryValidation.validate(scene) } catch (_: InvalidScene) { throw ConstructionError("SCENE_INVALID") }
        return Construction(template, scene, steps.toList(), derived.toMap(), aliases.toMap(), notes.toList())
    }
}

/** "midpoints": "K:AC" or "K=AC, M:BB1": named midpoints of segments between points of a 3D solid (one drawing step each). */
internal fun markMidpoints(p: Params, draft: Draft, space: Space) {
    val raw = p.text("midpoints") ?: return
    raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.take(4).forEach { item ->
        val parts = item.split(':', '=').map { it.trim() }
        val ends = if (parts.size == 2) Regex("[A-Za-z][0-9]*").findAll(parts[1]).map { it.value }.toList() else emptyList()
        if (parts.size != 2 || ends.size != 2 || !parts[0].matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}"))) throw ConstructionError("MIDPOINTS")
        val name = parts[0]; val a = space.p[ends[0]] ?: throw ConstructionError("MIDPOINTS"); val b = space.p[ends[1]] ?: throw ConstructionError("MIDPOINTS")
        if (space.p.containsKey(name)) throw ConstructionError("MIDPOINTS")
        val seg = ends[0] + pointLabel(ends[1]).let { it }
        draft.step("Mark $name, the midpoint of $seg: ${ends[0]}$name = $name${pointLabel(ends[1])}.", "Отметьте $name — середину $seg: ${ends[0]}$name = $name${pointLabel(ends[1])}.", "$seg ортасы — $name нүктесін белгілеңіз: ${ends[0]}$name = $name${pointLabel(ends[1])}.") {
            space.put(draft, name, (a + b) * 0.5)
        }
    }
}

/** Orthographic view with world z up; horizontal circles project to axis-aligned ellipses. */
internal class Space(view: P3) {
    val view = view.norm()
    val u = P3(0.0, 0.0, 1.0).cross(this.view).norm()
    val v = this.view.cross(u)
    /** Ellipse ratio ry/rx of a horizontal circle. */
    val flatten = hypot(v.x, v.y)
    val p = LinkedHashMap<String, P3>()
    val faces = mutableListOf<List<String>>()
    fun proj(q: P3) = q.dot(u) to -q.dot(v)
    fun put(d: Draft, name: String, q: P3, labelled: Boolean = true) { p[name] = q; val (x, y) = proj(q); d.point(name, x, y, labelled) }
    private val center get() = faces.flatten().distinct().map { p.getValue(it) }.let { list -> list.fold(P3(0.0, 0.0, 0.0)) { a, b -> a + b } * (1.0 / list.size) }
    private fun normal(face: List<String>): P3 {
        val a = p.getValue(face[0]); val b = p.getValue(face[1]); val c = p.getValue(face[2])
        var n = (b - a).cross(c - a).norm()
        val fc = face.map { p.getValue(it) }.fold(P3(0.0, 0.0, 0.0)) { x, y -> x + y } * (1.0 / face.size)
        if (n.dot(fc - center) < 0) n = n * -1.0
        return n
    }
    fun visible(face: List<String>) = normal(face).dot(view) > 1e-9
    private fun consecutive(face: List<String>, a: String, b: String) = face.indices.any { i -> val x = face[i]; val y = face[(i + 1) % face.size]; (x == a && y == b) || (x == b && y == a) }
    private fun onFace(q: P3, face: List<String>): Boolean {
        val n = normal(face); val a = p.getValue(face[0])
        if (abs((q - a).dot(n)) > 1e-7) return false
        return face.indices.all { i -> val x = p.getValue(face[i]); val y = p.getValue(face[(i + 1) % face.size]); (y - x).cross(q - x).dot(n) >= -1e-7 } ||
            face.indices.all { i -> val x = p.getValue(face[i]); val y = p.getValue(face[(i + 1) % face.size]); (y - x).cross(q - x).dot(n) <= 1e-7 }
    }
    /** Edge of the solid: visible if an adjacent face is; a segment lying in a face follows it; anything inside is hidden. */
    fun kind(a: String, b: String): String {
        val adjacent = faces.filter { consecutive(it, a, b) }
        if (adjacent.isNotEmpty()) return if (adjacent.any { visible(it) }) "segment" else "hidden_edge"
        val qa = p.getValue(a); val qb = p.getValue(b)
        val lying = faces.filter { onFace(qa, it) && onFace(qb, it) }
        if (lying.isNotEmpty()) return if (lying.any { visible(it) }) "segment" else "hidden_edge"
        return "hidden_edge"
    }
    fun perpendicular(o: String, a: String, b: String) {
        val x = p.getValue(a) - p.getValue(o); val y = p.getValue(b) - p.getValue(o)
        if (abs(x.dot(y)) > 1e-7 * x.len() * y.len()) throw ConstructionError("NOT_PERPENDICULAR_3D:$o")
    }
}

object GeometryConstructions {
    val templates = listOf("triangle", "rectangle", "square", "rhombus", "parallelogram", "trapezoid",
        "circle_chord", "circle_tangent", "circle_inscribed_angle",
        "cube", "rectangular_prism", "right_triangular_prism", "rhombus_prism", "regular_pyramid",
        "cylinder", "cone", "sphere", "triangle_rotation", "icosahedron", "icosahedron_net") + SolidsAndNets.templates

    fun build(template: String, parameters: List<Pair<String, String>>, language: String = "en"): Construction {
        val p = Params(parameters); val lang = if (language in setOf("ru", "kk")) language else "en"
        return when (template) {
            "triangle" -> triangle(p, lang)
            "rectangle", "square", "rhombus", "parallelogram", "trapezoid" -> quadrilateral(template, p, lang)
            "circle_chord" -> circleChord(p, lang)
            "circle_tangent" -> circleTangent(p, lang)
            "circle_inscribed_angle" -> circleInscribed(p, lang)
            "cube", "rectangular_prism", "right_triangular_prism", "rhombus_prism" -> prism(template, p, lang)
            "regular_pyramid" -> pyramid(p, lang)
            "cylinder" -> cylinder(p, lang)
            "cone" -> cone(p, lang)
            "sphere" -> sphere(p, lang)
            "triangle_rotation" -> rotation(p, lang)
            "icosahedron" -> icosahedron(p, lang)
            "icosahedron_net" -> icosahedronNet(p, lang)
            in SolidsAndNets.templates -> SolidsAndNets.build(template, p, lang)
            else -> throw ConstructionError("UNSUPPORTED_TEMPLATE")
        }
    }

    // ---------- planar ----------

    private fun triangle(p: Params, lang: String): Construction {
        val (n1, n2, n3) = p.names(3, "ABC")
        fun side(x: String, y: String) = p.opt("$x$y", "$y$x")
        fun angleAt(x: String) = p.opt("angle_$x")?.also { if (it <= 0 || it >= 180) throw ConstructionError("ANGLE:$x") }
        val equal = p.opt("side")
        // Opposite sides: a=|n2 n3|, b=|n1 n3|, c=|n1 n2|.
        var a = side(n2, n3) ?: equal; var b = side(n1, n3) ?: equal; var c = side(n1, n2) ?: equal
        val gA = angleAt(n1); val gB = angleAt(n2); val gC = angleAt(n3)
        val angles = listOfNotNull(gA, gB, gC)
        var A = gA; var B = gB; var C = gC
        if (angles.size >= 2) {
            if (angles.size == 3 && abs(angles.sum() - 180) > 1e-6) throw ConstructionError("ANGLE_SUM")
            val fa = gA ?: (180 - gB!! - gC!!); val fb = gB ?: (180 - fa - gC!!); val fc = gC ?: (180 - fa - fb)
            if (fa <= 0 || fb <= 0 || fc <= 0) throw ConstructionError("ANGLE_SUM")
            val ga = a; val gb = b; val gc = c
            val k = when { ga != null -> ga / sin(fa * PI / 180); gb != null -> gb / sin(fb * PI / 180); gc != null -> gc / sin(fc * PI / 180); else -> throw ConstructionError("MISSING:side") }
            a = k * sin(fa * PI / 180); b = k * sin(fb * PI / 180); c = k * sin(fc * PI / 180); A = fa; B = fb; C = fc
        } else if (listOfNotNull(a, b, c).size == 2) {
            fun cosRule(x: Double, y: Double, deg: Double) = sqrt(x * x + y * y - 2 * x * y * cos(deg * PI / 180))
            val ga = a; val gb = b; val gc = c
            when {
                ga == null && gA != null -> a = cosRule(gb!!, gc!!, gA)
                gb == null && gB != null -> b = cosRule(ga!!, gc!!, gB)
                gc == null && gC != null -> c = cosRule(ga!!, gb!!, gC)
                else -> throw ConstructionError("UNDERDETERMINED_OR_SSA")
            }
        }
        val sa = a; val sb = b; val sc = c
        if (sa == null || sb == null || sc == null) throw ConstructionError("UNDERDETERMINED")
        triangleRest(p, lang, n1, n2, n3, sa, sb, sc, A, B, C, equal)?.let { return it }
        throw ConstructionError("UNDERDETERMINED")
    }

    private fun triangleRest(p: Params, lang: String, n1: String, n2: String, n3: String, a: Double, b: Double, c: Double, A: Double?, B: Double?, C: Double?, equal: Double?): Construction? {
        fun side(x: String, y: String) = p.opt("$x$y", "$y$x")
        if (a <= 0 || b <= 0 || c <= 0 || a + b <= c + 1e-9 || a + c <= b + 1e-9 || b + c <= a + 1e-9) throw ConstructionError("IMPOSSIBLE_TRIANGLE")
        val len = mapOf(setOf(n2, n3) to a, setOf(n1, n3) to b, setOf(n1, n2) to c)
        fun l(x: String, y: String) = len.getValue(setOf(x, y))
        val special = listOf("altitude_from", "median_from", "bisector_from").firstNotNullOfOrNull { p.text(it) }
        val apex = special ?: listOf(n1 to a, n2 to b, n3 to c).maxBy { it.second }.first.let { longestOpposite -> longestOpposite }
        if (apex !in listOf(n1, n2, n3)) throw ConstructionError("VERTEX:$apex")
        val (left, right) = listOf(n1, n2, n3).filter { it != apex }
        val d = l(left, right); val px = (l(left, apex).pow(2) - l(right, apex).pow(2) + d * d) / (2 * d); val py = sqrt(max(l(left, apex).pow(2) - px * px, 0.0))
        val draft = Draft("2d", lang)
        val given = { x: String, y: String -> side(x, y) != null || equal != null }
        draft.step("Draw side ${left}${right} = ${ExactValue.pretty(d)}.", "Начертите сторону ${left}${right} = ${ExactValue.pretty(d)}.", "${left}${right} = ${ExactValue.pretty(d)} қабырғасын сызыңыз.") {
            draft.point(left, 0.0, 0.0); draft.point(right, d, 0.0); val e = draft.seg(left, right); if (given(left, right)) draft.dim(e, ExactValue.pretty(d))
        }
        draft.step("Compass: arc of radius ${ExactValue.pretty(l(left, apex))} from $left and ${ExactValue.pretty(l(right, apex))} from $right; the intersection is $apex.",
            "Циркулем: дуга радиуса ${ExactValue.pretty(l(left, apex))} из $left и ${ExactValue.pretty(l(right, apex))} из $right; их пересечение — $apex.",
            "Циркульмен: $left нүктесінен ${ExactValue.pretty(l(left, apex))}, $right нүктесінен ${ExactValue.pretty(l(right, apex))} радиуспен доға; қиылысуы — $apex.") {
            draft.point(apex, px, -py)
        }
        draft.step("Connect $apex with $left and $right.", "Соедините $apex с $left и $right.", "$apex нүктесін $left және $right нүктелерімен қосыңыз.") {
            listOf(left, right).forEach { q -> val e = draft.seg(q, apex); if (given(q, apex)) draft.dim(e, ExactValue.pretty(l(q, apex))) }
            listOf(n1 to A, n2 to B, n3 to C).forEach { (v, deg) ->
                val others = listOf(n1, n2, n3).filter { it != v }
                if (deg != null && p.opt("angle_$v") != null) { if (abs(deg - 90) < 1e-9) draft.right(v, others[0], others[1]) else draft.angle(v, others[0], others[1], "${ExactValue.pretty(deg)}°") }
            }
        }
        val s = 0.5 * d * py
        draft.derive(a, "$n2$n3", "$n3$n2"); draft.derive(b, "$n1$n3", "$n3$n1"); draft.derive(c, "$n1$n2", "$n2$n1")
        draft.derive(s, "S"); draft.derive(a + b + c, "P")
        fun ang(x: Double, y: Double, z: Double) = acos(((y * y + z * z - x * x) / (2 * y * z)).coerceIn(-1.0, 1.0)) * 180 / PI
        draft.derive(ang(a, b, c), "angle_$n1"); draft.derive(ang(b, a, c), "angle_$n2"); draft.derive(ang(c, a, b), "angle_$n3")
        val baseEdge = draft.aliases.getValue("$left$right")
        p.text("altitude_from")?.let {
            val h = p.name("altitude_foot", "H")
            draft.step("Drop the perpendicular $apex$h to line $left$right and mark the right angle.", "Опустите перпендикуляр $apex$h на прямую $left$right и отметьте прямой угол.", "$apex нүктесінен $left$right түзуіне $apex$h перпендикулярын түсіріп, тік бұрышты белгілеңіз.") {
                draft.point(h, px, 0.0)
                when {
                    px < -1e-9 -> draft.seg(h, left, "dashed_line")
                    px > d + 1e-9 -> draft.seg(right, h, "dashed_line")
                }
                val alt = draft.seg(apex, h); draft.dim(alt, ExactValue.pretty(py))
                if (abs(px) > 1e-9 && abs(px - d) > 1e-9) { draft.right(h, apex, if (px > d / 2) left else right); draft.constraints.add(GeometryConstraint("perpendicular", alt, baseEdge, null, "derived")) }
            }
            draft.derive(py, "$apex$h", "$h$apex", "h"); draft.derive(abs(px), "$left$h", "$h$left"); draft.derive(abs(d - px), "$h$right", "$right$h")
        }
        p.text("median_from")?.let {
            val m = p.name("median_foot", "M")
            draft.step("Mark the midpoint $m of $left$right and draw the median $apex$m.", "Отметьте середину $m стороны $left$right и проведите медиану $apex$m.", "$left$right қабырғасының ортасы $m нүктесін белгілеп, $apex$m медианасын жүргізіңіз.") {
                draft.point(m, d / 2, 0.0); draft.seg(apex, m)
                val e1 = draft.seg(left, m); val e2 = draft.seg(m, right)
                draft.add(GeometryObject.Mark("m1_$m", "equal_mark", e1, 1)); draft.add(GeometryObject.Mark("m2_$m", "equal_mark", e2, 1))
            }
            draft.derive(hypot(px - d / 2, py), "$apex$m", "$m$apex")
        }
        p.text("bisector_from")?.let {
            val f = p.name("bisector_foot", "L")
            val lx = d * l(left, apex) / (l(left, apex) + l(right, apex))
            draft.step("Draw the bisector $apex$f: it divides $left$right in the ratio ${ExactValue.pretty(l(left, apex))}:${ExactValue.pretty(l(right, apex))}.",
                "Проведите биссектрису $apex$f: она делит $left$right в отношении ${ExactValue.pretty(l(left, apex))}:${ExactValue.pretty(l(right, apex))}.",
                "$apex$f биссектрисасын жүргізіңіз: ол $left$right қабырғасын ${ExactValue.pretty(l(left, apex))}:${ExactValue.pretty(l(right, apex))} қатынасында бөледі.") {
                draft.point(f, lx, 0.0); draft.seg(apex, f); draft.angle(apex, left, f, null); draft.angle(apex, f, right, null)
            }
            draft.derive(hypot(px - lx, py), "$apex$f", "$f$apex")
        }
        val pa = 0.0 to 0.0; val pb = d to 0.0; val pc = px to -py
        p.text("circumcenter")?.let { o ->
            val dd = 2 * (pa.first * (pb.second - pc.second) + pb.first * (pc.second - pa.second) + pc.first * (pa.second - pb.second))
            fun sq(q: Pair<Double, Double>) = q.first * q.first + q.second * q.second
            val ux = (sq(pa) * (pb.second - pc.second) + sq(pb) * (pc.second - pa.second) + sq(pc) * (pa.second - pb.second)) / dd
            val uy = (sq(pa) * (pc.first - pb.first) + sq(pb) * (pa.first - pc.first) + sq(pc) * (pb.first - pa.first)) / dd
            val r = hypot(ux, uy)
            draft.step("Circumcircle: centre $o where the perpendicular bisectors meet, radius R = ${ExactValue.pretty(r)}.", "Описанная окружность: центр $o — пересечение серединных перпендикуляров, R = ${ExactValue.pretty(r)}.", "Сырттай сызылған шеңбер: центрі $o — орта перпендикулярлардың қиылысуы, R = ${ExactValue.pretty(r)}.") {
                draft.point(o, ux, uy); draft.circle("circ_$o", o, r)
            }
            draft.derive(r, "R")
        }
        p.text("incenter")?.let { i ->
            val la = l(right, apex); val lb = l(left, apex); val lc = d
            val per = la + lb + lc
            val ix = (la * pa.first + lb * pb.first + lc * pc.first) / per; val iy = (la * pa.second + lb * pb.second + lc * pc.second) / per
            val r = 2 * s / per
            draft.step("Incircle: centre $i where the bisectors meet, radius r = ${ExactValue.pretty(r)}.", "Вписанная окружность: центр $i — пересечение биссектрис, r = ${ExactValue.pretty(r)}.", "Іштей сызылған шеңбер: центрі $i — биссектрисалардың қиылысуы, r = ${ExactValue.pretty(r)}.") {
                draft.point(i, ix, iy); draft.circle("inc_$i", i, r)
            }
            draft.derive(r, "r")
        }
        markFind(draft, p)
        return draft.build("triangle", "Triangle $n1$n2$n3 constructed from the given values", false)
    }

    /** Unknown segments named in "find" get a "?" label. */
    private fun markFind(draft: Draft, p: Params) {
        val wanted = p.text("find")?.split(',', ' ', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val targets = wanted.mapNotNull { draft.aliases[it] }.filter { e -> draft.objects.none { it is GeometryObject.Label && it.target == e } }
        if (targets.isNotEmpty()) draft.step("Mark the unknown with “?”.", "Отметьте искомое знаком «?».", "Ізделетін шаманы «?» белгісімен белгілеңіз.") { targets.forEach { draft.add(GeometryObject.Label("q_$it", "dimension_label", it, "?")) } }
    }

    private fun quadrilateral(kind: String, p: Params, lang: String): Construction {
        val (A, B, C, D) = p.names(4, "ABCD")
        val draft = Draft("2d", lang)
        val ad: Double; val ab: Double; val alpha: Double
        var bOffset: Pair<Double, Double>? = null
        when (kind) {
            "square" -> { ad = p.pos("side", "$A$B", "$A$D"); ab = ad; alpha = 90.0 }
            "rectangle" -> { ad = p.pos("$A$D", "$B$C"); ab = p.pos("$A$B", "$C$D"); alpha = 90.0 }
            "rhombus" -> { ad = p.pos("side", "$A$B"); ab = ad; alpha = p.num("angle_$A", "angle") }
            "parallelogram" -> { ad = p.pos("$A$D", "$B$C"); ab = p.pos("$A$B", "$C$D"); alpha = p.num("angle_$A", "angle") }
            else -> {
                ad = p.pos("$A$D"); val bc = p.pos("$B$C"); val h = p.pos("height", "h")
                val leg = p.opt("$A$B")
                val bx = if (leg != null) { if (leg < h) throw ConstructionError("IMPOSSIBLE_TRAPEZOID"); sqrt(leg * leg - h * h) } else (ad - bc) / 2
                if (bx + bc > ad + 1e-9 && leg == null) throw ConstructionError("IMPOSSIBLE_TRAPEZOID")
                bOffset = bx to h; ab = hypot(bx, h); alpha = atan2(h, bx) * 180 / PI
                draft.derive(bc, "$B$C", "$C$B"); draft.derive(h, "h")
            }
        }
        if (kind != "trapezoid" && (alpha <= 0 || alpha >= 180)) throw ConstructionError("ANGLE:$A")
        val bx = bOffset?.first ?: ab * cos(alpha * PI / 180); val by = bOffset?.second ?: ab * sin(alpha * PI / 180)
        val cx = if (kind == "trapezoid") bx + p.pos("$B$C") else bx + ad; val cy = by
        draft.step("Draw $A$D = ${ExactValue.pretty(ad)}.", "Начертите $A$D = ${ExactValue.pretty(ad)}.", "$A$D = ${ExactValue.pretty(ad)} кесіндісін сызыңыз.") {
            draft.point(A, 0.0, 0.0); draft.point(D, ad, 0.0); draft.dim(draft.seg(A, D), ExactValue.pretty(ad))
        }
        draft.step(if (abs(alpha - 90) < 1e-9) "Raise the perpendicular $A$B = ${ExactValue.pretty(ab)}." else "Construct $A$B = ${ExactValue.pretty(ab)} at ${ExactValue.pretty(alpha)}° to $A$D.",
            if (abs(alpha - 90) < 1e-9) "Восставьте перпендикуляр $A$B = ${ExactValue.pretty(ab)}." else "Постройте $A$B = ${ExactValue.pretty(ab)} под углом ${ExactValue.pretty(alpha)}° к $A$D.",
            if (abs(alpha - 90) < 1e-9) "$A$B = ${ExactValue.pretty(ab)} перпендикулярын тұрғызыңыз." else "$A$D кесіндісіне ${ExactValue.pretty(alpha)}° бұрышпен $A$B = ${ExactValue.pretty(ab)} салыңыз.") {
            draft.point(B, bx, -by); val e = draft.seg(A, B); if (kind != "trapezoid" || p.has("$A$B")) draft.dim(e, ExactValue.pretty(ab))
            if (abs(alpha - 90) < 1e-9) draft.right(A, B, D) else if (kind != "trapezoid") draft.angle(A, D, B, "${ExactValue.pretty(alpha)}°")
        }
        draft.step("Complete the figure: point $C and sides $B$C, $C$D.", "Достройте фигуру: точка $C, стороны $B$C и $C$D.", "Фигураны толықтырыңыз: $C нүктесі, $B$C және $C$D қабырғалары.") {
            draft.point(C, cx, -cy); val bc = draft.seg(B, C); draft.seg(C, D)
            if (kind == "trapezoid") draft.dim(bc, ExactValue.pretty(cx - bx))
        }
        val ac = hypot(cx, cy); val bd = hypot(ad - bx, by)
        if (p.flag("diagonals") || kind == "rhombus" || p.text("find")?.let { f -> listOf("$A$C", "$C$A", "$B$D", "$D$B").any { it in f } } == true) {
            draft.step("Draw the diagonals $A$C and $B$D.", "Проведите диагонали $A$C и $B$D.", "$A$C және $B$D диагональдарын жүргізіңіз.") {
                draft.seg(A, C, "dashed_line"); draft.seg(B, D, "dashed_line")
            }
        }
        draft.derive(ad, "$A$D", "$D$A"); draft.derive(ab, "$A$B", "$B$A"); draft.derive(ac, "$A$C", "$C$A"); draft.derive(bd, "$B$D", "$D$B")
        draft.derive(if (kind == "trapezoid") (ad + (cx - bx)) / 2 * by else ad * by, "S")
        markFind(draft, p)
        return draft.build(kind, "${kind.replaceFirstChar { it.uppercase() }} $A$B$C$D constructed from the given values", false)
    }

    private fun circleChord(p: Params, lang: String): Construction {
        val o = p.name("center", "O"); val (a, b) = p.names(2, "AB")
        val r = p.pos("radius", "r")
        val chord = p.opt("$a$b", "chord") ?: p.opt("angle_${a}${o}${b}", "central_angle")?.let { 2 * r * sin(it * PI / 360) } ?: throw ConstructionError("MISSING:chord")
        if (chord <= 0 || chord > 2 * r + 1e-9) throw ConstructionError("IMPOSSIBLE_CHORD")
        val dist = sqrt(max(r * r - chord * chord / 4, 0.0)); val m = p.name("midpoint", "M")
        val draft = Draft("2d", lang)
        draft.step("Draw the circle with centre $o and radius ${ExactValue.pretty(r)}.", "Начертите окружность с центром $o и радиусом ${ExactValue.pretty(r)}.", "Центрі $o, радиусы ${ExactValue.pretty(r)} шеңбер сызыңыз.") { draft.point(o, 0.0, 0.0); draft.circle("circle_$o", o, r) }
        draft.step("Draw the chord $a$b = ${ExactValue.pretty(chord)}.", "Проведите хорду $a$b = ${ExactValue.pretty(chord)}.", "$a$b = ${ExactValue.pretty(chord)} хордасын жүргізіңіз.") {
            draft.point(a, -chord / 2, dist); draft.point(b, chord / 2, dist); draft.dim(draft.seg(a, b), ExactValue.pretty(chord))
            draft.seg(o, a); draft.seg(o, b)
        }
        if (dist > 1e-9) draft.step("Drop $o$m ⟂ $a$b; $m is the midpoint of the chord.", "Опустите $o$m ⟂ $a$b; $m — середина хорды.", "$o$m ⟂ $a$b түсіріңіз; $m — хорданың ортасы.") {
            draft.point(m, 0.0, dist); val e = draft.seg(o, m, "dashed_line"); draft.right(m, o, b); draft.dim(e, ExactValue.pretty(dist))
        }
        draft.derive(chord, "$a$b", "$b$a"); draft.derive(dist, "$o$m", "$m$o", "d"); draft.derive(2 * asin(chord / (2 * r)) * 180 / PI, "angle_$a$o$b")
        return draft.build("circle_chord", "Circle ($o, ${ExactValue.pretty(r)}) with chord $a$b", false)
    }

    private fun circleTangent(p: Params, lang: String): Construction {
        val o = p.name("center", "O"); val pt = p.name("point", "P"); val (a, b) = p.names(2, "AB")
        val r = p.pos("radius", "r"); val d = p.pos("$o$pt", "distance")
        if (d <= r) throw ConstructionError("POINT_NOT_OUTSIDE")
        val tan = sqrt(d * d - r * r); val ax = r * r / d; val ay = r * tan / d
        val draft = Draft("2d", lang)
        draft.step("Draw the circle ($o, ${ExactValue.pretty(r)}) and point $pt with $o$pt = ${ExactValue.pretty(d)}.", "Начертите окружность ($o, ${ExactValue.pretty(r)}) и точку $pt, $o$pt = ${ExactValue.pretty(d)}.", "($o, ${ExactValue.pretty(r)}) шеңберін және $o$pt = ${ExactValue.pretty(d)} болатын $pt нүктесін сызыңыз.") {
            draft.point(o, 0.0, 0.0); draft.circle("circle_$o", o, r); draft.point(pt, d, 0.0); draft.dim(draft.seg(o, pt, "dashed_line"), ExactValue.pretty(d))
        }
        draft.step("Tangents $pt$a and $pt$b touch where the radius is perpendicular to the tangent.", "Касательные $pt$a и $pt$b: радиус в точке касания перпендикулярен касательной.", "$pt$a және $pt$b жанамалары: жанасу нүктесіндегі радиус жанамаға перпендикуляр.") {
            draft.point(a, ax, -ay); draft.point(b, ax, ay)
            draft.dim(draft.seg(pt, a), ExactValue.pretty(tan)); draft.seg(pt, b); draft.seg(o, a); draft.seg(o, b)
            draft.right(a, o, pt); draft.right(b, o, pt)
        }
        draft.derive(tan, "$pt$a", "$a$pt", "$pt$b", "$b$pt"); draft.derive(2 * asin(r / d) * 180 / PI, "angle_$a$pt$b")
        return draft.build("circle_tangent", "Tangents from $pt to circle ($o, ${ExactValue.pretty(r)})", false)
    }

    private fun circleInscribed(p: Params, lang: String): Construction {
        val o = p.name("center", "O"); val (a, b, c) = p.names(3, "ABC")
        val r = p.pos("radius", "r"); val central = p.num("angle_$a$o$b", "central_angle")
        if (central <= 0 || central >= 180) throw ConstructionError("ANGLE:central")
        val h = central * PI / 360
        val draft = Draft("2d", lang)
        draft.step("Draw the circle with centre $o.", "Начертите окружность с центром $o.", "Центрі $o шеңбер сызыңыз.") { draft.point(o, 0.0, 0.0); draft.circle("circle_$o", o, r) }
        draft.step("Central angle $a$o$b = ${ExactValue.pretty(central)}°.", "Центральный угол $a$o$b = ${ExactValue.pretty(central)}°.", "$a$o$b центрлік бұрышы = ${ExactValue.pretty(central)}°.") {
            draft.point(a, -r * sin(h), r * cos(h)); draft.point(b, r * sin(h), r * cos(h)); draft.seg(o, a); draft.seg(o, b); draft.angle(o, a, b, "${ExactValue.pretty(central)}°")
        }
        draft.step("Inscribed angle $a$c$b on the same arc is half of it.", "Вписанный угол $a$c$b, опирающийся на ту же дугу, равен половине.", "Сол доғаға тірелген $a$c$b іштей сызылған бұрышы оның жартысына тең.") {
            draft.point(c, 0.0, -r); draft.seg(c, a); draft.seg(c, b); draft.angle(c, a, b, "${ExactValue.pretty(central / 2)}°")
        }
        draft.derive(central / 2, "angle_$a$c$b", "angle_$c"); draft.derive(2 * r * sin(h), "$a$b", "$b$a")
        return draft.build("circle_inscribed_angle", "Central and inscribed angles on arc $a$b", false)
    }

    // ---------- solids ----------

    private val solidView = P3(4.0, -6.0, 5.0)
    private val roundView = P3(0.0, -1.0, 0.35)

    private fun prism(kind: String, p: Params, lang: String): Construction {
        val draft = Draft("orthographic", lang); val space = Space(if (kind == "right_triangular_prism") P3(5.0, -6.0, 4.0) else solidView)
        val base: List<String>; val coords: List<Pair<Double, Double>>; val h: Double
        when (kind) {
            "cube" -> { base = p.names(4, "ABCD"); val a = p.pos("edge", "a", "side"); coords = listOf(0.0 to 0.0, a to 0.0, a to a, 0.0 to a); h = a }
            "rectangular_prism" -> { base = p.names(4, "ABCD"); val a = p.pos("length", "a", "${base[0]}${base[1]}"); val b = p.pos("width", "b", "${base[1]}${base[2]}"); h = p.pos("height", "c", "h"); coords = listOf(0.0 to 0.0, a to 0.0, a to b, 0.0 to b) }
            "rhombus_prism" -> {
                base = p.names(4, "ABCD"); val a = p.pos("side", "a"); val al = p.num("angle_${base[0]}", "angle"); h = p.pos("height", "h")
                if (al <= 0 || al >= 180) throw ConstructionError("ANGLE")
                val bx = a * cos(al * PI / 180); val by = a * sin(al * PI / 180)
                coords = listOf(0.0 to 0.0, a to 0.0, a + bx to by, bx to by)
            }
            else -> {
                base = p.names(3, "ABC"); h = p.pos("height", "h"); val eq = p.opt("side")
                val ab = p.opt("${base[0]}${base[1]}") ?: eq ?: throw ConstructionError("MISSING:side"); val bc = p.opt("${base[1]}${base[2]}") ?: eq ?: ab; val ca = p.opt("${base[2]}${base[0]}") ?: eq ?: ab
                if (ab + bc <= ca || ab + ca <= bc || bc + ca <= ab) throw ConstructionError("IMPOSSIBLE_TRIANGLE")
                val cx = (ca * ca - bc * bc + ab * ab) / (2 * ab); coords = listOf(0.0 to 0.0, ab to 0.0, cx to sqrt(ca * ca - cx * cx))
            }
        }
        // Centre the base at the origin so the default view sees a balanced solid.
        val mx = coords.map { it.first }.average(); val my = coords.map { it.second }.average()
        val top = base.map { it + "1" }
        base.forEachIndexed { i, n -> space.p[n] = P3(coords[i].first - mx, coords[i].second - my, 0.0) }
        top.forEachIndexed { i, n -> space.p[n] = P3(coords[i].first - mx, coords[i].second - my, h) }
        space.faces.add(base); space.faces.add(top)
        base.indices.forEach { i -> val j = (i + 1) % base.size; space.faces.add(listOf(base[i], base[j], top[j], top[i])) }
        fun len(a: String, b: String) = (space.p.getValue(a) - space.p.getValue(b)).len()
        val baseName = base.joinToString(""); val topName = top.joinToString("") { pointLabel(it) }
        draft.step("Draw the base $baseName as a parallelogram-like projection (hidden sides dashed).", "Начертите основание $baseName в проекции (невидимые стороны пунктиром).", "$baseName табанын проекцияда сызыңыз (көрінбейтін қабырғалар үзік сызықпен).") {
            base.forEach { space.put(draft, it, space.p.getValue(it)) }
            base.indices.forEach { i -> val a = base[i]; val b = base[(i + 1) % base.size]; draft.seg(a, b, space.kind(a, b)) }
            draft.dim(draft.aliases.getValue("${base[0]}${base[1]}"), ExactValue.pretty(len(base[0], base[1])))
            if (kind == "rectangular_prism" || kind == "right_triangular_prism") draft.dim(draft.aliases.getValue("${base[1]}${base[2]}"), ExactValue.pretty(len(base[1], base[2])))
            if (kind == "rhombus_prism") draft.angle(base[0], base[1], base[3], "${ExactValue.pretty(p.num("angle_${base[0]}", "angle"))}°")
        }
        draft.step("Draw the vertical lateral edges of height ${ExactValue.pretty(h)}.", "Проведите вертикальные боковые рёбра высотой ${ExactValue.pretty(h)}.", "Биіктігі ${ExactValue.pretty(h)} тік бүйір қырларын жүргізіңіз.") {
            base.indices.forEach { i -> space.put(draft, top[i], space.p.getValue(top[i])); draft.seg(base[i], top[i], space.kind(base[i], top[i])) }
            // Height on the outermost (leftmost on screen) lateral edge, where the label has free space.
            val outer = base.indices.minBy { space.proj(space.p.getValue(base[it])).first }
            draft.dim(draft.aliases.getValue("${base[outer]}_${top[outer]}"), ExactValue.pretty(h))
        }
        draft.step("Draw the upper base $topName.", "Начертите верхнее основание $topName.", "$topName жоғарғы табанын сызыңыз.") {
            top.indices.forEach { i -> val a = top[i]; val b = top[(i + 1) % top.size]; draft.seg(a, b, space.kind(a, b)) }
        }
        draft.derive(h, "h", "${base[0]}${top[0]}", "${base[0]}_${top[0]}")
        base.indices.forEach { i -> val a = base[i]; val b = base[(i + 1) % base.size]; draft.derive(len(a, b), "$a$b", "$b$a") }
        if (base.size == 4) { draft.derive(len(base[0], base[2]), "${base[0]}${base[2]}", "${base[2]}${base[0]}"); draft.derive(len(base[1], base[3]), "${base[1]}${base[3]}", "${base[3]}${base[1]}") }
        // Space diagonal, its projection on the base and the angle between them (requested or longest by default for rhombus prisms).
        val requested = p.text("space_diagonal")?.let { s -> Regex("[A-Z][0-9]*").findAll(s).map { it.value }.toList() }
        val disabled = p.text("space_diagonal")?.lowercase(Locale.ROOT) in setOf("none", "false", "no")
        val diag = when {
            disabled -> null
            requested != null && requested.size == 2 -> requested
            kind == "rhombus_prism" || kind == "rectangular_prism" || kind == "cube" -> {
                val first = if (len(base[0], base[2]) >= len(base[1], base[3])) 0 else 1
                listOf(base[first], top[first + 2])
            }
            else -> null
        }
        if (diag != null) {
            val (d0, d1) = diag
            if (d0 !in space.p || d1 !in space.p) throw ConstructionError("SPACE_DIAGONAL")
            val lower = if (d0 in base) d0 else d1; val upper = if (lower == d0) d1 else d0
            if (upper !in top) throw ConstructionError("SPACE_DIAGONAL")
            val foot = base[top.indexOf(upper)]
            space.perpendicular(foot, lower, upper)
            val theta = atan2(h, len(lower, foot)) * 180 / PI
            draft.step("Space diagonal ${pointLabel(lower)}${pointLabel(upper)} and its projection ${lower}${foot} on the base; θ is the angle between them (right angle at $foot).",
                "Диагональ ${pointLabel(lower)}${pointLabel(upper)} и её проекция ${lower}${foot} на основание; θ — угол между ними (прямой угол при $foot).",
                "${pointLabel(lower)}${pointLabel(upper)} диагоналі және оның табандағы ${lower}${foot} проекциясы; θ — олардың арасындағы бұрыш ($foot нүктесінде тік бұрыш).") {
                draft.seg(lower, upper, space.kind(lower, upper)); val pr = draft.seg(lower, foot, space.kind(lower, foot)); draft.dim(pr, ExactValue.pretty(len(lower, foot)))
                draft.right(foot, lower, upper); draft.angle(lower, foot, upper, "θ")
            }
            draft.derive(len(lower, upper), "$lower$upper", "${lower}_$upper", "$upper$lower", "d"); draft.derive(theta, "theta", "θ", "angle")
        }
        val area = when (kind) { "right_triangular_prism" -> { val (a, b, c) = base.map { space.p.getValue(it) }; (b - a).cross(c - a).len() / 2 }
            else -> { val a = space.p.getValue(base[0]); (space.p.getValue(base[1]) - a).cross(space.p.getValue(base[3]) - a).len() } }
        draft.derive(area, "S_base"); draft.derive(area * h, "V")
        markFind(draft, p)
        markMidpoints(p, draft, space)
        return draft.build(kind, "${kind.replace('_', ' ')} $baseName$topName — orthographic schematic; right angles checked in 3D", true)
    }

    private fun bestPyramidTurn(space: Space, n: Int, big: Double, h: Double): Double {
        fun segDist(p: Pair<Double, Double>, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
            val dx = b.first - a.first; val dy = b.second - a.second; val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (((p.first - a.first) * dx + (p.second - a.second) * dy) / len).coerceIn(0.0, 1.0)
            return hypot(p.first - a.first - t * dx, p.second - a.second - t * dy)
        }
        fun clearance(turn: Double): Double {
            val ph = -PI / 2 - PI / n + turn
            val pts = (0 until n).map { space.proj(P3(big * cos(ph + 2 * PI * it / n), big * sin(ph + 2 * PI * it / n), 0.0)) } +
                listOf(space.proj(P3(0.0, 0.0, h)), space.proj(P3(0.0, 0.0, 0.0)))
            val apex = n; val centre = n + 1
            val edges = (0 until n).flatMap { listOf(it to (it + 1) % n, it to apex) } + listOf(centre to apex, 0 to centre)
            return pts.indices.minOf { k -> edges.filter { (a, b) -> k != a && k != b }.minOf { (a, b) -> segDist(pts[k], pts[a], pts[b]) } } / big
        }
        val keep = clearance(0.0)
        val (score, turn) = (-12..12).map { val t = it * 5 * PI / 180; clearance(t) to t }.maxBy { it.first }
        return if (score > keep * 1.25 + 0.01) turn else 0.0
    }

    private fun pyramid(p: Params, lang: String): Construction {
        val n = (p.opt("sides", "n") ?: 3.0).roundToInt(); if (n !in 3..6) throw ConstructionError("SIDES")
        val base = p.names(n, "ABCDEF".take(n)); val s = p.name("apex", "S"); val o = p.name("center", "O")
        val a = p.pos("base_side", "side", "a")
        val big = a / (2 * sin(PI / n)); val small = a / (2 * tan(PI / n))
        val h = p.opt("height", "h", "$s$o")?.also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:height") }
            ?: p.opt("lateral_edge", "$s${base[0]}")?.let { l -> if (l <= big) throw ConstructionError("IMPOSSIBLE_PYRAMID"); sqrt(l * l - big * big) }
            ?: p.opt("apothem")?.let { m -> if (m <= small) throw ConstructionError("IMPOSSIBLE_PYRAMID"); sqrt(m * m - small * small) }
            ?: throw ConstructionError("MISSING:height")
        val draft = Draft("orthographic", lang); val space = Space(P3(2.4, -7.0, 3.2))
        // First base vertex towards the viewer's front-left so the height triangle is visible; then turn the base by
        // the angle (±60°) that keeps every projected vertex furthest from edges it is not on. A fixed angle let a
        // back vertex land on a lateral edge (triangular pyramid: C drawn on SB).
        val phase = -PI / 2 - PI / n + if (n == 3) bestPyramidTurn(space, n, big, h) else 0.0
        base.forEachIndexed { i, v -> val ang = phase + 2 * PI * i / n; space.p[v] = P3(big * cos(ang), big * sin(ang), 0.0) }
        space.p[s] = P3(0.0, 0.0, h); space.p[o] = P3(0.0, 0.0, 0.0)
        space.faces.add(base); base.indices.forEach { i -> space.faces.add(listOf(base[i], base[(i + 1) % n], s)) }
        space.perpendicular(o, s, base[0])
        val baseName = base.joinToString("")
        draft.step(if (n == 3) "Draw the base triangle $baseName (equilateral, side ${ExactValue.pretty(a)})." else "Draw the regular base $baseName (side ${ExactValue.pretty(a)}).",
            if (n == 3) "Начертите основание — правильный треугольник $baseName со стороной ${ExactValue.pretty(a)}." else "Начертите правильное основание $baseName со стороной ${ExactValue.pretty(a)}.",
            if (n == 3) "Табанын — қабырғасы ${ExactValue.pretty(a)} дұрыс $baseName үшбұрышын сызыңыз." else "Қабырғасы ${ExactValue.pretty(a)} дұрыс $baseName табанын сызыңыз.") {
            base.forEach { space.put(draft, it, space.p.getValue(it)) }
            base.indices.forEach { i -> val x = base[i]; val y = base[(i + 1) % n]; draft.seg(x, y, space.kind(x, y)) }
            draft.dim(draft.aliases.getValue("${base[0]}${base[1]}"), ExactValue.pretty(a))
        }
        draft.step("Mark the centre $o of the base (${if (n == 3) "intersection of medians" else "intersection of diagonals"}); $o${base[0]} = R = ${ExactValue.pretty(big)}.",
            "Отметьте центр $o основания (${if (n == 3) "пересечение медиан" else "пересечение диагоналей"}); $o${base[0]} = R = ${ExactValue.pretty(big)}.",
            "Табанның $o центрін белгілеңіз (${if (n == 3) "медианалардың қиылысуы" else "диагональдардың қиылысуы"}); $o${base[0]} = R = ${ExactValue.pretty(big)}.") {
            space.put(draft, o, space.p.getValue(o)); val r = draft.seg(o, base[0], space.kind(o, base[0])); draft.dim(r, ExactValue.pretty(big))
        }
        draft.step("Draw the height $s$o = ${ExactValue.pretty(h)} straight up from $o; $s$o ⟂ base.", "Из $o вертикально вверх проведите высоту $s$o = ${ExactValue.pretty(h)}; $s$o ⟂ основанию.", "$o нүктесінен жоғары қарай $s$o = ${ExactValue.pretty(h)} биіктігін жүргізіңіз; $s$o ⟂ табан.") {
            space.put(draft, s, space.p.getValue(s)); val e = draft.seg(s, o, space.kind(s, o)); draft.dim(e, ExactValue.pretty(h)); draft.right(o, s, base[0])
        }
        draft.step("Connect $s with every base vertex (lateral edges).", "Соедините $s со всеми вершинами основания (боковые рёбра).", "$s нүктесін табанның барлық төбелерімен қосыңыз (бүйір қырлар).") {
            base.forEach { v -> draft.seg(s, v, space.kind(s, v)) }
        }
        val lateral = sqrt(h * h + big * big); val apothem = sqrt(h * h + small * small)
        if (p.flag("apothem_segment") || p.has("apothem")) {
            val m = p.name("midpoint", "M")
            draft.step("Apothem $s$m to the midpoint $m of ${base[0]}${base[1]}; $s$m ⟂ ${base[0]}${base[1]}.", "Апофема $s$m к середине $m стороны ${base[0]}${base[1]}; $s$m ⟂ ${base[0]}${base[1]}.", "${base[0]}${base[1]} қабырғасының ортасы $m-ге $s$m апофемасы; $s$m ⟂ ${base[0]}${base[1]}.") {
                space.put(draft, m, (space.p.getValue(base[0]) + space.p.getValue(base[1])) * 0.5); space.perpendicular(m, s, base[1])
                draft.seg(s, m, space.kind(s, m)); draft.seg(o, m, space.kind(o, m)); draft.right(m, s, base[1])
            }
        }
        if (n == 4 && (p.flag("diagonal_section") || p.has("diagonal_section_area"))) {
            val c = base[2]; val d = a * sqrt(2.0)
            draft.step("Diagonal section $s${base[0]}$c: the diagonal ${base[0]}$c = a√2 = ${ExactValue.pretty(d)} passes through $o, so $s$o is the height of triangle $s${base[0]}$c.",
                "Диагональное сечение $s${base[0]}$c: диагональ ${base[0]}$c = a√2 = ${ExactValue.pretty(d)} проходит через $o, поэтому $s$o — высота треугольника $s${base[0]}$c.",
                "$s${base[0]}$c диагональдық қимасы: ${base[0]}$c = a√2 = ${ExactValue.pretty(d)} диагоналі $o арқылы өтеді, сондықтан $s$o — $s${base[0]}$c үшбұрышының биіктігі.") {
                draft.seg(base[0], c, "highlighted_edge"); draft.seg(s, base[0], "highlighted_edge"); draft.seg(s, c, "highlighted_edge")
            }
            draft.derive(d, "d", "${base[0]}$c", "$c${base[0]}"); draft.derive(d * h / 2, "S_diag", "S_section", "S_sec")
        }
        markMidpoints(p, draft, space)
        draft.derive(big, "R", "$o${base[0]}", "${base[0]}$o"); draft.derive(small, "r"); draft.derive(h, "h", "$s$o", "$o$s", "H")
        base.forEach { v -> draft.derive(lateral, "$s$v", "$v$s") }; draft.derive(lateral, "l", "lateral_edge"); draft.derive(apothem, "apothem")
        val baseArea = n * a * small / 2; draft.derive(baseArea, "S_base"); draft.derive(baseArea * h / 3, "V"); draft.derive(n * a * apothem / 2, "S_lat")
        markFind(draft, p)
        return draft.build("regular_pyramid", "Regular pyramid $s$baseName — orthographic schematic; $s$o ⟂ base checked in 3D", true)
    }

    /** Horizontal circle as two arcs: near half solid, far half dashed (or both solid for a visible top base). */
    private fun ellipse(draft: Draft, space: Space, id: String, center: String, r: Double, backDashed: Boolean) {
        draft.arc("${id}_front", center, r, r * space.flatten, 0.0, 180.0, false)
        draft.arc("${id}_back", center, r, r * space.flatten, 180.0, 180.0, backDashed)
    }

    private fun cylinder(p: Params, lang: String): Construction {
        val r = p.pos("radius", "r")
        val o = p.name("center", "O"); val o1 = p.name("top_center", "${o}1"); val (a, b) = p.names(2, "AB")
        // Height given, or from the diagonal of the axial section: h = √(d² − (2r)²).
        val h = p.opt("height", "h")?.also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:height") }
            ?: p.opt("axial_diagonal", "diagonal", "$a${b}1")?.let { d -> if (d <= 2 * r) throw ConstructionError("IMPOSSIBLE_CYLINDER"); sqrt(d * d - 4 * r * r) }
            ?: throw ConstructionError("MISSING:height")
        val a1 = a + "1"; val b1 = b + "1"
        val draft = Draft("oblique", lang); val space = Space(roundView)
        p.opt("axial_diagonal", "diagonal", "$a$b1")?.let { d -> if (abs(sqrt(4 * r * r + h * h) - d) > 1e-6 * d) throw ConstructionError("INCONSISTENT:diagonal") }
        draft.step("Draw the lower base: an ellipse with centre $o (far half dashed).", "Начертите нижнее основание — эллипс с центром $o (дальняя половина пунктиром).", "Төменгі табанды — центрі $o эллипс сызыңыз (алыс жартысы үзік сызықпен).") {
            space.put(draft, o, P3(0.0, 0.0, 0.0)); ellipse(draft, space, "base", o, r, true)
        }
        draft.step("Draw the axis $o${pointLabel(o1)} = ${ExactValue.pretty(h)} and the equal upper ellipse.", "Проведите ось $o${pointLabel(o1)} = ${ExactValue.pretty(h)} и такой же верхний эллипс.", "$o${pointLabel(o1)} = ${ExactValue.pretty(h)} осін және сондай жоғарғы эллипсті сызыңыз.") {
            space.put(draft, o1, P3(0.0, 0.0, h)); draft.seg(o, o1, "dashed_line"); ellipse(draft, space, "top", o1, r, false)
        }
        draft.step("Draw the generators ${a}${pointLabel(a1)} and ${b}${pointLabel(b1)} at the ends of the horizontal diameter.", "Проведите образующие ${a}${pointLabel(a1)} и ${b}${pointLabel(b1)} через концы горизонтального диаметра.", "Көлденең диаметрдің ұштары арқылы ${a}${pointLabel(a1)} және ${b}${pointLabel(b1)} жасаушыларын жүргізіңіз.") {
            space.put(draft, a, P3(-r, 0.0, 0.0)); space.put(draft, b, P3(r, 0.0, 0.0)); space.put(draft, a1, P3(-r, 0.0, h)); space.put(draft, b1, P3(r, 0.0, h))
            draft.seg(a, a1); val gen = draft.seg(b, b1); draft.dim(gen, ExactValue.pretty(h))
            draft.dim(draft.seg(o, b, "dashed_line"), ExactValue.pretty(r))
        }
        if (p.flag("axial_section") || p.has("axial_diagonal") || p.has("diagonal") || p.has("$a$b1")) {
            space.perpendicular(b, a, b1)
            draft.step("Axial section: rectangle ${a}${b}${pointLabel(b1)}${pointLabel(a1)}; draw the diagonal ${a}${pointLabel(b1)}.", "Осевое сечение — прямоугольник ${a}${b}${pointLabel(b1)}${pointLabel(a1)}; проведите диагональ ${a}${pointLabel(b1)}.", "Осьтік қима — ${a}${b}${pointLabel(b1)}${pointLabel(a1)} тіктөртбұрышы; ${a}${pointLabel(b1)} диагоналін жүргізіңіз.") {
                draft.seg(a, b, "hidden_edge"); draft.seg(a1, b1); val d = draft.seg(a, b1, "highlighted_edge"); draft.dim(d, ExactValue.pretty(sqrt(4 * r * r + h * h))); draft.right(b, a, b1)
            }
        }
        val d = sqrt(4 * r * r + h * h)
        draft.derive(r, "r", "R", "$o$b"); draft.derive(h, "h", "H"); draft.derive(d, "d", "$a$b1", "${a}_$b1"); draft.derive(2 * PI * r * h, "S_lat"); draft.derive(2 * PI * r * (r + h), "S"); draft.derive(PI * r * r * h, "V")
        return draft.build("cylinder", "Cylinder r = ${ExactValue.pretty(r)}, h = ${ExactValue.pretty(h)} — schematic; right angles checked in 3D", true)
    }

    private fun cone(p: Params, lang: String): Construction {
        val r = p.pos("radius", "r"); val s = p.name("apex", "S"); val o = p.name("center", "O"); val (a, b) = p.names(2, "AB")
        val h = p.opt("height", "h", "$s$o") ?: p.opt("slant", "l", "$s$a")?.let { l -> if (l <= r) throw ConstructionError("IMPOSSIBLE_CONE"); sqrt(l * l - r * r) } ?: throw ConstructionError("MISSING:height")
        if (h <= 0) throw ConstructionError("NOT_POSITIVE:height")
        val draft = Draft("oblique", lang); val space = Space(roundView)
        draft.step("Draw the base ellipse with centre $o and horizontal diameter $a$b.", "Начертите основание — эллипс с центром $o и горизонтальным диаметром $a$b.", "Табанын — центрі $o, көлденең диаметрі $a$b эллипс сызыңыз.") {
            space.put(draft, o, P3(0.0, 0.0, 0.0)); ellipse(draft, space, "base", o, r, true)
            space.put(draft, a, P3(-r, 0.0, 0.0)); space.put(draft, b, P3(r, 0.0, 0.0)); draft.dim(draft.seg(o, b, "dashed_line"), ExactValue.pretty(r))
        }
        draft.step("Draw the height $s$o = ${ExactValue.pretty(h)} vertically.", "Проведите вертикально высоту $s$o = ${ExactValue.pretty(h)}.", "$s$o = ${ExactValue.pretty(h)} биіктігін тік жүргізіңіз.") {
            space.put(draft, s, P3(0.0, 0.0, h)); space.perpendicular(o, s, b); draft.dim(draft.seg(s, o, "hidden_edge"), ExactValue.pretty(h)); draft.right(o, s, b)
        }
        val l = sqrt(r * r + h * h)
        draft.step("Draw the generators $s$a and $s$b (axial section $s$a$b).", "Проведите образующие $s$a и $s$b (осевое сечение $s$a$b).", "$s$a және $s$b жасаушыларын жүргізіңіз ($s$a$b осьтік қимасы).") {
            draft.seg(s, a); draft.dim(draft.seg(s, b), ExactValue.pretty(l)); draft.seg(a, b, "hidden_edge")
        }
        draft.derive(r, "r", "R"); draft.derive(h, "h", "$s$o", "$o$s"); draft.derive(l, "l", "$s$a", "$a$s", "$s$b", "$b$s"); draft.derive(PI * r * l, "S_lat"); draft.derive(PI * r * (r + l), "S"); draft.derive(PI * r * r * h / 3, "V")
        return draft.build("cone", "Cone r = ${ExactValue.pretty(r)}, h = ${ExactValue.pretty(h)} — schematic; right angle checked in 3D", true)
    }

    private fun sphere(p: Params, lang: String): Construction {
        val r = p.pos("radius", "r"); val o = p.name("center", "O"); val a = p.name("point", "A")
        val draft = Draft("oblique", lang); val space = Space(roundView)
        draft.step("Draw the outline circle with centre $o.", "Начертите контур — окружность с центром $o.", "Центрі $o контур шеңберін сызыңыз.") { space.put(draft, o, P3(0.0, 0.0, 0.0)); draft.circle("outline", o, r) }
        draft.step("Draw the equator as an ellipse (far half dashed) and the radius $o$a.", "Начертите экватор эллипсом (дальняя половина пунктиром) и радиус $o$a.", "Экваторды эллипспен (алыс жартысы үзік сызықпен) және $o$a радиусын сызыңыз.") {
            ellipse(draft, space, "equator", o, r, true); space.put(draft, a, P3(r, 0.0, 0.0)); draft.dim(draft.seg(o, a, "dashed_line"), ExactValue.pretty(r))
        }
        draft.derive(r, "r", "R", "$o$a"); draft.derive(4 * PI * r * r, "S"); draft.derive(4 * PI * r * r * r / 3, "V")
        return draft.build("sphere", "Sphere r = ${ExactValue.pretty(r)} — schematic", true)
    }

    /** Triangle rotated about one side: two cones sharing a base (acute foot) — the double-cone solid. */
    private fun rotation(p: Params, lang: String): Construction {
        val (n1, n2, n3) = p.names(3, "ABC")
        val axis = p.text("axis")?.let { s -> Regex("[A-Z][0-9]*").findAll(s).map { it.value }.toList() } ?: listOf(n1, n3)
        if (axis.size != 2 || axis.any { it !in listOf(n1, n2, n3) } || axis[0] == axis[1]) throw ConstructionError("AXIS")
        val (top, bottom) = axis; val off = listOf(n1, n2, n3).first { it !in axis }
        val ax = p.pos("$top$bottom", "$bottom$top"); val l1 = p.pos("$top$off", "$off$top"); val l2 = p.pos("$off$bottom", "$bottom$off")
        if (ax + l1 <= l2 || ax + l2 <= l1 || l1 + l2 <= ax) throw ConstructionError("IMPOSSIBLE_TRIANGLE")
        val ah = (l1 * l1 - l2 * l2 + ax * ax) / (2 * ax); val hc = ax - ah; val r = sqrt(l1 * l1 - ah * ah)
        if (ah <= 1e-9 || hc <= 1e-9) throw ConstructionError("UNSUPPORTED_OBTUSE_ROTATION")
        val h = p.name("foot", "H"); val mirror = off + "p"
        val draft = Draft("oblique", lang); val space = Space(roundView)
        draft.step("Draw the axis $top$bottom = ${ExactValue.pretty(ax)} vertically and mark $h with $top$h = ${ExactValue.pretty(ah)}, $h$bottom = ${ExactValue.pretty(hc)}.",
            "Проведите ось $top$bottom = ${ExactValue.pretty(ax)} вертикально и отметьте $h: $top$h = ${ExactValue.pretty(ah)}, $h$bottom = ${ExactValue.pretty(hc)}.",
            "$top$bottom = ${ExactValue.pretty(ax)} осін тік жүргізіп, $h нүктесін белгілеңіз: $top$h = ${ExactValue.pretty(ah)}, $h$bottom = ${ExactValue.pretty(hc)}.") {
            space.put(draft, top, P3(0.0, 0.0, ah)); space.put(draft, h, P3(0.0, 0.0, 0.0)); space.put(draft, bottom, P3(0.0, 0.0, -hc))
            draft.dim(draft.seg(top, h, "dashed_line"), ExactValue.pretty(ah)); draft.dim(draft.seg(h, bottom, "dashed_line"), ExactValue.pretty(hc))
        }
        draft.step("Draw $h$off ⟂ $top$bottom with length r = ${ExactValue.pretty(r)}; triangle $n1$n2$n3 is the original figure.", "Проведите $h$off ⟂ $top$bottom длиной r = ${ExactValue.pretty(r)}; треугольник $n1$n2$n3 — исходная фигура.", "$top$bottom осіне $h$off ⟂ ұзындығы r = ${ExactValue.pretty(r)} жүргізіңіз; $n1$n2$n3 үшбұрышы — бастапқы фигура.") {
            space.put(draft, off, P3(r, 0.0, 0.0)); space.perpendicular(h, top, off); space.perpendicular(h, bottom, off)
            draft.dim(draft.seg(h, off, "dashed_line"), ExactValue.pretty(r)); draft.right(h, top, off)
            draft.dim(draft.seg(top, off), ExactValue.pretty(l1)); draft.dim(draft.seg(off, bottom), ExactValue.pretty(l2))
        }
        draft.step("Rotation: $off draws a circle with centre $h and radius r — the common base (ellipse, far half dashed).", "Вращение: точка $off описывает окружность с центром $h и радиусом r — общее основание (эллипс, дальняя половина пунктиром).", "Айналу: $off нүктесі центрі $h, радиусы r шеңбер сызады — ортақ табан (эллипс, алыс жартысы үзік сызықпен).") {
            ellipse(draft, space, "common", h, r, true)
        }
        draft.step("Mirror point ${pointLabel(mirror)}; draw $top${pointLabel(mirror)} and ${pointLabel(mirror)}$bottom: two cones with a common base.", "Симметричная точка ${pointLabel(mirror)}; проведите $top${pointLabel(mirror)} и ${pointLabel(mirror)}$bottom: два конуса с общим основанием.", "Симметриялы ${pointLabel(mirror)} нүктесі; $top${pointLabel(mirror)} және ${pointLabel(mirror)}$bottom жүргізіңіз: ортақ табаны бар екі конус.") {
            space.put(draft, mirror, P3(-r, 0.0, 0.0)); draft.seg(top, mirror); draft.seg(mirror, bottom)
        }
        draft.derive(r, "r", "R", "$off$h", "$h$off"); draft.derive(ah, "$top$h", "$h$top"); draft.derive(hc, "$h$bottom", "$bottom$h")
        draft.derive(PI * r * (l1 + l2), "S", "S_surface"); draft.derive(PI * r * r * ax / 3, "V")
        return draft.build("triangle_rotation", "Triangle $n1$n2$n3 rotated about $top$bottom: two cones with common base radius ${ExactValue.pretty(r)}", true)
    }

    private fun icosahedronVertices(): Pair<List<P3>, List<List<Int>>> {
        val g = (1 + sqrt(5.0)) / 2; val v = mutableListOf<P3>()
        for (a in listOf(-1.0, 1.0)) for (b in listOf(-1.0, 1.0)) { v.add(P3(0.0, a, b * g)); v.add(P3(a, b * g, 0.0)); v.add(P3(b * g, 0.0, a)) }
        fun edge(i: Int, j: Int) = abs((v[i] - v[j]).dot(v[i] - v[j]) - 4) < 1e-9
        val faces = mutableListOf<List<Int>>()
        for (i in v.indices) for (j in i + 1 until v.size) for (k in j + 1 until v.size) if (edge(i, j) && edge(j, k) && edge(i, k)) faces.add(listOf(i, j, k))
        return v to faces
    }

    private fun polyhedronFacts(draft: Draft, a: Double) {
        draft.derive(20.0, "faces", "F"); draft.derive(30.0, "edges", "E"); draft.derive(12.0, "vertices", "V_count")
        draft.derive(sqrt(3.0) / 4 * a * a, "S_face"); draft.derive(5 * sqrt(3.0) * a * a, "S", "S_total"); draft.derive(5 * (3 + sqrt(5.0)) / 12 * a.pow(3), "V")
    }

    private fun icosahedron(p: Params, lang: String): Construction {
        val a = p.pos("edge", "a")
        val (raw, faces) = icosahedronVertices()
        if (faces.size != 20) throw ConstructionError("TOPOLOGY")
        val names = raw.indices.map { "V$it" }
        val draft = Draft("orthographic", lang); val space = Space(P3(0.3, -1.0, 0.45))
        val k = a / 2
        names.forEachIndexed { i, n -> space.p[n] = raw[i] * k }
        faces.forEach { f -> space.faces.add(f.map { names[it] }) }
        val edges = faces.flatMap { f -> listOf(f[0] to f[1], f[1] to f[2], f[0] to f[2]) }.map { (x, y) -> min(x, y) to max(x, y) }.distinct()
        if (edges.size != 30 || raw.indices.any { v -> edges.count { it.first == v || it.second == v } != 5 }) throw ConstructionError("TOPOLOGY")
        val visible = edges.filter { (x, y) -> space.kind(names[x], names[y]) == "segment" }
        draft.step("Draw the visible edges: 5 equilateral triangles meet at every vertex.", "Начертите видимые рёбра: в каждой вершине сходятся 5 правильных треугольников.", "Көрінетін қырларды сызыңыз: әр төбеде 5 дұрыс үшбұрыш түйіседі.") {
            names.forEach { space.put(draft, it, space.p.getValue(it), labelled = false) }
            visible.forEach { (x, y) -> draft.seg(names[x], names[y], "segment") }
        }
        draft.step("Add the hidden edges as dashed lines (30 edges, 20 faces in total).", "Добавьте невидимые рёбра пунктиром (всего 30 рёбер, 20 граней).", "Көрінбейтін қырларды үзік сызықпен қосыңыз (барлығы 30 қыр, 20 жақ).") {
            (edges - visible.toSet()).forEach { (x, y) -> draft.seg(names[x], names[y], "hidden_edge") }
        }
        draft.step("Label one edge a = ${ExactValue.pretty(a)}.", "Подпишите ребро a = ${ExactValue.pretty(a)}.", "Бір қырына a = ${ExactValue.pretty(a)} деп жазыңыз.") {
            val (x, y) = visible.maxBy { (x, y) -> val q = space.proj(space.p.getValue(names[x])); val w = space.proj(space.p.getValue(names[y])); (q.second + w.second) }
            draft.dim(draft.seg(names[x], names[y], "segment"), "a = ${ExactValue.pretty(a)}")
        }
        polyhedronFacts(draft, a)
        return draft.build("icosahedron", "Regular icosahedron, edge ${ExactValue.pretty(a)}: 20 equilateral faces, 30 edges, 12 vertices", true)
    }

    private fun icosahedronNet(p: Params, lang: String): Construction {
        val a = p.pos("edge", "a"); val h = sqrt(3.0) / 2
        val draft = Draft("2d", lang)
        val tri = mutableListOf<List<String>>()
        fun pt(name: String, x: Double, y: Double) = draft.point(name, x * a, -y * a, labelled = false)
        draft.step("Draw a strip of 10 equilateral triangles with side ${ExactValue.pretty(a)}.", "Начертите полосу из 10 правильных треугольников со стороной ${ExactValue.pretty(a)}.", "Қабырғасы ${ExactValue.pretty(a)} болатын 10 дұрыс үшбұрыштан тұратын жолақ сызыңыз.") {
            for (i in 0..5) { pt("L$i", i.toDouble(), 0.0); pt("U$i", i + 0.5, h) }
            for (i in 0..4) { tri.add(listOf("L$i", "L${i + 1}", "U$i")); tri.add(listOf("U$i", "U${i + 1}", "L${i + 1}")) }
            tri.toList().forEach { f -> draft.seg(f[0], f[1]); draft.seg(f[1], f[2]); draft.seg(f[0], f[2]) }
        }
        draft.step("Add 5 triangles above the strip.", "Добавьте 5 треугольников сверху.", "Жолақтың үстіне 5 үшбұрыш қосыңыз.") {
            for (i in 0..4) { pt("T$i", i + 1.0, 2 * h); val f = listOf("U$i", "U${i + 1}", "T$i"); tri.add(f); draft.seg(f[0], f[2]); draft.seg(f[1], f[2]) }
        }
        draft.step("Add 5 triangles below the strip: 20 faces in total.", "Добавьте 5 треугольников снизу: всего 20 граней.", "Жолақтың астына 5 үшбұрыш қосыңыз: барлығы 20 жақ.") {
            for (i in 0..4) { pt("D$i", i + 0.5, -h); val f = listOf("L$i", "L${i + 1}", "D$i"); tri.add(f); draft.seg(f[0], f[2]); draft.seg(f[1], f[2]) }
            // Outer right edge of the strip: free space beside it for the label.
            draft.dim(draft.aliases.getValue("L5_U5"), "a = ${ExactValue.pretty(a)}")
        }
        // Net checks: 20 equilateral faces, connected through shared edges.
        if (tri.size != 20 || tri.any { f -> listOf(draft.dist(f[0], f[1]), draft.dist(f[1], f[2]), draft.dist(f[0], f[2])).any { abs(it - a) > 1e-9 * a } }) throw ConstructionError("NET")
        val seen = mutableSetOf(0); val queue = ArrayDeque(listOf(0))
        while (queue.isNotEmpty()) { val f = queue.removeFirst(); tri.indices.filter { it !in seen && tri[it].intersect(tri[f].toSet()).size == 2 }.forEach { seen.add(it); queue.add(it) } }
        if (seen.size != 20) throw ConstructionError("NET")
        polyhedronFacts(draft, a)
        return draft.build("icosahedron_net", "Icosahedron net: 20 equilateral triangles, edge ${ExactValue.pretty(a)}", false)
    }
}

/** Progressive steps for any scene that has no template steps (e.g. a model-drawn diagram). */
object DrawSteps {
    fun auto(scene: GeometryScene, language: String): List<DrawStep> {
        val lang = if (language in setOf("ru", "kk")) language else "en"
        val groups = listOf(
            Triple(t(lang, "Mark the points and draw the main figure.", "Отметьте точки и начертите основную фигуру.", "Нүктелерді белгілеп, негізгі фигураны сызыңыз."),
                { o: GeometryObject -> o is GeometryObject.Point || o is GeometryObject.Curve || o is GeometryObject.Polygon || o is GeometryObject.Circle || o is GeometryObject.Axes || (o is GeometryObject.Edge && o.kind in setOf("segment", "line", "ray", "highlighted_edge")) || (o is GeometryObject.Arc && !o.dashed) }, 0),
            Triple(t(lang, "Add hidden and auxiliary lines (dashed).", "Добавьте невидимые и вспомогательные линии (пунктиром).", "Көрінбейтін және көмекші сызықтарды үзік сызықпен қосыңыз."),
                { o: GeometryObject -> (o is GeometryObject.Edge && o.kind in setOf("hidden_edge", "dashed_line")) || (o is GeometryObject.Arc && o.dashed) }, 1),
            Triple(t(lang, "Mark angles, right angles and equal or parallel segments.", "Отметьте углы, прямые углы, равные и параллельные отрезки.", "Бұрыштарды, тік бұрыштарды, тең және параллель кесінділерді белгілеңіз."),
                { o: GeometryObject -> o is GeometryObject.Angle || o is GeometryObject.Mark }, 2),
            Triple(t(lang, "Write the lengths and labels.", "Подпишите длины и обозначения.", "Ұзындықтар мен белгілерді жазыңыз."), { o: GeometryObject -> o is GeometryObject.Label }, 3))
        return groups.mapNotNull { (text, test, _) -> scene.objects.filter(test).map { it.id }.toSet().takeIf { it.isNotEmpty() }?.let { DrawStep(text, it) } }
    }
    /** Scene restricted to the objects revealed by steps 0..index. */
    fun reveal(scene: GeometryScene, steps: List<DrawStep>, index: Int): GeometryScene {
        val ids = steps.take(index + 1).flatMap { it.ids }.toSet()
        val points = scene.objects.filterIsInstance<GeometryObject.Point>().map { it.id }.toSet()
        val kept = scene.objects.filter { it.id in ids }
        val needed = kept.flatMap { o -> when (o) {
            is GeometryObject.Edge -> listOf(o.from, o.to); is GeometryObject.Angle -> listOf(o.vertex, o.from, o.to); is GeometryObject.Circle -> listOf(o.center)
            is GeometryObject.Arc -> listOf(o.center); is GeometryObject.Polygon -> o.vertices; is GeometryObject.Axes -> listOf(o.origin, o.xEnd, o.yEnd)
            else -> emptyList() } }.filter { it in points && it !in ids }.toSet()
        val keptIds = kept.map { it.id }.toSet() + needed
        val objects = scene.objects.filter { o -> o.id in keptIds && (o !is GeometryObject.Label || o.target in keptIds) && (o !is GeometryObject.Mark || o.target in keptIds) }
            .map { o -> if (o is GeometryObject.Point && o.id in needed) o.copy(label = null) else o }
        return scene.copy(objects = objects, constraints = emptyList())
    }
}

/** Deterministic cross-check of "NAME = value" pairs in the model's answer against construction values. */
object AnswerCheck {
    fun compare(derived: Map<String, Double>, answer: String): List<String> {
        val results = mutableListOf<String>()
        // Chunks like "r = 4 см", "SA = √16 = 4", "θ = 30°"; the value after the last "=" is compared.
        answer.split(',', ';', '\n').forEach { chunk ->
            val parts = chunk.split('=').map { it.trim() }
            if (parts.size < 2) return@forEach
            val m = Regex("([A-Za-zА-Яа-яα-ωΑ-Ω][A-Za-z0-9_₀-₉′]*)$").find(parts[0]) ?: return@forEach
            val name = m.value.replace(Regex("[₀-₉]")) { (it.value[0] - '₀').toString() }.replace("′", "p")
            val expected = derived[name] ?: return@forEach
            val value = parts.last().trimEnd('.')
            val given = ExactValue.parse(value) ?: return@forEach
            results.add(if (abs(given - expected) <= 1e-3 * max(1.0, abs(expected))) "LOCAL CHECK ✓ $name = ${ExactValue.pretty(expected)}"
                else "⚠ LOCAL CHECK: construction gives $name = ${ExactValue.pretty(expected)}, answer says $value")
        }
        return results.distinct().take(8)
    }
}
