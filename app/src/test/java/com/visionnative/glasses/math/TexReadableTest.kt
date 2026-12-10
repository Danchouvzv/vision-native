package com.visionnative.glasses.math

import org.junit.Assert.assertEquals
import org.junit.Test

/** Plain-text fallback for formulas, checked against the real pyramid reply captured on the glasses. */
class TexReadableTest {
    @Test fun nestedFractionsAndRoots() {
        assertEquals("AO=6√2/2=3√2 см, SO=√(5^2-(3√2)^2)=√7 см.",
            TexSafety.readable("AO=\\frac{6\\sqrt{2}}{2}=3\\sqrt{2}\\,\\text{см},\\qquad SO=\\sqrt{5^2-(3\\sqrt{2})^2}=\\sqrt{7}\\,\\text{см}."))
        assertEquals("V=1/3· 6^2·√7=12√7 см^3.", TexSafety.readable("V=\\frac13\\cdot 6^2\\cdot\\sqrt{7}=12\\sqrt{7}\\,\\text{см}^3."))
        assertEquals("S_полн=6^2+4·(6·4)/2=84 см^2", TexSafety.readable("S_{\\text{полн}}=6^2+4\\cdot\\frac{6\\cdot4}{2}=84\\,\\text{см}^2"))
    }
}
