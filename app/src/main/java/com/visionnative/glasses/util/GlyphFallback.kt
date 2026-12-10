package com.visionnative.glasses.util

import android.graphics.Paint

/**
 * The Rokid monospace font lacks some Unicode math glyphs (seen on device: "s⁻¹" drew a tofu box). Any character
 * the actual Paint cannot draw is replaced by a readable ASCII/basic equivalent; drawable characters are untouched.
 */
object GlyphFallback {
    private val table = mapOf(
        '⁻' to "^-", '⁺' to "^+", '⁼' to "^=", '⁽' to "^(", '⁾' to ")", 'ⁿ' to "^n", 'ⁱ' to "^i",
        '⁰' to "^0", '¹' to "^1", '²' to "^2", '³' to "^3", '⁴' to "^4", '⁵' to "^5", '⁶' to "^6", '⁷' to "^7", '⁸' to "^8", '⁹' to "^9",
        '₀' to "_0", '₁' to "_1", '₂' to "_2", '₃' to "_3", '₄' to "_4", '₅' to "_5", '₆' to "_6", '₇' to "_7", '₈' to "_8", '₉' to "_9",
        '₊' to "_+", '₋' to "_-", '√' to "sqrt", '∛' to "cbrt", '∠' to "angle ", '⊥' to " perp ", '∥' to "||", '≈' to "~=", '≠' to "!=",
        '≤' to "<=", '≥' to ">=", '∞' to "inf", '∑' to "sum", '∫' to "int", '∆' to "Δ", '·' to "*", '⋅' to "*", '×' to "x", '−' to "-",
        '⅓' to "1/3", '⅔' to "2/3", '½' to "1/2", '¼' to "1/4", '¾' to "3/4", '°' to " deg", '′' to "'", '″' to "\"",
    )
    private val cache = HashMap<Char, Boolean>()
    @Synchronized fun apply(text: String, paint: Paint): String {
        if (text.all { it.code < 0x80 }) return text
        val out = StringBuilder(text.length)
        for (c in text) {
            if (c.code < 0x80 || c.isSurrogate()) { out.append(c); continue }
            val ok = cache.getOrPut(c) { runCatching { paint.hasGlyph(c.toString()) }.getOrDefault(true) }
            if (ok) out.append(c) else {
                // A superscript run after "^" needs no repeated caret: "⁻¹" -> "^-1".
                val sub = table[c]
                if (sub == null) out.append('?')
                else if (sub.length == 2 && (sub[0] == '^' || sub[0] == '_') && out.length >= 2 && out[out.length - 2] == sub[0]) out.append(sub[1])
                else out.append(sub)
            }
        }
        return out.toString()
    }
}
