package com.visionnative.glasses

import com.visionnative.glasses.math.MathDemo
import com.visionnative.glasses.math.MathFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedSuperscriptTest {
    @Test fun powersBecomeInlineKatex() {
        assertEquals("d = 0.50 mm = \$5.0\\cdot 10^{-4}\$ m", MathFeed.sup("d = 0.50 mm = 5.0·10⁻⁴ m"))
        assertEquals("A = 2 m\$^{2}\$", MathFeed.sup("A = 2 m²"))
        assertEquals("E ≈ \$2.5\\cdot 10^{11}\$ Pa", MathFeed.sup("E ≈ 2.5·10¹¹ Pa"))
        assertEquals("already \$x^2\$ and m²", MathFeed.sup("already \$x^2\$ and m²"))
        assertEquals("v = \$3{,}0\\cdot 10^{8}\$ м/с", MathFeed.sup("v = 3,0·10⁸ м/с"))
        assertEquals("no powers", MathFeed.sup("no powers"))
    }
    @Test fun scientificNumbersAreNotBrokenAcrossLines() {
        assertEquals("v_1\\approx{7.9\\cdot10^{3}\\,\\text{m/s}}", MathFeed.keepNumbers("v_1\\approx7.9\\cdot10^{3}\\,\\text{m/s}"))
        assertEquals("{-6.25\\cdot 10^{7}}", MathFeed.keepNumbers("-6.25\\cdot 10^{7}"))
        assertEquals("{3{,}0\\cdot10^{8}}", MathFeed.keepNumbers("3{,}0\\cdot10^{8}"))
        assertEquals("x^2+1", MathFeed.keepNumbers("x^2+1"))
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
