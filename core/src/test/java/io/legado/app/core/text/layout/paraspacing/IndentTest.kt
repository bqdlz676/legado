package io.legado.app.core.text.layout.paraspacing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩进回执单测：首行/整段标记、坏字宽返零、超半行压半数。纯 JVM 夹具。
 */
class IndentTest {

    private fun spec(indentChars: Int, firstLineOnly: Boolean): ParaSpec =
        ParaSpec.of("PROSE", gapLines = 1, indentChars = indentChars, firstLineOnly = firstLineOnly)

    // ⑦ firstLineOnly 为 true 标 firstOnly；否则标 wholePara，二者互斥。
    @Test
    fun `first line only flag and whole paragraph flag are mutually exclusive`() {
        val firstOnly = Indent.indent(spec(2, firstLineOnly = true), charWidthPx = 10f)
        assertTrue(firstOnly.firstOnly)
        assertFalse(firstOnly.wholePara)

        val whole = Indent.indent(spec(2, firstLineOnly = false), charWidthPx = 10f)
        assertFalse(whole.firstOnly)
        assertTrue(whole.wholePara)
    }

    // ⑧ charWidthPx ≤0（含非有限）：判 invalid 返 0，不猜字宽。
    @Test
    fun `nonpositive char width returns zero invalid`() {
        val zero = Indent.indent(spec(2, firstLineOnly = true), charWidthPx = 0f)
        assertTrue(zero.invalid)
        assertEquals(0f, zero.pixels, 1e-6f)
        assertEquals(0, zero.chars)

        val negative = Indent.indent(spec(2, firstLineOnly = true), charWidthPx = -4f)
        assertTrue(negative.invalid)
        assertEquals(0f, negative.pixels, 1e-6f)
    }

    // ⑨ 缩进超半行：标 tooDeep 压到半数；未超半行原样生效。
    @Test
    fun `indent over half line marked tooDeep and clamped to half`() {
        val deep = Indent.indent(
            spec(indentChars = 8, firstLineOnly = true),
            charWidthPx = 10f,
            lineWidthPx = 100f,
        )
        assertTrue(deep.tooDeep)
        assertEquals(50f, deep.pixels, 1e-6f)
        assertEquals(5, deep.chars)

        val shallow = Indent.indent(
            spec(indentChars = 2, firstLineOnly = true),
            charWidthPx = 10f,
            lineWidthPx = 100f,
        )
        assertFalse(shallow.tooDeep)
        assertEquals(20f, shallow.pixels, 1e-6f)
        assertEquals(2, shallow.chars)
    }
}
