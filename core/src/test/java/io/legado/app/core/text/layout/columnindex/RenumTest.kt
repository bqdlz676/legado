package io.legado.app.core.text.layout.columnindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨章重排单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑨平移段整体增减列数、重排后仍从 1 连续；⑩删列使某章列数 ≤0 判 invalid
 * 跳过且其余章不断号；fromChapter 越界钳首 / 末章标 clamped。
 */
class RenumTest {

    private fun numberingOf(vararg counts: Int): NumberingIndex =
        NumberingIndex.numbering(
            counts.mapIndexed { index, count ->
                ColSpan.of(chapterIndex = index, colCount = count, firstLine = 1, linePerCol = 4)
            },
        )

    @Test
    fun `平移段整体增列重排后全书仍从一连续`() {
        val old = numberingOf(3, 2, 4)
        val renum = Renum.renum(old, fromChapter = 1, deltaCols = +2)

        assertFalse(renum.clamped)
        assertEquals(13L, renum.totalCols)
        assertEquals(1L, renum.ranges.first { !it.invalid }.startCol)
        assertEquals(13L, renum.ranges.last { !it.invalid }.endCol)
        assertEquals(1L, renum.ranges[0].startCol)
        assertEquals(3L, renum.ranges[0].endCol)
        assertEquals(4L, renum.ranges[1].startCol)
        assertEquals(7L, renum.ranges[1].endCol)
        assertEquals(8L, renum.ranges[2].startCol)
        assertEquals(13L, renum.ranges[2].endCol)
        assertEquals(2, renum.renumberedChapters)
    }

    @Test
    fun `删列使某章列数不大于零跳过其余章不断号`() {
        val old = numberingOf(3, 2, 4)
        // 第二章 2−3 = −1 丢弃；第三章 4−3 = 1 保留。
        val renum = Renum.renum(old, fromChapter = 1, deltaCols = -3)

        assertEquals(1, renum.invalidChapters)
        assertTrue(renum.ranges[1].invalid)
        assertEquals(4L, renum.totalCols)
        assertEquals(1L, renum.ranges[0].startCol)
        assertEquals(3L, renum.ranges[0].endCol)
        assertEquals(4L, renum.ranges[2].startCol)
        assertEquals(4L, renum.ranges[2].endCol)
        // 跳过章不留断层：前章末列 +1 = 后章首列。
        assertEquals(renum.ranges[0].endCol + 1, renum.ranges[2].startCol)
    }

    @Test
    fun `起始章越界钳到首末章并标clamped`() {
        val old = numberingOf(3, 2, 4)

        val beforeFirst = Renum.renum(old, fromChapter = -5, deltaCols = 0)
        val afterLast = Renum.renum(old, fromChapter = 99, deltaCols = 0)

        assertTrue(beforeFirst.clamped)
        assertTrue(afterLast.clamped)
        // 钳首章：平移段覆盖全表，列号不变。
        assertEquals(old.totalCols, beforeFirst.totalCols)
        // 钳末章：只平移最后一章，列号不变。
        assertEquals(old.totalCols, afterLast.totalCols)
        assertEquals(1, afterLast.renumberedChapters)
    }
}
