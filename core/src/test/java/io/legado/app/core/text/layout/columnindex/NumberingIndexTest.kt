package io.legado.app.core.text.layout.columnindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全书连续列号编排单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④跨章列号从 1 连续，首章首列 1、末列等于总列数；⑤空章列表标 empty；
 * ⑥章数超上限标 overCap 但列号照算完。
 */
class NumberingIndexTest {

    private fun chapter(colCount: Int, index: Int) =
        ColSpan.of(chapterIndex = index, colCount = colCount, firstLine = 1, linePerCol = 4)

    @Test
    fun `跨章列号从一起连续首章首列一末列等于总列数`() {
        val numbering = NumberingIndex.numbering(listOf(chapter(3, 0), chapter(2, 1), chapter(4, 2)))

        assertFalse(numbering.empty)
        assertEquals(9L, numbering.totalCols)
        assertEquals(1L, numbering.ranges.first().startCol)
        assertEquals(9L, numbering.ranges.last().endCol)
        assertEquals(1L, numbering.ranges[0].startCol)
        assertEquals(3L, numbering.ranges[0].endCol)
        assertEquals(4L, numbering.ranges[1].startCol)
        assertEquals(5L, numbering.ranges[1].endCol)
        assertEquals(6L, numbering.ranges[2].startCol)

        for (i in 1 until numbering.ranges.size) {
            assertEquals(numbering.ranges[i - 1].endCol + 1, numbering.ranges[i].startCol)
        }
    }

    @Test
    fun `空章列表标empty返空`() {
        val numbering = NumberingIndex.numbering(emptyList())

        assertTrue(numbering.empty)
        assertTrue(numbering.ranges.isEmpty())
        assertEquals(0L, numbering.totalCols)
        assertFalse(numbering.overCap)
    }

    @Test
    fun `章数超上限标overCap但列号照算完`() {
        val chapters = List(7) { chapter(1, it) }
        val numbering = NumberingIndex.numbering(chapters, cap = 5)

        assertTrue(numbering.overCap)
        assertEquals(7, numbering.ranges.size)
        assertEquals(7L, numbering.totalCols)
        // 不截断：末章末列必须等于总列数。
        assertEquals(numbering.totalCols, numbering.ranges.last().endCol)
    }
}
