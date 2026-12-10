package com.visionnative.glasses

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The JVM accepts a bare "}" in a regex; Android's ICU engine throws PatternSyntaxException (measured on the
 * RG-glasses with app_process). JVM unit tests therefore cannot catch it, so every Regex("…") literal in the app
 * sources is scanned for a "}" outside a character class that does not close an interval like {2} or {1,3}.
 */
class AndroidRegexSafetyTest {
    private fun bareCloseBrace(src: String): Boolean {
        var i = 0; var inClass = false; var openInterval = false
        while (i < src.length) {
            val c = src[i]
            when {
                c == '\\' -> { i += 2; continue }
                inClass -> if (c == ']') inClass = false
                c == '[' -> inClass = true
                c == '{' -> openInterval = Regex("""\{\d+(,\d*)?}""").matchesAt(src, i)
                c == '}' -> { if (!openInterval) return true; openInterval = false }
            }
            i++
        }
        return false
    }
    @Test fun noRegexLiteralBreaksOnAndroid() {
        val literal = Regex("""Regex\("((?:[^"\\]|\\.)*)"""")
        val bad = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            f.readLines().withIndex().flatMap { (n, line) -> literal.findAll(line).map { m ->
                Triple(f.name, n + 1, m.groupValues[1].replace("\\\\", "\\")) } }
        }.filter { !it.third.contains("$") && bareCloseBrace(it.third) }.toList()
        assertTrue("Android-incompatible regex: $bad", bad.isEmpty())
    }
    @Test fun detectorCatchesTheDeviceFailure() {
        assertTrue(bareCloseBrace("""\\frac\{([^{}]*)}\{([^{}]*)}"""))
        assertTrue(!bareCloseBrace("""\\frac\{([^\{\}]*)\}\{([^\{\}]*)\}""") && !bareCloseBrace("""a{2,3}b"""))
    }
}
