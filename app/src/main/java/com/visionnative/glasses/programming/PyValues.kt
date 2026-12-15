package com.visionnative.glasses.programming

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** Python values. int = BigInteger, float = Double, bool = Boolean, str = String. */
object PyNone
class PyList(val a: ArrayList<Any>)
class PyTuple(val a: List<Any>)
class PyRange(val start: BigInteger, val stop: BigInteger, val step: BigInteger) {
    val length: BigInteger get() {
        val n = if (step.signum() > 0) (stop - start + step - BigInteger.ONE).divide(step) else (start - stop - step - BigInteger.ONE).divide(step.negate())
        return n.max(BigInteger.ZERO)
    }
    fun at(i: BigInteger): BigInteger = start + step * i
}
class PyDict { val m = LinkedHashMap<Any, Array<Any>>() /* normalised key -> [key, value] */ }
class PyView(val d: PyDict, val kind: String)
class PyIter(val it: Iterator<Any>, val kind: String)
class PyType(val name: String) { override fun equals(other: Any?) = other is PyType && other.name == name; override fun hashCode() = name.hashCode() }
class PyBuiltin(val name: String, val fn: (List<Any>, Map<String, Any>) -> Any)
class PyBound(val self: Any, val name: String)
class PyModule(val name: String, val members: Map<String, Any>)
class PyExc(val type: String, val args: List<Any>)
internal class PyFunc(val name: String, val params: List<Param>, val defaults: List<Any?>, val body: List<S>?, val expr: E?, val closure: Frame, val info: FnInfo)
internal class FnInfo(val locals: Set<String>, val globals: Set<String>, val nonlocals: Set<String>)

/** A raised Python exception. */
class PyErr(val type: String, val msg: String, val obj: PyExc = PyExc(type, if (msg.isEmpty()) emptyList() else listOf(msg))) : RuntimeException("$type: $msg") {
    override fun fillInStackTrace(): Throwable = this
}

internal data class TupleKey(val items: List<Any>)
internal data class FloatKey(val bits: Long)
internal object NoneKey
private val DUMMY = Any()

/** Hashing compatible with CPython for int, bool, float and tuples of those; str and None hash differently in every run. */
internal object PyHash {
    private val MOD = (1L shl 61) - 1
    private val BIG_MOD = BigInteger.ONE.shiftLeft(61) - BigInteger.ONE
    private val P1 = 0x9E3779B185EBCA87UL.toLong()
    private val P2 = 0xC2B2AE3D27D4EB4FUL.toLong()
    private val P5 = 0x27D4EB2F165667C5L

    fun int(n: BigInteger): Long {
        var h = n.abs().mod(BIG_MOD).toLong()
        if (n.signum() < 0) h = -h
        return if (h == -1L) -2 else h
    }
    fun double(v0: Double): Long {
        if (v0.isInfinite()) return if (v0 > 0) 314159 else -314159
        if (v0.isNaN() || v0 == 0.0) return 0
        var v = v0; var shift = 0
        if (Math.getExponent(v) < java.lang.Double.MIN_EXPONENT) { v *= Math.scalb(1.0, 54); shift = 54 }
        var e = Math.getExponent(v) + 1
        var m = Math.scalb(v, -e)
        e -= shift
        var sign = 1L
        if (m < 0) { sign = -1; m = -m }
        var x = 0L
        while (m != 0.0) {
            x = ((x shl 28) and MOD) or (x ushr (61 - 28))
            m *= 268435456.0; e -= 28
            val y = m.toLong(); m -= y.toDouble(); x += y
            if (x >= MOD) x -= MOD
        }
        e = if (e >= 0) e % 61 else 61 - 1 - ((-1 - e) % 61)
        x = ((x shl e) and MOD) or (x ushr (61 - e))
        x *= sign
        return if (x == -1L) -2 else x
    }
    /** Normalised key (equal for 1, 1.0 and True), its hash and whether that hash is the same in every CPython run. */
    fun key(v: Any): Triple<Any, Long, Boolean> = when (v) {
        is Boolean -> { val n = if (v) BigInteger.ONE else BigInteger.ZERO; Triple(n, int(n), true) }
        is BigInteger -> Triple(v, int(v), true)
        is Double -> {
            if (!v.isNaN() && !v.isInfinite() && v == Math.floor(v)) { val n = BigDecimal(v).toBigInteger(); Triple(n, int(n), true) }
            else Triple(FloatKey(v.toRawBits()), double(v), !v.isNaN())
        }
        is String -> Triple(v, v.hashCode().toLong(), false)
        PyNone -> Triple(NoneKey, 0L, false)
        is PyTuple -> {
            var acc = P5; var det = true
            val norms = v.a.map { item -> val k = key(item); det = det && k.third; acc += k.second * P2; acc = (acc shl 31) or (acc ushr 33); acc *= P1; k.first }
            acc += v.a.size.toLong() xor (P5 xor 3527539L)
            Triple(TupleKey(norms), if (acc == -1L) 1546275796 else acc, det)
        }
        is PyType -> Triple(v, v.name.hashCode().toLong(), false)
        is PyFunc, is PyBuiltin -> Triple(v, System.identityHashCode(v).toLong(), false)
        is PySet -> if (v.frozen) Triple(v, 0L, false) else throw PyErr("TypeError", "unhashable type: 'set'")
        is PyList -> throw PyErr("TypeError", "unhashable type: 'list'")
        is PyDict -> throw PyErr("TypeError", "unhashable type: 'dict'")
        else -> throw PyErr("TypeError", "unhashable type: '${Py.typeName(v)}'")
    }
}

/** A set laid out exactly like CPython's hash table, so iteration and printing follow the same order. */
class PySet(val frozen: Boolean = false) {
    private var keys = arrayOfNulls<Any>(8)
    private var norms = arrayOfNulls<Any>(8)
    private var hashes = LongArray(8)
    private var mask = 7
    private var fill = 0
    var used = 0; private set
    private var finger = 0
    private var index = HashMap<Any, Int>()
    /** True when an element (str, None) hashes differently in each CPython run: printed order is then not predictable. */
    var unordered = false; private set

    fun contains(norm: Any) = index.containsKey(norm)
    fun elements(): List<Any> = (0..mask).mapNotNull { i -> keys[i]?.takeIf { it !== DUMMY } }
    private fun slots(): List<Int> = (0..mask).filter { keys[it] != null && keys[it] !== DUMMY }

    fun add(v: Any) { val k = PyHash.key(v); addEntry(v, k.first, k.second, !k.third) }
    private fun addEntry(key: Any, norm: Any, hash: Long, nondet: Boolean) {
        if (index.containsKey(norm)) return
        if (nondet) unordered = true
        val m = mask.toLong()
        var i = hash and m
        if (keys[i.toInt()] == null) { unused(i.toInt(), key, norm, hash); return }
        var free = -1
        var perturb = hash
        while (true) {
            if (keys[i.toInt()] === DUMMY) free = i.toInt()
            if (i + 9 <= m) for (j in 1..9) {
                val k = (i + j).toInt()
                if (keys[k] == null) { placeAt(k, free, key, norm, hash); return }
                if (keys[k] === DUMMY) free = k
            }
            perturb = perturb ushr 5
            i = (i * 5 + 1 + perturb) and m
            if (keys[i.toInt()] == null) { placeAt(i.toInt(), free, key, norm, hash); return }
        }
    }
    private fun placeAt(slot: Int, free: Int, key: Any, norm: Any, hash: Long) {
        if (free < 0) { unused(slot, key, norm, hash); return }
        put(free, key, norm, hash); used++
    }
    private fun unused(slot: Int, key: Any, norm: Any, hash: Long) {
        put(slot, key, norm, hash); fill++; used++
        if (fill * 5 >= mask * 3) resize(if (used > 50000) used * 2 else used * 4)
    }
    private fun put(slot: Int, key: Any, norm: Any, hash: Long) { keys[slot] = key; norms[slot] = norm; hashes[slot] = hash; index[norm] = slot }

    private fun resize(minused: Int) {
        var size = 8
        while (size <= minused) size = size shl 1
        val oldKeys = keys; val oldNorms = norms; val oldHashes = hashes
        keys = arrayOfNulls(size); norms = arrayOfNulls(size); hashes = LongArray(size); mask = size - 1; index = HashMap()
        for (i in oldKeys.indices) { val k = oldKeys[i]; if (k != null && k !== DUMMY) insertClean(k, oldNorms[i]!!, oldHashes[i]) }
        fill = used
    }
    private fun insertClean(key: Any, norm: Any, hash: Long) {
        val m = mask.toLong()
        var perturb = hash
        var i = hash and m
        while (true) {
            if (keys[i.toInt()] == null) { put(i.toInt(), key, norm, hash); return }
            if (i + 9 <= m) for (j in 1..9) { val k = (i + j).toInt(); if (keys[k] == null) { put(k, key, norm, hash); return } }
            perturb = perturb ushr 5
            i = (i * 5 + 1 + perturb) and m
        }
    }

    fun discard(v: Any): Boolean = discardNorm(PyHash.key(v).first)
    private fun discardNorm(norm: Any): Boolean {
        val slot = index.remove(norm) ?: return false
        keys[slot] = DUMMY; norms[slot] = null; hashes[slot] = -1; used--
        return true
    }
    fun pop(): Any {
        if (used == 0) throw PyErr("KeyError", "'pop from an empty set'", PyExc("KeyError", listOf("pop from an empty set")))
        var i = finger and mask
        while (keys[i] == null || keys[i] === DUMMY) { i++; if (i > mask) i = 0 }
        val key = keys[i]!!
        index.remove(norms[i]); keys[i] = DUMMY; norms[i] = null; hashes[i] = -1; used--
        finger = i + 1
        return key
    }
    fun clear() { keys = arrayOfNulls(8); norms = arrayOfNulls(8); hashes = LongArray(8); mask = 7; fill = 0; used = 0; index = HashMap(); unordered = false }

    /** set_merge: union with another set, including CPython's resize and fast-copy paths. */
    fun merge(other: PySet) {
        if (other === this || other.used == 0) return
        if (other.unordered) unordered = true
        if ((fill + other.used) * 5 >= mask * 3) resize((used + other.used) * 2)
        if (fill == 0 && mask == other.mask && other.fill == other.used) {
            for (i in 0..mask) { val k = other.keys[i]; if (k != null) put(i, k, other.norms[i]!!, other.hashes[i]) }
            fill = other.fill; used = other.used; return
        }
        if (fill == 0) {
            fill = other.used; used = other.used
            other.slots().forEach { i -> insertClean(other.keys[i]!!, other.norms[i]!!, other.hashes[i]) }
            return
        }
        other.slots().forEach { i -> addEntry(other.keys[i]!!, other.norms[i]!!, other.hashes[i], other.unordered) }
    }
    fun updateFromDict(d: PyDict) {
        if ((fill + d.m.size) * 5 >= mask * 3) resize((used + d.m.size) * 2)
        d.m.values.forEach { add(it[0]) }
    }
    fun copyFrom(other: PySet) { merge(other) }
    fun becomes(other: PySet) {
        keys = other.keys.copyOf(); norms = other.norms.copyOf(); hashes = other.hashes.copyOf(); mask = other.mask; fill = other.fill; used = other.used
        index = HashMap(other.index); unordered = other.unordered
    }
    /** Elements with their keys in table order (for operations that keep CPython's iteration order). */
    internal fun entries(): List<Triple<Any, Any, Long>> = slots().map { Triple(keys[it]!!, norms[it]!!, hashes[it]) }
    internal fun addKnown(e: Triple<Any, Any, Long>, nondet: Boolean) = addEntry(e.first, e.second, e.third, nondet)
    internal fun discardKnown(norm: Any) = discardNorm(norm)
}

/** Shared value helpers: type names, truth, repr/str, number formatting. */
object Py {
    fun typeName(v: Any): String = when (v) {
        PyNone -> "NoneType"; is Boolean -> "bool"; is BigInteger -> "int"; is Double -> "float"; is String -> "str"
        is PyList -> "list"; is PyTuple -> "tuple"; is PyDict -> "dict"; is PySet -> if (v.frozen) "frozenset" else "set"; is PyRange -> "range"
        is PyView -> "dict_${v.kind}"; is PyIter -> v.kind; is PyType -> "type"; is PyBuiltin -> "builtin_function_or_method"; is PyBound -> "builtin_function_or_method"
        is PyFunc -> "function"; is PyModule -> "module"; is PyExc -> v.type
        else -> v.javaClass.simpleName
    }
    fun truthy(v: Any): Boolean = when (v) {
        PyNone -> false; is Boolean -> v; is BigInteger -> v.signum() != 0; is Double -> v != 0.0; is String -> v.isNotEmpty()
        is PyList -> v.a.isNotEmpty(); is PyTuple -> v.a.isNotEmpty(); is PyDict -> v.m.isNotEmpty(); is PySet -> v.used > 0
        is PyRange -> v.length.signum() > 0; is PyView -> v.d.m.isNotEmpty()
        else -> true
    }

    fun floatRepr(d: Double): String {
        if (d.isNaN()) return "nan"
        if (d.isInfinite()) return if (d > 0) "inf" else "-inf"
        if (d == 0.0) return if (1.0 / d < 0) "-0.0" else "0.0"
        val exact = BigDecimal(d)
        var r = exact
        for (p in 1..17) { val x = exact.round(MathContext(p, RoundingMode.HALF_EVEN)); if (x.toDouble() == d) { r = x; break } }
        val raw = r.unscaledValue().abs().toString()
        val digits = raw.trimEnd('0').ifEmpty { "0" }
        val decpt = raw.length - r.scale()
        val exp = decpt - 1
        val sign = if (d < 0) "-" else ""
        return sign + if (exp in -4..15) {
            when {
                decpt <= 0 -> "0." + "0".repeat(-decpt) + digits
                decpt >= digits.length -> digits + "0".repeat(decpt - digits.length) + ".0"
                else -> digits.substring(0, decpt) + "." + digits.substring(decpt)
            }
        } else {
            val mant = if (digits.length > 1) digits[0] + "." + digits.substring(1) else digits
            mant + "e" + (if (exp < 0) "-" else "+") + Math.abs(exp).toString().padStart(2, '0')
        }
    }

    fun strRepr(s: String): String {
        val quote = if ('\'' in s && '"' !in s) '"' else '\''
        val b = StringBuilder().append(quote)
        for (c in s) when {
            c == quote -> b.append('\\').append(c)
            c == '\\' -> b.append("\\\\")
            c == '\n' -> b.append("\\n"); c == '\r' -> b.append("\\r"); c == '\t' -> b.append("\\t")
            c.code < 0x20 || c.code == 0x7f -> b.append("\\x%02x".format(c.code))
            else -> b.append(c)
        }
        return b.append(quote).toString()
    }

    /** Fixed-point text of a double with [prec] decimals, rounded from its exact binary value like CPython. */
    fun fixed(d: Double, prec: Int): String {
        if (d.isNaN()) return "nan"
        if (d.isInfinite()) return if (d > 0) "inf" else "-inf"
        val s = BigDecimal(d).setScale(prec, RoundingMode.HALF_EVEN).toPlainString()
        return if ((d < 0 || (d == 0.0 && 1.0 / d < 0)) && !s.startsWith("-")) "-$s" else s
    }
    fun sci(d: Double, prec: Int, upper: Boolean = false): String {
        if (d.isNaN() || d.isInfinite()) return fixed(d, 0).let { if (upper) it.uppercase() else it }
        val neg = d < 0 || (d == 0.0 && 1.0 / d < 0)
        val r = if (d == 0.0) BigDecimal.ZERO.setScale(prec) else BigDecimal(Math.abs(d)).round(MathContext(prec + 1, RoundingMode.HALF_EVEN))
        val digits = if (d == 0.0) "0".repeat(prec + 1) else r.unscaledValue().toString().padEnd(prec + 1, '0').substring(0, prec + 1)
        val exp = if (d == 0.0) 0 else r.precision() - r.scale() - 1
        val mant = if (prec > 0) digits[0] + "." + digits.substring(1) else digits.substring(0, 1)
        return (if (neg) "-" else "") + mant + (if (upper) "E" else "e") + (if (exp < 0) "-" else "+") + Math.abs(exp).toString().padStart(2, '0')
    }
    fun general(d: Double, prec0: Int, alt: Boolean = false, upper: Boolean = false): String {
        if (d.isNaN() || d.isInfinite()) return fixed(d, 0).let { if (upper) it.uppercase() else it }
        val prec = if (prec0 == 0) 1 else prec0
        val exp = if (d == 0.0) 0 else BigDecimal(Math.abs(d)).round(MathContext(prec, RoundingMode.HALF_EVEN)).let { it.precision() - it.scale() - 1 }
        var s = if (exp >= -4 && exp < prec) fixed(d, prec - 1 - exp) else sci(d, prec - 1, upper)
        if (!alt) {
            val e = s.indexOfFirst { it == 'e' || it == 'E' }
            val (m, tail) = if (e >= 0) s.substring(0, e) to s.substring(e) else s to ""
            s = (if ('.' in m) m.trimEnd('0').trimEnd('.') else m) + tail
        }
        return s
    }
}
