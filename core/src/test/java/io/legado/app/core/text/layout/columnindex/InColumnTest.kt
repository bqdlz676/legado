package io.legado.app.core.text.layout.columnindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列内行定位单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑦列号越界钳首 / 末列标 clamped；⑧末列不满时行数少于每列上限并标
 * shortLast，各列行数之和等于本章总行数。
 */
class InColumnTest {

    @Test
    fun `列号越界钳到首末列并标clamped`() {
        val span = ColSpan.of(chapterIndex = 0, colCount = 3, firstLine = 1, linePerCol = 4)

        val beforeFirst = InColumn.inColumn(span, colNo = -1)
        val afterLast = InColumn.inColumn(span, colNo = 99)

        assertTrue(beforeFirst.clamped)
        assertEquals(1, beforeFirst.colNo)
        assertTrue(afterLast.clamped)
        assertEquals(3, afterLast.colNo)
    }

    @Test
    fun `末列不满行数少于上限标shortLast各列行数之和等于总行数`() {
        // 3 列 × 每列 4 行容量，实际只排 10 行：前两列各 4 行，末列 2 行。
        val span = ColSpan.of(chapterIndex = 0, colCount = 3, firstLine = 1, linePerCol = 4, actualLineCount = 10)

        val first = InColumn.inColumn(span, colNo = 1)
        val middle = InColumn.inColumn(span, colNo = 2)
        val last = InColumn.inColumn(span, colNo = 3)

        assertFalse(first.shortLast)
        assertFalse(middle.shortLast)
        assertTrue(last.shortLast)
        assertEquals(4L, first.rowsInCol)
        assertEquals(4L, middle.rowsInCol)
        assertEquals(2L, last.rowsInCol)
        assertEquals(1L, first.startLine)
        assertEquals(4L, first.endLine)
        assertEquals(5L, middle.startLine)
        assertEquals(8L, middle.endLine)
        assertEquals(9L, last.startLine)
        assertEquals(10L, last.endLine)
        assertEquals(span.lineCount, first.rowsInCol + middle.rowsInCol + last.rowsInCol)
    }

    @Test
    fun `整章排满时末列不标shortLast`() {
        val span = ColSpan.of(chapterIndex = 0, colCount = 3, firstLine = 1, linePerCol = 4)
        val last = InColumn.inColumn(span, colNo = 3)

        assertFalse(last.shortLast)
        assertEquals(4L, last.rowsInCol)
        assertEquals(12L, span.lineCount)
    }
}
