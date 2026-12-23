package io.legado.app.core.text.layout.numbering2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 编号统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：项数、四类项数、各标记次数、最大编号、缺号总数、
 * 悬空引用数；附问题事件汇总与空输入全零兜底。
 */
class NumberingStatsTest {

    @Test
    fun `统计计数与输入一致`() {
        val items = listOf(
            NumberItem("图", 1), NumberItem("图", 1),
            NumberItem("表", 1),
            NumberItem("注", null),
            NumberItem("项", 1),
        )

        val assignment = NumberingAssign.assign(items, Scheme.parse("章内"))
        val report = NumberingAudit.audit(assignment.entries, listOf(Ref(Kind.FIGURE, 1, 1)))
        val stats = NumberingStats.summarize(items, assignment, report)

        assertEquals(5, stats.itemCount)
        assertEquals(2, stats.figureCount)
        assertEquals(1, stats.tableCount)
        assertEquals(1, stats.noteCount)
        assertEquals(1, stats.itemKindCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.assumedCount)
        assertEquals(5, stats.perChapterCount)
        assertEquals(0, stats.globalCount)
        assertEquals(0, stats.styledCount)
        assertEquals(1, stats.orphanChapterCount)
        assertEquals(0, stats.overCapCount)
        assertEquals(0, stats.emptyCount)
        assertEquals(0, stats.gapCount)
        assertEquals(0, stats.duplicateCount)
        assertEquals(0, stats.outOfOrderCount)
        assertEquals(0, stats.danglingRefCount)
        assertEquals(1, stats.cleanCount)
        assertEquals(2, stats.maxNumber)
        assertEquals(0, stats.missingTotal)
        assertEquals(0, stats.danglingTotal)
    }

    @Test
    fun `统计汇总问题事件与缺号悬空总数`() {
        // 图 1、3 缺 2；表 2 重复两处；正文引用指向不存在的表 9。
        val entries = listOf(
            AssignedEntry(0, Kind.FIGURE, 1, 1, "图1", "perChapter", false, false, false, false),
            AssignedEntry(1, Kind.FIGURE, 1, 3, "图3", "perChapter", false, false, false, false),
            AssignedEntry(2, Kind.TABLE, 1, 2, "表2", "perChapter", false, false, false, false),
            AssignedEntry(3, Kind.TABLE, 1, 2, "表2", "perChapter", false, false, false, false),
        )
        val assignment = Assignment(entries, empty = false)
        val report = NumberingAudit.audit(entries, listOf(Ref(Kind.TABLE, 1, 9)))
        val stats = NumberingStats.summarize(emptyList(), assignment, report)

        // 图组 {1,3} 缺 2；表组 {2} 按 1..max 口径缺 1，两组各一缺号。
        assertEquals(2, stats.gapCount)
        assertEquals(2, stats.missingTotal)
        assertEquals(1, stats.duplicateCount)
        assertEquals(0, stats.outOfOrderCount)
        assertEquals(1, stats.danglingRefCount)
        assertEquals(1, stats.danglingTotal)
        assertEquals(0, stats.cleanCount)
        assertEquals(3, stats.maxNumber)
    }

    @Test
    fun `空输入统计全零兜底`() {
        val assignment = NumberingAssign.assign(emptyList(), Scheme.parse("章内"))
        val report = NumberingAudit.audit(emptyList(), emptyList())
        val stats = NumberingStats.summarize(emptyList(), assignment, report)

        assertEquals(NumberingStats.Empty, stats)
        assertEquals(0, stats.maxNumber)
    }
}
