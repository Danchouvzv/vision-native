package com.visionnative.glasses

import com.visionnative.glasses.math.MathDemo
import com.visionnative.glasses.math.MathFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedSuperscriptTest {
    @Test fun powersBecomeInlineKatex() {
        assertEquals("d = 0.50 mm = \$5.0\\cdot 10^{-4}\$ m", MathFeed.sup("d = 0.50 mm = 5.0·10⁻⁴ m"))
        assertEquals("A = 2 \$m^{2}\$", MathFeed.sup("A = 2 m²"))
        assertEquals("E ≈ \$2.5\\cdot 10^{11}\$ Pa", MathFeed.sup("E ≈ 2.5·10¹¹ Pa"))
        assertEquals("already \$x^2\$ and m²", MathFeed.sup("already \$x^2\$ and m²"))
        assertEquals("v = \$3{,}0\\cdot 10^{8}\$ м/с", MathFeed.sup("v = 3,0·10⁸ м/с"))
        assertEquals("∫\$x^{n}\$dx = \$x^{n+1}\$/(n + 1)", MathFeed.sup("∫xⁿdx = xⁿ⁺¹/(n + 1)"))
        assertEquals("=x^3+5x\\nobreak +\\nobreak C", MathFeed.forScreen("=x^3+5x+C"))
        assertEquals("e^x(x-1) \\nobreak +\\nobreak C", MathFeed.forScreen("e^x(x-1) + C"))
        assertEquals("C+1", MathFeed.forScreen("C+1"))
        assertEquals("cos\$^{2}\$x", MathFeed.sup("cos²x"))
        assertEquals("no powers", MathFeed.sup("no powers"))
    }
    @Test fun scientificNumbersAreNotBrokenAcrossLines() {
        assertEquals("v_1\\approx{7.9\\cdot10^{3}\\,\\text{m/s}}", MathFeed.keepNumbers("v_1\\approx7.9\\cdot10^{3}\\,\\text{m/s}"))
        assertEquals("{-6.25\\cdot 10^{7}}", MathFeed.keepNumbers("-6.25\\cdot 10^{7}"))
        assertEquals("{3{,}0\\cdot10^{8}}", MathFeed.keepNumbers("3{,}0\\cdot10^{8}"))
        assertEquals("x^2+1", MathFeed.keepNumbers("x^2+1"))
    }
    @Test fun formulasAreTypesetForReading() {
        assertEquals("=4-\\dfrac{8}{3}=\\dfrac{4}{3}", MathFeed.forScreen("=4-\\frac{8}{3}=\\frac{4}{3}"))
        assertEquals("e^{\\frac{x}{2}}+\\dfrac{1}{x}", MathFeed.forScreen("e^{\\frac{x}{2}}+\\frac{1}{x}"))
        assertEquals("\\lim\\limits_{x\\to0}\\dfrac{\\sin x}{x}", MathFeed.forScreen("\\lim_{x\\to0}\\frac{\\sin x}{x}"))
        assertEquals("\\dfrac{a}{b}", MathFeed.forScreen("\\dfrac{a}{b}"))
        val longNumerator = "y'=\\frac{(x+1)'(x-2)-(x+1)(x-2)'}{(x-2)^2}"
        assertEquals(longNumerator, MathFeed.forScreen(longNumerator))
        assertEquals("\\dfrac{2}{\\cos^2 2x}", MathFeed.forScreen("\\frac{2}{\\cos^2 2x}"))
        assertEquals("x_{\\frac12}", MathFeed.forScreen("x_{\\frac12}"))
        assertEquals("v\\approx{7.9\\cdot10^{3}}", MathFeed.forScreen("v\\approx7.9\\cdot10^{3}"))
    }
    @Test fun findAloneHasItsOwnHeader() {
        val q = MathDemo.algebra.questions[0]
        val blocks = MathFeed.blocks(q, 0, 11, null, emptyList(), "", "")
        assertTrue(blocks.any { it["t"] == "h" && it["text"] == "НАЙТИ" })
        assertTrue(blocks.none { it["t"] == "h" && it["text"] == "ДАНО" })
    }
    @Test fun givenComesBeforeSolutionOneLinePerQuantity() {
        val q = MathDemo.physics.questions[0]
        val blocks = MathFeed.blocks(q, 0, 5, null, emptyList(), "", "")
        val kinds = blocks.map { it["t"] }
        assertTrue(kinds.indexOf("given") in 0 until kinds.indexOf("li"))
        assertEquals(q.givens.size + 1, kinds.count { it == "given" })
        assertTrue(blocks.none { it["t"] == "p" && it["text"].orEmpty().contains("Given:") })
        assertTrue(MathFeed.plain(blocks).contains("d = 0.50 mm = 5.0·10⁻⁴ m"))
    }
}
