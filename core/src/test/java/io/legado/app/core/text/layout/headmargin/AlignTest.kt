package io.legado.app.core.text.layout.headmargin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列对齐单测：竖排右起、横排左起、占列向上取整、越版心截断、列数非法返不对齐。
 * 纯 JVM 夹具，不读资产、不联网。
 */
class AlignTest {

    private fun band(text: String = "题名"): Band =
        Band.of("HEAD", 30f, text, lineHeightPx = 20f)

    // ⑧ 竖排右起：起列为最右一列；占列按字宽 ÷ 列距向上取整（半列也占整列）。
    @Test
    fun `vertical starts rightmost column and rounds columns up`() {
        // 字宽 15、列距 20：两字宽 30，30/20=1.5，向上取整为 2 列。
        val vertical = Align.align(
            band(),
            columnCount = 10,
            colPitchPx = 20f,
            textLen = 2,
            vertical = true,
            charSizePx = 15f,
        )
        assertFalse(vertical.invalid)
        assertTrue(vertical.vertical)
        assertEquals(10, vertical.startColumn)
        assertEquals(2, vertical.occupiedColumns)
        assertEquals(2, vertical.wantedColumns)
        assertFalse(vertical.overflow)

        // 横排左起：起列为第 1 列。
        val horizontal = Align.align(
            band(),
            columnCount = 10,
            colPitchPx = 20f,
            textLen = 3,
            vertical = false,
        )
        assertEquals(1, horizontal.startColumn)
        assertEquals(3, horizontal.occupiedColumns)
    }

    // ⑨ 占列超过 columnCount：标 overflow，占列截到 columnCount，书眉不越版心。
    @Test
    fun `overflow clamps occupied columns to column count`() {
        val over = Align.align(
            band("十二个字的题名"),
            columnCount = 10,
            colPitchPx = 20f,
            textLen = 12,
            vertical = false,
        )
        assertTrue(over.overflow)
        assertFalse(over.invalid)
        assertEquals(12, over.wantedColumns)
        assertEquals(10, over.occupiedColumns)
    }

    // ⑩ columnCount ≤0：判 invalid，返不对齐（起列 0、占列 0），不猜列数。
    @Test
    fun `nonpositive column count is invalid with no alignment`() {
        val zero = Align.align(band(), columnCount = 0, colPitchPx = 20f, textLen = 3, vertical = true)
        assertTrue(zero.invalid)
        assertEquals(0, zero.startColumn)
        assertEquals(0, zero.occupiedColumns)
        assertFalse(zero.overflow)

        val negative = Align.align(band(), columnCount = -3, colPitchPx = 20f, textLen = 3, vertical = false)
        assertTrue(negative.invalid)
        assertEquals(0, negative.occupiedColumns)
    }

    // 列距非法：一并判 invalid，不除零。
    @Test
    fun `nonpositive pitch is invalid`() {
        val badPitch = Align.align(band(), columnCount = 10, colPitchPx = 0f, textLen = 3, vertical = false)
        assertTrue(badPitch.invalid)
        assertEquals(0, badPitch.occupiedColumns)
    }
}
