package com.visionnative.glasses.geometry

import java.util.Locale
import kotlin.math.*

/**
 * Real function of x from a school-notation string ("x^3-3x^2+1", "\\frac{x^2}{4}-2\\sqrt{x}", "2x+8/x", "x·e^x").
 * Pure arithmetic over a bounded expression: no reflection, no I/O, no code execution.
 */
class RealFunction private constructor(private val root: (Double) -> Double, val source: String) {
    operator fun invoke(x: Double): Double = runCatching { root(x) }.getOrDefault(Double.NaN)
    companion object {
        fun parse(raw: String): RealFunction? = runCatching {
            val s = normalize(raw)
            require(s.isNotEmpty() && s.length <= 240 && s.contains('x'))
            val node = Parser(s).all()
            RealFunction(node, raw.trim())
        }.getOrNull()

        fun normalize(raw: String): String {
            var s = raw.trim()
            // "y = …", "f(x) = …": only the right-hand side is the function.
            s = s.replace(Regex("^\\s*(?:[a-zA-Z]\\s*\\(\\s*x\\s*\\)|y)\\s*="), "")
            listOf("\\left", "\\right", "\\,", "\\;", "\\!", "\\ ", "$", "\\displaystyle").forEach { s = s.replace(it, "") }
            repeat(8) {
                s = s.replace(Regex("\\\\[dt]?frac\\{([^{}]*)\\}\\{([^{}]*)\\}"), "(($1)/($2))")
                s = s.replace(Regex("\\\\sqrt\\[([^\\]]*)\\]\\{([^{}]*)\\}"), "root($1;$2)")
                s = s.replace(Regex("\\\\sqrt\\{([^{}]*)\\}"), "√($1)")
                s = s.replace(Regex("\\^\\{([^{}]*)\\}"), "^($1)")
            }
            s = s.replace("\\cdot", "*").replace("\\times", "*").replace("\\pi", "π").replace("\\sqrt", "√")
                .replace("\\operatorname", "").replace("\\mathrm", "")
                .replace("\\", "").replace("·", "*").replace("×", "*").replace("−", "-").replace("–", "-").replace("÷", "/")
            s = s.replace('{', '(').replace('}', ')').replace('[', '(').replace(']', ')')
            val sup = mapOf('⁰' to "0", '¹' to "1", '²' to "2", '³' to "3", '⁴' to "4", '⁵' to "5", '⁶' to "6", '⁷' to "7", '⁸' to "8", '⁹' to "9", '⁻' to "-", '⁄' to "/")
            s = Regex("[⁰¹²³⁴⁵⁶⁷⁸⁹⁻⁄]+").replace(s) { m -> "^(" + m.value.map { sup.getValue(it) }.joinToString("") + ")" }
            s = s.replace(Regex("(\\d),(\\d)"), "$1.$2").replace(" ", "").lowercase(Locale.ROOT)
            return s
        }
    }

    /** Recursive descent; '^' is right-associative and binds tighter than unary minus (-x^2 = -(x^2)). */
    private class Parser(val s: String) {
        var i = 0
        val functions = listOf("arcsin", "arccos", "arctg", "arctan", "sqrt", "root", "sin", "cos", "tan", "tg", "ctg", "cot", "exp", "ln", "lg", "log", "abs")
        fun all(): (Double) -> Double { val v = expr(); require(i == s.length); return v }
        fun peek() = if (i < s.length) s[i] else '\u0000'
        fun expr(): (Double) -> Double {
            var v = term()
            while (peek() == '+' || peek() == '-') { val op = s[i++]; val a = v; val b = term(); v = if (op == '+') { x -> a(x) + b(x) } else { x -> a(x) - b(x) } }
            return v
        }
        fun startsAtom() = peek().let { it.isDigit() || it == '.' || it == '(' || it == '√' || it == 'π' || it == 'x' || it == 'e' || functions.any { f -> s.startsWith(f, i) } }
        fun term(): (Double) -> Double {
            var v = unary()
            while (true) {
                val a = v
                v = when {
                    peek() == '*' -> { i++; val b = unary(); { x -> a(x) * b(x) } }
                    peek() == '/' -> { i++; val b = unary(); { x -> a(x) / b(x) } }
                    startsAtom() -> { val b = power(); { x -> a(x) * b(x) } }
                    else -> return v
                }
            }
        }
        fun unary(): (Double) -> Double = when (peek()) { '-' -> { i++; val a = unary(); { x -> -a(x) } }; '+' -> { i++; unary() }; else -> power() }
        fun power(): (Double) -> Double {
            val base = atom()
            if (peek() != '^') return base
            i++
            val exponent = if (peek() == '-' || peek() == '+') unary() else power()
            return { x -> pow(base(x), exponent(x)) }
        }
        fun atom(): (Double) -> Double {
            val c = peek()
            for (f in functions) if (s.startsWith(f, i)) {
                i += f.length
                if (f == "root") { require(peek() == '('); i++; val n = expr(); require(peek() == ';'); i++; val a = expr(); require(peek() == ')'); i++; return { x -> pow(a(x), 1.0 / n(x)) } }
                // sin^2 x
                val p = if (peek() == '^') { i++; atom() } else null
                // "sin 2x" means sin(2x): without brackets the argument is the following product of atoms.
                val arg = if (peek() == '(') atom() else { var g = power(); while (startsAtom() && functions.none { s.startsWith(it, i) }) { val a = g; val b = power(); g = { x -> a(x) * b(x) } }; g }
                val g: (Double) -> Double = when (f) {
                    "sin" -> { x -> sin(arg(x)) }; "cos" -> { x -> cos(arg(x)) }; "tan", "tg" -> { x -> tan(arg(x)) }
                    "ctg", "cot" -> { x -> 1 / tan(arg(x)) }; "exp" -> { x -> exp(arg(x)) }; "ln" -> { x -> ln(arg(x)) }
                    "lg", "log" -> { x -> log10(arg(x)) }; "abs" -> { x -> abs(arg(x)) }; "sqrt" -> { x -> sqrt(arg(x)) }
                    "arcsin" -> { x -> asin(arg(x)) }; "arccos" -> { x -> acos(arg(x)) }; else -> { x -> atan(arg(x)) }
                }
                return if (p == null) g else { x -> pow(g(x), p(x)) }
            }
            return when {
                c == '(' -> { i++; val v = expr(); require(peek() == ')'); i++; v }
                c == '|' -> { i++; val v = expr(); require(peek() == '|'); i++; { x -> abs(v(x)) } }
                c == '√' -> { i++; val a = if (peek() == '(') atom() else atom(); { x -> sqrt(a(x)) } }
                c == 'π' -> { i++; { _ -> PI } }
                c == 'e' -> { i++; { _ -> E } }
                c == 'x' -> { i++; { x -> x } }
                c.isDigit() || c == '.' -> { val st = i; while (peek().isDigit() || peek() == '.') i++; val v = s.substring(st, i).toDouble(); { _ -> v } }
                else -> throw IllegalArgumentException("token")
            }
        }
        /** Odd roots of negative numbers are real (∛(−8) = −2), as in school. */
        fun pow(b: Double, e: Double): Double {
            if (b >= 0 || e == e.roundToLong().toDouble()) return b.pow(e)
            for (q in listOf(3, 5, 7, 9)) { val p = e * q; if (abs(p - p.roundToLong()) < 1e-9) { val r = (-b).pow(e); return if (p.roundToLong() % 2L == 0L) r else -r } }
            return Double.NaN
        }
    }
}

/**
 * Graph sketch of y = f(x) for "investigate and sketch" and "greatest / least value on [a; b]" tasks. Roots,
 * the y-intercept, local extrema and (optionally) the interval ends are computed here numerically; the model only
 * names the function. Axes may use different scales, which the description states.
 */
internal object FunctionGraph {
    fun nice(v: Double): String {
        if (abs(v) < 5e-10) return "0"
        val r = v.roundToLong()
        if (abs(v - r) < 1e-7 * max(1.0, abs(v))) return r.toString()
        for (d in 2..12) { val n = v * d; if (abs(n - n.roundToLong()) < 1e-7 * max(1.0, abs(n))) return "${n.roundToLong()}/$d" }
        val sq = v * v
        if (abs(sq - sq.roundToLong()) < 1e-7 * max(1.0, sq) && sq < 1e4) return (if (v < 0) "−" else "") + ExactValue.pretty(abs(v))
        return String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
    }
    private fun snap(v: Double): Double {
        val r = v.roundToLong().toDouble(); if (abs(v - r) < 1e-6) return r
        for (d in 2..12) { val n = (v * d).roundToLong().toDouble() / d; if (abs(v - n) < 1e-7) return n }
        return v
    }
    /** Compact "(2;−3)": the label must fit beside the point on a 480 px screen. */
    private fun coord(x: Double, y: Double) = "(${nice(x).replace('-', '−')};${nice(y).replace('-', '−')})"
    private fun exact(v: Double) = !nice(v).contains('.')

    /** Zero of g in [a, b] with a sign change, by bisection. */
    private fun bisect(g: (Double) -> Double, a0: Double, b0: Double): Double? {
        var a = a0; var b = b0; var fa = g(a); val fb = g(b)
        if (!fa.isFinite() || !fb.isFinite() || fa * fb > 0) return null
        repeat(80) { val m = (a + b) / 2; val fm = g(m); if (!fm.isFinite()) return null; if (fa * fm <= 0) b = m else { a = m; fa = fm } }
        return (a + b) / 2
    }
    private fun zeros(g: (Double) -> Double, lo: Double, hi: Double, n: Int = 4000): List<Double> {
        val out = mutableListOf<Double>(); val h = (hi - lo) / n
        var x0 = lo; var y0 = g(x0)
        for (k in 1..n) {
            val x1 = lo + k * h; val y1 = g(x1)
            if (y0.isFinite() && y1.isFinite()) {
                if (y0 == 0.0) out.add(x0)
                else if (y0 * y1 < 0) bisect(g, x0, x1)?.let { out.add(it) }
            }
            x0 = x1; y0 = y1
        }
        if (y0 == 0.0) out.add(x0)
        return out.map(::snap).distinctBy { (it * 1e6).roundToLong() }
    }

    fun build(p: Params, lang: String): Construction {
        val raw = p.text("f") ?: p.text("function") ?: p.text("y") ?: throw ConstructionError("MISSING:f")
        val f = RealFunction.parse(raw) ?: throw ConstructionError("VALUE:f")
        val name = p.text("name")?.takeIf { it.matches(Regex("[a-zA-Z]")) } ?: "f"
        val a = p.opt("a", "from", "x_from"); val b = p.opt("b", "to", "x_to")
        if (a != null && b != null && a >= b) throw ConstructionError("INTERVAL")
        fun d1(x: Double): Double { val h = 1e-5 * max(1.0, abs(x)); return (f(x + h) - f(x - h)) / (2 * h) }
        // Search window: wide enough for the usual school functions, then trimmed to the interesting part.
        val searchLo = min(a ?: -12.0, -12.0); val searchHi = max(b ?: 12.0, 12.0)
        val roots = zeros({ f(it) }, searchLo, searchHi).filter { abs(f(it)) < 1e-6 * max(1.0, abs(d1(it))) + 1e-9 }
        // f′ = 0, or f′ undefined where f is continuous (|x|, ∛x²); a pole also flips the sign of f′ and is rejected.
        val critical = zeros(::d1, searchLo, searchHi).filter { c ->
            val y = f(c); val h = 1e-6 * max(1.0, abs(c))
            y.isFinite() && (abs(d1(c)) < 1e-5 * max(1.0, abs(y)) || abs(f(c + h) - f(c - h)) < 1e-4 * (1 + abs(y)))
        }
        val extrema = critical.mapNotNull { c ->
            val h = 1e-3 * max(1.0, abs(c)); val l = d1(c - h); val r = d1(c + h)
            when { l > 0 && r < 0 -> c to "max"; l < 0 && r > 0 -> c to "min"; else -> null }
        }
        val keyX = (roots + extrema.map { it.first } + listOfNotNull(a, b, 0.0)).filter { it in searchLo..searchHi }
        var lo = (a ?: keyX.min()); var hi = (b ?: keyX.max())
        if (a == null || b == null) { val span = max(hi - lo, 2.0); if (a == null) lo -= span * 0.35; if (b == null) hi += span * 0.35 }
        else { val span = hi - lo; lo -= span * 0.12; hi += span * 0.12 }
        lo = min(lo, -0.5); hi = max(hi, 0.5)
        // Domain of the function inside the window.
        val n = 480
        val xs = (0..n).map { lo + (hi - lo) * it / n }
        val ys = xs.map { f(it) }
        if (ys.count { it.isFinite() } < n / 8) throw ConstructionError("DOMAIN")
        // y window: key values always, other samples trimmed so asymptotes cannot flatten the sketch.
        val keyY = (extrema.map { f(it.first) } + listOfNotNull(a?.let(f::invoke), b?.let(f::invoke), f(0.0).takeIf { it.isFinite() }, 0.0)).filter { it.isFinite() }
        // The window is fitted to the key points (extrema, intercepts, interval ends), not to the far branches,
        // so a small wiggle stays visible; the curve simply leaves the window.
        val finite = ys.filter { it.isFinite() }.sorted()
        var ylo = keyY.minOrNull() ?: finite[(finite.size * 0.2).toInt()]; var yhi = keyY.maxOrNull() ?: finite[((finite.size - 1) * 0.8).toInt()]
        if (yhi - ylo < 1e-6) { ylo -= 1; yhi += 1 }
        val ypad = (yhi - ylo) * (if (a != null && b != null) 0.15 else 0.45); ylo -= ypad; yhi += ypad
        ylo = min(ylo, -0.05 * (yhi - ylo)); yhi = max(yhi, 0.05 * (yhi - ylo))
        // Drawing units: x as is, y rescaled so the graph is about 0.8 as tall as it is wide.
        val k = 0.8 * (hi - lo) / (yhi - ylo)
        fun sx(x: Double) = x
        fun sy(y: Double) = -y * k
        val draft = Draft("2d", lang)
        val xAxisName = "xAxis"; val yAxisName = "yAxis"
        draft.step("Draw the coordinate axes.", "Начертите оси координат.", "Координат осьтерін сызыңыз.") {
            draft.point("Ox0", sx(lo), sy(0.0), false); draft.point(xAxisName, sx(hi), sy(0.0), false)
            draft.point("Oy0", sx(0.0), sy(ylo), false); draft.point(yAxisName, sx(0.0), sy(yhi), false)
            draft.point("O", 0.0, 0.0, false)
            draft.add(GeometryObject.Axes("axes", "O", xAxisName, yAxisName))
            draft.seg("Ox0", "O", "segment"); draft.seg("Oy0", "O", "segment")
            draft.label(xAxisName, "x"); draft.label(yAxisName, "y")
        }
        val keyIds = mutableListOf<String>()
        var counter = 0
        val markedX = mutableListOf<Double>()
        // One label per point: the y-intercept and an interval end at x = 0 are the same point.
        fun mark(x: Double, text: String): String? {
            if (markedX.any { abs(it - x) < 1e-9 }) return null
            markedX += x
            val id = "K${counter++}"; draft.point(id, sx(x), sy(f(x)), false); draft.label(id, text); keyIds.add(id); return id
        }
        val inWindow = { x: Double -> x > lo && x < hi && f(x).let { it.isFinite() && it in ylo..yhi } }
        draft.step("Mark the intercepts with the axes.", "Отметьте точки пересечения с осями.", "Осьтермен қиылысу нүктелерін белгілеңіз.") {
            // Irrational roots get a point but no long decimal label.
            roots.filter(inWindow).filter { r -> extrema.none { abs(it.first - r) < 1e-6 } }.forEach { r ->
                if (exact(r)) mark(r, coord(r, 0.0)) else { val id = "K${counter++}"; draft.point(id, sx(r), sy(0.0), false); keyIds.add(id) }
            }
            if (inWindow(0.0) && roots.none { abs(it) < 1e-9 } && extrema.none { abs(it.first) < 1e-9 }) mark(0.0, coord(0.0, f(0.0)))
        }
        draft.step("Mark the extrema: f′(x) = 0 and f′ changes sign.", "Отметьте экстремумы: f′(x) = 0 и f′ меняет знак.", "Экстремумдарды белгілеңіз: f′(x) = 0 және f′ таңбасын өзгертеді.") {
            extrema.filter { inWindow(it.first) }.forEach { (x, kind) -> mark(x, "$kind${coord(x, f(x))}") }
        }
        if (a != null && b != null) {
            draft.step("Mark the ends of the interval [${nice(a)}; ${nice(b)}].", "Отметьте концы отрезка [${nice(a)}; ${nice(b)}].", "[${nice(a)}; ${nice(b)}] кесіндісінің ұштарын белгілеңіз.") {
                listOf(a, b).forEach { x -> if (f(x).isFinite() && extrema.none { abs(it.first - x) < 1e-9 }) mark(x, coord(x, f(x))) }
            }
        }
        draft.step("Draw a smooth curve through the marked points.", "Проведите плавную кривую через отмеченные точки.", "Белгіленген нүктелер арқылы тегіс қисық сызыңыз.") {
            // Pieces break at discontinuities and where the graph leaves the window.
            val pieces = mutableListOf<MutableList<Pair<Double, Double>>>(); var cur = mutableListOf<Pair<Double, Double>>()
            for (i in xs.indices) {
                val y = ys[i]
                val jump = i > 0 && ys[i - 1].isFinite() && y.isFinite() && abs(y - ys[i - 1]) > (yhi - ylo) * 0.5
                if (!y.isFinite() || y < ylo || y > yhi || jump) { if (cur.size > 1) pieces.add(cur); cur = mutableListOf(); if (!(y.isFinite() && y in ylo..yhi)) continue }
                cur.add(sx(xs[i]) to sy(y))
            }
            if (cur.size > 1) pieces.add(cur)
            if (pieces.isEmpty()) throw ConstructionError("DOMAIN")
            // Interval part solid and bright, the rest dashed.
            pieces.forEachIndexed { j, piece ->
                if (a != null && b != null) {
                    val inside = piece.filter { it.first in a..b }; val left = piece.filter { it.first <= a }; val right = piece.filter { it.first >= b }
                    if (left.size > 1) draft.curve("graphL$j", left, dashed = true)
                    if (inside.size > 1) draft.curve("graph$j", inside)
                    if (right.size > 1) draft.curve("graphR$j", right, dashed = true)
                } else draft.curve("graph$j", piece)
            }
        }
        // Values the answer can be checked against.
        val maxima = extrema.filter { it.second == "max" }; val minima = extrema.filter { it.second == "min" }
        if (maxima.size == 1) { draft.derive(maxima[0].first, "x_max", "xmax"); draft.derive(f(maxima[0].first), "y_max", "ymax", "${name}_max") }
        if (minima.size == 1) { draft.derive(minima[0].first, "x_min", "xmin"); draft.derive(f(minima[0].first), "y_min", "ymin", "${name}_min") }
        if (a != null && b != null) {
            val candidates = (listOf(a, b) + critical.filter { it > a && it < b }).map { f(it) }.filter { it.isFinite() }
            if (candidates.isNotEmpty()) {
                draft.derive(candidates.max(), "max", "y_max", "${name}_max", "greatest", "наиб", "ең_үлкен")
                draft.derive(candidates.min(), "min", "y_min", "${name}_min", "least", "наим", "ең_кіші")
            }
        }
        val scaleNote = t(lang, "Sketch: the axes may use different scales; key points are computed exactly.",
            "Эскиз: масштабы осей могут различаться; ключевые точки вычислены точно.",
            "Эскиз: осьтердің масштабы әртүрлі болуы мүмкін; негізгі нүктелер дәл есептелген.")
        draft.notes.add(scaleNote)
        return draft.build("function_graph", "Graph of $name(x) = ${raw.take(80)} — $scaleNote", true)
    }
}
