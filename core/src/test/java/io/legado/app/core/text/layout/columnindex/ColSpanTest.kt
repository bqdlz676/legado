package io.legado.app.core.text.layout.columnindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章内列信息单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①列数 / 每列行数 ≤0 判 invalid；②首行号 <1 钳 1 标 clamped；
 * ③总行数 = 列数 × 行数，溢出按 Long 保全正数并标 overflow，断言不为负。
 */
class ColSpanTest {

    @Test
    fun `列数或每列行数小于等于零判invalid`() {
        val zeroCols = ColSpan.of(chapterIndex = 0, colCount = 0, firstLine = 1, linePerCol = 4)
        val zeroLines = ColSpan.of(chapterIndex = 1, colCount = 3, firstLine = 1, linePerCol = 0)
        val negative = ColSpan.of(chapterIndex = 2, colCount = -2, firstLine = 1, linePerCol = -5)

        assertTrue(zeroCols.invalid)
        assertTrue(zeroLines.invalid)
        assertTrue(negative.invalid)
        assertEquals(0L, zeroCols.lineCount)
        assertEquals(0L, zeroLines.lineCount)
        assertEquals(0L, negative.lineCount)
    }

    @Test
    fun `首行号小于一钳到一并标clamped`() {
        val span = ColSpan.of(chapterIndex = 0, colCount = 3, firstLine = -3, linePerCol = 4)

        assertTrue(span.clamped)
        assertEquals(1, span.firstLine)
        assertFalse(span.invalid)
    }

    @Test
    fun `总行数等于列数乘行数溢出按Long保全正数`() {
        // 46341² = 2_147_488_281 > Int.MAX_VALUE 2_147_483_647，Int 直乘会回绕成负。
        val span = ColSpan.of(chapterIndex = 0, colCount = 46341, firstLine = 1, linePerCol = 46341)

        assertTrue(span.overflow)
        assertEquals(46341L * 46341L, span.lineCount)
        assertTrue(span.lineCount > 0)
        assertFalse(span.invalid)
    }
}
