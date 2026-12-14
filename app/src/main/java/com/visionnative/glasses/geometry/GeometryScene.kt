package com.visionnative.glasses.geometry

import kotlin.math.*

data class GeometryScene(val width: Double, val height: Double, val projection: String, val approximate: Boolean,
    val description: String, val objects: List<GeometryObject>, val constraints: List<GeometryConstraint> = emptyList())
sealed interface GeometryObject { val id: String
    data class Point(override val id: String, val x: Double, val y: Double, val label: String? = null) : GeometryObject
    data class Edge(override val id: String, val kind: String, val from: String, val to: String) : GeometryObject
    data class Polygon(override val id: String, val vertices: List<String>) : GeometryObject
    data class Circle(override val id: String, val center: String, val radius: Double) : GeometryObject
    data class Arc(override val id: String, val center: String, val rx: Double, val ry: Double, val start: Double, val sweep: Double, val dashed: Boolean) : GeometryObject
    data class Angle(override val id: String, val vertex: String, val from: String, val to: String, val label: String?, val right: Boolean) : GeometryObject
    data class Label(override val id: String, val kind: String, val target: String, val text: String, val dx: Double = 0.0, val dy: Double = 0.0) : GeometryObject
    data class Mark(override val id: String, val kind: String, val target: String, val count: Int) : GeometryObject
    data class Axes(override val id: String, val origin: String, val xEnd: String, val yEnd: String) : GeometryObject
    /** Locally computed polyline in scene coordinates (a function graph); never accepted from the model. */
    data class Curve(override val id: String, val xs: List<Double>, val ys: List<Double>, val dashed: Boolean = false) : GeometryObject
}
data class GeometryConstraint(val kind: String, val first: String, val second: String, val value: Double?, val source: String)
class InvalidScene : IllegalArgumentException("Invalid or inconsistent diagram")

/** Points on an arc as drawn by Canvas.drawArc: parametric ellipse, angles clockwise in y-down screen space. */
object ArcGeometry {
    fun point(cx: Double, cy: Double, rx: Double, ry: Double, degrees: Double): Pair<Double, Double> {
        val t = degrees * PI / 180
        return cx + rx * cos(t) to cy + ry * sin(t)
    }
    fun samples(cx: Double, cy: Double, arc: GeometryObject.Arc, count: Int = 72): List<Pair<Double, Double>> =
        (0..count).map { point(cx, cy, arc.rx, arc.ry, arc.start + arc.sweep * it / count) }
}

object GeometryValidation {
    val edgeKinds = setOf("segment", "line", "ray", "dashed_line", "hidden_edge", "highlighted_edge")
    /** Relative tolerance (~2°, 3.5 % length) between asserted relations and drawing coordinates. */
    const val TOLERANCE = 0.035
    private const val BOUNDS_SLACK = 0.5
    private fun ok(test: Boolean) { if (!test) throw InvalidScene() }

    /**
     * Only a 2D scene keeps lengths and angles on screen. Orthographic/oblique projections are affine:
     * parallelism survives, but a true 3D right angle or equal length generally does not, so those
     * relations are checked for references only and never against projected screen coordinates.
     */
    fun preservesMetric(scene: GeometryScene) = scene.projection == "2d"

    fun validate(scene: GeometryScene): GeometryScene {
        ok(scene.width.isFinite() && scene.height.isFinite() && scene.width in 1.0..1000.0 && scene.height in 1.0..1000.0)
        ok(scene.projection in setOf("2d", "orthographic", "oblique") && scene.description.length <= 300)
        ok(scene.objects.size in 1..160 && scene.constraints.size <= 64)
        val ids = scene.objects.map { it.id }; ok(ids.distinct().size == ids.size && ids.all { it.matches(Regex("[A-Za-z][A-Za-z0-9_-]{0,31}")) })
        val points = scene.objects.filterIsInstance<GeometryObject.Point>().associateBy { it.id }
        val objects = scene.objects.associateBy { it.id }
        val metric = preservesMetric(scene)
        ok(points.size in 1..64)
        fun point(id: String) = points[id] ?: throw InvalidScene()
        fun edge(id: String) = objects[id] as? GeometryObject.Edge ?: throw InvalidScene()
        fun vector(e: GeometryObject.Edge): Pair<Double, Double> { val a = point(e.from); val b = point(e.to); return b.x - a.x to b.y - a.y }
        fun length(v: Pair<Double, Double>) = hypot(v.first, v.second)
        fun parallel(a: Pair<Double, Double>, b: Pair<Double, Double>) = abs(a.first * b.second - a.second * b.first) / (length(a) * length(b)) < TOLERANCE
        fun perpendicular(a: Pair<Double, Double>, b: Pair<Double, Double>) = abs(a.first * b.first + a.second * b.second) / (length(a) * length(b)) < TOLERANCE
        fun sameLength(a: Pair<Double, Double>, b: Pair<Double, Double>) = abs(length(a) - length(b)) / max(length(a), length(b)) < TOLERANCE
        fun inside(x: Double, y: Double) = x >= -BOUNDS_SLACK && x <= scene.width + BOUNDS_SLACK && y >= -BOUNDS_SLACK && y <= scene.height + BOUNDS_SLACK
        fun label(value: String?) { ok(value == null || value.length in 1..48 && value.none { it.code < 32 || it == '<' || it == '>' || it == '\\' }) }
        scene.objects.forEach { o -> when (o) {
            is GeometryObject.Point -> { ok(o.x.isFinite() && o.y.isFinite() && o.x in 0.0..scene.width && o.y in 0.0..scene.height); label(o.label) }
            is GeometryObject.Edge -> { ok(o.kind in edgeKinds); ok(length(vector(o)) > 1e-6) }
            is GeometryObject.Polygon -> {
                ok(o.vertices.size in 3..32 && o.vertices.distinct().size == o.vertices.size); o.vertices.forEach { point(it) }
                val area = o.vertices.indices.sumOf { i -> val a = point(o.vertices[i]); val b = point(o.vertices[(i + 1) % o.vertices.size]); a.x * b.y - b.x * a.y }
                ok(abs(area) > 1e-6)
            }
            is GeometryObject.Circle -> { val c = point(o.center); ok(o.radius.isFinite() && o.radius > 0 && inside(c.x - o.radius, c.y - o.radius) && inside(c.x + o.radius, c.y + o.radius)) }
            is GeometryObject.Arc -> {
                val c = point(o.center); ok(listOf(o.rx, o.ry, o.start, o.sweep).all { it.isFinite() })
                ok(o.rx > 0 && o.ry > 0 && abs(o.sweep) in 0.01..360.0 && abs(o.start) <= 3600)
                // Only the part that is actually drawn must fit; a visible half-ellipse may touch the border.
                ok(ArcGeometry.samples(c.x, c.y, o).all { (x, y) -> inside(x, y) })
            }
            is GeometryObject.Angle -> {
                val v = point(o.vertex); val a = point(o.from); val b = point(o.to)
                val u = a.x - v.x to a.y - v.y; val w = b.x - v.x to b.y - v.y
                ok(length(u) > 1e-6 && length(w) > 1e-6 && !(parallel(u, w) && u.first * w.first + u.second * w.second > 0))
                if (o.right && metric) ok(perpendicular(u, w))
                label(o.label)
            }
            is GeometryObject.Label -> {
                ok(o.kind in setOf("label", "vertex_label", "dimension_label"))
                ok(objects[o.target].let { it is GeometryObject.Point || it is GeometryObject.Edge || it is GeometryObject.Circle || it is GeometryObject.Arc || it is GeometryObject.Angle || it is GeometryObject.Polygon })
                ok(o.dx.isFinite() && o.dy.isFinite() && abs(o.dx) <= 100 && abs(o.dy) <= 100); label(o.text)
            }
            is GeometryObject.Mark -> { edge(o.target); ok(o.kind in setOf("parallel_mark", "equal_mark") && o.count in 1..3) }
            is GeometryObject.Axes -> { val a = point(o.origin); val x = point(o.xEnd); val y = point(o.yEnd); ok(hypot(x.x - a.x, x.y - a.y) > 1e-6 && hypot(y.x - a.x, y.y - a.y) > 1e-6) }
            is GeometryObject.Curve -> { ok(o.xs.size == o.ys.size && o.xs.size in 2..600); o.xs.indices.forEach { i -> ok(o.xs[i].isFinite() && o.ys[i].isFinite() && inside(o.xs[i], o.ys[i])) } }
        } }
        scene.objects.filterIsInstance<GeometryObject.Mark>().groupBy { it.kind to it.count }.values.forEach { marks ->
            val base = vector(edge(marks.first().target))
            marks.drop(1).forEach { mark ->
                val other = vector(edge(mark.target))
                if (mark.kind == "parallel_mark") ok(parallel(base, other)) else if (metric) ok(sameLength(base, other))
            }
        }
        scene.constraints.forEach { c ->
            ok(c.source in setOf("given", "derived")); if (c.value != null) ok(c.value.isFinite())
            when (c.kind) {
                "parallel" -> ok(parallel(vector(edge(c.first)), vector(edge(c.second))))
                "perpendicular" -> { val a = vector(edge(c.first)); val b = vector(edge(c.second)); if (metric) ok(perpendicular(a, b)) }
                "equal_length" -> { val a = vector(edge(c.first)); val b = vector(edge(c.second)); if (metric) ok(sameLength(a, b)) }
                "point_on_circle" -> {
                    val p = point(c.first); val circle = objects[c.second] as? GeometryObject.Circle ?: throw InvalidScene(); val center = point(circle.center)
                    ok(abs(hypot(p.x - center.x, p.y - center.y) - circle.radius) / circle.radius < TOLERANCE)
                }
                "angle_degrees" -> {
                    val a = objects[c.first] as? GeometryObject.Angle ?: throw InvalidScene()
                    ok(c.value != null && c.value in 0.0..180.0)
                    if (metric) {
                        val v = point(a.vertex); val p = point(a.from); val q = point(a.to)
                        val ux = p.x - v.x; val uy = p.y - v.y; val wx = q.x - v.x; val wy = q.y - v.y
                        val angle = acos(((ux * wx + uy * wy) / (hypot(ux, uy) * hypot(wx, wy))).coerceIn(-1.0, 1.0)) * 180 / PI
                        ok(abs(angle - c.value!!) < 2.0)
                    }
                }
                else -> throw InvalidScene()
            }
        }
        return scene
    }
}

/** Axis-aligned extent of what is actually drawn (points, circles, arcs), in scene units. */
data class SceneBounds(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width get() = right - left
    val height get() = bottom - top
    companion object {
        fun of(scene: GeometryScene): SceneBounds {
            val points = scene.objects.filterIsInstance<GeometryObject.Point>().associateBy { it.id }
            val xs = mutableListOf<Double>(); val ys = mutableListOf<Double>()
            fun add(x: Double, y: Double) { xs.add(x); ys.add(y) }
            scene.objects.forEach { o -> when (o) {
                is GeometryObject.Point -> add(o.x, o.y)
                is GeometryObject.Circle -> points[o.center]?.let { add(it.x - o.radius, it.y - o.radius); add(it.x + o.radius, it.y + o.radius) }
                is GeometryObject.Arc -> points[o.center]?.let { c -> ArcGeometry.samples(c.x, c.y, o).forEach { (x, y) -> add(x, y) } }
                is GeometryObject.Curve -> o.xs.indices.forEach { add(o.xs[it], o.ys[it]) }
                else -> Unit
            } }
            if (xs.isEmpty()) return SceneBounds(0.0, 0.0, scene.width, scene.height)
            return SceneBounds(xs.min(), ys.min(), xs.max(), ys.max())
        }
    }
}

data class DiagramTransform(val scale: Double, val x: Double, val y: Double) {
    fun map(px: Double, py: Double) = x + px * scale to y + py * scale
    companion object {
        fun fit(scene: GeometryScene, width: Double, height: Double, padding: Double = 28.0): DiagramTransform {
            val s = min((width - 2 * padding).coerceAtLeast(1.0) / scene.width, (height - 2 * padding).coerceAtLeast(1.0) / scene.height)
            return DiagramTransform(s, (width - scene.width * s) / 2, (height - scene.height * s) / 2)
        }
        /**
         * Uniform scale fitted to the drawn figure instead of the declared canvas, so a small figure in a large
         * canvas still fills the display. A minimum span (15 % of the figure's larger side) keeps a nearly
         * collinear figure from being stretched; a single point falls back to the declared canvas.
         */
        fun fitContent(scene: GeometryScene, width: Double, height: Double, padding: Double = 28.0): DiagramTransform {
            val b = SceneBounds.of(scene)
            val extent = max(b.width, b.height)
            val minSpan = if (extent > 1e-6) extent * 0.15 else max(scene.width, scene.height)
            val spanX = max(b.width, minSpan); val spanY = max(b.height, minSpan)
            val s = min((width - 2 * padding).coerceAtLeast(1.0) / spanX, (height - 2 * padding).coerceAtLeast(1.0) / spanY)
            val cx = (b.left + b.right) / 2; val cy = (b.top + b.bottom) / 2
            return DiagramTransform(s, width / 2 - cx * s, height / 2 - cy * s)
        }
    }
}
data class LabelBox(val x: Double, val y: Double, val width: Double, val height: Double) {
    fun overlap(b: LabelBox) = max(0.0, min(x + width, b.x + b.width) - max(x, b.x)) * max(0.0, min(y + height, b.y + b.height) - max(y, b.y))
}
object DiagramLabels {
    private fun clampBox(cx: Double, cy: Double, width: Double, height: Double, vw: Double, vh: Double) =
        LabelBox((cx - width / 2).coerceIn(4.0, (vw - width - 4).coerceAtLeast(4.0)), (cy - height / 2).coerceIn(4.0, (vh - height - 4).coerceAtLeast(4.0)), width, height)

    fun place(x: Double, y: Double, w: Double, h: Double, vw: Double, vh: Double, existing: List<LabelBox>): LabelBox {
        val width = min(w, (vw - 8).coerceAtLeast(1.0)); val height = min(h, (vh - 8).coerceAtLeast(1.0))
        val offsets = listOf(8.0 to -h - 8, -w - 8 to -h - 8, 8.0 to 8.0, -w - 8 to 8.0, 0.0 to -2 * h - 12, 0.0 to h + 12)
        return offsets.map { (dx, dy) -> LabelBox((x + dx).coerceIn(4.0, (vw - width - 4).coerceAtLeast(4.0)), (y + dy).coerceIn(4.0, (vh - height - 4).coerceAtLeast(4.0)), width, height) }
            .minByOrNull { box -> existing.sumOf { box.overlap(it) } }!!
    }

    /**
     * Places a label just beyond [gap] from the anchor in the preferred direction (e.g. outside a vertex,
     * along an angle bisector, on the outer side of an edge), rotating the direction only when the preferred
     * spot is occupied. A zero direction means "centered on the anchor first".
     */
    /** Length of segment [x1,y1,x2,y2] inside the box (Liang–Barsky clip). */
    fun clippedLength(box: LabelBox, s: DoubleArray): Double {
        val dx = s[2] - s[0]; val dy = s[3] - s[1]; var lo = 0.0; var hi = 1.0
        fun edge(p: Double, q: Double): Boolean {
            if (abs(p) < 1e-12) return q >= 0
            val r = q / p; if (p < 0) { if (r > hi) return false; if (r > lo) lo = r } else { if (r < lo) return false; if (r < hi) hi = r }
            return true
        }
        if (!(edge(-dx, s[0] - box.x) && edge(dx, box.x + box.width - s[0]) && edge(-dy, s[1] - box.y) && edge(dy, box.y + box.height - s[1]))) return 0.0
        return (hi - lo) * hypot(dx, dy)
    }

    fun placeToward(ax: Double, ay: Double, dirX: Double, dirY: Double, gap: Double, w: Double, h: Double, vw: Double, vh: Double, existing: List<LabelBox>, lines: List<DoubleArray> = emptyList(), spacing: Double = 3.0): LabelBox =
        placeAlong(listOf(ax to ay), dirX, dirY, gap, w, h, vw, vh, existing, lines, spacing)

    /** True when a placed label is far enough from its anchor that a leader line is needed to show what it labels. */
    fun needsLeader(box: LabelBox, ax: Double, ay: Double, labelHeight: Double) = hypot(box.x + box.width / 2 - ax, box.y + box.height / 2 - ay) > 1.3 * labelHeight + box.width / 2

    /** Same as [placeToward] over several anchors (e.g. positions along an edge), the first anchor preferred. */
    fun placeAlong(anchors: List<Pair<Double, Double>>, dirX: Double, dirY: Double, gap: Double, w: Double, h: Double, vw: Double, vh: Double, existing: List<LabelBox>, lines: List<DoubleArray> = emptyList(), spacing: Double = 3.0, own: DoubleArray? = null): LabelBox {
        val width = min(w, (vw - 8).coerceAtLeast(1.0)); val height = min(h, (vh - 8).coerceAtLeast(1.0))
        val d = hypot(dirX, dirY)
        val centers = mutableListOf<Pair<Double, Double>>()
        val base = if (d < 1e-9) -PI / 4 else atan2(dirY, dirX)
        // Close ring first, then one label-height further out to escape crowded vertices.
        for (extra in listOf(0.0, height)) for ((ax, ay) in anchors) {
            if (d < 1e-9 && extra == 0.0) centers.add(ax to ay)
            // A dimension may sit on its own segment (breaking the line) when every outside spot is crowded.
            if (own != null && extra == height) centers.add(ax to ay)
            for (turn in listOf(0.0, 0.35, -0.35, 0.8, -0.8, 1.57, -1.57, 2.36, -2.36, PI)) {
                val ux = cos(base + turn); val uy = sin(base + turn)
                val reach = gap + extra + abs(ux) * width / 2 + abs(uy) * height / 2
                centers.add(ax + ux * reach to ay + uy * reach)
            }
        }
        val boxes = centers.map { (cx, cy) -> clampBox(cx, cy, width, height, vw, vh) }
        // Labels keep a small gap between each other; their black backing must not hide drawn lines,
        // so crossing a line costs like covering another label. Stable: the first candidate wins ties.
        fun cost(box: LabelBox): Double {
            val padded = LabelBox(box.x - spacing, box.y - spacing, box.width + 2 * spacing, box.height + 2 * spacing)
            return existing.sumOf { padded.overlap(it) } + lines.sumOf { if (it === own) 0.0 else clippedLength(padded, it) } * height
        }
        return boxes.minByOrNull(::cost)!!
    }
}

/**
 * Preferred label directions in screen space (pure math, shared by the Canvas view and local checks).
 * [points] are already-mapped screen positions keyed by point id.
 */
class LabelDirections(scene: GeometryScene, private val points: Map<String, Pair<Double, Double>>) {
    private val neighbours = mutableMapOf<String, MutableSet<String>>()
    private val centroid = points.values.let { list -> if (list.isEmpty()) 0.0 to 0.0 else list.map { it.first }.average() to list.map { it.second }.average() }
    init {
        fun link(a: String, b: String) { neighbours.getOrPut(a) { mutableSetOf() }.add(b); neighbours.getOrPut(b) { mutableSetOf() }.add(a) }
        scene.objects.forEach { o -> when (o) {
            is GeometryObject.Edge -> if (o.kind !in setOf("line", "ray")) link(o.from, o.to)
            is GeometryObject.Polygon -> o.vertices.indices.forEach { i -> link(o.vertices[i], o.vertices[(i + 1) % o.vertices.size]) }
            is GeometryObject.Axes -> { link(o.origin, o.xEnd); link(o.origin, o.yEnd) }
            else -> Unit
        } }
    }
    private fun p(id: String) = points.getValue(id)

    /** Away from the edges and polygon sides that meet at the vertex; else away from the figure centre. */
    fun outward(id: String): Pair<Double, Double> {
        val (ax, ay) = p(id); var x = 0.0; var y = 0.0
        neighbours[id].orEmpty().forEach { n -> val (qx, qy) = p(n); val d = hypot(qx - ax, qy - ay); if (d > 1e-6) { x -= (qx - ax) / d; y -= (qy - ay) / d } }
        if (hypot(x, y) > 0.2) return x to y
        val cx = ax - centroid.first; val cy = ay - centroid.second
        return if (hypot(cx, cy) > 1.0) cx to cy else 0.6 to -0.8
    }

    /** Inside the angle, along its bisector (perpendicular to the sides for a straight angle). */
    fun bisector(angle: GeometryObject.Angle): Pair<Double, Double> {
        val (vx, vy) = p(angle.vertex); val (ax, ay) = p(angle.from); val (bx, by) = p(angle.to)
        val la = hypot(ax - vx, ay - vy); val lb = hypot(bx - vx, by - vy)
        val ux = (ax - vx) / la; val uy = (ay - vy) / la; val wx = (bx - vx) / lb; val wy = (by - vy) / lb
        val x = ux + wx; val y = uy + wy
        return if (hypot(x, y) > 1e-3) x to y else -uy to ux
    }

    /** Edge midpoint and the normal pointing to the outer side of the figure. */
    fun edgeSide(edge: GeometryObject.Edge): Pair<Pair<Double, Double>, Pair<Double, Double>> {
        val (ax, ay) = p(edge.from); val (bx, by) = p(edge.to)
        val mid = (ax + bx) / 2 to (ay + by) / 2; val d = hypot(bx - ax, by - ay)
        var nx = -(by - ay) / d; var ny = (bx - ax) / d
        if (nx * (mid.first - centroid.first) + ny * (mid.second - centroid.second) < 0) { nx = -nx; ny = -ny }
        return mid to (nx to ny)
    }
}

/** Drawn strokes as screen-space segments, so labels can be kept off them. */
object DiagramObstacles {
    fun segments(scene: GeometryScene, points: Map<String, Pair<Double, Double>>, scale: Double, mapper: ((Double, Double) -> Pair<Double, Double>)? = null): List<DoubleArray> {
        val out = mutableListOf<DoubleArray>()
        fun add(a: Pair<Double, Double>, b: Pair<Double, Double>) { out.add(doubleArrayOf(a.first, a.second, b.first, b.second)) }
        fun polyline(list: List<Pair<Double, Double>>) { list.zipWithNext().forEach { (a, b) -> add(a, b) } }
        scene.objects.forEach { o -> when (o) {
            is GeometryObject.Edge -> add(points.getValue(o.from), points.getValue(o.to))
            is GeometryObject.Polygon -> polyline((o.vertices + o.vertices.first()).map { points.getValue(it) })
            is GeometryObject.Axes -> { add(points.getValue(o.origin), points.getValue(o.xEnd)); add(points.getValue(o.origin), points.getValue(o.yEnd)) }
            is GeometryObject.Circle -> { val c = points.getValue(o.center); polyline(ArcGeometry.samples(c.first, c.second, GeometryObject.Arc(o.id, o.center, o.radius * scale, o.radius * scale, 0.0, 360.0, false), 36)) }
            is GeometryObject.Arc -> { val c = points.getValue(o.center); polyline(ArcGeometry.samples(c.first, c.second, o.copy(rx = o.rx * scale, ry = o.ry * scale), 36)) }
            is GeometryObject.Curve -> { val m = mapper; if (m != null) polyline(o.xs.indices.map { m(o.xs[it], o.ys[it]) }) }
            else -> Unit
        } }
        return out
    }
}
