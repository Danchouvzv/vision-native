package com.visionnative.glasses.math

import com.visionnative.glasses.geometry.ExactValue
import com.visionnative.glasses.geometry.RealFunction
import kotlin.math.abs
import kotlin.math.max

/**
 * Numeric re-check of the calculus results an answer claims (derivative, its value, antiderivative, extrema,
 * greatest/least value, definite integral). The model states each claim in plain notation; the glasses recompute
 * it from f and print "LOCAL CHECK ✓" or "⚠ LOCAL CHECK" — a claim that cannot be parsed is skipped, never flagged.
 */
object CalcCheck {
    data class Claim(val kind: String, val f: String, val x: String, val claim: String)
    val kinds = listOf("derivative", "second_derivative", "derivative_value", "second_derivative_value", "function_value", "antiderivative",
        "critical_point", "maximum", "minimum", "greatest_value", "least_value", "definite_integral")

    private val samples = listOf(0.37, 0.83, 1.31, 1.79, 2.47, 3.21, 4.13, -0.61, -1.43, -2.29, -3.7, 5.3)

    private fun d1(f: (Double) -> Double, x: Double): Double {
        val h = 1e-4 * max(1.0, abs(x))
        return (8 * (f(x + h) - f(x - h)) - (f(x + 2 * h) - f(x - 2 * h))) / (12 * h)
    }
    private fun d2(f: (Double) -> Double, x: Double): Double {
        val h = 2e-3 * max(1.0, abs(x))
        return (-f(x + 2 * h) + 16 * f(x + h) - 30 * f(x) + 16 * f(x - h) - f(x - 2 * h)) / (12 * h * h)
    }
    private fun near(a: Double, b: Double, tol: Double = 1e-4) = abs(a - b) <= tol * max(1.0, max(abs(a), abs(b)))
    /** Exact where it is short (639/32, 2√3, −500/27), otherwise up to 6 decimals — never a misleading 19.97. */
    private fun fmt(v: Double): String {
        val r = Math.round(v)
        if (abs(v - r) < 1e-9 * max(1.0, abs(v))) return r.toString()
        for (d in 2..64) { val n = v * d; if (abs(n - Math.round(n)) < 1e-9 * max(1.0, abs(n))) return "${Math.round(n)}/$d" }
        val p = ExactValue.pretty(v)
        if (p.any { it == '√' || it == 'π' }) return p
        return String.format(java.util.Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }
    private fun value(s: String): Double? = ExactValue.parse(s.replace(Regex("^.*=\\s*"), ""))
    private fun function(s: String): ((Double) -> Double)? {
        val t = s.replace(Regex("\\+\\s*[Cc]\\s*$"), "").trim()
        RealFunction.parse(t)?.let { return { x -> it(x) } }
        // A constant result such as f'(x) = 2.
        return ExactValue.parse(t.replace(Regex("^.*=\\s*"), ""))?.let { c -> { _: Double -> c } }
    }
    private fun segment(s: String): Pair<Double, Double>? {
        val parts = s.trim().removePrefix("[").removeSuffix("]").removePrefix("(").removeSuffix(")").split(';', '|').map { it.trim() }
        if (parts.size != 2) return null
        val a = ExactValue.parse(parts[0]) ?: return null; val b = ExactValue.parse(parts[1]) ?: return null
        return if (a < b) a to b else null
    }
    /** Points where both sides are defined (and smooth enough to differentiate). */
    private fun compareAt(left: (Double) -> Double, right: (Double) -> Double, tol: Double): Pair<Int, Double?> {
        var used = 0
        for (x in samples) {
            val l = left(x); val r = right(x)
            if (!l.isFinite() || !r.isFinite() || abs(l) > 1e9) continue
            used++
            if (!near(l, r, tol)) return used to x
        }
        return used to null
    }

    fun run(claims: List<Claim>): List<String> = claims.take(8).mapNotNull { c -> runCatching { one(c) }.getOrNull() }.distinct()

    private fun one(c: Claim): String? {
        val f = RealFunction.parse(c.f) ?: return null
        val fn: (Double) -> Double = { x -> f(x) }
        val name = "f"
        return when (c.kind) {
            "derivative", "second_derivative", "antiderivative" -> {
                val claimed = function(c.claim) ?: return null
                val (label, left, right, tol) = when (c.kind) {
                    "derivative" -> Quad("$name'(x)", { x: Double -> claimed(x) }, { x: Double -> d1(fn, x) }, 1e-4)
                    "second_derivative" -> Quad("$name''(x)", { x: Double -> claimed(x) }, { x: Double -> d2(fn, x) }, 2e-3)
                    else -> Quad("F'(x) = $name(x)", { x: Double -> d1(claimed, x) }, fn, 1e-4)
                }
                val (used, bad) = compareAt(left, right, tol)
                when {
                    bad != null -> "⚠ LOCAL CHECK: $label does not match at x = ${fmt(bad)} (${fmt(left(bad))} vs ${fmt(right(bad))})"
                    used >= 3 -> "LOCAL CHECK ✓ $label (${used} points)"
                    else -> null
                }
            }
            "derivative_value", "second_derivative_value", "function_value" -> {
                val x0 = value(c.x) ?: return null; val claimed = value(c.claim) ?: return null
                val (label, actual, tol) = when (c.kind) {
                    "derivative_value" -> Triple("$name'(${fmt(x0)})", d1(fn, x0), 1e-5)
                    "second_derivative_value" -> Triple("$name''(${fmt(x0)})", d2(fn, x0), 2e-3)
                    else -> Triple("$name(${fmt(x0)})", fn(x0), 1e-7)
                }
                if (!actual.isFinite()) return null
                if (near(actual, claimed, tol)) "LOCAL CHECK ✓ $label = ${fmt(actual)}" else "⚠ LOCAL CHECK: $label = ${fmt(actual)} by calculation, answer says ${c.claim}"
            }
            "critical_point" -> {
                val x0 = value(c.x) ?: return null
                val d = d1(fn, x0); val scale = max(1.0, abs(d1(fn, x0 + 0.5)) + abs(d1(fn, x0 - 0.5)))
                if (!fn(x0).isFinite()) return null
                if (!d.isFinite() || abs(d) <= 1e-5 * scale || abs(d1(fn, x0 + 1e-3) - d1(fn, x0 - 1e-3)) > 1e3) "LOCAL CHECK ✓ $name'(${fmt(x0)}) = 0"
                else "⚠ LOCAL CHECK: $name'(${fmt(x0)}) = ${fmt(d)}, not 0 — x = ${fmt(x0)} is not a critical point"
            }
            "maximum", "minimum" -> {
                val x0 = value(c.x) ?: return null
                val y0 = fn(x0); if (!y0.isFinite()) return null
                val dx = 1e-3 * max(1.0, abs(x0))
                val l = fn(x0 - dx); val r = fn(x0 + dx)
                val isMax = c.kind == "maximum"
                val ok = if (isMax) y0 >= l - 1e-12 && y0 >= r - 1e-12 else y0 <= l + 1e-12 && y0 <= r + 1e-12
                val kindRu = if (isMax) "max" else "min"
                if (!ok) return "⚠ LOCAL CHECK: x = ${fmt(x0)} is not a local $kindRu of f"
                val y = c.claim.takeIf { it.isNotBlank() }?.let { value(it) }
                if (y != null && !near(y, y0, 1e-6)) "⚠ LOCAL CHECK: $kindRu at x = ${fmt(x0)}, but f(${fmt(x0)}) = ${fmt(y0)}, answer says ${c.claim}"
                else "LOCAL CHECK ✓ $kindRu: x = ${fmt(x0)}, f = ${fmt(y0)}"
            }
            "greatest_value", "least_value" -> {
                val (a, b) = segment(c.x) ?: return null; val claimed = value(c.claim) ?: return null
                val n = 4000
                var bestX = Double.NaN; var best = Double.NaN
                for (i in 0..n) {
                    val x = a + (b - a) * i / n; val y = fn(x); if (!y.isFinite()) continue
                    if (best.isNaN() || (if (c.kind == "greatest_value") y > best else y < best)) { best = y; bestX = x }
                }
                if (best.isNaN()) return null
                // Refine around the best grid point (the extremum may lie between nodes).
                var lo = maxOf(a, bestX - (b - a) / n); var hi = minOf(b, bestX + (b - a) / n)
                repeat(80) {
                    val m1 = lo + (hi - lo) / 3; val m2 = hi - (hi - lo) / 3
                    val better = if (c.kind == "greatest_value") fn(m1) > fn(m2) else fn(m1) < fn(m2)
                    if (better) hi = m2 else lo = m1
                }
                val refined = fn((lo + hi) / 2)
                if (refined.isFinite() && (if (c.kind == "greatest_value") refined > best else refined < best)) best = refined
                val label = if (c.kind == "greatest_value") "max" else "min"
                if (near(best, claimed, 1e-6)) "LOCAL CHECK ✓ $label on [${fmt(a)}; ${fmt(b)}] = ${fmt(best)}"
                else "⚠ LOCAL CHECK: $label on [${fmt(a)}; ${fmt(b)}] = ${fmt(best)} by calculation, answer says ${c.claim}"
            }
            "definite_integral" -> {
                val (a, b) = segment(c.x) ?: return null; val claimed = value(c.claim) ?: return null
                val n = 4000; val h = (b - a) / n
                var sum = fn(a) + fn(b)
                for (i in 1 until n) sum += (if (i % 2 == 1) 4 else 2) * fn(a + i * h)
                val v = sum * h / 3
                if (!v.isFinite()) return null
                if (near(v, claimed, 1e-6)) "LOCAL CHECK ✓ ∫ from ${fmt(a)} to ${fmt(b)} = ${fmt(v)}"
                else "⚠ LOCAL CHECK: ∫ from ${fmt(a)} to ${fmt(b)} = ${fmt(v)} by calculation, answer says ${c.claim}"
            }
            else -> null
        }
    }
    private data class Quad(val label: String, val left: (Double) -> Double, val right: (Double) -> Double, val tol: Double)
}
