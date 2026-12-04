package io.legado.app.core.text.layout.columnindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列号定位统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：规模口径、七类标记次数、均值 / 最大值、被重排章数；
 * 附空输入全零兜底。
 */
class ColStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        val cols = listOf(
            ColSpan.of(chapterIndex = 0, colCount = 3, firstLine = 1, linePerCol = 4),
            ColSpan.of(chapterIndex = 1, colCount = 0, firstLine = 1, linePerCol = 4),
            ColSpan.of(chapterIndex = 2, colCount = 5, firstLine = -2, linePerCol = 4),
            ColSpan.of(chapterIndex = 3, colCount = 46341, firstLine = 1, linePerCol = 46341),
        )
        val numbering = NumberingIndex.numbering(cols)

        val anchors = listOf(
            InColumn.inColumn(cols[0], colNo = -1),
            InColumn.inColumn(
                ColSpan.of(chapterIndex = 4, colCount = 3, firstLine = 1, linePerCol = 4, actualLineCount = 10),
                colNo = 3,
            ),
        )
        val renum = Renum.renum(numbering, fromChapter = 1, deltaCols = 0)

        val stats = ColStats.summarize(cols, numbering, anchors, renum)

        assertEquals(4, stats.chapterCount)
        assertEquals(46349L, stats.totalCols)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(1, stats.overflowCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(1, stats.shortLastCount)
        assertEquals(46341, stats.maxColsPerChapter)
        assertEquals(3, stats.renumberedChapterCount)
        assertEquals(46349f / 4, stats.averageColsPerChapter, 0.001f)
    }

    @Test
    fun `空输入统计全零兜底`() {
        val emptyNumbering = NumberingIndex.numbering(emptyList())
        val stats = ColStats.summarize(emptyList(), emptyNumbering, emptyList(), null)

        assertEquals(ColStats.Empty, stats)
        assertTrue(stats.averageColsPerChapter == 0f)
        assertEquals(0, stats.maxColsPerChapter)
    }
}
