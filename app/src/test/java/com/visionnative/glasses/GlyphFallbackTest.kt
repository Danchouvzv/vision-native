package com.visionnative.glasses

import android.graphics.Paint
import com.visionnative.glasses.util.GlyphFallback
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A Paint lacking superscripts stands in for the Rokid monospace font (device-observed "s▯¹" defect). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class GlyphFallbackTest {
    private class NoSuperscripts : Paint() { override fun hasGlyph(string: String) = string[0] !in "⁻¹²" }
    @Test fun missingSuperscriptMinusBecomesReadable() {
        assertEquals("+12 kg m s^-1.", GlyphFallback.apply("+12 kg m s⁻¹.", NoSuperscripts()))
        assertEquals("r^2 и ½", GlyphFallback.apply("r² и ½", NoSuperscripts()))
    }
    @Test fun drawableTextIsUntouched() {
        assertEquals("Δp = 3,0 · 4 = 12", GlyphFallback.apply("Δp = 3,0 · 4 = 12", NoSuperscripts()))
    }
}
