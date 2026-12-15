package com.visionnative.glasses.programming

/**
 * Re-runs the Python code of an answer on the glasses and compares its console output with the output the AI wrote.
 * MATCH / MATCH_ANY_ORDER (sets of strings print in a different order in every CPython run) / MISMATCH (with the real
 * output) / UNCHECKED (code outside the supported subset, needs more input than given, too slow).
 */
object PyCheck {
    enum class Status { MATCH, MATCH_ANY_ORDER, MISMATCH, UNCHECKED }
    class Verdict(val status: Status, val actual: String, val note: String)

    private val errorLine = Regex("^([A-Za-z]*(Error|Exception)|KeyboardInterrupt|StopIteration)(:.*)?$")

    /** Runs [code] with [input] (one line per input() call) in a large-stack thread, bounded in steps and time. */
    fun run(code: String, input: String, timeoutMs: Long = 4000): Any? {
        val lines = input.replace("\r\n", "\n").split('\n').let { if (input.isBlank()) emptyList() else it.map { l -> l.trimEnd() } }
        var result: Any? = null
        val t = Thread(null, { result = try { PyRun.run(code, lines) } catch (e: Throwable) { e } }, "py-check", 64L shl 20)
        t.isDaemon = true
        t.start(); t.join(timeoutMs)
        return if (t.isAlive) PyUnsupported("too slow") else result
    }

    /** The console as the student sees it: prompts followed by the typed line. */
    fun console(r: PyResult, echo: Boolean = true, prompts: Boolean = true): String = buildString {
        r.events.forEach { e ->
            when (e) {
                is PyEvent.Out -> append(e.s)
                is PyEvent.Prompt -> if (prompts) append(e.s)
                is PyEvent.In -> if (echo) append(e.s).append('\n') else if (prompts) {}
            }
        }
        r.error?.let { if (isNotEmpty() && !endsWith("\n")) append('\n'); append(it.type); if (it.msg.isNotEmpty()) append(": ").append(it.msg) }
    }

    private fun lines(s: String): List<String> = s.replace("\r\n", "\n").replace(' ', ' ').split('\n').map { it.trimEnd() }.dropLastWhile { it.isEmpty() }
    private fun canonical(ls: List<String>) = ls.map { it.toCharArray().sorted().joinToString("") }.sorted()

    fun check(code: String, input: String, expected: String): Verdict {
        if (code.isBlank() || expected.isBlank()) return Verdict(Status.UNCHECKED, "", "nothing to compare")
        val r = when (val x = run(code, input)) {
            is PyResult -> x
            is PyNeedsInput -> return Verdict(Status.UNCHECKED, "", "needs more input lines")
            is PyUnsupported -> return Verdict(Status.UNCHECKED, "", x.message ?: "unsupported")
            else -> return Verdict(Status.UNCHECKED, "", "could not run")
        }
        val shown = console(r)
        val exp = lines(expected)
        val expErrorIndex = exp.indexOfLast { errorLine.matches(it.trim()) }
        val expError = if (expErrorIndex >= 0) exp[expErrorIndex].trim().substringBefore(':') else null
        val traceback = exp.indexOfFirst { it.startsWith("Traceback") }.let { if (it < 0) expErrorIndex else it }
        val expOut = if (expError != null) exp.subList(0, maxOf(0, traceback)) else exp
        val actualError = r.error?.type
        // Messages differ between Python versions: compare only the error type.
        val errorOk = expError == actualError || (expError != null && actualError != null && PyRun.isSubclass(actualError, expError))
        val variants = listOf(console(r, true, true), console(r, false, true), console(r, false, false), console(r, true, false)).map { v ->
            val ls = lines(v); if (r.error != null) ls.dropLast(1).let { l -> if (l.lastOrNull()?.isEmpty() == true) l.dropLast(1) else l } else ls
        }.distinct()
        if (errorOk) {
            variants.forEach { if (it == expOut) return Verdict(Status.MATCH, shown, "") }
            if (r.nondeterministic) variants.forEach { if (canonical(it) == canonical(expOut)) return Verdict(Status.MATCH_ANY_ORDER, shown, "set order varies") }
        }
        return Verdict(Status.MISMATCH, shown, if (!errorOk) (if (actualError == null) "program runs without error" else "program stops with $actualError") else "")
    }
}
