package com.visionnative.glasses.geometry

import kotlin.math.*

/**
 * Grade-11 polyhedra and solids of revolution that the core templates do not cover: regular n-gonal prisms,
 * regular truncated pyramids, truncated cones, and the nets (развёртки / жазбалар) of prisms, pyramids, cylinders,
 * cones and truncated cones. Every coordinate and derived value is computed here from the given parameters.
 */
internal object SolidsAndNets {
    val templates = listOf("regular_prism", "regular_frustum", "cone_frustum", "prism_net", "pyramid_net", "cylinder_net", "cone_net", "cone_frustum_net", "frustum_net", "function_graph")

    fun build(template: String, p: Params, lang: String): Construction = when (template) {
        "regular_prism" -> regularPrism(p, lang)
        "regular_frustum" -> frustum(p, lang)
        "cone_frustum" -> coneFrustum(p, lang)
        "prism_net" -> prismNet(p, lang)
        "pyramid_net" -> pyramidNet(p, lang)
        "cylinder_net" -> cylinderNet(p, lang)
        "cone_net" -> coneNet(p, lang)
        "cone_frustum_net" -> coneFrustumNet(p, lang)
        "frustum_net" -> frustumNet(p, lang)
        "function_graph" -> FunctionGraph.build(p, lang)
        else -> throw ConstructionError("UNSUPPORTED_TEMPLATE")
    }

    private val pretty = ExactValue::pretty
    private fun sides(p: Params): Int = (p.opt("sides", "n") ?: throw ConstructionError("MISSING:sides")).roundToInt().also { if (it !in setOf(3, 4, 6)) throw ConstructionError("SIDES") }
    private fun polygonArea(n: Int, a: Double) = n * a * a / (4 * tan(PI / n))
    private fun circumradius(n: Int, a: Double) = a / (2 * sin(PI / n))
    private fun inradius(n: Int, a: Double) = a / (2 * tan(PI / n))
    private fun ellipse(draft: Draft, space: Space, id: String, center: String, r: Double, backDashed: Boolean) {
        draft.arc("${id}_front", center, r, r * space.flatten, 0.0, 180.0, false)
        draft.arc("${id}_back", center, r, r * space.flatten, 180.0, 180.0, backDashed)
    }

    // ---------- 3D solids ----------

    /**
     * Base rotation (±40°) that keeps every projected vertex furthest from the edges it does not belong to, so
     * a hexagon's back vertices cannot land on front edges. [r1]/[r2] are the lower/upper circumradii.
     */
    private fun bestTurn(space: Space, n: Int, r1: Double, r2: Double, h: Double): Double {
        fun segDist(p: Pair<Double, Double>, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
            val dx = b.first - a.first; val dy = b.second - a.second; val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (((p.first - a.first) * dx + (p.second - a.second) * dy) / len).coerceIn(0.0, 1.0)
            return hypot(p.first - a.first - t * dx, p.second - a.second - t * dy)
        }
        fun score(turn: Double): Double {
            val ph = -PI / 2 - PI / n + turn
            val pts = (0 until n).map { space.proj(P3(r1 * cos(ph + 2 * PI * it / n), r1 * sin(ph + 2 * PI * it / n), 0.0)) } +
                (0 until n).map { space.proj(P3(r2 * cos(ph + 2 * PI * it / n), r2 * sin(ph + 2 * PI * it / n), h)) }
            val edges = (0 until n).flatMap { listOf(it to (it + 1) % n, n + it to n + (it + 1) % n, it to n + it) }
            return pts.indices.minOf { k -> edges.filter { (a, b) -> k != a && k != b }.minOf { (a, b) -> segDist(pts[k], pts[a], pts[b]) } }
        }
        return (-8..8).map { it * 5 * PI / 180 }.maxBy { score(it) }
    }

    private fun regularPrism(p: Params, lang: String): Construction {
        val n = sides(p); val base = p.names(n, "ABCDEF".take(n)); val top = base.map { it + "1" }
        val a = p.pos("base_side", "side", "a"); val h = p.pos("height", "h", "lateral_edge")
        val draft = Draft("orthographic", lang); val space = Space(P3(2.0, -7.0, 3.6))
        val big = circumradius(n, a); val phase = -PI / 2 - PI / n + bestTurn(space, n, big, big, h)
        base.indices.forEach { i -> val ang = phase + 2 * PI * i / n; space.p[base[i]] = P3(big * cos(ang), big * sin(ang), 0.0); space.p[top[i]] = P3(big * cos(ang), big * sin(ang), h) }
        space.faces.add(base); space.faces.add(top); base.indices.forEach { i -> val j = (i + 1) % n; space.faces.add(listOf(base[i], base[j], top[j], top[i])) }
        val baseName = base.joinToString(""); val topName = top.joinToString("") { pointLabel(it) }
        draft.step("Draw the regular base $baseName (side ${pretty(a)}), hidden sides dashed.", "Начертите правильное основание $baseName (сторона ${pretty(a)}), невидимые стороны пунктиром.", "Қабырғасы ${pretty(a)} дұрыс $baseName табанын сызыңыз, көрінбейтін қабырғалар үзік сызықпен.") {
            base.forEach { space.put(draft, it, space.p.getValue(it)) }
            base.indices.forEach { i -> val x = base[i]; val y = base[(i + 1) % n]; draft.seg(x, y, space.kind(x, y)) }
            draft.dim(draft.aliases.getValue("${base[0]}${base[1]}"), pretty(a))
        }
        draft.step("Draw the lateral edges ⟂ base, length ${pretty(h)}.", "Проведите боковые рёбра ⟂ основанию длиной ${pretty(h)}.", "Ұзындығы ${pretty(h)} бүйір қырларын табанға ⟂ жүргізіңіз.") {
            base.indices.forEach { i -> space.put(draft, top[i], space.p.getValue(top[i])); draft.seg(base[i], top[i], space.kind(base[i], top[i])) }
            space.perpendicular(base[0], top[0], base[1])
            val outer = base.indices.minBy { space.proj(space.p.getValue(base[it])).first }
            draft.dim(draft.aliases.getValue("${base[outer]}_${top[outer]}"), pretty(h))
        }
        draft.step("Draw the upper base $topName.", "Начертите верхнее основание $topName.", "$topName жоғарғы табанын сызыңыз.") {
            top.indices.forEach { i -> val x = top[i]; val y = top[(i + 1) % n]; draft.seg(x, y, space.kind(x, y)) }
        }
        val sBase = polygonArea(n, a); val sLat = n * a * h
        draft.derive(h, "h", "H", "${base[0]}${top[0]}", "${base[0]}_${top[0]}"); draft.derive(a, "a")
        draft.derive(sBase, "S_base", "S_osn"); draft.derive(sLat, "S_lat", "S_bok"); draft.derive(sLat + 2 * sBase, "S", "S_full", "S_total"); draft.derive(sBase * h, "V")
        draft.derive(n.toDouble(), "n"); draft.derive(2.0 * n, "vertices", "вершин"); draft.derive(3.0 * n, "edges", "рёбер"); draft.derive(n + 2.0, "faces", "граней")
        if (n == 4) draft.derive(sqrt(2 * a * a + h * h), "d")
        if (n == 6) { draft.derive(2 * a, "d_big"); draft.derive(sqrt(4 * a * a + h * h), "d") }
        markMidpoints(p, draft, space)
        return draft.build("regular_prism", "Regular ${n}-gonal prism $baseName$topName — orthographic schematic; lateral edges ⟂ base checked in 3D", true)
    }

    /** Regular truncated pyramid: lower base side a, upper base side b, height / apothem / lateral edge. */
    private fun frustum(p: Params, lang: String): Construction {
        val n = sides(p); val base = p.names(n, "ABCDEF".take(n)); val top = base.map { it + "1" }
        val a = p.pos("base_side", "a", "lower_side"); val b = p.pos("top_side", "b", "upper_side")
        if (b >= a) throw ConstructionError("IMPOSSIBLE_FRUSTUM")
        val dr = circumradius(n, a) - circumradius(n, b); val di = inradius(n, a) - inradius(n, b)
        val h = p.opt("height", "h")?.also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:height") }
            ?: p.opt("apothem", "m")?.let { m -> if (m <= di) throw ConstructionError("IMPOSSIBLE_FRUSTUM"); sqrt(m * m - di * di) }
            ?: p.opt("lateral_edge", "l")?.let { l -> if (l <= dr) throw ConstructionError("IMPOSSIBLE_FRUSTUM"); sqrt(l * l - dr * dr) }
            ?: throw ConstructionError("MISSING:height")
        val o = p.name("center", "O"); val o1 = o + "1"
        // Higher viewpoint than a pyramid: the small upper base must stay readable.
        val draft = Draft("orthographic", lang); val space = Space(P3(1.6, -7.0, 4.8))
        val r1 = circumradius(n, a); val r2 = circumradius(n, b)
        val phase = -PI / 2 - PI / n + if (n == 4) 0.0 else bestTurn(space, n, r1, r2, h)
        base.indices.forEach { i -> val ang = phase + 2 * PI * i / n; space.p[base[i]] = P3(r1 * cos(ang), r1 * sin(ang), 0.0); space.p[top[i]] = P3(r2 * cos(ang), r2 * sin(ang), h) }
        space.p[o] = P3(0.0, 0.0, 0.0); space.p[o1] = P3(0.0, 0.0, h)
        space.faces.add(base); space.faces.add(top); base.indices.forEach { i -> val j = (i + 1) % n; space.faces.add(listOf(base[i], base[j], top[j], top[i])) }
        val baseName = base.joinToString(""); val topName = top.joinToString("") { pointLabel(it) }
        draft.step("Draw the lower base $baseName (side ${pretty(a)}).", "Начертите нижнее основание $baseName (сторона ${pretty(a)}).", "Қабырғасы ${pretty(a)} төменгі $baseName табанын сызыңыз.") {
            base.forEach { space.put(draft, it, space.p.getValue(it)) }
            base.indices.forEach { i -> val x = base[i]; val y = base[(i + 1) % n]; draft.seg(x, y, space.kind(x, y)) }
            draft.dim(draft.aliases.getValue("${base[0]}${base[1]}"), pretty(a))
        }
        draft.step("Mark the centres $o and ${pointLabel(o1)}; the height $o${pointLabel(o1)} = ${pretty(h)} ⟂ bases.", "Отметьте центры $o и ${pointLabel(o1)}; высота $o${pointLabel(o1)} = ${pretty(h)} ⟂ основаниям.", "$o және ${pointLabel(o1)} центрлерін белгілеңіз; $o${pointLabel(o1)} = ${pretty(h)} биіктігі табандарға ⟂.") {
            space.put(draft, o, space.p.getValue(o)); space.put(draft, o1, space.p.getValue(o1))
            // Only given values are written on the figure; a derived height stays in the solution.
            val heightEdge = draft.seg(o, o1, "hidden_edge"); if (p.has("height") || p.has("h")) draft.dim(heightEdge, pretty(h))
            space.perpendicular(o, o1, base[0]); draft.right(o, o1, base[0])
            draft.seg(o, base[0], "hidden_edge")
        }
        draft.step("Draw the upper base $topName (side ${pretty(b)}) parallel to the lower one, and the lateral edges.", "Начертите верхнее основание $topName (сторона ${pretty(b)}) параллельно нижнему и боковые рёбра.", "Төменгіге параллель $topName жоғарғы табанын (қабырғасы ${pretty(b)}) және бүйір қырларын сызыңыз.") {
            top.forEach { space.put(draft, it, space.p.getValue(it)) }
            top.indices.forEach { i -> val x = top[i]; val y = top[(i + 1) % n]; draft.seg(x, y, space.kind(x, y)) }
            base.indices.forEach { i -> draft.seg(base[i], top[i], space.kind(base[i], top[i])) }
            draft.dim(draft.aliases.getValue("${top[0]}_${top[1]}"), pretty(b))
        }
        val m = sqrt(h * h + di * di); val l = sqrt(h * h + dr * dr)
        if (p.flag("apothem_segment") || p.has("apothem") || p.has("m")) {
            val mid = p.name("midpoint", "M"); val mid1 = mid + "1"
            draft.step("Apothem $mid${pointLabel(mid1)}: the height of the lateral face (trapezoid), ⟂ to both bases' sides.", "Апофема $mid${pointLabel(mid1)} — высота боковой грани (трапеции), ⟂ сторонам оснований.", "$mid${pointLabel(mid1)} апофемасы — бүйір жақтың (трапецияның) биіктігі, табан қабырғаларына ⟂.") {
                space.put(draft, mid, (space.p.getValue(base[0]) + space.p.getValue(base[1])) * 0.5); space.put(draft, mid1, (space.p.getValue(top[0]) + space.p.getValue(top[1])) * 0.5)
                space.perpendicular(mid, mid1, base[1]); draft.dim(draft.seg(mid, mid1, space.kind(mid, mid1)), pretty(m)); draft.right(mid, mid1, base[1])
            }
        }
        val s1 = polygonArea(n, a); val s2 = polygonArea(n, b); val sLat = n * (a + b) / 2 * m
        draft.derive(h, "h", "H", "$o$o1", "${o}_$o1"); draft.derive(m, "apothem", "m", "h_a"); draft.derive(l, "l", "lateral_edge", "${base[0]}${top[0]}", "${base[0]}_${top[0]}")
        draft.derive(s1, "S1", "S_lower", "S_base1"); draft.derive(s2, "S2", "S_upper", "S_base2"); draft.derive(sLat, "S_lat", "S_bok")
        draft.derive(sLat + s1 + s2, "S", "S_full", "S_total"); draft.derive(h / 3 * (s1 + s2 + sqrt(s1 * s2)), "V")
        markFind(draft, p)
        markMidpoints(p, draft, space)
        return draft.build("regular_frustum", "Regular truncated ${n}-gonal pyramid $baseName$topName — orthographic schematic; height ⟂ bases checked in 3D", true)
    }

    private fun markFind(draft: Draft, p: Params) {
        val f = p.text("find") ?: return
        draft.aliases[f]?.let { draft.step("Mark the unknown $f.", "Отметьте искомое $f.", "Ізделетін $f белгілеңіз.") { draft.add(GeometryObject.Label("find_$f", "label", it, "$f = ?")) } }
    }

    /** Truncated cone: radii R > r, height or slant. */
    private fun coneFrustum(p: Params, lang: String): Construction {
        val big = p.pos("radius", "R", "lower_radius"); val small = p.pos("top_radius", "r", "upper_radius")
        if (small >= big) throw ConstructionError("IMPOSSIBLE_FRUSTUM")
        val dr = big - small
        val h = p.opt("height", "h")?.also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:height") }
            ?: p.opt("slant", "l")?.let { l -> if (l <= dr) throw ConstructionError("IMPOSSIBLE_FRUSTUM"); sqrt(l * l - dr * dr) }
            ?: throw ConstructionError("MISSING:height")
        val l = sqrt(h * h + dr * dr)
        val o = p.name("center", "O"); val o1 = o + "1"; val (a, b) = p.names(2, "AB"); val a1 = a + "1"; val b1 = b + "1"
        val draft = Draft("oblique", lang); val space = Space(P3(0.0, -1.0, 0.35))
        draft.step("Draw the lower base: ellipse with centre $o, radius R = ${pretty(big)} (far half dashed).", "Начертите нижнее основание — эллипс с центром $o, R = ${pretty(big)} (дальняя половина пунктиром).", "Төменгі табанды — центрі $o, R = ${pretty(big)} эллипс сызыңыз (алыс жартысы үзік сызықпен).") {
            space.put(draft, o, P3(0.0, 0.0, 0.0)); ellipse(draft, space, "base", o, big, true)
            space.put(draft, a, P3(-big, 0.0, 0.0)); space.put(draft, b, P3(big, 0.0, 0.0)); draft.dim(draft.seg(o, b, "dashed_line"), pretty(big))
        }
        draft.step("Draw the axis $o${pointLabel(o1)} = h = ${pretty(h)} and the upper base, radius r = ${pretty(small)}.", "Проведите ось $o${pointLabel(o1)} = h = ${pretty(h)} и верхнее основание радиуса r = ${pretty(small)}.", "$o${pointLabel(o1)} = h = ${pretty(h)} осін және радиусы r = ${pretty(small)} жоғарғы табанды сызыңыз.") {
            space.put(draft, o1, P3(0.0, 0.0, h)); draft.dim(draft.seg(o, o1, "dashed_line"), pretty(h)); ellipse(draft, space, "top", o1, small, false)
            space.put(draft, b1, P3(small, 0.0, h)); space.put(draft, a1, P3(-small, 0.0, h)); draft.dim(draft.seg(o1, b1, "dashed_line"), pretty(small))
            space.perpendicular(o, o1, b); draft.right(o, o1, b)
        }
        draft.step("Draw the generators ${a}${pointLabel(a1)} and ${b}${pointLabel(b1)} = l = ${pretty(l)}; the axial section is an isosceles trapezoid.", "Проведите образующие ${a}${pointLabel(a1)} и ${b}${pointLabel(b1)} = l = ${pretty(l)}; осевое сечение — равнобедренная трапеция.", "${a}${pointLabel(a1)} және ${b}${pointLabel(b1)} = l = ${pretty(l)} жасаушыларын жүргізіңіз; осьтік қима — тең бүйірлі трапеция.") {
            draft.seg(a, a1); draft.dim(draft.seg(b, b1), pretty(l))
            if (p.flag("axial_section")) { draft.seg(a, b, "hidden_edge"); draft.seg(a1, b1, "dashed_line") }
        }
        val sLat = PI * (big + small) * l
        draft.derive(big, "R", "R1"); draft.derive(small, "r", "R2"); draft.derive(h, "h", "H", "$o$o1", "${o}_$o1"); draft.derive(l, "l", "${b}${b1}", "${b}_$b1", "${a}_$a1")
        draft.derive(sLat, "S_lat", "S_bok"); draft.derive(sLat + PI * (big * big + small * small), "S", "S_full", "S_total")
        draft.derive(PI * h / 3 * (big * big + big * small + small * small), "V"); draft.derive((big + small) * h, "S_axial", "S_section")
        return draft.build("cone_frustum", "Truncated cone R = ${pretty(big)}, r = ${pretty(small)}, h = ${pretty(h)} — schematic; axis ⟂ bases checked in 3D", true)
    }

    // ---------- nets (2D, true shape) ----------

    /** Prism net: a strip of lateral rectangles and the two bases on the first rectangle. Rectangular box via length/width/height. */
    private fun prismNet(p: Params, lang: String): Construction {
        val box = p.has("length") || p.has("width")
        val widths: List<Double>; val n: Int; val h = p.pos("height", "h")
        if (box) { val l = p.pos("length", "a"); val w = p.pos("width", "b"); widths = listOf(l, w, l, w); n = 4 }
        else { n = sides(p); val a = p.pos("base_side", "side", "a"); widths = List(n) { a } }
        val draft = Draft("2d", lang)
        val xs = widths.runningFold(0.0) { s, w -> s + w }
        draft.step("Draw the lateral strip: ${widths.size} rectangles of height ${pretty(h)} (perimeter of the base ${pretty(widths.sum())}).", "Начертите полосу боковой поверхности: ${widths.size} прямоугольника высотой ${pretty(h)} (периметр основания ${pretty(widths.sum())}).", "Бүйір бетінің жолағын сызыңыз: биіктігі ${pretty(h)} ${widths.size} тіктөртбұрыш (табан периметрі ${pretty(widths.sum())}).") {
            xs.forEachIndexed { i, x -> draft.point("L$i", x, 0.0, false); draft.point("U$i", x, -h, false) }
            for (i in widths.indices) { draft.seg("L$i", "L${i + 1}"); draft.seg("U$i", "U${i + 1}") }
            xs.indices.forEach { i -> draft.seg("L$i", "U$i", if (i == 0 || i == xs.lastIndex) "segment" else "dashed_line") }
            draft.dim(draft.aliases.getValue("L0_U0"), "h = ${pretty(h)}")
            draft.dim(draft.aliases.getValue("L0_L1"), pretty(widths[0]))
            if (box) draft.dim(draft.aliases.getValue("L1_L2"), pretty(widths[1]))
        }
        draft.step("Attach the two bases to the first rectangle (top and bottom).", "Пристройте два основания к первому прямоугольнику (сверху и снизу).", "Екі табанды бірінші тіктөртбұрышқа жоғарыдан және төменнен жалғаңыз.") {
            val w0 = widths[0]
            fun regular(prefix: String, y0: Double, dir: Double) {
                // Regular polygon on the edge (0,y0)-(w0,y0), outward in direction dir.
                if (box) {
                    val d = widths[1]
                    draft.point("${prefix}a", 0.0, y0 + dir * d, false); draft.point("${prefix}b", w0, y0 + dir * d, false)
                    draft.seg(if (dir < 0) "U0" else "L0", "${prefix}a"); draft.seg("${prefix}a", "${prefix}b"); draft.seg("${prefix}b", if (dir < 0) "U1" else "L1")
                    return
                }
                var px = w0; var py = y0; var ang = 0.0; val turn = 2 * PI / n
                val names = mutableListOf(if (dir < 0) "U1" else "L1")
                for (k in 1 until n - 1) {
                    ang += turn * (if (dir < 0) -1 else 1)
                    px += w0 * cos(ang); py += w0 * sin(ang)
                    val id = "$prefix$k"; draft.point(id, px, py, false); draft.seg(names.last(), id); names.add(id)
                }
                draft.seg(names.last(), if (dir < 0) "U0" else "L0")
            }
            regular("T", -h, -1.0); regular("B", 0.0, 1.0)
        }
        val perimeter = widths.sum()
        val sBase = if (box) widths[0] * widths[1] else polygonArea(n, widths[0])
        draft.derive(perimeter * h, "S_lat", "S_bok"); draft.derive(sBase, "S_base", "S_osn"); draft.derive(perimeter * h + 2 * sBase, "S", "S_full", "S_total"); draft.derive(perimeter, "P", "P_base")
        return draft.build("prism_net", "Net of a ${if (box) "rectangular box" else "regular $n-gonal prism"}: lateral strip ${pretty(perimeter)} × ${pretty(h)} and two bases", false)
    }

    /** Regular pyramid net: base polygon with an isosceles triangle (height = apothem) on every side. */
    private fun pyramidNet(p: Params, lang: String): Construction {
        val n = sides(p); val a = p.pos("base_side", "side", "a")
        val r = inradius(n, a); val big = circumradius(n, a)
        val m = p.opt("apothem", "m")?.also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:apothem") }
            ?: p.opt("height", "h")?.let { h -> sqrt(h * h + r * r) }
            ?: p.opt("lateral_edge", "l")?.let { l -> if (l <= a / 2) throw ConstructionError("IMPOSSIBLE_PYRAMID"); sqrt(l * l - a * a / 4) }
            ?: throw ConstructionError("MISSING:apothem")
        if (p.has("height") && m <= r) throw ConstructionError("IMPOSSIBLE_PYRAMID")
        val draft = Draft("2d", lang)
        val phase = PI / 2 - PI / n
        val v = (0 until n).map { i -> val ang = phase - 2 * PI * i / n; big * cos(ang) to -big * sin(ang) }
        draft.step("Draw the regular base (side ${pretty(a)}).", "Начертите правильное основание (сторона ${pretty(a)}).", "Қабырғасы ${pretty(a)} дұрыс табанды сызыңыз.") {
            v.forEachIndexed { i, (x, y) -> draft.point("B$i", x, y, false) }
            for (i in 0 until n) draft.seg("B$i", "B${(i + 1) % n}", "dashed_line")
            draft.dim(draft.aliases.getValue("B0_B1"), pretty(a))
        }
        draft.step("On every side build an isosceles triangle with height (apothem) m = ${pretty(m)}.", "На каждой стороне постройте равнобедренный треугольник с высотой (апофемой) m = ${pretty(m)}.", "Әр қабырғаға биіктігі (апофемасы) m = ${pretty(m)} тең бүйірлі үшбұрыш салыңыз.") {
            for (i in 0 until n) {
                val (x1, y1) = v[i]; val (x2, y2) = v[(i + 1) % n]; val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
                val len = hypot(mx, my); val tx = mx + mx / len * m; val ty = my + my / len * m
                draft.point("S$i", tx, ty, false); draft.seg("B$i", "S$i"); draft.seg("S$i", "B${(i + 1) % n}")
                if (i == 0) { draft.point("M0", mx, my, false); draft.dim(draft.seg("M0", "S0", "dashed_line"), "m = ${pretty(m)}"); draft.right("M0", "S0", "B1") }
            }
        }
        val sLat = n * a * m / 2; val sBase = polygonArea(n, a)
        draft.derive(m, "m", "apothem", "h_a"); draft.derive(sLat, "S_lat", "S_bok"); draft.derive(sBase, "S_base", "S_osn"); draft.derive(sLat + sBase, "S", "S_full", "S_total")
        draft.derive(sqrt(m * m + a * a / 4), "l", "lateral_edge")
        if (m > r) draft.derive(sqrt(m * m - r * r), "h", "H")
        return draft.build("pyramid_net", "Net of a regular $n-gonal pyramid: base side ${pretty(a)}, apothem ${pretty(m)}", false)
    }

    /**
     * Net of a truncated pyramid: the lower base, a trapezoid on every side (height = apothem) and the upper base on
     * the first trapezoid. Every vertex copy carries its name, so a named point ("midpoints": "K:AC") can be shown on
     * the net. Without all dimensions it is drawn as a regular net NOT TO SCALE, with no measurements written.
     */
    private fun frustumNet(p: Params, lang: String): Construction {
        val n = sides(p); val names = p.names(n, "ABCDEF".take(n))
        val exact = p.has("base_side") || p.has("a")
        val a = if (exact) p.pos("base_side", "a", "lower_side") else 6.0
        val b = if (exact) p.pos("top_side", "b", "upper_side") else 3.4
        if (b >= a) throw ConstructionError("IMPOSSIBLE_FRUSTUM")
        val di = inradius(n, a) - inradius(n, b); val dr = circumradius(n, a) - circumradius(n, b)
        val m = if (!exact) 3.0 else p.opt("apothem", "m")?.also { if (it <= 0) throw ConstructionError("NOT_POSITIVE:apothem") }
            ?: p.opt("height", "h")?.let { h -> if (h <= 0) throw ConstructionError("NOT_POSITIVE:height"); sqrt(h * h + di * di) }
            ?: p.opt("lateral_edge", "l")?.let { l -> val half = (a - b) / 2; if (l <= half) throw ConstructionError("IMPOSSIBLE_FRUSTUM"); sqrt(l * l - half * half) }
            ?: throw ConstructionError("MISSING:apothem")
        val draft = Draft("2d", lang)
        val big = circumradius(n, a); val phase = PI / 2 - PI / n
        val v = (0 until n).map { i -> val ang = phase - 2 * PI * i / n; big * cos(ang) to -big * sin(ang) }
        val segs = mutableListOf<Pair<String, String>>()
        fun seg(x: String, y: String, kind: String = "segment"): String { segs += x to y; return draft.seg(x, y, kind) }
        fun pt(id: String, xy: Pair<Double, Double>, label: String) { draft.point(id, xy.first, xy.second, true); draft.rename(id, pointLabel(label)) }
        val top = names.map { it + "1" }
        val baseName = names.joinToString(""); val topName = top.joinToString("") { pointLabel(it) }
        draft.step("Draw the lower base $baseName${if (exact) " (side ${pretty(a)})" else ""}; its sides are fold lines.", "Начертите нижнее основание $baseName${if (exact) " (сторона ${pretty(a)})" else ""}; его стороны — линии сгиба.", "Төменгі $baseName табанын сызыңыз${if (exact) " (қабырғасы ${pretty(a)})" else ""}; қабырғалары — бүктелу сызықтары.") {
            v.forEachIndexed { i, xy -> pt(names[i], xy, names[i]) }
            for (i in 0 until n) seg(names[i], names[(i + 1) % n], "dashed_line")
            if (exact) draft.dim(draft.aliases.getValue("${names[0]}${names[1]}"), pretty(a))
        }
        val outer = HashMap<Int, Pair<Pair<Double, Double>, Pair<Double, Double>>>()
        draft.step("On every side build an isosceles trapezoid (lateral face): parallel side ${if (exact) pretty(b) else "= upper base side"}, height = apothem${if (exact) " m = ${pretty(m)}" else ""}.",
            "На каждой стороне постройте равнобокую трапецию (боковую грань): параллельная сторона ${if (exact) pretty(b) else "= стороне верхнего основания"}, высота = апофема${if (exact) " m = ${pretty(m)}" else ""}.",
            "Әр қабырғаға тең бүйірлі трапеция (бүйір жақ) салыңыз: параллель қабырғасы ${if (exact) pretty(b) else "= жоғарғы табан қабырғасы"}, биіктігі = апофема${if (exact) " m = ${pretty(m)}" else ""}.") {
            for (i in 0 until n) {
                val j = (i + 1) % n
                val (x1, y1) = v[i]; val (x2, y2) = v[j]; val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
                val len = hypot(mx, my); val nx = mx / len; val ny = my / len; val ux = (x2 - x1) / a; val uy = (y2 - y1) / a
                val p1 = (mx + nx * m - ux * b / 2) to (my + ny * m - uy * b / 2); val p2 = (mx + nx * m + ux * b / 2) to (my + ny * m + uy * b / 2)
                outer[i] = p1 to p2
                val t1 = "F${i}a"; val t2 = "F${i}b"
                pt(t1, p1, top[i]); pt(t2, p2, top[j])
                seg(names[i], t1); seg(t1, t2, if (i == 0) "dashed_line" else "segment"); seg(t2, names[j])
                if (i == 0 && exact) {
                    draft.point("M0", mx, my, false); draft.point("M1", mx + nx * m, my + ny * m, false)
                    draft.dim(draft.seg("M0", "M1", "dashed_line"), "m = ${pretty(m)}"); draft.dim(draft.aliases.getValue("F0a_F0b"), pretty(b))
                }
            }
        }
        draft.step("Attach the upper base $topName to the outer side ${pointLabel(top[0])}${pointLabel(top[1])} of the first trapezoid.", "Приложите верхнее основание $topName к внешней стороне ${pointLabel(top[0])}${pointLabel(top[1])} первой трапеции.", "Жоғарғы $topName табанын бірінші трапецияның ${pointLabel(top[0])}${pointLabel(top[1])} сыртқы қабырғасына жалғаңыз.") {
            val (p1, p2) = outer.getValue(0)
            val mx = (p1.first + p2.first) / 2; val my = (p1.second + p2.second) / 2; val len = hypot(mx, my)
            val ri = inradius(n, b); val cx = mx + mx / len * ri; val cy = my + my / len * ri
            val r = circumradius(n, b); val a0 = atan2(p1.second - cy, p1.first - cx); val a1 = atan2(p2.second - cy, p2.first - cx)
            var step = a1 - a0; while (step > PI) step -= 2 * PI; while (step < -PI) step += 2 * PI
            var prev = "F0b"
            for (k in 2 until n) {
                val ang = a0 + step * k; val id = "U$k"
                pt(id, (cx + r * cos(ang)) to (cy + r * sin(ang)), top[k]); seg(prev, id); prev = id
            }
            seg(prev, "F0a")
        }
        // Named midpoints on the net: on a segment joining copies of the two named vertices.
        p.text("midpoints")?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(4)?.forEach { item ->
            val parts = item.split(':', '=').map { it.trim() }
            val ends = if (parts.size == 2) Regex("[A-Za-z][0-9]*").findAll(parts[1]).map { it.value }.toList() else emptyList()
            if (parts.size != 2 || ends.size != 2 || !parts[0].matches(Regex("[A-Za-z][A-Za-z0-9]{0,5}"))) throw ConstructionError("MIDPOINTS")
            val want = setOf(pointLabel(ends[0]), pointLabel(ends[1]))
            val s0 = segs.firstOrNull { (x, y) -> setOf(draft.labels[x], draft.labels[y]) == want } ?: throw ConstructionError("MIDPOINTS")
            val name = parts[0]
            draft.step("$name is the midpoint of ${pointLabel(ends[0])}${pointLabel(ends[1])}: mark it in the middle of that side of the net.", "$name — середина ${pointLabel(ends[0])}${pointLabel(ends[1])}: отметьте её посередине этой стороны развёртки.", "$name — ${pointLabel(ends[0])}${pointLabel(ends[1])} ортасы: оны жазбадағы осы қабырғаның ортасына белгілеңіз.") {
                val q1 = draft.pts.getValue(s0.first); val q2 = draft.pts.getValue(s0.second)
                draft.point("N_$name", (q1.first + q2.first) / 2, (q1.second + q2.second) / 2, true); draft.rename("N_$name", name)
            }
        }
        if (exact) {
            val sLat = n * (a + b) / 2 * m; val s1 = polygonArea(n, a); val s2 = polygonArea(n, b)
            draft.derive(m, "m", "apothem", "h_a"); draft.derive(sLat, "S_lat", "S_bok"); draft.derive(sLat + s1 + s2, "S", "S_full", "S_total")
            if (m > di) draft.derive(sqrt(m * m - di * di), "h", "H")
            draft.derive(sqrt(m * m + (a - b) * (a - b) / 4), "l", "lateral_edge")
        }
        val c = draft.build("frustum_net", if (exact) "Net of a regular truncated $n-gonal pyramid $baseName$topName: sides ${pretty(a)} and ${pretty(b)}, apothem ${pretty(m)}"
            else "Net of the truncated pyramid $baseName$topName — not to scale", !exact)
        if (exact) return c
        val note = when (lang) { "ru" -> "РАЗВЁРТКА БЕЗ МАСШТАБА: размеры не даны."; "kk" -> "МАСШТАБСЫЗ ЖАЗБА: өлшемдері берілмеген."; else -> "NET NOT TO SCALE: no dimensions given." }
        return c.copy(notes = c.notes + note)
    }

    private fun cylinderNet(p: Params, lang: String): Construction {
        val r = p.pos("radius", "r"); val h = p.pos("height", "h"); val c = 2 * PI * r
        val draft = Draft("2d", lang)
        draft.step("Lateral surface: a rectangle 2πr × h = ${pretty(c)} × ${pretty(h)}.", "Боковая поверхность — прямоугольник 2πr × h = ${pretty(c)} × ${pretty(h)}.", "Бүйір беті — 2πr × h = ${pretty(c)} × ${pretty(h)} тіктөртбұрыш.") {
            draft.point("A", 0.0, 0.0, false); draft.point("B", c, 0.0, false); draft.point("C", c, -h, false); draft.point("D", 0.0, -h, false)
            draft.dim(draft.seg("A", "B"), "2πr = ${pretty(c)}"); draft.seg("B", "C"); draft.seg("C", "D"); draft.dim(draft.seg("D", "A"), "h = ${pretty(h)}")
        }
        draft.step("Two circles of radius r = ${pretty(r)} touching the long sides.", "Два круга радиуса r = ${pretty(r)}, касающиеся длинных сторон.", "Ұзын қабырғаларға жанасатын радиусы r = ${pretty(r)} екі дөңгелек.") {
            draft.point("O1", c / 2, -h - r, false); draft.point("O2", c / 2, r, false); draft.circle("top", "O1", r); draft.circle("bottom", "O2", r)
            draft.point("R2", c / 2 + r, r, false); draft.dim(draft.seg("O2", "R2", "dashed_line"), "r = ${pretty(r)}")
        }
        draft.derive(c, "C", "length", "2πr", "AB"); draft.derive(c * h, "S_lat", "S_bok"); draft.derive(PI * r * r, "S_base", "S_osn"); draft.derive(c * h + 2 * PI * r * r, "S", "S_full", "S_total")
        return draft.build("cylinder_net", "Cylinder net: rectangle ${pretty(c)} × ${pretty(h)} and two circles r = ${pretty(r)}", false)
    }

    /** Cone net: sector of radius l and angle 360°·r/l, base circle touching the arc. */
    private fun coneNet(p: Params, lang: String): Construction {
        val r = p.pos("radius", "r")
        val l = p.opt("slant", "l")?.also { if (it <= r) throw ConstructionError("IMPOSSIBLE_CONE") } ?: p.opt("height", "h")?.let { h -> sqrt(h * h + r * r) } ?: throw ConstructionError("MISSING:slant")
        val alpha = 360 * r / l
        val draft = Draft("2d", lang)
        // Sector symmetric about the downward vertical (screen y down: 90°).
        val start = 90 - alpha / 2
        fun at(deg: Double) = l * cos(deg * PI / 180) to l * sin(deg * PI / 180)
        draft.step("Sector of radius l = ${pretty(l)} and angle α = 360°·r/l = ${pretty(alpha)}°.", "Сектор радиуса l = ${pretty(l)} с углом α = 360°·r/l = ${pretty(alpha)}°.", "Радиусы l = ${pretty(l)}, бұрышы α = 360°·r/l = ${pretty(alpha)}° сектор.") {
            draft.point("S", 0.0, 0.0, false); at(start).let { draft.point("A", it.first, it.second, false) }; at(start + alpha).let { draft.point("B", it.first, it.second, false) }
            draft.dim(draft.seg("S", "A"), "l = ${pretty(l)}"); draft.seg("S", "B")
            draft.arc("sector", "S", l, l, start, alpha, false)
            if (alpha < 179.5) draft.angle("S", "A", "B", "α = ${pretty(alpha)}°") else draft.label("S", "α = ${pretty(alpha)}°", 0.0, 18.0)
        }
        draft.step("Base circle of radius r = ${pretty(r)} touching the arc (arc length = 2πr).", "Круг основания радиуса r = ${pretty(r)}, касающийся дуги (длина дуги = 2πr).", "Доғаға жанасатын радиусы r = ${pretty(r)} табан дөңгелегі (доға ұзындығы = 2πr).") {
            draft.point("O", 0.0, l + r, false); draft.circle("base", "O", r); draft.point("R", r, l + r, false); draft.dim(draft.seg("O", "R", "dashed_line"), "r = ${pretty(r)}")
        }
        draft.derive(alpha, "α", "alpha", "angle", "phi", "φ"); draft.derive(l, "l"); draft.derive(r, "r", "R"); draft.derive(2 * PI * r, "arc", "L_arc")
        draft.derive(PI * r * l, "S_lat", "S_bok", "S_sector"); draft.derive(PI * r * (r + l), "S", "S_full", "S_total")
        if (alpha > 360 + 1e-9) throw ConstructionError("IMPOSSIBLE_CONE")
        return draft.build("cone_net", "Cone net: sector radius ${pretty(l)}, angle ${pretty(alpha)}°, base circle r = ${pretty(r)}", false)
    }

    /** Truncated cone net: annular sector (radii L and L − l, angle 360°·R/L) and the two base circles. */
    private fun coneFrustumNet(p: Params, lang: String): Construction {
        val big = p.pos("radius", "R"); val small = p.pos("top_radius", "r"); if (small >= big) throw ConstructionError("IMPOSSIBLE_FRUSTUM")
        val l = p.opt("slant", "l") ?: p.opt("height", "h")?.let { h -> sqrt(h * h + (big - small) * (big - small)) } ?: throw ConstructionError("MISSING:slant")
        if (l <= big - small) throw ConstructionError("IMPOSSIBLE_FRUSTUM")
        val outer = l * big / (big - small); val inner = outer - l; val alpha = 360 * big / outer
        val draft = Draft("2d", lang); val start = 90 - alpha / 2
        fun at(rad: Double, deg: Double) = rad * cos(deg * PI / 180) to rad * sin(deg * PI / 180)
        draft.step("Annular sector: radii ${pretty(outer)} and ${pretty(inner)}, angle ${pretty(alpha)}°.", "Часть кольца: радиусы ${pretty(outer)} и ${pretty(inner)}, угол ${pretty(alpha)}°.", "Сақина бөлігі: радиустары ${pretty(outer)} және ${pretty(inner)}, бұрышы ${pretty(alpha)}°.") {
            draft.point("S", 0.0, 0.0, false)
            listOf("A" to at(outer, start), "B" to at(outer, start + alpha), "A1" to at(inner, start), "B1" to at(inner, start + alpha)).forEach { (n, q) -> draft.point(n, q.first, q.second, false) }
            draft.dim(draft.seg("A1", "A"), "l = ${pretty(l)}"); draft.seg("B1", "B"); draft.seg("S", "A1", "dashed_line"); draft.seg("S", "B1", "dashed_line")
            draft.arc("outer", "S", outer, outer, start, alpha, false); draft.arc("inner", "S", inner, inner, start, alpha, false)
        }
        draft.step("Base circles R = ${pretty(big)} and r = ${pretty(small)}.", "Круги оснований R = ${pretty(big)} и r = ${pretty(small)}.", "R = ${pretty(big)} және r = ${pretty(small)} табан дөңгелектері.") {
            draft.point("O", 0.0, outer + big, false); draft.circle("big", "O", big); draft.point("O1", 0.0, inner - small, false); draft.circle("small", "O1", small)
        }
        draft.derive(alpha, "α", "alpha", "angle"); draft.derive(outer, "L", "L_outer"); draft.derive(l, "l")
        draft.derive(PI * (big + small) * l, "S_lat", "S_bok"); draft.derive(PI * (big + small) * l + PI * (big * big + small * small), "S", "S_full", "S_total")
        return draft.build("cone_frustum_net", "Truncated cone net: annular sector angle ${pretty(alpha)}°, bases R = ${pretty(big)}, r = ${pretty(small)}", false)
    }
}
