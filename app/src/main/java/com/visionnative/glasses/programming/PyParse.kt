package com.visionnative.glasses.programming

/**
 * Lexer and parser for the school subset of Python 3 (basics → strings → lists → tuples → dicts → sets → functions).
 * Used only to re-run the code of an AI answer on the glasses and compare the printed output; anything outside the
 * subset raises [PyUnsupported] so the answer is shown without a check instead of with a wrong one.
 */
class PySyntaxError(message: String, val line: Int) : Exception(message)
class PyUnsupported(message: String) : Exception(message)

internal enum class T { NAME, NUMBER, STRING, OP, NEWLINE, INDENT, DEDENT, EOF }
internal class Tok(val t: T, val s: String, val line: Int, val prefix: String = "")

internal object PyLexer {
    private val ops3 = listOf("**=", "//=", ">>=", "<<=", "...")
    private val ops2 = listOf("**", "//", "==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "->", "<<", ">>", ":=")
    private const val ops1 = "+-*/%<>=()[]{},:.;@&|^~!"

    fun lex(source: String): List<Tok> {
        val s = source.replace("\r\n", "\n").replace('\r', '\n').replace(' ', ' ')
        val out = mutableListOf<Tok>()
        val indents = ArrayList<Int>().apply { add(0) }
        var i = 0; var line = 1; var depth = 0; var lineStart = true
        while (i < s.length) {
            if (lineStart && depth == 0) {
                var col = 0; var j = i
                while (j < s.length && (s[j] == ' ' || s[j] == '\t' || s[j] == '\u000c')) { col = if (s[j] == '\t') (col / 8 + 1) * 8 else col + 1; j++ }
                if (j >= s.length) { i = j; break }
                if (s[j] == '\n' || s[j] == '#') {
                    while (j < s.length && s[j] != '\n') j++
                    i = j + 1; line++; continue
                }
                if (col > indents.last()) { indents.add(col); out += Tok(T.INDENT, "", line) }
                else {
                    while (col < indents.last()) { indents.removeAt(indents.lastIndex); out += Tok(T.DEDENT, "", line) }
                    if (col != indents.last()) throw PySyntaxError("IndentationError: unindent does not match any outer indentation level", line)
                }
                i = j; lineStart = false
            }
            val c = s[i]
            when {
                c == '\n' -> { if (depth == 0) { out += Tok(T.NEWLINE, "", line); lineStart = true }; line++; i++ }
                c == ' ' || c == '\t' || c == '\u000c' -> i++
                c == '#' -> while (i < s.length && s[i] != '\n') i++
                c == '\\' && i + 1 < s.length && s[i + 1] == '\n' -> { i += 2; line++ }
                c.isLetter() || c == '_' -> {
                    var j = i
                    while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                    val word = s.substring(i, j)
                    if (j < s.length && (s[j] == '"' || s[j] == '\'') && word.lowercase() in setOf("r", "f", "rf", "fr", "b", "br", "rb", "u")) {
                        val r = string(s, j, line); out += Tok(T.STRING, r.first, line, word.lowercase()); line = r.third; i = r.second
                    } else { out += Tok(T.NAME, word, line); i = j }
                }
                c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit()) -> {
                    var j = i
                    if (c == '0' && i + 1 < s.length && s[i + 1].lowercaseChar() in "xob") {
                        j += 2; while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '_')) j++
                    } else {
                        while (j < s.length && (s[j].isDigit() || s[j] == '_')) j++
                        if (j < s.length && s[j] == '.') { j++; while (j < s.length && (s[j].isDigit() || s[j] == '_')) j++ }
                        if (j < s.length && (s[j] == 'e' || s[j] == 'E')) {
                            var k = j + 1
                            if (k < s.length && (s[k] == '+' || s[k] == '-')) k++
                            if (k < s.length && s[k].isDigit()) { j = k; while (j < s.length && (s[j].isDigit() || s[j] == '_')) j++ }
                        }
                        if (j < s.length && (s[j] == 'j' || s[j] == 'J')) throw PyUnsupported("complex numbers")
                    }
                    if (j < s.length && (s[j].isLetter() || s[j] == '_')) throw PySyntaxError("SyntaxError: invalid syntax", line)
                    out += Tok(T.NUMBER, s.substring(i, j), line); i = j
                }
                c == '"' || c == '\'' -> { val r = string(s, i, line); out += Tok(T.STRING, r.first, line, ""); line = r.third; i = r.second }
                else -> {
                    val op = ops3.firstOrNull { s.startsWith(it, i) } ?: ops2.firstOrNull { s.startsWith(it, i) } ?: c.takeIf { it in ops1 }?.toString()
                        ?: throw PySyntaxError("SyntaxError: invalid character '$c'", line)
                    if (op == "!") throw PySyntaxError("SyntaxError: invalid syntax", line)
                    when (op) { "(", "[", "{" -> depth++; ")", "]", "}" -> depth = maxOf(0, depth - 1) }
                    out += Tok(T.OP, op, line); i += op.length
                }
            }
        }
        if (out.isNotEmpty() && out.last().t != T.NEWLINE && out.last().t != T.DEDENT) out += Tok(T.NEWLINE, "", line)
        while (indents.size > 1) { indents.removeAt(indents.lastIndex); out += Tok(T.DEDENT, "", line) }
        out += Tok(T.EOF, "", line)
        return out
    }

    /** Raw body of a string literal starting at the quote, the index after it and the line after it. */
    private fun string(s: String, start: Int, line0: Int): Triple<String, Int, Int> {
        val q = s[start]
        val triple = s.startsWith("$q$q$q", start)
        var i = start + if (triple) 3 else 1
        var line = line0
        val body = StringBuilder()
        while (true) {
            if (i >= s.length) throw PySyntaxError("SyntaxError: unterminated string literal", line0)
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) { body.append(c).append(s[i + 1]); if (s[i + 1] == '\n') line++; i += 2; continue }
            if (triple && s.startsWith("$q$q$q", i)) return Triple(body.toString(), i + 3, line)
            if (!triple && c == q) return Triple(body.toString(), i + 1, line)
            if (c == '\n') { if (!triple) throw PySyntaxError("SyntaxError: unterminated string literal", line0); line++ }
            body.append(c); i++
        }
    }

    fun unescape(raw: String): String {
        if ('\\' !in raw) return raw
        val b = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c != '\\' || i + 1 >= raw.length) { b.append(c); i++; continue }
            val n = raw[i + 1]
            i += 2
            when (n) {
                'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); '\\' -> b.append('\\'); '\'' -> b.append('\''); '"' -> b.append('"')
                'a' -> b.append('\u0007'); 'b' -> b.append('\b'); 'f' -> b.append('\u000c'); 'v' -> b.append('\u000b'); '\n' -> {}
                'x' -> { b.append(raw.substring(i, minOf(raw.length, i + 2)).toInt(16).toChar()); i += 2 }
                'u' -> { b.append(raw.substring(i, minOf(raw.length, i + 4)).toInt(16).toChar()); i += 4 }
                'U' -> { b.appendCodePoint(raw.substring(i, minOf(raw.length, i + 8)).toInt(16)); i += 8 }
                in '0'..'7' -> { var j = i - 1; var v = 0; while (j < raw.length && j < i + 2 && raw[j] in '0'..'7') { v = v * 8 + (raw[j] - '0'); j++ }; b.append(v.toChar()); i = j }
                else -> b.append('\\').append(n)
            }
        }
        return b.toString()
    }
}

// ---------- syntax tree ----------
internal sealed class E
internal class Const(val v: Any) : E()
internal class Name(val id: String) : E()
internal class FPart(val e: E, val conv: Char?, val spec: FStr?, val selfDoc: String?)
internal class FStr(val parts: List<Any>) : E()
internal class Bin(val op: String, val l: E, val r: E) : E()
internal class Unary(val op: String, val e: E) : E()
internal class BoolOp(val and: Boolean, val l: E, val r: E) : E()
internal class Cmp(val first: E, val ops: List<String>, val rest: List<E>) : E()
internal class IfExp(val cond: E, val a: E, val b: E) : E()
internal class Lambda(val params: List<Param>, val body: E) : E()
internal class Arg(val name: String?, val value: E, val star: Int)
internal class Call(val fn: E, val args: List<Arg>) : E()
internal class Attr(val obj: E, val name: String) : E()
internal class Sub(val obj: E, val index: E) : E()
internal class SliceE(val lo: E?, val hi: E?, val step: E?) : E()
internal class ListE(val items: List<E>) : E()
internal class TupleE(val items: List<E>) : E()
internal class SetE(val items: List<E>) : E()
internal class DictE(val keys: List<E?>, val values: List<E>) : E()
internal class Starred(val e: E) : E()
internal class Gen(val target: E, val iter: E, val ifs: List<E>)
internal class Comp(val kind: Char, val elt: E, val value: E?, val gens: List<Gen>) : E()

internal class Param(val name: String, val default: E?, val kind: Int) // 0 normal, 1 *args, 2 **kwargs, 3 keyword-only

internal sealed class S { var line = 0 }
internal class ExprS(val e: E) : S()
internal class Assign(val targets: List<E>, val value: E) : S()
internal class AugAssign(val target: E, val op: String, val value: E) : S()
internal class If(val cond: E, val body: List<S>, val orelse: List<S>) : S()
internal class While(val cond: E, val body: List<S>, val orelse: List<S>) : S()
internal class For(val target: E, val iter: E, val body: List<S>, val orelse: List<S>) : S()
internal class Jump(val kind: String) : S() // break / continue / pass
internal class Def(val name: String, val params: List<Param>, val body: List<S>) : S()
internal class Return(val e: E?) : S()
internal class Scope(val global: Boolean, val names: List<String>) : S()
internal class Del(val targets: List<E>) : S()
internal class Handler(val type: E?, val name: String?, val body: List<S>)
internal class Try(val body: List<S>, val handlers: List<Handler>, val orelse: List<S>, val fin: List<S>) : S()
internal class Raise(val e: E?) : S()
internal class Import(val module: String, val alias: String?, val names: List<Pair<String, String>>?) : S()
internal class Assert(val test: E, val msg: E?) : S()

internal class PyParser(private val toks: List<Tok>) {
    private var p = 0
    private val peek get() = toks[p]
    private fun at(s: String) = peek.s == s && (peek.t == T.OP || peek.t == T.NAME)
    private fun atOp(s: String) = peek.t == T.OP && peek.s == s
    private fun accept(s: String): Boolean = if (at(s)) { p++; true } else false
    private fun fail(): Nothing = throw PySyntaxError(if (peek.t == T.INDENT) "IndentationError: unexpected indent" else "SyntaxError: invalid syntax", peek.line)
    private fun expect(s: String) { if (!accept(s)) fail() }
    private fun name(): String { if (peek.t != T.NAME || peek.s in keywords) fail(); return toks[p++].s }

    companion object {
        val keywords = setOf("False", "None", "True", "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del", "elif", "else",
            "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise", "return", "try",
            "while", "with", "yield")
        fun parse(code: String): List<S> = PyParser(PyLexer.lex(code)).file()
        fun parseExpr(code: String, line: Int): E {
            val toks = PyLexer.lex("(" + code.trim() + ")").filter { it.t != T.NEWLINE && it.t != T.INDENT && it.t != T.DEDENT }
            val parser = PyParser(toks.map { Tok(it.t, it.s, line, it.prefix) })
            val e = parser.testlist()
            if (parser.peek.t != T.EOF) parser.fail()
            return e
        }
    }

    fun file(): List<S> {
        val out = mutableListOf<S>()
        while (peek.t != T.EOF) { if (peek.t == T.NEWLINE) { p++; continue }; out += stmt() }
        return out
    }

    private fun block(): List<S> {
        expect(":")
        if (peek.t != T.NEWLINE) return simple()
        p++
        if (peek.t != T.INDENT) throw PySyntaxError("IndentationError: expected an indented block", peek.line)
        p++
        val out = mutableListOf<S>()
        while (peek.t != T.DEDENT && peek.t != T.EOF) { if (peek.t == T.NEWLINE) { p++; continue }; out += stmt() }
        if (peek.t == T.DEDENT) p++
        return out
    }

    private fun stmt(): List<S> {
        val line = peek.line
        val s: S = when {
            at("if") -> { p++; ifRest() }
            at("while") -> { p++; val c = namedTest(); val b = block(); val e = if (at("else")) { p++; block() } else emptyList(); While(c, b, e) }
            at("for") -> {
                p++; val t = targetList(); expect("in"); val it = testlist(); val b = block()
                val e = if (at("else")) { p++; block() } else emptyList(); For(t, it, b, e)
            }
            at("def") -> { p++; val n = name(); expect("("); val ps = params(")"); expect(")"); if (accept("->")) test(); Def(n, ps, block()) }
            at("try") -> {
                p++; val body = block(); val hs = mutableListOf<Handler>()
                while (at("except")) {
                    p++
                    var type: E? = null; var nm: String? = null
                    if (!atOp(":")) { type = test(); if (accept("as")) nm = name() else if (accept(",")) fail() }
                    hs += Handler(type, nm, block())
                }
                val orelse = if (at("else")) { p++; block() } else emptyList()
                val fin = if (at("finally")) { p++; block() } else emptyList()
                if (hs.isEmpty() && fin.isEmpty()) fail()
                Try(body, hs, orelse, fin)
            }
            at("class") || at("with") || at("async") || atOp("@") -> throw PyUnsupported(peek.s)
            else -> return simple().onEach { if (it.line == 0) it.line = line }
        }
        s.line = line
        return listOf(s)
    }

    private fun ifRest(): S {
        val c = namedTest(); val b = block()
        val e = when {
            at("elif") -> { val l = peek.line; p++; listOf(ifRest().also { it.line = l }) }
            at("else") -> { p++; block() }
            else -> emptyList()
        }
        return If(c, b, e)
    }

    private fun simple(): List<S> {
        val out = mutableListOf<S>()
        while (true) {
            val line = peek.line
            out += small().also { it.line = line }
            if (!accept(";")) break
            if (peek.t == T.NEWLINE) break
        }
        if (peek.t == T.NEWLINE) p++ else if (peek.t != T.EOF && peek.t != T.DEDENT) fail()
        return out
    }

    private fun small(): S {
        when {
            accept("pass") -> return Jump("pass")
            accept("break") -> return Jump("break")
            accept("continue") -> return Jump("continue")
            accept("return") -> return Return(if (endOfSimple()) null else testlist())
            at("global") || at("nonlocal") -> { val g = toks[p++].s == "global"; val ns = mutableListOf(name()); while (accept(",")) ns += name(); return Scope(g, ns) }
            accept("del") -> { val ts = mutableListOf(expr()); while (accept(",")) { if (endOfSimple()) break; ts += expr() }; return Del(ts) }
            accept("raise") -> return Raise(if (endOfSimple()) null else test().also { if (accept("from")) test() })
            accept("assert") -> { val t = test(); return Assert(t, if (accept(",")) test() else null) }
            accept("import") -> {
                val m = dotted(); val a = if (accept("as")) name() else null
                if (atOp(",")) throw PyUnsupported("import list")
                return Import(m, a, null)
            }
            accept("from") -> {
                val m = dotted(); expect("import")
                val paren = accept("(")
                val names = mutableListOf<Pair<String, String>>()
                if (accept("*")) names += "*" to "*" else do {
                    if (paren && atOp(")")) break
                    val n = name(); names += n to (if (accept("as")) name() else n)
                } while (accept(","))
                if (paren) expect(")")
                return Import(m, null, names)
            }
        }
        val first = testlistStar()
        if (atOp("=")) {
            val targets = mutableListOf(first)
            var value: E = first
            while (accept("=")) { value = if (at("yield")) throw PyUnsupported("yield") else testlistStar(); targets += value }
            targets.removeAt(targets.lastIndex)
            targets.forEach { checkTarget(it) }
            return Assign(targets, value)
        }
        if (peek.t == T.OP && peek.s.length >= 2 && peek.s.endsWith("=") && peek.s !in setOf("==", "!=", "<=", ">=")) {
            val op = toks[p++].s.dropLast(1)
            if (first !is Name && first !is Sub && first !is Attr) throw PySyntaxError("SyntaxError: illegal expression for augmented assignment", peek.line)
            return AugAssign(first, op, testlist())
        }
        if (atOp(":")) { // annotated assignment: x: int = 5
            p++; test(); checkTarget(first)
            return if (accept("=")) Assign(listOf(first), testlist()) else Jump("pass")
        }
        return ExprS(first)
    }

    private fun checkTarget(e: E) {
        when (e) {
            is Name, is Sub, is Attr -> {}
            is TupleE -> e.items.forEach { checkTarget(if (it is Starred) it.e else it) }
            is ListE -> e.items.forEach { checkTarget(if (it is Starred) it.e else it) }
            else -> throw PySyntaxError("SyntaxError: cannot assign to expression", peek.line)
        }
    }

    private fun endOfSimple() = peek.t == T.NEWLINE || peek.t == T.EOF || atOp(";")
    private fun dotted(): String { val b = StringBuilder(name()); while (accept(".")) b.append('.').append(name()); return b.toString() }

    fun params(close: String): List<Param> {
        val out = mutableListOf<Param>()
        var kwOnly = false
        while (!atOp(close)) {
            when {
                accept("**") -> out += Param(name(), null, 2)
                accept("*") -> { if (atOp(",") || atOp(close)) kwOnly = true else out += Param(name(), null, 1); kwOnly = true }
                accept("/") -> {}
                else -> {
                    val n = name()
                    if (close == ")" && accept(":")) test()
                    out += Param(n, if (accept("=")) test() else null, if (kwOnly) 3 else 0)
                }
            }
            if (!accept(",")) break
        }
        return out
    }

    // ---------- expressions ----------
    fun testlist(): E {
        val first = test()
        if (!atOp(",")) return first
        val items = mutableListOf(first)
        while (accept(",")) { if (endOfList()) break; items += test() }
        return TupleE(items)
    }
    private fun testlistStar(): E {
        val first = starOr { test() }
        if (!atOp(",")) return first
        val items = mutableListOf(first)
        while (accept(",")) { if (endOfList()) break; items += starOr { test() } }
        return TupleE(items)
    }
    private fun endOfList() = peek.t == T.NEWLINE || peek.t == T.EOF || (peek.t == T.OP && peek.s in setOf(")", "]", "}", "=", ";", ":")) || (peek.t == T.OP && peek.s.endsWith("=") && peek.s.length >= 2 && peek.s !in setOf("==", "!=", "<=", ">=")) || at("in")
    private inline fun starOr(f: () -> E): E = if (accept("*")) Starred(expr()) else f()
    private fun targetList(): E {
        val first = starOr { expr() }
        if (!atOp(",")) return first.also { checkTarget(it) }
        val items = mutableListOf(first)
        while (accept(",")) { if (at("in") || atOp("=")) break; items += starOr { expr() } }
        return TupleE(items).also { checkTarget(it) }
    }
    private fun namedTest(): E {
        val e = test()
        if (atOp(":=")) throw PyUnsupported("walrus")
        return e
    }

    fun test(): E {
        if (accept("lambda")) { val ps = params(":"); expect(":"); return Lambda(ps, test()) }
        val a = orTest()
        if (at("if")) {
            val save = p
            p++
            val c = orTest()
            if (!accept("else")) { p = save; return a }
            return IfExp(c, a, test())
        }
        return a
    }
    private fun testNoCond(): E = if (accept("lambda")) { val ps = params(":"); expect(":"); Lambda(ps, testNoCond()) } else orTest()
    private fun orTest(): E { var l = andTest(); while (accept("or")) l = BoolOp(false, l, andTest()); return l }
    private fun andTest(): E { var l = notTest(); while (accept("and")) l = BoolOp(true, l, notTest()); return l }
    private fun notTest(): E = if (accept("not")) Unary("not", notTest()) else comparison()
    private fun comparison(): E {
        val first = expr()
        val ops = mutableListOf<String>(); val rest = mutableListOf<E>()
        while (true) {
            val op = when {
                peek.t == T.OP && peek.s in setOf("<", ">", "==", ">=", "<=", "!=") -> toks[p++].s
                at("in") -> { p++; "in" }
                at("not") && toks[p + 1].s == "in" -> { p += 2; "not in" }
                at("is") -> { p++; if (accept("not")) "is not" else "is" }
                else -> null
            } ?: break
            ops += op; rest += expr()
        }
        return if (ops.isEmpty()) first else Cmp(first, ops, rest)
    }
    fun expr(): E { var l = xor(); while (atOp("|")) { p++; l = Bin("|", l, xor()) }; return l }
    private fun xor(): E { var l = and(); while (atOp("^")) { p++; l = Bin("^", l, and()) }; return l }
    private fun and(): E { var l = shift(); while (atOp("&")) { p++; l = Bin("&", l, shift()) }; return l }
    private fun shift(): E { var l = arith(); while (atOp("<<") || atOp(">>")) { val o = toks[p++].s; l = Bin(o, l, arith()) }; return l }
    private fun arith(): E { var l = term(); while (atOp("+") || atOp("-")) { val o = toks[p++].s; l = Bin(o, l, term()) }; return l }
    private fun term(): E {
        var l = factor()
        while (peek.t == T.OP && peek.s in setOf("*", "/", "//", "%", "@")) { val o = toks[p++].s; l = Bin(o, l, factor()) }
        return l
    }
    private fun factor(): E = if (peek.t == T.OP && peek.s in setOf("+", "-", "~")) { val o = toks[p++].s; Unary(o, factor()) } else power()
    private fun power(): E { val b = primary(); return if (accept("**")) Bin("**", b, factor()) else b }

    private fun primary(): E {
        var e = atom()
        while (true) {
            e = when {
                atOp("(") -> { p++; Call(e, callArgs()) }
                atOp("[") -> { p++; val i = subscripts(); expect("]"); Sub(e, i) }
                atOp(".") -> { p++; Attr(e, name()) }
                else -> return e
            }
        }
    }
    private fun callArgs(): List<Arg> {
        val out = mutableListOf<Arg>()
        while (!atOp(")")) {
            out += when {
                accept("**") -> Arg(null, test(), 2)
                accept("*") -> Arg(null, test(), 1)
                peek.t == T.NAME && toks[p + 1].t == T.OP && toks[p + 1].s == "=" -> { val n = name(); p++; Arg(n, test(), 0) }
                else -> {
                    val v = test()
                    if (at("for")) { val g = comp('g', v, null); Arg(null, g, 0) } else Arg(null, v, 0)
                }
            }
            if (!accept(",")) break
        }
        expect(")")
        return out
    }
    private fun subscripts(): E {
        val first = slice()
        if (!atOp(",")) return first
        val items = mutableListOf(first)
        while (accept(",")) { if (atOp("]")) break; items += slice() }
        return TupleE(items)
    }
    private fun slice(): E {
        val lo = if (atOp(":")) null else test()
        if (!accept(":")) return lo!!
        val hi = if (atOp(":") || atOp("]") || atOp(",")) null else test()
        val step = if (accept(":")) (if (atOp("]") || atOp(",")) null else test()) else null
        return SliceE(lo, hi, step)
    }
    private fun comp(kind: Char, elt: E, value: E?): E {
        val gens = mutableListOf<Gen>()
        while (accept("for")) {
            val t = targetList(); expect("in"); val it = orTest()
            val ifs = mutableListOf<E>()
            while (at("if")) { p++; ifs += testNoCond() }
            gens += Gen(t, it, ifs)
        }
        return Comp(kind, elt, value, gens)
    }

    private fun atom(): E {
        val t = peek
        when (t.t) {
            T.NUMBER -> { p++; return Const(number(t.s)) }
            T.STRING -> {
                val parts = mutableListOf<Any>(); var fstring = false
                while (peek.t == T.STRING) {
                    val s = toks[p++]
                    if ('b' in s.prefix) throw PyUnsupported("bytes")
                    val raw = 'r' in s.prefix
                    if ('f' in s.prefix) { fstring = true; parts.addAll(fparts(s.s, raw, s.line)) }
                    else parts += if (raw) s.s else PyLexer.unescape(s.s)
                }
                return if (fstring) FStr(parts) else Const(parts.joinToString("") { it as String })
            }
            T.NAME -> {
                p++
                return when (t.s) {
                    "True" -> Const(true); "False" -> Const(false); "None" -> Const(PyNone)
                    "yield", "await" -> throw PyUnsupported(t.s)
                    in keywords -> { p--; fail() }
                    else -> Name(t.s)
                }
            }
            T.OP -> when (t.s) {
                "(" -> {
                    p++
                    if (accept(")")) return TupleE(emptyList())
                    val first = starOr { test() }
                    if (at("for")) { val g = comp('g', first, null); expect(")"); return g }
                    if (accept(")")) return first
                    val items = mutableListOf(first)
                    while (accept(",")) { if (atOp(")")) break; items += starOr { test() } }
                    expect(")")
                    return TupleE(items)
                }
                "[" -> {
                    p++
                    if (accept("]")) return ListE(emptyList())
                    val first = starOr { test() }
                    if (at("for")) { val c = comp('l', first, null); expect("]"); return c }
                    val items = mutableListOf(first)
                    while (accept(",")) { if (atOp("]")) break; items += starOr { test() } }
                    expect("]")
                    return ListE(items)
                }
                "{" -> {
                    p++
                    if (accept("}")) return DictE(emptyList(), emptyList())
                    if (accept("**")) { val keys = mutableListOf<E?>(null); val vals = mutableListOf(expr()); dictRest(keys, vals); return DictE(keys, vals) }
                    val first = starOr { test() }
                    if (accept(":")) {
                        val v = test()
                        if (at("for")) { val c = comp('d', first, v); expect("}"); return c }
                        val keys = mutableListOf<E?>(first); val vals = mutableListOf(v); dictRest(keys, vals)
                        return DictE(keys, vals)
                    }
                    if (at("for")) { val c = comp('s', first, null); expect("}"); return c }
                    val items = mutableListOf(first)
                    while (accept(",")) { if (atOp("}")) break; items += starOr { test() } }
                    expect("}")
                    return SetE(items)
                }
                "..." -> throw PyUnsupported("Ellipsis")
                else -> fail()
            }
            else -> fail()
        }
    }
    private fun dictRest(keys: MutableList<E?>, vals: MutableList<E>) {
        while (accept(",")) {
            if (atOp("}")) break
            if (accept("**")) { keys += null; vals += expr(); continue }
            keys += test(); expect(":"); vals += test()
        }
        expect("}")
    }

    private fun number(s: String): Any {
        val t = s.replace("_", "")
        val low = t.lowercase()
        return when {
            low.startsWith("0x") -> java.math.BigInteger(t.substring(2), 16)
            low.startsWith("0o") -> java.math.BigInteger(t.substring(2), 8)
            low.startsWith("0b") -> java.math.BigInteger(t.substring(2), 2)
            '.' in t || 'e' in low -> t.toDouble()
            t.length > 1 && t.startsWith("0") && t.any { it != '0' } -> throw PySyntaxError("SyntaxError: leading zeros in decimal integer literals are not permitted", peek.line)
            else -> java.math.BigInteger(t)
        }
    }

    /** f-string body → literal strings and FPart fields. */
    private fun fparts(body: String, raw: Boolean, line: Int): List<Any> {
        val out = mutableListOf<Any>()
        val lit = StringBuilder()
        fun flush() { if (lit.isNotEmpty()) { out += if (raw) lit.toString() else PyLexer.unescape(lit.toString()); lit.clear() } }
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (c == '{' && i + 1 < body.length && body[i + 1] == '{') { lit.append('{'); i += 2; continue }
            if (c == '}' && i + 1 < body.length && body[i + 1] == '}') { lit.append('}'); i += 2; continue }
            if (c == '}') throw PySyntaxError("SyntaxError: f-string: single '}' is not allowed", line)
            if (c != '{') { lit.append(c); i++; continue }
            flush()
            // find the end of the field, respecting nesting and quotes
            var j = i + 1; var depth = 0; var quote: Char? = null
            var exprEnd = -1; var conv: Char? = null; var specStart = -1
            while (j < body.length) {
                val d = body[j]
                if (quote != null) { if (d == quote) quote = null; j++; continue }
                when {
                    d == '\'' || d == '"' -> quote = d
                    d == '(' || d == '[' || d == '{' -> depth++
                    (d == ')' || d == ']') -> depth--
                    d == '}' && depth > 0 -> depth--
                    d == '}' && depth == 0 -> break
                    depth == 0 && exprEnd < 0 && d == '!' && j + 1 < body.length && body[j + 1] != '=' -> { exprEnd = j; conv = body[j + 1]; j += 2; if (j < body.length && body[j] == ':') { specStart = j + 1 }; if (specStart >= 0) break; continue }
                    depth == 0 && exprEnd < 0 && d == ':' -> { exprEnd = j; specStart = j + 1; break }
                }
                j++
            }
            var end: Int
            if (specStart >= 0) {
                var k = specStart; var nest = 0
                while (k < body.length && !(body[k] == '}' && nest == 0)) { if (body[k] == '{') nest++ else if (body[k] == '}') nest--; k++ }
                end = k
            } else end = j
            if (end >= body.length) throw PySyntaxError("SyntaxError: f-string: expecting '}'", line)
            if (exprEnd < 0) exprEnd = end
            var exprText = body.substring(i + 1, exprEnd)
            var selfDoc: String? = null
            if (exprText.trimEnd().endsWith("=") && !exprText.trimEnd().endsWith("==") && !exprText.trimEnd().endsWith("!=") && !exprText.trimEnd().endsWith("<=") && !exprText.trimEnd().endsWith(">=")) {
                selfDoc = exprText; exprText = exprText.trimEnd().dropLast(1)
            }
            if (exprText.isBlank()) throw PySyntaxError("SyntaxError: f-string: empty expression not allowed", line)
            val spec = if (specStart >= 0) FStr(fparts(body.substring(specStart, end), raw, line)) else null
            out += FPart(parseExpr(exprText, line), conv, spec, selfDoc)
            i = end + 1
        }
        flush()
        return out
    }
}
