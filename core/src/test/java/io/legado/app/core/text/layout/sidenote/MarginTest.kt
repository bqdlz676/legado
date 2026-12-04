package io.legado.app.core.text.layout.sidenote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页边可用宽裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ⑤–⑥：可用宽取 min(maxMargin, pageW/2 − bodyInset) 且 ≤0 标 tooNarrow 返 0；
 * maxMargin ≤0 回落 pageW/4 标 assumed，pageW ≤0 判 invalid。
 */
class MarginTest {

    // ⑤ 可用宽 = min(maxMarginPx, pageW/2 − bodyInsetPx)；上限更紧时取上限，版心余量更紧时取余量。
    @Test
    fun `available width takes min of cap and body room`() {
        val capped = Margin.margin(pageW = 600f, bodyInsetPx = 20f, maxMarginPx = 100f)
        assertFalse(capped.invalid)
        assertFalse(capped.assumed)
        assertFalse(capped.tooNarrow)
        assertEquals(100f, capped.widthPx, 1e-6f)

        val roomTight = Margin.margin(pageW = 600f, bodyInsetPx = 20f, maxMarginPx = 300f)
        assertEquals(280f, roomTight.widthPx, 1e-6f)
    }

    // ⑤ 可用宽 ≤0：标 tooNarrow 返 0，页边挤没了不硬放批注。
    @Test
    fun `nonpositive available width flagged tooNarrow and returns zero`() {
        val narrow = Margin.margin(pageW = 100f, bodyInsetPx = 60f, maxMarginPx = 50f)
        assertTrue(narrow.tooNarrow)
        assertEquals(0f, narrow.widthPx, 1e-6f)
        assertFalse(narrow.invalid)
    }

    // ⑥ maxMarginPx ≤0：判 invalid、回落 pageW/4 标 assumed。
    @Test
    fun `nonpositive max margin falls back to quarter page with assumed`() {
        val zero = Margin.margin(pageW = 600f, bodyInsetPx = 20f, maxMarginPx = 0f)
        assertTrue(zero.invalid)
        assertTrue(zero.assumed)
        assertEquals(150f, zero.widthPx, 1e-6f)

        val negative = Margin.margin(pageW = 600f, bodyInsetPx = 20f, maxMarginPx = -4f)
        assertTrue(negative.assumed)
        assertEquals(150f, negative.widthPx, 1e-6f)
    }

    // ⑥ pageW ≤0：判 invalid 返 0；不参与 tooNarrow 裁决。
    @Test
    fun `nonpositive page width judges invalid and returns zero`() {
        val zero = Margin.margin(pageW = 0f, bodyInsetPx = 20f, maxMarginPx = 100f)
        assertTrue(zero.invalid)
        assertFalse(zero.tooNarrow)
        assertEquals(0f, zero.widthPx, 1e-6f)

        val negative = Margin.margin(pageW = -100f, bodyInsetPx = 20f, maxMarginPx = 100f)
        assertTrue(negative.invalid)
        assertEquals(0f, negative.widthPx, 1e-6f)
    }
}
