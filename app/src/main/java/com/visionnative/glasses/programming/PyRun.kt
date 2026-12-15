package com.visionnative.glasses.programming

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

internal class Frame(val vars: HashMap<String, Any>, val parent: Frame?, val fn: Boolean, val info: FnInfo?)

private class BreakSig : RuntimeException() { override fun fillInStackTrace(): Throwable = this }
private class ContinueSig : RuntimeException() { override fun fillInStackTrace(): Throwable = this }
private class ReturnSig(val v: Any) : RuntimeException() { override fun fillInStackTrace(): Throwable = this }
private class ExitSig : RuntimeException() { override fun fillInStackTrace(): Throwable = this }
class PyNeedsInput : RuntimeException("program asks for more input than given")

/** One console event: printed text, an input() prompt, or the line typed for input(). */
sealed class PyEvent { class Out(val s: String) : PyEvent(); class Prompt(val s: String) : PyEvent(); class In(val s: String) : PyEvent() }

/** Result of running a program: console events, an uncaught exception (type, message, line) and whether the order of printed str-sets is unpredictable. */
class PyResult(val events: List<PyEvent>, val error: PyErr?, val errorLine: Int, val nondeterministic: Boolean)

/**
 * Tree-walking interpreter for the school subset of Python 3. Output and errors match CPython for the covered subset;
 * anything else throws [PyUnsupported]. Limits: [maxSteps] evaluation steps, 1000 nested calls, 200 000 output characters.
 */
class PyRun(private val stdin: List<String>, private val maxSteps: Long = 3_000_000) {
    private val events = mutableListOf<PyEvent>()
    private var outChars = 0
    private var nondet = false
    private var steps = 0L
    private var depth = 0
    private var line = 0
    private var inputIndex = 0
    private val globals = HashMap<String, Any>()
    private val top = Frame(globals, null, false, null)
    private var handling: PyErr? = null

    companion object {
        private val ZERO = BigInteger.ZERO; private val ONE = BigInteger.ONE
        private val excParents = mapOf(
            "ZeroDivisionError" to "ArithmeticError", "OverflowError" to "ArithmeticError", "ArithmeticError" to "Exception",
            "IndexError" to "LookupError", "KeyError" to "LookupError", "LookupError" to "Exception", "UnboundLocalError" to "NameError",
            "RecursionError" to "RuntimeError", "NotImplementedError" to "RuntimeError", "IndentationError" to "SyntaxError", "TabError" to "IndentationError",
            "ValueError" to "Exception", "TypeError" to "Exception", "NameError" to "Exception", "AttributeError" to "Exception", "RuntimeError" to "Exception",
            "AssertionError" to "Exception", "EOFError" to "Exception", "StopIteration" to "Exception", "SyntaxError" to "Exception", "ImportError" to "Exception",
            "ModuleNotFoundError" to "ImportError", "Exception" to "BaseException", "KeyboardInterrupt" to "BaseException", "SystemExit" to "BaseException")
        fun isSubclass(t: String, of: String): Boolean { var c: String? = t; while (c != null) { if (c == of) return true; c = excParents[c] }; return false }

        /** Parse and run; SyntaxError is reported as an error result like CPython (nothing printed). */
        fun run(code: String, stdin: List<String>): PyResult {
            val prog = try { PyParser.parse(code) } catch (e: PySyntaxError) {
                val type = e.message!!.substringBefore(':')
                return PyResult(emptyList(), PyErr(type, e.message!!.substringAfter(": ", "")), e.line, false)
            }
            return PyRun(stdin).exec(prog)
        }
    }

    internal fun exec(prog: List<S>): PyResult {
        var err: PyErr? = null
        try { block(prog, top) }
        catch (e: PyErr) { err = e }
        catch (_: ExitSig) {}
        catch (_: StackOverflowError) { err = PyErr("RecursionError", "maximum recursion depth exceeded") }
        catch (e: BreakSig) { err = PyErr("SyntaxError", "'break' outside loop") }
        catch (e: ContinueSig) { err = PyErr("SyntaxError", "'continue' not properly in loop") }
        catch (e: ReturnSig) { err = PyErr("SyntaxError", "'return' outside function") }
        return PyResult(events.toList(), err, line, nondet)
    }

    private fun tick() { if (++steps > maxSteps) throw PyUnsupported("too many steps (infinite loop?)") }
    private fun out(s: String) {
        outChars += s.length
        if (outChars > 200_000) throw PyUnsupported("too much output")
        val last = events.lastOrNull()
        if (last is PyEvent.Out) events[events.lastIndex] = PyEvent.Out(last.s + s) else events += PyEvent.Out(s)
    }

    // ---------- statements ----------
    private fun block(body: List<S>, f: Frame) { for (s in body) stmt(s, f) }

    private fun stmt(s: S, f: Frame) {
        tick(); line = s.line
        when (s) {
            is ExprS -> eval(s.e, f)
            is Assign -> { val v = eval(s.value, f); s.targets.forEach { assign(it, v, f) } }
            is AugAssign -> augAssign(s, f)
            is If -> if (truthy(eval(s.cond, f))) block(s.body, f) else block(s.orelse, f)
            is While -> {
                var broke = false
                while (truthy(eval(s.cond, f))) {
                    tick()
                    try { block(s.body, f) } catch (_: BreakSig) { broke = true; break } catch (_: ContinueSig) {}
                }
                if (!broke) block(s.orelse, f)
            }
            is For -> {
                var broke = false
                val it = iter(eval(s.iter, f))
                while (it.hasNext()) {
                    tick()
                    assign(s.target, it.next(), f)
                    try { block(s.body, f) } catch (_: BreakSig) { broke = true; break } catch (_: ContinueSig) {}
                }
                if (!broke) block(s.orelse, f)
            }
            is Jump -> when (s.kind) { "break" -> throw BreakSig(); "continue" -> throw ContinueSig(); else -> {} }
            is Def -> store(s.name, makeFunc(s.name, s.params, s.body, null, f), f)
            is Return -> throw ReturnSig(s.e?.let { eval(it, f) } ?: PyNone)
            is Scope -> {}
            is Del -> s.targets.forEach { delete(it, f) }
            is Try -> tryStmt(s, f)
            is Raise -> {
                if (s.e == null) throw handling ?: PyErr("RuntimeError", "No active exception to reraise")
                throw when (val v = eval(s.e, f)) {
                    is PyType -> if (v.name in excParents) PyErr(v.name, "") else throw PyErr("TypeError", "exceptions must derive from BaseException")
                    is PyExc -> PyErr(v.type, v.args.firstOrNull()?.let { str(it) } ?: "", v)
                    else -> PyErr("TypeError", "exceptions must derive from BaseException")
                }
            }
            is Import -> import(s, f)
            is Assert -> if (!truthy(eval(s.test, f))) throw PyErr("AssertionError", s.msg?.let { str(eval(it, f)) } ?: "")
        }
    }

    private fun tryStmt(s: Try, f: Frame) {
        try {
            var failed = false
            try { block(s.body, f) } catch (e: PyErr) {
                failed = true
                val h = s.handlers.firstOrNull { h -> h.type == null || matches(e.type, eval(h.type, f)) } ?: throw e
                if (h.name != null) store(h.name, e.obj, f)
                val saved = handling
                handling = e
                try { block(h.body, f) } finally { handling = saved }
            } catch (_: StackOverflowError) {
                throw PyErr("RecursionError", "maximum recursion depth exceeded")
            }
            if (!failed) block(s.orelse, f)
        } finally { block(s.fin, f) }
    }
    private fun matches(type: String, spec: Any): Boolean = when (spec) {
        is PyType -> isSubclass(type, spec.name)
        is PyTuple -> spec.a.any { matches(type, it) }
        else -> throw PyErr("TypeError", "catching classes that do not inherit from BaseException is not allowed")
    }

    private fun import(s: Import, f: Frame) {
        val mod = when (s.module) {
            "math" -> mathModule
            "random", "time", "datetime", "os", "sys" -> throw PyUnsupported("module ${s.module}")
            else -> throw PyErr("ModuleNotFoundError", "No module named '${s.module}'")
        }
        if (s.names == null) { store(s.alias ?: s.module, mod, f); return }
        s.names.forEach { (n, a) ->
            if (n == "*") mod.members.forEach { (k, v) -> store(k, v, f) }
            else store(a, mod.members[n] ?: throw PyErr("ImportError", "cannot import name '$n' from '${s.module}'"), f)
        }
    }

    private fun augAssign(s: AugAssign, f: Frame) {
        when (val t = s.target) {
            is Name -> { val cur = load(t.id, f); store(t.id, inplace(s.op, cur, eval(s.value, f)), f) }
            is Sub -> {
                val obj = eval(t.obj, f); val idx = eval(t.index, f)
                val cur = getItem(obj, idx)
                setItem(obj, idx, inplace(s.op, cur, eval(s.value, f)))
            }
            else -> throw PyUnsupported("attribute assignment")
        }
    }
    private fun inplace(op: String, a: Any, b: Any): Any {
        if (a is PyList && op == "+") { a.a.addAll(toList(b).also { if (b !is PyList && b !is PyTuple && b !is String && b !is PyRange && b !is PySet && b !is PyDict && b !is PyIter && b !is PyView) throw PyErr("TypeError", "'${typeName(b)}' object is not iterable") }); return a }
        if (a is PyList && op == "*") { val n = repeatCount(b, a); val copy = ArrayList(a.a); a.a.clear(); repeat(n) { a.a.addAll(copy) }; return a }
        if (a is PySet && !a.frozen && b is PySet && op in setOf("|", "&", "-", "^")) {
            when (op) { "|" -> a.merge(b); "&" -> a.becomes(intersection(a, b)); "-" -> differenceUpdate(a, b); "^" -> symmetricUpdate(a, b) }
            return a
        }
        if (a is PyDict && op == "|" && b is PyDict) { b.m.forEach { (k, e) -> dictSet(a, e[0], e[1], k) }; return a }
        return binop(op, a, b)
    }

    private fun assign(t: E, v: Any, f: Frame) {
        when (t) {
            is Name -> store(t.id, v, f)
            is Sub -> setItem(eval(t.obj, f), eval(t.index, f), v)
            is TupleE -> unpack(t.items, v, f)
            is ListE -> unpack(t.items, v, f)
            is Attr -> throw PyUnsupported("attribute assignment")
            else -> throw PyErr("SyntaxError", "cannot assign")
        }
    }
    private fun unpack(targets: List<E>, v: Any, f: Frame) {
        val items = toList(v.also { if (!iterable(it)) throw PyErr("TypeError", "cannot unpack non-iterable ${typeName(it)} object") })
        val star = targets.indexOfFirst { it is Starred }
        if (star < 0) {
            if (items.size > targets.size) throw PyErr("ValueError", "too many values to unpack (expected ${targets.size})")
            if (items.size < targets.size) throw PyErr("ValueError", "not enough values to unpack (expected ${targets.size}, got ${items.size})")
            targets.forEachIndexed { i, t -> assign(t, items[i], f) }
        } else {
            val after = targets.size - star - 1
            if (items.size < targets.size - 1) throw PyErr("ValueError", "not enough values to unpack (expected at least ${targets.size - 1}, got ${items.size})")
            for (i in 0 until star) assign(targets[i], items[i], f)
            assign((targets[star] as Starred).e, PyList(ArrayList(items.subList(star, items.size - after))), f)
            for (i in 0 until after) assign(targets[star + 1 + i], items[items.size - after + i], f)
        }
    }
    private fun delete(t: E, f: Frame) {
        when (t) {
            is Name -> {
                val target = if (f.fn && f.info != null && t.id in f.info.globals) globals else f.vars
                if (target.remove(t.id) == null) throw PyErr("NameError", "name '${t.id}' is not defined")
            }
            is Sub -> {
                val obj = eval(t.obj, f); val idx = eval(t.index, f)
                when (obj) {
                    is PyList -> if (idx is PySliceV) { val r = sliceIdx(idx, obj.a.size); r.indices.sortedDescending().forEach { obj.a.removeAt(it) } } else obj.a.removeAt(index(idx, obj.a.size, "list assignment"))
                    is PyDict -> if (obj.m.remove(PyHash.key(idx).first) == null) throw keyError(idx)
                    else -> throw PyErr("TypeError", "'${typeName(obj)}' object doesn't support item deletion")
                }
            }
            is TupleE -> t.items.forEach { delete(it, f) }
            else -> throw PyUnsupported("del")
        }
    }

    // ---------- names ----------
    private fun store(name: String, v: Any, f: Frame) {
        if (f.fn && f.info != null) {
            if (name in f.info.globals) { globals[name] = v; return }
            if (name in f.info.nonlocals) { var p = f.parent; while (p != null && p.fn) { if (p.vars.containsKey(name)) { p.vars[name] = v; return }; p = p.parent }; throw PyErr("SyntaxError", "no binding for nonlocal '$name' found") }
        }
        f.vars[name] = v
    }
    private fun load(name: String, f: Frame): Any {
        if (f.fn && f.info != null) {
            if (name in f.info.globals) return globals[name] ?: builtins[name] ?: throw PyErr("NameError", "name '$name' is not defined")
            if (name in f.info.locals) return f.vars[name] ?: throw PyErr("UnboundLocalError", "local variable '$name' referenced before assignment")
        }
        var p: Frame? = f
        while (p != null) { p.vars[name]?.let { return it }; p = p.parent }
        return builtins[name] ?: throw PyErr("NameError", "name '$name' is not defined")
    }

    private fun makeFunc(name: String, params: List<Param>, body: List<S>?, expr: E?, f: Frame): PyFunc {
        val defaults = params.map { p -> p.default?.let { eval(it, f) } }
        val globalsDecl = mutableSetOf<String>(); val nonlocals = mutableSetOf<String>(); val assigned = mutableSetOf<String>()
        fun targets(e: E) { when (e) { is Name -> assigned += e.id; is TupleE -> e.items.forEach(::targets); is ListE -> e.items.forEach(::targets); is Starred -> targets(e.e); else -> {} } }
        fun scan(list: List<S>) {
            list.forEach { s ->
                when (s) {
                    is Assign -> s.targets.forEach(::targets); is AugAssign -> targets(s.target); is For -> { targets(s.target); scan(s.body); scan(s.orelse) }
                    is If -> { scan(s.body); scan(s.orelse) }; is While -> { scan(s.body); scan(s.orelse) }
                    is Try -> { scan(s.body); s.handlers.forEach { h -> h.name?.let { assigned += it }; scan(h.body) }; scan(s.orelse); scan(s.fin) }
                    is Def -> assigned += s.name; is Del -> s.targets.forEach(::targets)
                    is Import -> if (s.names == null) assigned += (s.alias ?: s.module) else s.names.forEach { assigned += it.second }
                    is Scope -> if (s.global) globalsDecl += s.names else nonlocals += s.names
                    else -> {}
                }
            }
        }
        body?.let(::scan)
        params.forEach { assigned += it.name }
        return PyFunc(name, params, defaults, body, expr, f, FnInfo(assigned - globalsDecl - nonlocals, globalsDecl, nonlocals))
    }

    private fun callFunc(fn: PyFunc, args: List<Any>, kw: Map<String, Any>): Any {
        val vars = HashMap<String, Any>()
        val positional = fn.params.filter { it.kind == 0 }
        val star = fn.params.firstOrNull { it.kind == 1 }
        val kwStar = fn.params.firstOrNull { it.kind == 2 }
        if (args.size > positional.size && star == null) {
            val given = args.size
            throw PyErr("TypeError", "${fn.name}() takes ${positional.size} positional argument${if (positional.size == 1) "" else "s"} but $given ${if (given == 1) "was" else "were"} given")
        }
        positional.forEachIndexed { i, p -> if (i < args.size) vars[p.name] = args[i] }
        if (star != null) vars[star.name] = PyTuple(if (args.size > positional.size) args.subList(positional.size, args.size).toList() else emptyList())
        val extra = PyDict()
        kw.forEach { (k, v) ->
            val p = fn.params.firstOrNull { it.name == k && (it.kind == 0 || it.kind == 3) }
            if (p != null) { if (vars.containsKey(k)) throw PyErr("TypeError", "${fn.name}() got multiple values for argument '$k'"); vars[k] = v }
            else if (kwStar != null) dictSet(extra, k, v) else throw PyErr("TypeError", "${fn.name}() got an unexpected keyword argument '$k'")
        }
        if (kwStar != null) vars[kwStar.name] = extra
        val missing = fn.params.withIndex().filter { (i, p) -> (p.kind == 0 || p.kind == 3) && !vars.containsKey(p.name) && fn.defaults[i] == null }.map { it.value.name }
        if (missing.isNotEmpty()) {
            val list = if (missing.size == 1) "'${missing[0]}'" else missing.dropLast(1).joinToString(", ") { "'$it'" } + " and '${missing.last()}'"
            throw PyErr("TypeError", "${fn.name}() missing ${missing.size} required positional argument${if (missing.size == 1) "" else "s"}: $list")
        }
        fn.params.forEachIndexed { i, p -> if (!vars.containsKey(p.name) && fn.defaults[i] != null) vars[p.name] = fn.defaults[i]!! }
        if (++depth > 990) { depth--; throw PyErr("RecursionError", "maximum recursion depth exceeded") }
        val savedLine = line
        try {
            val frame = Frame(vars, fn.closure, true, fn.info)
            if (fn.expr != null) return eval(fn.expr, frame)
            try { block(fn.body!!, frame) } catch (r: ReturnSig) { return r.v }
            catch (_: BreakSig) { throw PyErr("SyntaxError", "'break' outside loop") }
            return PyNone
        } finally { depth--; line = savedLine }
    }

    // ---------- expressions ----------
    internal class PySliceV(val lo: Any, val hi: Any, val step: Any)

    private fun eval(e: E, f: Frame): Any {
        tick()
        return when (e) {
            is Const -> e.v
            is Name -> load(e.id, f)
            is FStr -> fstring(e, f)
            is Bin -> binop(e.op, eval(e.l, f), eval(e.r, f))
            is Unary -> unary(e.op, eval(e.e, f))
            is BoolOp -> { val l = eval(e.l, f); if (e.and) (if (!truthy(l)) l else eval(e.r, f)) else (if (truthy(l)) l else eval(e.r, f)) }
            is Cmp -> {
                var left = eval(e.first, f)
                for (i in e.ops.indices) {
                    val right = eval(e.rest[i], f)
                    if (!compare(e.ops[i], left, right)) return false
                    left = right
                }
                true
            }
            is IfExp -> if (truthy(eval(e.cond, f))) eval(e.a, f) else eval(e.b, f)
            is Lambda -> makeFunc("<lambda>", e.params, null, e.body, f)
            is Call -> {
                val fn = eval(e.fn, f)
                val args = ArrayList<Any>(); val kw = LinkedHashMap<String, Any>()
                e.args.forEach { a ->
                    when {
                        a.star == 1 -> args.addAll(toList(eval(a.value, f)))
                        a.star == 2 -> { val d = eval(a.value, f) as? PyDict ?: throw PyErr("TypeError", "argument after ** must be a mapping"); d.m.values.forEach { kw[it[0] as String] = it[1] } }
                        a.name != null -> kw[a.name] = eval(a.value, f)
                        else -> args += eval(a.value, f)
                    }
                }
                call(fn, args, kw)
            }
            is Attr -> attr(eval(e.obj, f), e.name)
            is Sub -> getItem(eval(e.obj, f), eval(e.index, f))
            is SliceE -> PySliceV(e.lo?.let { eval(it, f) } ?: PyNone, e.hi?.let { eval(it, f) } ?: PyNone, e.step?.let { eval(it, f) } ?: PyNone)
            is ListE -> PyList(items(e.items, f))
            is TupleE -> PyTuple(items(e.items, f))
            is SetE -> {
                val vals = items(e.items, f)
                val set = PySet()
                // CPython folds a display of 3+ constants into a frozenset constant and copies it in (BUILD_SET + SET_UPDATE).
                if (e.items.size > 2 && e.items.all { constant(it) }) { val folded = PySet(true); vals.forEach { folded.add(it) }; set.merge(folded) }
                else vals.forEach { set.add(it) }
                set
            }
            is DictE -> { val d = PyDict(); e.keys.forEachIndexed { i, k -> if (k == null) (eval(e.values[i], f) as PyDict).m.forEach { (n, kv) -> dictSet(d, kv[0], kv[1], n) } else { val kk = eval(k, f); dictSet(d, kk, eval(e.values[i], f)) } }; d }
            is Starred -> throw PyErr("SyntaxError", "can't use starred expression here")
            is Comp -> comprehension(e, f)
        }
    }
    private fun constant(e: E): Boolean = e is Const || (e is Unary && e.op == "-" && e.e is Const && (e.e.v is BigInteger || e.e.v is Double)) || (e is TupleE && e.items.all { constant(it) })
    private fun items(list: List<E>, f: Frame): ArrayList<Any> {
        val out = ArrayList<Any>()
        list.forEach { if (it is Starred) out.addAll(toList(eval(it.e, f))) else out += eval(it, f) }
        return out
    }
    private fun comprehension(c: Comp, f: Frame): Any {
        val names = mutableSetOf<String>()
        fun targets(e: E) { when (e) { is Name -> names += e.id; is TupleE -> e.items.forEach(::targets); is ListE -> e.items.forEach(::targets); is Starred -> targets(e.e); else -> {} } }
        c.gens.forEach { targets(it.target) }
        val frame = Frame(HashMap(), f, true, FnInfo(names, emptySet(), emptySet()))
        val list = ArrayList<Any>(); val set = PySet(); val dict = PyDict()
        val firstIter = eval(c.gens[0].iter, f)
        fun loop(level: Int) {
            if (level == c.gens.size) {
                when (c.kind) { 'l', 'g' -> list += eval(c.elt, frame); 's' -> set.add(eval(c.elt, frame)); else -> dictSet(dict, eval(c.elt, frame), eval(c.value!!, frame)) }
                return
            }
            val g = c.gens[level]
            val it = iter(if (level == 0) firstIter else eval(g.iter, frame))
            while (it.hasNext()) {
                tick()
                assign(g.target, it.next(), frame)
                if (g.ifs.all { truthy(eval(it, frame)) }) loop(level + 1)
            }
        }
        loop(0)
        return when (c.kind) { 'l' -> PyList(list); 'g' -> PyIter(list.iterator(), "generator"); 's' -> set; else -> dict }
    }
    private fun fstring(e: FStr, f: Frame): String = buildString {
        e.parts.forEach { part ->
            if (part is String) append(part) else {
                val p = part as FPart
                val v = eval(p.e, f)
                if (p.selfDoc != null) append(p.selfDoc)
                val conv = p.conv ?: if (p.selfDoc != null && p.spec == null) 'r' else null
                val shown: Any = when (conv) { 'r' -> repr(v); 's' -> str(v); 'a' -> repr(v); null -> v; else -> throw PyErr("SyntaxError", "f-string: invalid conversion character") }
                append(format(shown, p.spec?.let { fstring(it, f) } ?: ""))
            }
        }
    }

    // ---------- calling ----------
    private fun call(fn: Any, args: List<Any>, kw: Map<String, Any>): Any = when (fn) {
        is PyFunc -> callFunc(fn, args, kw)
        is PyBuiltin -> fn.fn(args, kw)
        is PyType -> construct(fn.name, args, kw)
        is PyBound -> method(fn.self, fn.name, args, kw)
        else -> throw PyErr("TypeError", "'${typeName(fn)}' object is not callable")
    }

    private fun attr(obj: Any, name: String): Any {
        if (obj is PyModule) return obj.members[name] ?: throw PyErr("AttributeError", "module '${obj.name}' has no attribute '$name'")
        if (obj is PyType && obj.name == "dict" && name == "fromkeys") return PyBuiltin("fromkeys") { a, _ -> val d = PyDict(); toList(a[0]).forEach { dictSet(d, it, a.getOrElse(1) { PyNone }) }; d }
        if (obj is PyType && obj.name in setOf("str", "list", "set", "dict", "tuple", "int", "float") && name in (methodNames[obj.name] ?: emptySet())) return PyBuiltin(name) { a, k -> if (a.isEmpty()) throw PyErr("TypeError", "unbound method needs an argument"); method(a[0], name, a.drop(1), k) }
        if (obj is PyExc && name == "args") return PyTuple(obj.args)
        val tn = typeName(obj)
        if (name in (methodNames[tn] ?: emptySet())) return PyBound(obj, name)
        if (obj is PyFunc && name == "__name__") return obj.name
        if ((obj is BigInteger || obj is Boolean) && name in setOf("real", "numerator")) return toInt(obj)
        if (obj is Double && name == "real") return obj
        throw PyErr("AttributeError", if (obj is PyType) "type object '${obj.name}' has no attribute '$name'" else "'$tn' object has no attribute '$name'")
    }

    // ---------- helpers ----------
    fun typeName(v: Any) = Py.typeName(v)
    private fun truthy(v: Any) = Py.truthy(v)
    private fun isInt(v: Any) = v is BigInteger || v is Boolean
    private fun isNum(v: Any) = v is BigInteger || v is Boolean || v is Double
    private fun toInt(v: Any): BigInteger = when (v) { is BigInteger -> v; is Boolean -> if (v) ONE else ZERO; else -> throw PyErr("TypeError", "'${typeName(v)}' object cannot be interpreted as an integer") }
    private fun toDouble(v: Any): Double = when (v) {
        is Double -> v; is BigInteger -> if (v.bitLength() < 1024) v.toDouble() else throw PyErr("OverflowError", "int too large to convert to float")
        is Boolean -> if (v) 1.0 else 0.0; else -> throw PyErr("TypeError", "must be real number, not ${typeName(v)}")
    }
    private fun keyError(k: Any) = PyErr("KeyError", repr(k), PyExc("KeyError", listOf(k)))
    private fun iterable(v: Any) = v is PyList || v is PyTuple || v is String || v is PyDict || v is PySet || v is PyRange || v is PyIter || v is PyView

    fun repr(v: Any): String = reprIn(v, HashSet())
    private fun reprIn(v: Any, seen: MutableSet<Any>): String {
        fun inner(x: Any) = reprIn(x, seen)
        fun guard(container: Any, open: String, body: () -> String): String {
            if (!seen.add(System.identityHashCode(container))) return "$open...${if (open == "[") "]" else "}"}"
            try { return body() } finally { seen.remove(System.identityHashCode(container)) }
        }
        return when (v) {
            PyNone -> "None"; is Boolean -> if (v) "True" else "False"; is BigInteger -> v.toString(); is Double -> Py.floatRepr(v); is String -> Py.strRepr(v)
            is PyList -> guard(v, "[") { v.a.joinToString(", ", "[", "]") { inner(it) } }
            is PyTuple -> if (v.a.size == 1) "(" + inner(v.a[0]) + ",)" else v.a.joinToString(", ", "(", ")") { inner(it) }
            is PyDict -> guard(v, "{") { v.m.values.joinToString(", ", "{", "}") { inner(it[0]) + ": " + inner(it[1]) } }
            is PySet -> { if (v.unordered && v.used > 1) nondet = true; val body = v.elements().joinToString(", ") { inner(it) }
                if (v.frozen) "frozenset(" + (if (v.used == 0) "" else "{$body}") + ")" else if (v.used == 0) "set()" else "{$body}" }
            is PyRange -> if (v.step == ONE) "range(${v.start}, ${v.stop})" else "range(${v.start}, ${v.stop}, ${v.step})"
            is PyView -> "dict_${v.kind}(" + toList(v).joinToString(", ", "[", "]") { inner(it) } + ")"
            is PyType -> if (v.name in excParents) "<class '${v.name}'>" else "<class '${v.name}'>"
            is PyBuiltin -> "<built-in function ${v.name}>"
            is PyExc -> v.type + "(" + v.args.joinToString(", ") { inner(it) } + ")"
            is PyModule -> "<module '${v.name}' (built-in)>"
            else -> { nondet = true; "<${typeName(v)} object at 0x7f0000000000>" }
        }
    }
    fun str(v: Any): String = when (v) {
        is String -> v
        is PyExc -> if (v.type == "KeyError" && v.args.size == 1) repr(v.args[0]) else if (v.args.size == 1) str(v.args[0]) else if (v.args.isEmpty()) "" else repr(PyTuple(v.args))
        else -> repr(v)
    }

    private fun iter(v: Any): Iterator<Any> = when (v) {
        is PyList -> object : Iterator<Any> { var i = 0; override fun hasNext() = i < v.a.size; override fun next(): Any = v.a[i++] }
        is PyTuple -> v.a.iterator()
        is String -> v.map { it.toString() }.iterator()
        is PyRange -> object : Iterator<Any> { var i = ZERO; val n = v.length; override fun hasNext() = i < n; override fun next(): Any { val x = v.at(i); i += ONE; return x } }
        is PyDict -> object : Iterator<Any> {
            val size = v.m.size; val keys = v.m.values.map { it[0] }.iterator()
            override fun hasNext(): Boolean { if (v.m.size != size) throw PyErr("RuntimeError", "dictionary changed size during iteration"); return keys.hasNext() }
            override fun next() = keys.next()
        }
        is PySet -> {
            if (v.unordered && v.used > 1) nondet = true
            object : Iterator<Any> {
                val size = v.used; val keys = v.elements().iterator()
                override fun hasNext(): Boolean { if (v.used != size) throw PyErr("RuntimeError", "Set changed size during iteration"); return keys.hasNext() }
                override fun next() = keys.next()
            }
        }
        is PyView -> when (v.kind) {
            "keys" -> iter(v.d)
            "values" -> v.d.m.values.map { it[1] }.iterator()
            else -> v.d.m.values.map { PyTuple(listOf(it[0], it[1])) as Any }.iterator()
        }
        is PyIter -> v.it
        else -> throw PyErr("TypeError", "'${typeName(v)}' object is not iterable")
    }
    private fun toList(v: Any): List<Any> { if (v is PyList) return ArrayList(v.a); val out = ArrayList<Any>(); val it = iter(v); while (it.hasNext()) { tick(); out += it.next() }; return out }

    private fun dictSet(d: PyDict, k: Any, v: Any, norm: Any = PyHash.key(k).first) {
        val cur = d.m[norm]
        if (cur != null) cur[1] = v else d.m[norm] = arrayOf(k, v)
    }

    // ---------- comparison ----------
    private fun eq(a: Any, b: Any): Boolean {
        if (a === b) return true
        if (isNum(a) && isNum(b)) return numCmp(a, b) == 0
        return when {
            a is String && b is String -> a == b
            a is PyList && b is PyList -> a.a.size == b.a.size && a.a.indices.all { eq(a.a[it], b.a[it]) }
            a is PyTuple && b is PyTuple -> a.a.size == b.a.size && a.a.indices.all { eq(a.a[it], b.a[it]) }
            a is PyDict && b is PyDict -> a.m.size == b.m.size && a.m.all { (k, e) -> b.m[k]?.let { eq(e[1], it[1]) } ?: false }
            a is PySet && b is PySet -> a.used == b.used && a.elements().all { b.contains(PyHash.key(it).first) }
            a is PyRange && b is PyRange -> toList(a).let { x -> val y = toList(b); x.size == y.size && x.indices.all { eq(x[it], y[it]) } }
            a is PyType && b is PyType -> a.name == b.name
            a is PyView && b is PyView && a.kind == "keys" && b.kind == "keys" -> eq(asSet(a), asSet(b))
            else -> false
        }
    }
    private fun asSet(v: Any): PySet = PySet().also { s -> toList(v).forEach { s.add(it) } }
    private fun numCmp(a: Any, b: Any): Int {
        if (isInt(a) && isInt(b)) return toInt(a).compareTo(toInt(b))
        val x = if (a is Double) a else null; val y = if (b is Double) b else null
        if (x != null && y != null) return if (x.isNaN() || y.isNaN()) 2 else x.compareTo(y).let { if (x == y) 0 else it }
        val d = x ?: y!!
        if (d.isNaN()) return 2
        if (d.isInfinite()) return if (x != null) (if (d > 0) 1 else -1) else (if (d > 0) -1 else 1)
        val bd = BigDecimal(d)
        return if (x != null) bd.compareTo(BigDecimal(toInt(b))) else BigDecimal(toInt(a)).compareTo(bd)
    }
    private fun lt(a: Any, b: Any, op: String): Boolean {
        if (isNum(a) && isNum(b)) { val c = numCmp(a, b); return c != 2 && when (op) { "<" -> c < 0; "<=" -> c <= 0; ">" -> c > 0; else -> c >= 0 } }
        if (a is String && b is String) { val c = a.compareTo(b); return when (op) { "<" -> c < 0; "<=" -> c <= 0; ">" -> c > 0; else -> c >= 0 } }
        if ((a is PyList && b is PyList) || (a is PyTuple && b is PyTuple)) {
            val x = if (a is PyList) a.a else (a as PyTuple).a; val y = if (b is PyList) b.a else (b as PyTuple).a
            for (i in 0 until minOf(x.size, y.size)) if (!eq(x[i], y[i])) return lt(x[i], y[i], op)
            val c = x.size.compareTo(y.size)
            return when (op) { "<" -> c < 0; "<=" -> c <= 0; ">" -> c > 0; else -> c >= 0 }
        }
        if (a is PySet && b is PySet) {
            val sub = a.elements().all { b.contains(PyHash.key(it).first) }; val sup = b.elements().all { a.contains(PyHash.key(it).first) }
            return when (op) { "<=" -> sub; "<" -> sub && a.used < b.used; ">=" -> sup; else -> sup && a.used > b.used }
        }
        throw PyErr("TypeError", "'$op' not supported between instances of '${typeName(a)}' and '${typeName(b)}'")
    }
    private fun compare(op: String, a: Any, b: Any): Boolean = when (op) {
        "==" -> eq(a, b); "!=" -> !eq(a, b)
        "<", "<=", ">", ">=" -> lt(a, b, op)
        "in" -> contains(b, a); "not in" -> !contains(b, a)
        "is" -> same(a, b); "is not" -> !same(a, b)
        else -> throw PyUnsupported(op)
    }
    private fun same(a: Any, b: Any): Boolean = when {
        a === b -> true
        a is Boolean && b is Boolean -> a == b
        a is BigInteger && b is BigInteger -> a == b && a >= BigInteger.valueOf(-5) && a <= BigInteger.valueOf(256)
        a is String && b is String -> { if (a == b && !a.all { it.isLetterOrDigit() || it == '_' }) nondet = true; a == b }
        a is PyType && b is PyType -> a.name == b.name
        else -> false
    }
    private fun contains(c: Any, x: Any): Boolean = when (c) {
        is String -> if (x is String) c.contains(x) else throw PyErr("TypeError", "'in <string>' requires string as left operand, not ${typeName(x)}")
        is PyList -> c.a.any { eq(it, x) }
        is PyTuple -> c.a.any { eq(it, x) }
        is PyDict -> c.m.containsKey(PyHash.key(x).first)
        is PySet -> c.contains(PyHash.key(x).first)
        is PyView -> if (c.kind == "keys") c.d.m.containsKey(PyHash.key(x).first) else toList(c).any { eq(it, x) }
        is PyRange -> isNum(x) && toList(c).any { eq(it, x) }
        is PyIter -> { var found = false; while (c.it.hasNext()) { if (eq(c.it.next(), x)) { found = true; break } }; found }
        else -> throw PyErr("TypeError", "argument of type '${typeName(c)}' is not iterable")
    }

    // ---------- arithmetic ----------
    private fun floorDiv(a: BigInteger, b: BigInteger): BigInteger { val qr = a.divideAndRemainder(b); return if (qr[1].signum() != 0 && (qr[1].signum() != b.signum())) qr[0] - ONE else qr[0] }
    private fun repeatCount(n: Any, seq: Any): Int {
        if (!isInt(n)) throw PyErr("TypeError", "can't multiply sequence by non-int of type '${typeName(n)}'")
        val c = toInt(n)
        if (c.signum() <= 0) return 0
        val len = when (seq) { is String -> seq.length; is PyList -> seq.a.size; is PyTuple -> seq.a.size; else -> 1 }
        if (c > BigInteger.valueOf(1_000_000) || c.toLong() * len > 1_000_000) throw PyUnsupported("huge repetition")
        return c.toInt()
    }
    private fun binop(op: String, a: Any, b: Any): Any {
        if (isNum(a) && isNum(b)) return arith(op, a, b)
        when (op) {
            "+" -> when {
                a is String && b is String -> return (a + b).also { if (it.length > 1_000_000) throw PyUnsupported("huge string") }
                a is PyList && b is PyList -> return PyList(ArrayList(a.a).apply { addAll(b.a) })
                a is PyTuple && b is PyTuple -> return PyTuple(a.a + b.a)
                a is String -> throw PyErr("TypeError", "can only concatenate str (not \"${typeName(b)}\") to str")
                a is PyList -> throw PyErr("TypeError", "can only concatenate list (not \"${typeName(b)}\") to list")
                a is PyTuple -> throw PyErr("TypeError", "can only concatenate tuple (not \"${typeName(b)}\") to tuple")
            }
            "*" -> {
                val (seq, n) = if (isInt(b)) a to b else if (isInt(a)) b to a else (a to b)
                when (seq) {
                    is String -> if (isInt(n)) return seq.repeat(repeatCount(n, seq))
                    is PyList -> if (isInt(n)) { val k = repeatCount(n, seq); return PyList(ArrayList<Any>().apply { repeat(k) { addAll(seq.a) } }) }
                    is PyTuple -> if (isInt(n)) { val k = repeatCount(n, seq); return PyTuple(ArrayList<Any>().apply { repeat(k) { addAll(seq.a) } }) }
                }
                if (a is String || b is String || a is PyList || b is PyList || a is PyTuple || b is PyTuple) {
                    val other = if (a is String || a is PyList || a is PyTuple) b else a
                    throw PyErr("TypeError", "can't multiply sequence by non-int of type '${typeName(other)}'")
                }
            }
            "%" -> if (a is String) return percentFormat(a, b)
            "|", "&", "-", "^" -> if (a is PySet && b is PySet) return when (op) {
                "|" -> PySet(a.frozen).also { it.merge(a); it.merge(b) }
                "&" -> intersection(a, b)
                "-" -> difference(a, b)
                else -> symmetric(a, b)
            } else if (op == "|" && a is PyDict && b is PyDict) return PyDict().also { d -> a.m.forEach { (k, e) -> dictSet(d, e[0], e[1], k) }; b.m.forEach { (k, e) -> dictSet(d, e[0], e[1], k) } }
        }
        throw PyErr("TypeError", "unsupported operand type(s) for ${if (op == "**") "** or pow()" else op}: '${typeName(a)}' and '${typeName(b)}'")
    }
    private fun arith(op: String, a: Any, b: Any): Any {
        if (isInt(a) && isInt(b)) {
            val x = toInt(a); val y = toInt(b)
            return when (op) {
                "+" -> x + y; "-" -> x - y; "*" -> x * y
                "/" -> { if (y.signum() == 0) throw PyErr("ZeroDivisionError", "division by zero"); trueDiv(x, y) }
                "//" -> { if (y.signum() == 0) throw PyErr("ZeroDivisionError", "integer division or modulo by zero"); floorDiv(x, y) }
                "%" -> { if (y.signum() == 0) throw PyErr("ZeroDivisionError", "integer division or modulo by zero"); x - y * floorDiv(x, y) }
                "**" -> if (y.signum() >= 0) { if (y > BigInteger.valueOf(100_000) || (x.bitLength() * y.toLong()) > 3_000_000) throw PyUnsupported("huge power"); x.pow(y.toInt()) }
                        else { if (x.signum() == 0) throw PyErr("ZeroDivisionError", "0.0 cannot be raised to a negative power"); Math.pow(toDouble(x), toDouble(y)) }
                "&" -> x.and(y); "|" -> x.or(y); "^" -> x.xor(y)
                "<<" -> { if (y.signum() < 0) throw PyErr("ValueError", "negative shift count"); if (y > BigInteger.valueOf(100_000)) throw PyUnsupported("huge shift"); x.shiftLeft(y.toInt()) }
                ">>" -> { if (y.signum() < 0) throw PyErr("ValueError", "negative shift count"); x.shiftRight(minOf(y, BigInteger.valueOf(1_000_000)).toInt()) }
                else -> throw PyErr("TypeError", "unsupported operand type(s) for $op: 'int' and 'int'")
            }
        }
        if (op in setOf("&", "|", "^", "<<", ">>")) throw PyErr("TypeError", "unsupported operand type(s) for $op: '${typeName(a)}' and '${typeName(b)}'")
        val x = toDouble(a); val y = toDouble(b)
        return when (op) {
            "+" -> x + y; "-" -> x - y; "*" -> x * y
            "/" -> { if (y == 0.0) throw PyErr("ZeroDivisionError", "float division by zero"); x / y }
            "//" -> { if (y == 0.0) throw PyErr("ZeroDivisionError", "float divmod()"); floatFloorDiv(x, y) }
            "%" -> { if (y == 0.0) throw PyErr("ZeroDivisionError", "float modulo"); floatMod(x, y) }
            "**" -> {
                if (x == 0.0 && y < 0) throw PyErr("ZeroDivisionError", "0.0 cannot be raised to a negative power")
                if (x < 0 && y != Math.floor(y)) throw PyUnsupported("complex result")
                val r = Math.pow(x, y)
                if (r.isInfinite() && !x.isInfinite() && !y.isInfinite()) throw PyErr("OverflowError", "(34, 'Result too large')")
                r
            }
            else -> throw PyUnsupported(op)
        }
    }
    private fun floatMod(x: Double, y: Double): Double {
        var m = x % y
        if (m != 0.0) { if ((y < 0) != (m < 0)) m += y } else m = Math.copySign(0.0, y)
        return m
    }
    private fun floatFloorDiv(x: Double, y: Double): Double {
        val mod = x % y
        var div = (x - mod) / y
        if (mod != 0.0 && (y < 0) != (mod < 0)) div -= 1.0
        var floordiv: Double
        if (div != 0.0) { floordiv = Math.floor(div); if (div - floordiv > 0.5) floordiv += 1.0 } else floordiv = Math.copySign(0.0, x / y)
        return floordiv
    }
    private fun trueDiv(x: BigInteger, y: BigInteger): Double {
        if (x.bitLength() <= 53 && y.bitLength() <= 53) return x.toDouble() / y.toDouble()
        return BigDecimal(x).divide(BigDecimal(y), java.math.MathContext(40)).toDouble()
    }
    private fun unary(op: String, v: Any): Any = when (op) {
        "not" -> !truthy(v)
        "-" -> when { isInt(v) -> toInt(v).negate(); v is Double -> -v; else -> throw PyErr("TypeError", "bad operand type for unary -: '${typeName(v)}'") }
        "+" -> when { isInt(v) -> toInt(v); v is Double -> v; else -> throw PyErr("TypeError", "bad operand type for unary +: '${typeName(v)}'") }
        "~" -> if (isInt(v)) toInt(v).not() else throw PyErr("TypeError", "bad operand type for unary ~: '${typeName(v)}'")
        else -> throw PyUnsupported(op)
    }

    // ---------- sets ----------
    private fun anySet(v: Any): PySet = if (v is PySet) v else PySet().also { s -> if (v is PyDict) s.updateFromDict(v) else toList(v).forEach { s.add(it) } }
    private fun copySet(a: PySet, frozen: Boolean = a.frozen) = PySet(frozen).also { it.merge(a) }
    private fun intersection(a0: PySet, b0: PySet): PySet {
        if (a0 === b0) return copySet(a0)
        var so = a0; var other = b0
        if (other.used > so.used) { so = b0; other = a0 }
        val result = PySet(a0.frozen)
        other.entries().forEach { e -> if (so.contains(e.second)) result.addKnown(e, other.unordered) }
        return result
    }
    private fun intersectionIterable(so: PySet, other: Any): PySet {
        if (other is PySet) return intersection(so, other)
        val result = PySet(so.frozen)
        toList(other).forEach { v -> if (so.contains(PyHash.key(v).first)) result.add(v) }
        return result
    }
    private fun difference(so: PySet, other: PySet): PySet {
        if ((so.used shr 2) > other.used) return copySet(so).also { r -> differenceUpdate(r, other) }
        val result = PySet(so.frozen)
        so.entries().forEach { e -> if (!other.contains(e.second)) result.addKnown(e, so.unordered) }
        return result
    }
    private fun differenceUpdate(so: PySet, other: Any) {
        if (other === so) { so.clear(); return }
        if (other is PySet) other.entries().forEach { so.discardKnown(it.second) } else toList(other).forEach { so.discard(it) }
    }
    private fun symmetric(so: PySet, other: PySet): PySet { val r = PySet(so.frozen).also { it.merge(other) }; symmetricUpdate(r, so); return r }
    private fun symmetricUpdate(so: PySet, other0: Any) {
        if (other0 === so) { so.clear(); return }
        val other = if (other0 is PySet) other0 else anySet(other0)
        other.entries().forEach { e -> if (!so.discardKnown(e.second)) so.addKnown(e, other.unordered) }
    }

    // ---------- indexing ----------
    private fun index(i: Any, size: Int, what: String): Int {
        if (!isInt(i)) throw PyErr("TypeError", "${what.substringBefore(' ')} indices must be integers or slices, not ${typeName(i)}")
        var k = toInt(i)
        if (k.signum() < 0) k += BigInteger.valueOf(size.toLong())
        if (k.signum() < 0 || k >= BigInteger.valueOf(size.toLong())) throw PyErr("IndexError", "$what index out of range")
        return k.toInt()
    }
    private class SliceRange(val start: Int, val stop: Int, val step: Int, val indices: List<Int>)
    private fun sliceIdx(s: PySliceV, len: Int): SliceRange {
        fun num(v: Any): Long? = if (v == PyNone) null else if (isInt(v)) toInt(v).max(BigInteger.valueOf(Long.MIN_VALUE / 4)).min(BigInteger.valueOf(Long.MAX_VALUE / 4)).toLong()
            else throw PyErr("TypeError", "slice indices must be integers or None or have an __index__ method")
        val step = num(s.step) ?: 1
        if (step == 0L) throw PyErr("ValueError", "slice step cannot be zero")
        val n = len.toLong()
        fun adjust(v: Long?, def: Long, lowClamp: Long, highClamp: Long): Long {
            if (v == null) return def
            var x = v
            if (x < 0) { x += n; if (x < 0) x = lowClamp } else if (x >= n) x = highClamp
            return x
        }
        val start = if (step > 0) adjust(num(s.lo), 0, 0, n) else adjust(num(s.lo), n - 1, -1, n - 1)
        val stop = if (step > 0) adjust(num(s.hi), n, 0, n) else adjust(num(s.hi), -1, -1, n - 1)
        val out = ArrayList<Int>()
        var i = start
        if (step > 0) while (i < stop) { out += i.toInt(); i += step } else while (i > stop) { out += i.toInt(); i += step }
        return SliceRange(start.toInt(), stop.toInt(), step.toInt(), out)
    }
    private fun getItem(obj: Any, i: Any): Any {
        return when (obj) {
            is PyList -> if (i is PySliceV) PyList(ArrayList(sliceIdx(i, obj.a.size).indices.map { obj.a[it] })) else obj.a[index(i, obj.a.size, "list")]
            is PyTuple -> if (i is PySliceV) PyTuple(sliceIdx(i, obj.a.size).indices.map { obj.a[it] }) else obj.a[index(i, obj.a.size, "tuple")]
            is String -> if (i is PySliceV) sliceIdx(i, obj.length).indices.map { obj[it] }.joinToString("") else obj[index(i, obj.length, "string")].toString()
            is PyDict -> obj.m[PyHash.key(i).first]?.get(1) ?: throw keyError(i)
            is PyRange -> if (i is PySliceV) PyList(ArrayList(toList(obj))).let { l -> val r = sliceIdx(i, l.a.size); PyRange(obj.start + obj.step * BigInteger.valueOf(r.start.toLong()), obj.start + obj.step * BigInteger.valueOf(r.stop.toLong()), obj.step * BigInteger.valueOf(r.step.toLong())) }
                else { val n = obj.length; if (n > BigInteger.valueOf(Int.MAX_VALUE.toLong())) throw PyUnsupported("huge range"); obj.at(BigInteger.valueOf(index(i, n.toInt(), "range object").toLong())) }
            is PyType -> throw PyUnsupported("generic alias")
            else -> throw PyErr("TypeError", "'${typeName(obj)}' object is not subscriptable")
        }
    }
    private fun setItem(obj: Any, i: Any, v: Any) {
        when (obj) {
            is PyList -> if (i is PySliceV) {
                val r = sliceIdx(i, obj.a.size); val vals = toList(v)
                if (r.step == 1) {
                    val stop = maxOf(r.start, r.stop)
                    for (k in stop - 1 downTo r.start) obj.a.removeAt(k)
                    obj.a.addAll(r.start, vals)
                } else {
                    if (vals.size != r.indices.size) throw PyErr("ValueError", "attempt to assign sequence of size ${vals.size} to extended slice of size ${r.indices.size}")
                    r.indices.forEachIndexed { k, idx -> obj.a[idx] = vals[k] }
                }
            } else obj.a[index(i, obj.a.size, "list assignment")] = v
            is PyDict -> dictSet(obj, i, v)
            else -> throw PyErr("TypeError", "'${typeName(obj)}' object does not support item assignment")
        }
    }

    // ---------- formatting ----------
    private fun format(v: Any, spec: String): String {
        if (spec.isEmpty()) return str(v)
        val m = Regex("^(?:(.)?([<>=^]))?([+\\- ])?(#)?(0)?(\\d+)?([,_])?(?:\\.(\\d+))?([bcdeEfFgGnosxX%])?$", RegexOption.DOT_MATCHES_ALL).find(spec)
            ?: throw PyErr("ValueError", "Invalid format specifier")
        val g = m.groupValues
        var fill = g[1].ifEmpty { " " }; var align = g[2]; val sign = g[3]; val alt = g[4].isNotEmpty(); val zero = g[5].isNotEmpty()
        val width = g[6].toIntOrNull() ?: 0; val group = g[7]; val prec = g[8].toIntOrNull(); val type = g[9]
        if (zero && align.isEmpty()) { fill = "0"; align = "=" }
        var body: String; var neg = false; var prefix = ""
        when {
            v is String -> {
                if (type.isNotEmpty() && type != "s") throw PyErr("ValueError", "Unknown format code '$type' for object of type 'str'")
                if (sign.isNotEmpty()) throw PyErr("ValueError", "Sign not allowed in string format specifier")
                body = if (prec != null) v.take(prec) else v
                if (align.isEmpty()) align = "<"
            }
            isInt(v) && type in setOf("", "d", "n", "b", "o", "x", "X", "c") -> {
                if (prec != null) throw PyErr("ValueError", "Precision not allowed in integer format specifier")
                val n = toInt(v); neg = n.signum() < 0; val a = n.abs()
                body = when (type) { "b" -> a.toString(2); "o" -> a.toString(8); "x" -> a.toString(16); "X" -> a.toString(16).uppercase(); "c" -> String(Character.toChars(n.toInt())); else -> a.toString() }
                if (alt) prefix = when (type) { "b" -> "0b"; "o" -> "0o"; "x" -> "0x"; "X" -> "0X"; else -> "" }
                if (group.isNotEmpty()) body = groupDigits(body, if (type in setOf("b", "o", "x", "X")) 4 else 3, group)
                if (align.isEmpty()) align = ">"
                if (v is Boolean && type.isEmpty() && spec.none { it.isDigit() || it in "+-<>^=,_" }) return str(v)
            }
            isNum(v) -> {
                if (type in setOf("b", "o", "x", "X", "c", "d", "n") || type == "s") throw PyErr("ValueError", "Unknown format code '$type' for object of type '${typeName(v)}'")
                val d = toDouble(v); neg = d < 0 || (d == 0.0 && 1.0 / d < 0); val a = Math.abs(d)
                body = when (type) {
                    "f", "F" -> Py.fixed(a, prec ?: 6).let { if (alt && (prec == 0)) "$it." else it }.let { if (type == "F") it.uppercase() else it }
                    "e", "E" -> Py.sci(a, prec ?: 6, type == "E")
                    "g", "G" -> Py.general(a, prec ?: 6, alt, type == "G")
                    "%" -> Py.fixed(a * 100, prec ?: 6) + "%"
                    else -> if (prec == null) (if (isInt(v)) toInt(v).abs().toString() else Py.floatRepr(a)) else Py.general(a, prec, alt).let { s -> if (s.none { it == '.' || it == 'e' || it == 'n' || it == 'i' }) "$s.0" else s }.let { s -> if (prec >= 1 && s.endsWith(".0") && isInt(v)) s else s }
                }
                if (group.isNotEmpty()) { val dot = body.indexOfFirst { it == '.' || it == 'e' || it == '%' }.let { if (it < 0) body.length else it }; body = groupDigits(body.substring(0, dot), 3, group) + body.substring(dot) }
                if (align.isEmpty()) align = ">"
            }
            else -> {
                if (type.isNotEmpty() && type != "s") throw PyErr("TypeError", "unsupported format string passed to ${typeName(v)}.__format__")
                body = str(v); if (align.isEmpty()) align = "<"
            }
        }
        val signStr = if (neg) "-" else when (sign) { "+" -> "+"; " " -> " "; else -> "" }
        val core = signStr + prefix + body
        val pad = width - core.length
        if (pad <= 0) return core
        return when (align) {
            "<" -> core + fill.repeat(pad)
            ">" -> fill.repeat(pad) + core
            "^" -> fill.repeat(pad / 2) + core + fill.repeat(pad - pad / 2)
            else -> signStr + prefix + fill.repeat(pad) + body
        }
    }
    private fun groupDigits(s: String, every: Int, sep: String): String {
        val b = StringBuilder()
        s.forEachIndexed { i, c -> if (i > 0 && (s.length - i) % every == 0) b.append(sep); b.append(c) }
        return b.toString()
    }
    private fun percentFormat(fmt: String, arg: Any): String {
        val args = if (arg is PyTuple) arg.a else listOf(arg)
        var ai = 0
        fun next(): Any = if (ai < args.size) args[ai++] else throw PyErr("TypeError", "not enough arguments for format string")
        val out = StringBuilder()
        var i = 0
        while (i < fmt.length) {
            val c = fmt[i]
            if (c != '%') { out.append(c); i++; continue }
            val m = Regex("^%([-+ 0#]*)(\\*|\\d+)?(?:\\.(\\d+))?([diouxXeEfFgGcrsa%])").find(fmt.substring(i)) ?: throw PyErr("ValueError", "incomplete format")
            val (flags, w, p, t) = m.destructured
            i += m.value.length
            if (t == "%") { out.append('%'); continue }
            val width = if (w == "*") toInt(next()).toInt() else w.toIntOrNull()
            val v = next()
            val align = if ('-' in flags) "<" else ""
            val spec = StringBuilder()
            when (t) {
                "s", "r", "a" -> { val s = if (t == "s") str(v) else repr(v); out.append(format(if (p.isNotEmpty()) s.take(p.toInt()) else s, (if (align.isNotEmpty()) "<" else ">") + (width ?: 0))); continue }
                "d", "i", "u" -> { if (!isNum(v)) throw PyErr("TypeError", "%$t format: a number is required, not ${typeName(v)}"); val n: Any = if (v is Double) BigDecimal(v).toBigInteger() else toInt(v)
                    if ('+' in flags) spec.append('+') else if (' ' in flags) spec.append(' ')
                    if ('0' in flags && align.isEmpty()) spec.append('0'); if (align.isNotEmpty()) spec.insert(0, "<"); width?.let { spec.append(it) }
                    out.append(format(n, spec.toString() + "d")); continue }
                else -> {
                    if (t == "c") { out.append(if (v is String) v else String(Character.toChars(toInt(v).toInt()))); continue }
                    if (!isNum(v)) throw PyErr("TypeError", "must be real number, not ${typeName(v)}")
                    if (align.isNotEmpty()) spec.append("<")
                    if ('+' in flags) spec.append('+') else if (' ' in flags) spec.append(' ')
                    if ('#' in flags) spec.append('#')
                    if ('0' in flags && align.isEmpty()) spec.append('0')
                    width?.let { spec.append(it) }
                    if (t in setOf("o", "x", "X")) { out.append(format(toInt(v), spec.toString() + t)); continue }
                    spec.append('.').append(if (p.isEmpty()) "6" else p).append(t)
                    out.append(format(toDouble(v), spec.toString()))
                }
            }
        }
        if (ai < args.size && arg is PyTuple) throw PyErr("TypeError", "not all arguments converted during string formatting")
        if (ai == 0 && arg !is PyTuple && args.isNotEmpty()) throw PyErr("TypeError", "not all arguments converted during string formatting")
        return out.toString()
    }
    private fun strFormat(fmt: String, args: List<Any>, kw: Map<String, Any>): String {
        val out = StringBuilder(); var auto = 0; var i = 0
        while (i < fmt.length) {
            val c = fmt[i]
            if (c == '{' && i + 1 < fmt.length && fmt[i + 1] == '{') { out.append('{'); i += 2; continue }
            if (c == '}' && i + 1 < fmt.length && fmt[i + 1] == '}') { out.append('}'); i += 2; continue }
            if (c == '}') throw PyErr("ValueError", "Single '}' encountered in format string")
            if (c != '{') { out.append(c); i++; continue }
            var j = i + 1; var nest = 0
            while (j < fmt.length && !(fmt[j] == '}' && nest == 0)) { if (fmt[j] == '{') nest++ else if (fmt[j] == '}') nest--; j++ }
            if (j >= fmt.length) throw PyErr("ValueError", "expected '}' before end of string")
            val field = fmt.substring(i + 1, j); i = j + 1
            var name = field; var conv = ""; var spec = ""
            val colon = field.indexOf(':'); if (colon >= 0) { spec = field.substring(colon + 1); name = field.substring(0, colon) }
            val bang = name.indexOf('!'); if (bang >= 0) { conv = name.substring(bang + 1); name = name.substring(0, bang) }
            val base = name.takeWhile { it != '[' && it != '.' }
            var v: Any = when {
                base.isEmpty() -> args.getOrNull(auto++) ?: throw PyErr("IndexError", "Replacement index ${auto - 1} out of range for positional args tuple")
                base.all { it.isDigit() } -> args.getOrNull(base.toInt()) ?: throw PyErr("IndexError", "Replacement index $base out of range for positional args tuple")
                else -> kw[base] ?: throw PyErr("KeyError", "'$base'")
            }
            Regex("\\[([^\\]]*)\\]").findAll(name.substring(base.length)).forEach { r -> val k = r.groupValues[1]; v = getItem(v, if (k.all { it.isDigit() } && k.isNotEmpty()) BigInteger(k) else k) }
            if (spec.contains('{')) spec = strFormat(spec, args.drop(auto), kw)
            v = when (conv) { "r", "a" -> repr(v); "s" -> str(v); else -> v }
            out.append(format(v, spec))
        }
        return out.toString()
    }

    // ---------- builtins ----------
    private fun noKw(name: String, kw: Map<String, Any>) { if (kw.isNotEmpty()) throw PyErr("TypeError", "$name() takes no keyword arguments") }
    private fun arity(name: String, a: List<Any>, min: Int, max: Int) {
        if (a.size < min || a.size > max) throw PyErr("TypeError", if (min == max) "$name() takes exactly ${if (min == 1) "one argument" else "$min arguments"} (${a.size} given)" else "$name expected ${if (a.size < min) "at least $min" else "at most $max"} argument${if ((if (a.size < min) min else max) == 1) "" else "s"}, got ${a.size}")
    }
    private fun sortKey(items: List<Any>, key: Any?, reverse: Boolean): List<Any> {
        val keyed = items.map { (if (key == null || key == PyNone) it else call(key, listOf(it), emptyMap())) to it }
        val cmp = Comparator<Pair<Any, Any>> { x, y -> if (lt(x.first, y.first, "<")) -1 else if (lt(y.first, x.first, "<")) 1 else 0 }
        return keyed.sortedWith(if (reverse) cmp.reversed() else cmp).map { it.second }
    }
    private fun minMax(name: String, a: List<Any>, kw: Map<String, Any>): Any {
        val items = if (a.size == 1) toList(a[0]) else a
        if (a.isEmpty()) throw PyErr("TypeError", "$name expected at least 1 argument, got 0")
        if (items.isEmpty()) return kw["default"] ?: throw PyErr("ValueError", "$name() arg is an empty sequence")
        val key = kw["key"]?.takeIf { it != PyNone }
        var best = items[0]; var bestKey = if (key != null) call(key, listOf(best), emptyMap()) else best
        for (x in items.drop(1)) {
            val k = if (key != null) call(key, listOf(x), emptyMap()) else x
            if (if (name == "max") lt(bestKey, k, "<") else lt(k, bestKey, "<")) { best = x; bestKey = k }
        }
        return best
    }
    private fun round(a: List<Any>): Any {
        val x = a[0]; val nd = a.getOrNull(1)?.takeIf { it != PyNone }
        if (isInt(x)) {
            if (nd == null) return toInt(x)
            val n = toInt(nd).toInt()
            if (n >= 0) return toInt(x)
            return BigDecimal(toInt(x)).setScale(n, RoundingMode.HALF_EVEN).toBigInteger()
        }
        if (x !is Double) throw PyErr("TypeError", "type ${typeName(x)} doesn't define __round__ method")
        if (nd == null) {
            if (x.isNaN()) throw PyErr("ValueError", "cannot convert float NaN to integer")
            if (x.isInfinite()) throw PyErr("OverflowError", "cannot convert float infinity to integer")
            return BigDecimal(x).setScale(0, RoundingMode.HALF_EVEN).toBigInteger()
        }
        if (x.isNaN() || x.isInfinite()) return x
        val r = BigDecimal(x).setScale(toInt(nd).toInt().coerceIn(-400, 400), RoundingMode.HALF_EVEN).toDouble()
        return if (r == 0.0) Math.copySign(0.0, x) else r
    }
    private fun parseInt(s0: String, base: Int): BigInteger {
        val s = s0.trim().replace("_", "")
        val bad = PyErr("ValueError", "invalid literal for int() with base $base: ${Py.strRepr(s0)}")
        if (s.isEmpty() || s0.trim().startsWith("_") || s0.contains("__")) throw bad
        var t = s; var neg = false
        if (t[0] == '+' || t[0] == '-') { neg = t[0] == '-'; t = t.substring(1) }
        var b = base
        if (base == 16 && t.lowercase().startsWith("0x")) t = t.substring(2)
        if (base == 0) { b = when { t.lowercase().startsWith("0x") -> { t = t.substring(2); 16 }; t.lowercase().startsWith("0o") -> { t = t.substring(2); 8 }; t.lowercase().startsWith("0b") -> { t = t.substring(2); 2 }; else -> 10 } }
        if (t.isEmpty() || !t.all { Character.digit(it, b) >= 0 }) throw bad
        return BigInteger(t.map { Character.forDigit(Character.digit(it, b), b) }.joinToString(""), b).let { if (neg) it.negate() else it }
    }
    private fun parseFloat(s0: String): Double {
        val s = s0.trim().lowercase()
        val bad = PyErr("ValueError", "could not convert string to float: ${Py.strRepr(s0)}")
        return when (s.removePrefix("+").removePrefix("-")) {
            "inf", "infinity" -> if (s.startsWith("-")) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
            "nan" -> Double.NaN
            else -> {
                if (!Regex("^[+-]?((\\d(_?\\d)*)?\\.?\\d(_?\\d)*|\\d(_?\\d)*\\.)(e[+-]?\\d(_?\\d)*)?$").matches(s)) throw bad
                s.replace("_", "").toDoubleOrNull() ?: throw bad
            }
        }
    }
    private fun construct(t: String, a: List<Any>, kw: Map<String, Any>): Any = when (t) {
        "int" -> {
            if (a.isEmpty()) ZERO else {
                val base = (kw["base"] ?: a.getOrNull(1))?.let { toInt(it).toInt() }
                val x = a[0]
                when {
                    base != null -> if (x is String) parseInt(x, base) else throw PyErr("TypeError", "int() can't convert non-string with explicit base")
                    x is String -> parseInt(x, 10)
                    isInt(x) -> toInt(x)
                    x is Double -> { if (x.isNaN()) throw PyErr("ValueError", "cannot convert float NaN to integer"); if (x.isInfinite()) throw PyErr("OverflowError", "cannot convert float infinity to integer"); BigDecimal(x).toBigInteger() }
                    else -> throw PyErr("TypeError", "int() argument must be a string, a bytes-like object or a number, not '${typeName(x)}'")
                }
            }
        }
        "float" -> if (a.isEmpty()) 0.0 else when (val x = a[0]) { is String -> parseFloat(x); is Double -> x; else -> if (isInt(x)) toDouble(x) else throw PyErr("TypeError", "float() argument must be a string or a number, not '${typeName(x)}'") }
        "str" -> if (a.isEmpty()) "" else str(a[0])
        "bool" -> if (a.isEmpty()) false else truthy(a[0])
        "list" -> PyList(if (a.isEmpty()) ArrayList() else ArrayList(toList(a[0])))
        "tuple" -> if (a.isEmpty()) PyTuple(emptyList()) else if (a[0] is PyTuple) a[0] else PyTuple(toList(a[0]))
        "set", "frozenset" -> {
            val s = PySet(t == "frozenset")
            if (a.isNotEmpty()) when (val x = a[0]) { is PySet -> s.merge(x); is PyDict -> s.updateFromDict(x); else -> toList(x).forEach { s.add(it) } }
            s
        }
        "dict" -> {
            val d = PyDict()
            if (a.isNotEmpty()) when (val x = a[0]) {
                is PyDict -> x.m.forEach { (k, e) -> dictSet(d, e[0], e[1], k) }
                else -> toList(x).forEachIndexed { i, pair ->
                    val kv = try { toList(pair) } catch (_: PyErr) { throw PyErr("TypeError", "cannot convert dictionary update sequence element #$i to a sequence") }
                    if (kv.size != 2) throw PyErr("ValueError", "dictionary update sequence element #$i has length ${kv.size}; 2 is required")
                    dictSet(d, kv[0], kv[1])
                }
            }
            kw.forEach { (k, v) -> dictSet(d, k, v) }
            d
        }
        "range" -> {
            if (a.isEmpty() || a.size > 3) throw PyErr("TypeError", "range expected at least 1 argument, got ${a.size}")
            a.forEach { if (!isInt(it)) throw PyErr("TypeError", "'${typeName(it)}' object cannot be interpreted as an integer") }
            val n = a.map { toInt(it) }
            val r = when (n.size) { 1 -> PyRange(ZERO, n[0], ONE); 2 -> PyRange(n[0], n[1], ONE); else -> PyRange(n[0], n[1], n[2]) }
            if (r.step.signum() == 0) throw PyErr("ValueError", "range() arg 3 must not be zero")
            r
        }
        "type" -> if (a.size == 1) typeOf(a[0]) else throw PyUnsupported("type() with 3 arguments")
        "object", "NoneType" -> throw PyUnsupported(t)
        else -> if (t in excParents) PyExc(t, a) else throw PyUnsupported(t)
    }
    private fun typeOf(v: Any): PyType = PyType(when (v) { is PyExc -> v.type; is PyType -> "type"; else -> typeName(v) })
    private fun isInstance(v: Any, t: Any): Boolean = when (t) {
        is PyTuple -> t.a.any { isInstance(v, it) }
        is PyType -> when (t.name) {
            "int" -> isInt(v); "float" -> v is Double; "object" -> true
            else -> if (v is PyExc) isSubclass(v.type, t.name) else typeName(v) == t.name
        }
        else -> throw PyErr("TypeError", "isinstance() arg 2 must be a type or tuple of types")
    }

    private val builtins: Map<String, Any> by lazy {
        val m = HashMap<String, Any>()
        fun def(name: String, fn: (List<Any>, Map<String, Any>) -> Any) { m[name] = PyBuiltin(name, fn) }
        listOf("int", "float", "str", "bool", "list", "tuple", "set", "frozenset", "dict", "range", "type", "object").forEach { m[it] = PyType(it) }
        excParents.keys.forEach { m[it] = PyType(it) }
        def("print") { a, kw ->
            val sep = kw["sep"]?.let { if (it == PyNone) " " else it as? String ?: throw PyErr("TypeError", "sep must be None or a string, not ${typeName(it)}") } ?: " "
            val end = kw["end"]?.let { if (it == PyNone) "\n" else it as? String ?: throw PyErr("TypeError", "end must be None or a string, not ${typeName(it)}") } ?: "\n"
            kw.keys.firstOrNull { it !in setOf("sep", "end", "flush", "file") }?.let { throw PyErr("TypeError", "'$it' is an invalid keyword argument for print()") }
            out(a.joinToString(sep) { str(it) } + end); PyNone
        }
        def("input") { a, _ ->
            if (a.size > 1) throw PyErr("TypeError", "input expected at most 1 argument, got ${a.size}")
            if (a.isNotEmpty()) { val p = str(a[0]); if (p.isNotEmpty()) events += PyEvent.Prompt(p) }
            if (inputIndex >= stdin.size) throw PyNeedsInput()
            stdin[inputIndex++].also { events += PyEvent.In(it) }
        }
        def("len") { a, kw -> noKw("len", kw); arity("len", a, 1, 1); BigInteger.valueOf(when (val x = a[0]) {
            is String -> x.length.toLong(); is PyList -> x.a.size.toLong(); is PyTuple -> x.a.size.toLong(); is PyDict -> x.m.size.toLong(); is PySet -> x.used.toLong()
            is PyRange -> x.length.toLong(); is PyView -> x.d.m.size.toLong(); else -> throw PyErr("TypeError", "object of type '${typeName(x)}' has no len()") }) }
        def("abs") { a, _ -> arity("abs", a, 1, 1); when (val x = a[0]) { is Double -> Math.abs(x); else -> if (isInt(x)) toInt(x).abs() else throw PyErr("TypeError", "bad operand type for abs(): '${typeName(x)}'") } }
        def("round") { a, kw -> round(if (kw.containsKey("ndigits")) a + kw["ndigits"]!! else a) }
        def("min") { a, kw -> minMax("min", a, kw) }
        def("max") { a, kw -> minMax("max", a, kw) }
        def("sum") { a, kw ->
            if (a.isEmpty()) throw PyErr("TypeError", "sum() takes at least 1 positional argument (0 given)")
            var acc: Any = a.getOrNull(1) ?: kw["start"] ?: ZERO
            if (acc is String) throw PyErr("TypeError", "sum() can't sum strings [use ''.join(seq) instead]")
            toList(a[0]).forEach { acc = binop("+", acc, it) }; acc
        }
        def("sorted") { a, kw -> arity("sorted", a, 1, 1); PyList(ArrayList(sortKey(toList(a[0]), kw["key"], kw["reverse"]?.let { truthy(it) } ?: false))) }
        def("reversed") { a, _ -> arity("reversed", a, 1, 1); val x = a[0]
            if (x is PySet) throw PyErr("TypeError", "'set' object is not reversible")
            if (x !is PyList && x !is PyTuple && x !is String && x !is PyRange && x !is PyDict) throw PyErr("TypeError", "'${typeName(x)}' object is not reversible")
            PyIter(toList(x).asReversed().iterator(), if (x is PyList) "list_reverseiterator" else "reversed") }
        def("enumerate") { a, kw -> var i = toInt(a.getOrNull(1) ?: kw["start"] ?: ZERO); val src = iter(a[0]); PyIter(object : Iterator<Any> { override fun hasNext() = src.hasNext(); override fun next(): Any = PyTuple(listOf(i, src.next())).also { i += ONE } }, "enumerate") }
        def("zip") { a, _ -> val its = a.map { iter(it) }; PyIter(object : Iterator<Any> { override fun hasNext() = its.isNotEmpty() && its.all { it.hasNext() }; override fun next(): Any = PyTuple(its.map { it.next() }) }, "zip") }
        def("map") { a, _ -> if (a.size < 2) throw PyErr("TypeError", "map() must have at least two arguments."); val fn = a[0]; val its = a.drop(1).map { iter(it) }
            PyIter(object : Iterator<Any> { override fun hasNext() = its.all { it.hasNext() }; override fun next(): Any = call(fn, its.map { it.next() }, emptyMap()) }, "map") }
        def("filter") { a, _ -> val fn = a[0]; PyIter(toList(a[1]).filter { if (fn == PyNone) truthy(it) else truthy(call(fn, listOf(it), emptyMap())) }.iterator(), "filter") }
        def("any") { a, _ -> toList(a[0]).any { truthy(it) } }
        def("all") { a, _ -> toList(a[0]).all { truthy(it) } }
        def("chr") { a, _ -> val n = toInt(a[0]).toInt(); if (n < 0 || n > 0x10ffff) throw PyErr("ValueError", "chr() arg not in range(0x110000)"); String(Character.toChars(n)) }
        def("ord") { a, _ -> val s = a[0] as? String ?: throw PyErr("TypeError", "ord() expected string of length 1, but ${typeName(a[0])} found")
            if (s.codePointCount(0, s.length) != 1) throw PyErr("TypeError", "ord() expected a character, but string of length ${s.length} found"); BigInteger.valueOf(s.codePointAt(0).toLong()) }
        def("divmod") { a, _ -> PyTuple(listOf(binop("//", a[0], a[1]), binop("%", a[0], a[1]))) }
        def("pow") { a, _ -> if (a.size == 3) toInt(a[0]).modPow(toInt(a[1]), toInt(a[2])) else binop("**", a[0], a[1]) }
        def("hex") { a, _ -> val n = toInt(a[0]); (if (n.signum() < 0) "-" else "") + "0x" + n.abs().toString(16) }
        def("bin") { a, _ -> val n = toInt(a[0]); (if (n.signum() < 0) "-" else "") + "0b" + n.abs().toString(2) }
        def("oct") { a, _ -> val n = toInt(a[0]); (if (n.signum() < 0) "-" else "") + "0o" + n.abs().toString(8) }
        def("format") { a, _ -> format(a[0], a.getOrNull(1)?.let { str(it) } ?: "") }
        def("repr") { a, _ -> repr(a[0]) }
        def("isinstance") { a, _ -> arity("isinstance", a, 2, 2); isInstance(a[0], a[1]) }
        def("iter") { a, _ -> PyIter(iter(a[0]), "iterator") }
        def("next") { a, _ -> val it = a[0] as? PyIter ?: throw PyErr("TypeError", "'${typeName(a[0])}' object is not an iterator"); if (it.it.hasNext()) it.it.next() else a.getOrNull(1) ?: throw PyErr("StopIteration", "") }
        def("hash") { a, _ -> val k = PyHash.key(a[0]); if (!k.third) nondet = true; BigInteger.valueOf(k.second) }
        def("id") { a, _ -> nondet = true; BigInteger.valueOf(System.identityHashCode(a[0]).toLong()) }
        def("exit") { _, _ -> throw ExitSig() }; m["quit"] = m["exit"]!!
        listOf("open", "eval", "exec", "compile", "globals", "locals", "vars", "dir", "help", "getattr", "setattr", "hasattr", "super", "property", "classmethod", "staticmethod", "__import__", "breakpoint", "memoryview", "bytearray", "bytes", "complex", "slice", "callable", "issubclass", "ascii", "delattr")
            .forEach { n -> def(n) { _, _ -> throw PyUnsupported(n) } }
        m
    }

    private val mathModule: PyModule by lazy {
        val m = HashMap<String, Any>()
        fun f1(name: String, fn: (Double) -> Double) { m[name] = PyBuiltin(name) { a, _ -> val r = fn(toDouble(a[0])); if (r.isNaN() && !toDouble(a[0]).isNaN()) throw PyErr("ValueError", "math domain error"); r } }
        m["pi"] = Math.PI; m["e"] = Math.E; m["tau"] = 2 * Math.PI; m["inf"] = Double.POSITIVE_INFINITY; m["nan"] = Double.NaN
        f1("sqrt") { if (it < 0) Double.NaN else Math.sqrt(it) }
        f1("sin", Math::sin); f1("cos", Math::cos); f1("tan", Math::tan); f1("asin", Math::asin); f1("acos", Math::acos); f1("atan", Math::atan)
        f1("exp", Math::exp); f1("fabs", Math::abs); f1("radians", Math::toRadians); f1("degrees", Math::toDegrees)
        f1("log10") { if (it <= 0) Double.NaN else Math.log10(it) }; f1("log2") { if (it <= 0) Double.NaN else Math.log(it) / Math.log(2.0) }
        m["log"] = PyBuiltin("log") { a, _ -> val x = toDouble(a[0]); if (x <= 0) throw PyErr("ValueError", "math domain error"); if (a.size > 1) Math.log(x) / Math.log(toDouble(a[1])) else Math.log(x) }
        m["pow"] = PyBuiltin("pow") { a, _ -> Math.pow(toDouble(a[0]), toDouble(a[1])) }
        m["hypot"] = PyBuiltin("hypot") { a, _ -> Math.sqrt(a.sumOf { toDouble(it) * toDouble(it) }) }
        m["atan2"] = PyBuiltin("atan2") { a, _ -> Math.atan2(toDouble(a[0]), toDouble(a[1])) }
        m["floor"] = PyBuiltin("floor") { a, _ -> if (isInt(a[0])) toInt(a[0]) else BigDecimal(Math.floor(toDouble(a[0]))).toBigInteger() }
        m["ceil"] = PyBuiltin("ceil") { a, _ -> if (isInt(a[0])) toInt(a[0]) else BigDecimal(Math.ceil(toDouble(a[0]))).toBigInteger() }
        m["trunc"] = PyBuiltin("trunc") { a, _ -> if (isInt(a[0])) toInt(a[0]) else BigDecimal(toDouble(a[0])).toBigInteger() }
        m["factorial"] = PyBuiltin("factorial") { a, _ -> val n = toInt(a[0]); if (n.signum() < 0) throw PyErr("ValueError", "factorial() not defined for negative values"); if (n > BigInteger.valueOf(3000)) throw PyUnsupported("huge factorial"); var r = ONE; var i = ONE; while (i <= n) { r *= i; i += ONE }; r }
        m["gcd"] = PyBuiltin("gcd") { a, _ -> a.fold(ZERO) { acc, x -> acc.gcd(toInt(x)) } }
        m["lcm"] = PyBuiltin("lcm") { a, _ -> a.fold(ONE) { acc, x -> val y = toInt(x).abs(); if (y.signum() == 0 || acc.signum() == 0) ZERO else acc / acc.gcd(y) * y } }
        m["isqrt"] = PyBuiltin("isqrt") { a, _ -> val n = toInt(a[0]); if (n.signum() < 0) throw PyErr("ValueError", "isqrt() argument must be nonnegative"); n.sqrt() }
        m["isclose"] = PyBuiltin("isclose") { a, kw -> val x = toDouble(a[0]); val y = toDouble(a[1]); val rel = kw["rel_tol"]?.let { toDouble(it) } ?: 1e-9; val abs = kw["abs_tol"]?.let { toDouble(it) } ?: 0.0
            x == y || Math.abs(x - y) <= maxOf(rel * maxOf(Math.abs(x), Math.abs(y)), abs) }
        PyModule("math", m)
    }

    // ---------- methods ----------
    private val methodNames: Map<String, Set<String>> = mapOf(
        "str" to setOf("upper", "lower", "title", "capitalize", "swapcase", "casefold", "strip", "lstrip", "rstrip", "split", "rsplit", "splitlines", "join", "replace", "find", "rfind",
            "index", "rindex", "count", "startswith", "endswith", "isdigit", "isalpha", "isalnum", "isupper", "islower", "isspace", "isnumeric", "isdecimal", "istitle", "isidentifier",
            "center", "ljust", "rjust", "zfill", "format", "partition", "rpartition", "removeprefix", "removesuffix", "expandtabs"),
        "list" to setOf("append", "extend", "insert", "pop", "remove", "index", "count", "sort", "reverse", "clear", "copy"),
        "tuple" to setOf("count", "index"),
        "dict" to setOf("keys", "values", "items", "get", "pop", "popitem", "update", "setdefault", "clear", "copy"),
        "set" to setOf("add", "remove", "discard", "pop", "clear", "copy", "union", "intersection", "difference", "symmetric_difference", "update", "intersection_update",
            "difference_update", "symmetric_difference_update", "issubset", "issuperset", "isdisjoint"),
        "frozenset" to setOf("copy", "union", "intersection", "difference", "symmetric_difference", "issubset", "issuperset", "isdisjoint"),
        "int" to setOf("bit_length", "to_bytes", "conjugate"), "bool" to setOf("bit_length"),
        "float" to setOf("is_integer", "as_integer_ratio", "conjugate"))

    private fun method(o: Any, name: String, a: List<Any>, kw: Map<String, Any>): Any {
        tick()
        return when (o) {
            is String -> strMethod(o, name, a, kw)
            is PyList -> listMethod(o, name, a, kw)
            is PyTuple -> when (name) {
                "count" -> BigInteger.valueOf(o.a.count { eq(it, a[0]) }.toLong())
                else -> o.a.indexOfFirst { eq(it, a[0]) }.let { if (it < 0) throw PyErr("ValueError", "tuple.index(x): x not in tuple"); BigInteger.valueOf(it.toLong()) }
            }
            is PyDict -> dictMethod(o, name, a, kw)
            is PySet -> setMethod(o, name, a)
            is Double -> when (name) { "is_integer" -> !o.isInfinite() && o == Math.floor(o); else -> throw PyUnsupported(name) }
            is BigInteger, is Boolean -> when (name) { "bit_length" -> BigInteger.valueOf(toInt(o).abs().bitLength().toLong()); else -> throw PyUnsupported(name) }
            else -> throw PyErr("AttributeError", "'${typeName(o)}' object has no attribute '$name'")
        }
    }
    private fun argStr(name: String, v: Any, what: String = "str"): String = v as? String ?: throw PyErr("TypeError", "$name arg must be None or str")
    private fun strMethod(s: String, name: String, a: List<Any>, kw: Map<String, Any>): Any {
        fun cased(c: Char) = c.isUpperCase() || c.isLowerCase() || c.isTitleCase()
        fun stripChars(i: Int) = a.getOrNull(i)?.takeIf { it != PyNone }?.let { argStr("strip", it) }
        fun slice(): String { val st = a.getOrNull(1)?.takeIf { it != PyNone }; val en = a.getOrNull(2)?.takeIf { it != PyNone }; if (st == null && en == null) return s
            val r = sliceIdx(PySliceV(st ?: PyNone, en ?: PyNone, PyNone), s.length); return if (r.stop > r.start) s.substring(r.start, r.stop) else "" }
        fun offset(): Int { val st = a.getOrNull(1)?.takeIf { it != PyNone } ?: return 0; return sliceIdx(PySliceV(st, PyNone, PyNone), s.length).start }
        return when (name) {
            "upper" -> s.uppercase(); "lower" -> s.lowercase(); "casefold" -> s.lowercase()
            "swapcase" -> s.map { if (it.isUpperCase()) it.lowercaseChar() else it.uppercaseChar() }.joinToString("")
            "title" -> { val b = StringBuilder(); var prev = false; for (c in s) { b.append(if (prev) c.lowercaseChar() else c.titlecaseChar()); prev = cased(c) }; b.toString() }
            "capitalize" -> if (s.isEmpty()) s else s[0].titlecaseChar() + s.substring(1).lowercase()
            "strip" -> stripChars(0)?.let { cs -> s.trim { it in cs } } ?: s.trim { it.isWhitespace() }
            "lstrip" -> stripChars(0)?.let { cs -> s.trimStart { it in cs } } ?: s.trimStart { it.isWhitespace() }
            "rstrip" -> stripChars(0)?.let { cs -> s.trimEnd { it in cs } } ?: s.trimEnd { it.isWhitespace() }
            "split", "rsplit" -> {
                val sep = (a.getOrNull(0) ?: kw["sep"])?.takeIf { it != PyNone }?.let { argStr("split", it) }
                val max = (a.getOrNull(1) ?: kw["maxsplit"])?.let { toInt(it).toInt() } ?: -1
                if (sep != null && sep.isEmpty()) throw PyErr("ValueError", "empty separator")
                val parts: List<String> = if (sep == null) {
                    if (name == "split") {
                        val out = ArrayList<String>(); var rest = s.trimStart()
                        while (rest.isNotEmpty()) {
                            if (max >= 0 && out.size == max) { out += rest; break }
                            val i = rest.indexOfFirst { it.isWhitespace() }
                            if (i < 0) { out += rest; break }
                            out += rest.substring(0, i); rest = rest.substring(i).trimStart()
                        }
                        out
                    } else {
                        val out = ArrayList<String>(); var rest = s.trimEnd()
                        while (rest.isNotEmpty()) {
                            if (max >= 0 && out.size == max) { out += rest; break }
                            val i = rest.indexOfLast { it.isWhitespace() }
                            if (i < 0) { out += rest; break }
                            out += rest.substring(i + 1); rest = rest.substring(0, i).trimEnd()
                        }
                        out.reversed()
                    }
                } else if (name == "split") s.split(sep, limit = if (max < 0) 0 else max + 1)
                else { val r = s.reversed().split(sep.reversed(), limit = if (max < 0) 0 else max + 1).map { it.reversed() }.reversed(); r }
                PyList(ArrayList(parts))
            }
            "splitlines" -> PyList(ArrayList(s.split(Regex("\r\n|\r|\n")).let { if (it.isNotEmpty() && it.last().isEmpty()) it.dropLast(1) else it }))
            "join" -> toList(a[0]).mapIndexed { i, x -> x as? String ?: throw PyErr("TypeError", "sequence item $i: expected str instance, ${typeName(x)} found") }.joinToString(s)
            "replace" -> {
                val old = argStr("replace", a[0]); val new = argStr("replace", a[1]); val count = a.getOrNull(2)?.let { toInt(it).toInt() } ?: -1
                if (count < 0) s.replace(old, new) else {
                    val b = StringBuilder(); var i = 0; var n = 0
                    if (old.isEmpty()) { for (c in s) { if (n < count) { b.append(new); n++ }; b.append(c) }; if (n < count) b.append(new); b.toString() }
                    else { while (n < count) { val j = s.indexOf(old, i); if (j < 0) break; b.append(s, i, j).append(new); i = j + old.length; n++ }; b.append(s.substring(i)).toString() }
                }
            }
            "find", "index", "rfind", "rindex" -> {
                val sub = a[0] as? String ?: throw PyErr("TypeError", "must be str, not ${typeName(a[0])}")
                val region = slice(); val off = offset()
                val i = if (name.startsWith("r")) region.lastIndexOf(sub) else region.indexOf(sub)
                if (i < 0 && name.endsWith("index")) throw PyErr("ValueError", "substring not found")
                BigInteger.valueOf(if (i < 0) -1 else (i + off).toLong())
            }
            "count" -> { val sub = a[0] as? String ?: throw PyErr("TypeError", "must be str, not ${typeName(a[0])}"); val region = slice()
                BigInteger.valueOf(if (sub.isEmpty()) region.length + 1L else { var n = 0L; var i = region.indexOf(sub); while (i >= 0) { n++; i = region.indexOf(sub, i + sub.length) }; n }) }
            "startswith", "endswith" -> {
                val region = slice()
                val opts = when (val x = a[0]) { is String -> listOf(x); is PyTuple -> x.a.map { it as String }; else -> throw PyErr("TypeError", "$name first arg must be str or a tuple of str, not ${typeName(x)}") }
                opts.any { if (name == "startswith") region.startsWith(it) else region.endsWith(it) }
            }
            "isdigit", "isnumeric", "isdecimal" -> s.isNotEmpty() && s.all { it.isDigit() || (name != "isdecimal" && it in "²³¹⁰⁴⁵⁶⁷⁸⁹") }
            "isalpha" -> s.isNotEmpty() && s.all { it.isLetter() }
            "isalnum" -> s.isNotEmpty() && s.all { it.isLetterOrDigit() }
            "isspace" -> s.isNotEmpty() && s.all { it.isWhitespace() }
            "isupper" -> s.any { cased(it) } && s.none { it.isLowerCase() }
            "islower" -> s.any { cased(it) } && s.none { it.isUpperCase() || it.isTitleCase() }
            "istitle" -> strMethod(s, "title", emptyList(), emptyMap()) == s && s.any { cased(it) }
            "isidentifier" -> s.isNotEmpty() && (s[0].isLetter() || s[0] == '_') && s.all { it.isLetterOrDigit() || it == '_' }
            "center", "ljust", "rjust" -> {
                val w = toInt(a[0]).toInt(); val fill = (a.getOrNull(1) as? String) ?: " "
                if (fill.length != 1) throw PyErr("TypeError", "The fill character must be exactly one character long")
                val pad = w - s.length
                if (pad <= 0) s else when (name) {
                    "ljust" -> s + fill.repeat(pad); "rjust" -> fill.repeat(pad) + s
                    else -> { val left = pad / 2 + (pad and w and 1); fill.repeat(left) + s + fill.repeat(pad - left) }
                }
            }
            "zfill" -> { val w = toInt(a[0]).toInt(); if (s.length >= w) s else { val sign = s.takeIf { it.isNotEmpty() && it[0] in "+-" }?.substring(0, 1) ?: ""; sign + "0".repeat(w - s.length) + s.substring(sign.length) } }
            "format" -> strFormat(s, a, kw)
            "partition" -> { val sep = a[0] as String; val i = s.indexOf(sep); if (i < 0) PyTuple(listOf(s, "", "")) else PyTuple(listOf(s.substring(0, i), sep, s.substring(i + sep.length))) }
            "rpartition" -> { val sep = a[0] as String; val i = s.lastIndexOf(sep); if (i < 0) PyTuple(listOf("", "", s)) else PyTuple(listOf(s.substring(0, i), sep, s.substring(i + sep.length))) }
            "removeprefix" -> s.removePrefix(a[0] as String); "removesuffix" -> s.removeSuffix(a[0] as String)
            "expandtabs" -> s.replace("\t", "        ")
            else -> throw PyErr("AttributeError", "'str' object has no attribute '$name'")
        }
    }
    private fun listMethod(l: PyList, name: String, a: List<Any>, kw: Map<String, Any>): Any {
        fun need(n: Int) { if (a.size != n) throw PyErr("TypeError", "$name() takes exactly ${if (n == 1) "one argument" else "$n arguments"} (${a.size} given)") }
        return when (name) {
            "append" -> { need(1); l.a.add(a[0]); PyNone }
            "extend" -> { need(1); l.a.addAll(toList(a[0])); PyNone }
            "insert" -> { if (a.size != 2) throw PyErr("TypeError", "insert expected 2 arguments, got ${a.size}"); var i = toInt(a[0]).toLong(); val n = l.a.size.toLong()
                if (i < 0) { i += n; if (i < 0) i = 0 } else if (i > n) i = n; l.a.add(i.toInt(), a[1]); PyNone }
            "pop" -> { if (l.a.isEmpty()) throw PyErr("IndexError", "pop from empty list"); val i = a.getOrNull(0)?.let { index(it, l.a.size, "pop") } ?: l.a.lastIndex; l.a.removeAt(i) }
            "remove" -> { need(1); val i = l.a.indexOfFirst { eq(it, a[0]) }; if (i < 0) throw PyErr("ValueError", "list.remove(x): x not in list"); l.a.removeAt(i); PyNone }
            "index" -> { val i = l.a.indexOfFirst { eq(it, a[0]) }; if (i < 0) throw PyErr("ValueError", "${repr(a[0])} is not in list"); BigInteger.valueOf(i.toLong()) }
            "count" -> { need(1); BigInteger.valueOf(l.a.count { eq(it, a[0]) }.toLong()) }
            "sort" -> { if (a.isNotEmpty()) throw PyErr("TypeError", "sort() takes no positional arguments"); val sorted = sortKey(l.a, kw["key"], kw["reverse"]?.let { truthy(it) } ?: false); l.a.clear(); l.a.addAll(sorted); PyNone }
            "reverse" -> { l.a.reverse(); PyNone }
            "clear" -> { l.a.clear(); PyNone }
            "copy" -> PyList(ArrayList(l.a))
            else -> throw PyErr("AttributeError", "'list' object has no attribute '$name'")
        }
    }
    private fun dictMethod(d: PyDict, name: String, a: List<Any>, kw: Map<String, Any>): Any = when (name) {
        "keys" -> PyView(d, "keys"); "values" -> PyView(d, "values"); "items" -> PyView(d, "items")
        "get" -> d.m[PyHash.key(a[0]).first]?.get(1) ?: a.getOrNull(1) ?: PyNone
        "pop" -> d.m.remove(PyHash.key(a[0]).first)?.get(1) ?: a.getOrNull(1) ?: throw keyError(a[0])
        "popitem" -> { val k = d.m.keys.lastOrNull() ?: throw PyErr("KeyError", "'popitem(): dictionary is empty'"); val e = d.m.remove(k)!!; PyTuple(listOf(e[0], e[1])) }
        "update" -> { a.getOrNull(0)?.let { x -> (construct("dict", listOf(x), emptyMap()) as PyDict).m.forEach { (k, e) -> dictSet(d, e[0], e[1], k) } }; kw.forEach { (k, v) -> dictSet(d, k, v) }; PyNone }
        "setdefault" -> { val k = PyHash.key(a[0]).first; d.m[k]?.get(1) ?: (a.getOrNull(1) ?: PyNone).also { dictSet(d, a[0], it, k) } }
        "clear" -> { d.m.clear(); PyNone }
        "copy" -> PyDict().also { c -> d.m.forEach { (k, e) -> c.m[k] = arrayOf(e[0], e[1]) } }
        else -> throw PyErr("AttributeError", "'dict' object has no attribute '$name'")
    }
    private fun setMethod(s: PySet, name: String, a: List<Any>): Any = when (name) {
        "add" -> { if (a.size != 1) throw PyErr("TypeError", "set.add() takes exactly one argument (${a.size} given)"); s.add(a[0]); PyNone }
        "remove" -> { if (!s.discard(a[0])) throw keyError(a[0]); PyNone }
        "discard" -> { s.discard(a[0]); PyNone }
        "pop" -> s.pop()
        "clear" -> { s.clear(); PyNone }
        "copy" -> copySet(s)
        "union" -> copySet(s).also { r -> a.forEach { x -> if (x is PySet) r.merge(x) else if (x is PyDict) r.updateFromDict(x) else toList(x).forEach { r.add(it) } } }
        "update" -> { a.forEach { x -> if (x is PySet) s.merge(x) else if (x is PyDict) s.updateFromDict(x) else toList(x).forEach { s.add(it) } }; PyNone }
        "intersection" -> if (a.isEmpty()) copySet(s) else a.fold(s) { acc, x -> intersectionIterable(acc, x) }.let { if (it === s) copySet(s) else it }
        "intersection_update" -> { if (a.isNotEmpty()) s.becomes(a.fold(s) { acc, x -> intersectionIterable(acc, x) }); PyNone }
        "difference" -> if (a.isEmpty()) copySet(s) else {
            val first = a[0]
            val r = if (first is PySet) difference(s, first) else copySet(s).also { differenceUpdate(it, first) }
            a.drop(1).forEach { differenceUpdate(r, it) }; r
        }
        "difference_update" -> { a.forEach { differenceUpdate(s, it) }; PyNone }
        "symmetric_difference" -> { val other = anySet(a[0]); PySet(s.frozen).also { it.merge(other); symmetricUpdate(it, s) } }
        "symmetric_difference_update" -> { symmetricUpdate(s, a[0]); PyNone }
        "issubset" -> { val o = anySet(a[0]); s.elements().all { o.contains(PyHash.key(it).first) } }
        "issuperset" -> toList(a[0]).all { s.contains(PyHash.key(it).first) }
        "isdisjoint" -> toList(a[0]).none { s.contains(PyHash.key(it).first) }
        else -> throw PyErr("AttributeError", "'set' object has no attribute '$name'")
    }
}
