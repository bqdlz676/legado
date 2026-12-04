package io.legado.app.core.text.layout.paraspacing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 段距回执单测：整行倍数直出、非整行吸附最近整行、坏行高返零判 invalid。纯 JVM 夹具。
 */
class GapTest {

    private fun spec(gapLines: Int): ParaSpec =
        ParaSpec.of("PROSE", gapLines, indentChars = 2, firstLineOnly = true)

    // ⑤ 段距按 gapLines × 行高；本就在整行上不标 snapped；非整行吸附到最近整行标 snapped。
    @Test
    fun `gap multiplies line height and snaps non whole lines`() {
        val whole = Gap.gap(spec(2), lineHeightPx = 20f)
        assertFalse(whole.invalid)
        assertFalse(whole.snapped)
        assertEquals(40f, whole.pixels, 1e-6f)
        assertEquals(2, whole.lines)

        // 2.3 行：吸附到 2 行，向上偏差不足半行。
        val down = Gap.decide(rawPx = 46f, lineHeightPx = 20f)
        assertTrue(down.snapped)
        assertEquals(40f, down.pixels, 1e-6f)
        assertEquals(2, down.lines)

        // 2.75 行：吸附到 3 行。
        val up = Gap.decide(rawPx = 55f, lineHeightPx = 20f)
        assertTrue(up.snapped)
        assertEquals(60f, up.pixels, 1e-6f)
        assertEquals(3, up.lines)
    }

    // ⑥ lineHeightPx ≤0（含非有限）：判 invalid 返 0，不猜行高。
    @Test
    fun `nonpositive line height returns zero invalid`() {
        val zero = Gap.gap(spec(2), lineHeightPx = 0f)
        assertTrue(zero.invalid)
        assertEquals(0f, zero.pixels, 1e-6f)
        assertEquals(0, zero.lines)

        val negative = Gap.gap(spec(2), lineHeightPx = -8f)
        assertTrue(negative.invalid)
        assertEquals(0f, negative.pixels, 1e-6f)

        val nan = Gap.decide(rawPx = 40f, lineHeightPx = Float.NaN)
        assertTrue(nan.invalid)
        assertEquals(0f, nan.pixels, 1e-6f)
    }
}
