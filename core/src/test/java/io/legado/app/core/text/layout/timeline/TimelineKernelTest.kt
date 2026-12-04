package io.legado.app.core.text.layout.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 年表版式单测（纯 JVM，只用 org.junit 与 Kotlin 标准库）。
 *
 * 覆盖派单十一条：①行高随条目数；②maxLines<1 回落默认标 clamped；③超上限折叠标 folded；
 * ④同年多条并一格；⑤按年升序稳定；⑥缺年补空档标 filled；⑦跨度过大只插省略格标
 * gapElided；⑧分页预留表头高；⑨同年不拆两页且挪页标 moved；⑩单行超页高独占一页标
 * oversize；⑪统计与输入一致。另补纪年越界边界与同年判定。
 *
 * 夹具单行行高 20f；行高断言用 0.001f 容差。
 */
class TimelineKernelTest {

    private val lineH: Float = 20f

    private fun anchor(year: Int) = EraYear(year, "", 0, "")

    private fun row(
        year: Int,
        entries: List<String>,
        weight: Int = 0,
        maxLines: Int = 3,
        lineHeightPx: Float = lineH,
    ) = TimelineRow.of(anchor(year), entries, weight, maxLines, lineHeightPx)

    // ① 行高随条目数增长，上限内逐条加高。
    @Test
    fun rowHeight_scalesWithEntryCount() {
        val one = row(2000, listOf("甲"))
        val two = row(2000, listOf("甲", "乙"))
        assertEquals(20f, one.rowHeight(lineH, 3), 0.001f)
        assertEquals(40f, two.rowHeight(lineH, 3), 0.001f)
        assertEquals(20f, one.heightPx, 0.001f)
        assertEquals(40f, two.heightPx, 0.001f)
    }

    // ② maxLines<1 回落默认 3 并标 clamped；坏配置不抛。
    @Test
    fun maxLinesBelowOne_fallsBackToDefault_andClamped() {
        val r = row(2000, listOf("甲", "乙", "丙", "丁"), maxLines = 0)
        assertTrue(r.clamped)
        assertEquals(3, r.maxLines)
        assertEquals(60f, r.heightPx, 0.001f)
    }

    // ③ 条目超上限：余下折叠标 folded，原文保留，行高只计可见部分。
    @Test
    fun entriesOverLimit_markedFolded() {
        val r = row(2000, listOf("甲", "乙", "丙", "丁", "戊"), maxLines = 2)
        assertTrue(r.folded)
        assertFalse(r.clamped)
        assertEquals(2, r.visibleCount)
        assertEquals(40f, r.heightPx, 0.001f)
        assertEquals(5, r.entries.size)
    }

    // ④ 同年多条并入一格，条目按入序拼接。
    @Test
    fun sameYearRows_mergeIntoOneBucket() {
        val rows = listOf(
            row(2000, listOf("甲", "乙")),
            row(2000, listOf("丙")),
        )
        val buckets = YearBucket.bucket(rows, fillGaps = false)
        assertEquals(1, buckets.size)
        assertEquals(listOf("甲", "乙", "丙"), buckets.first().entries)
    }

    // ⑤ 按公元年升序稳定；同键多行保留入序。
    @Test
    fun buckets_sortedAscending_andStable() {
        val rows = listOf(
            row(2001, listOf("辛")),
            row(1999, listOf("壬")),
            row(2000, listOf("癸")),
            row(2000, listOf("子")),
        )
        val buckets = YearBucket.bucket(rows, fillGaps = false)
        assertEquals(listOf(1999, 2000, 2001), buckets.map { it.year.year })
        assertEquals(listOf("癸", "子"), buckets[1].entries)
    }

    // ⑥ fillGaps=true 为相邻缺年逐年插空档格标 filled；false 不补。
    @Test
    fun fillGaps_insertsFilledSlots() {
        val rows = listOf(row(1999, listOf("甲")), row(2001, listOf("乙")))
        val filled = YearBucket.bucket(rows, fillGaps = true)
        assertEquals(listOf(1999, 2000, 2001), filled.map { it.year.year })
        assertTrue(filled[1].filled)
        assertEquals(1, filled.count { it.filled })

        val bare = YearBucket.bucket(rows, fillGaps = false)
        assertEquals(2, bare.size)
        assertFalse(bare.any { it.filled })
    }

    // ⑦ 缺年跨度超上限：只插一条省略格标 gapElided，不逐年铺空档。
    @Test
    fun largeGap_insertsOnlyElisionSlot() {
        val rows = listOf(row(1900, listOf("甲")), row(1950, listOf("乙")))
        val buckets = YearBucket.bucket(rows, fillGaps = true, gapFillLimit = 20)
        assertEquals(3, buckets.size)
        assertTrue(buckets[1].gapElided)
        assertFalse(buckets[1].filled)
        assertEquals(0, buckets.count { it.filled })
        assertEquals(1, buckets.count { it.gapElided })
    }

    // ⑧ 每页预留表头高：可排高 = 页高 − 表头高，余量按扣除后累计。
    @Test
    fun pages_reserveHeaderHeight() {
        // 行高 30f；页高 100、表头 20 → 可排 80，两行 60 放下，第三行余量不足。
        val rows = listOf(
            row(1, listOf("甲", "乙"), maxLines = 2, lineHeightPx = 15f),
            row(2, listOf("丙", "丁"), maxLines = 2, lineHeightPx = 15f),
            row(3, listOf("戊", "己"), maxLines = 2, lineHeightPx = 15f),
        )
        val plan = PageBreak.breakPages(rows, pageHeightPx = 100f, headerHeightPx = 20f)
        assertEquals(2, plan.pages.size)
        assertEquals(2, plan.pages[0].size)
        assertEquals(1, plan.pages[1].size)
    }

    // ⑨ 同年不拆两页；放不下整行挪下一页标 moved，任一年不出现在两页。
    @Test
    fun rowMoved_whenDoesNotFit_andYearNotSplitAcrossPages() {
        val rows = listOf(
            row(10, listOf("甲", "乙", "丙"), maxLines = 3, lineHeightPx = 16.667f), // 50f
            row(11, listOf("丁", "戊"), maxLines = 2, lineHeightPx = 20f), // 40f
            row(12, listOf("己", "庚"), maxLines = 2, lineHeightPx = 20f), // 40f
        )
        val plan = PageBreak.breakPages(rows, pageHeightPx = 100f, headerHeightPx = 0f)
        assertEquals(2, plan.pages.size)
        assertTrue(plan.all.last().moved)
        assertFalse(plan.all.first().moved)

        val onPage = plan.pages.map { page -> page.map { it.row.year.year }.toSet() }
        val intersection = onPage.reduce { acc, set -> acc.intersect(set) }
        assertTrue(intersection.isEmpty())
    }

    // ⑩ 单行高于整页可排高：独占一页标 oversize，不二次下推。
    @Test
    fun oversizeRow_ownsItsPage() {
        val big = row(1, listOf("甲", "乙", "丙"), maxLines = 3, lineHeightPx = 50f) // 150f
        val small = row(2, listOf("丁"), lineHeightPx = 30f) // 30f
        val plan = PageBreak.breakPages(listOf(big, small), pageHeightPx = 100f, headerHeightPx = 0f)
        assertEquals(2, plan.pages.size)
        assertTrue(plan.all.first().oversize)
        assertEquals(1, plan.pages[0].size)
        assertFalse(plan.all.last().oversize)
        assertEquals(1, plan.all.count { it.oversize })
    }

    // ⑪ 统计口径与输入一致：年数、条目总数、各标记次数、页数逐项对账。
    @Test
    fun stats_matchInputs() {
        val rows = listOf(
            row(-4000, listOf("越界")), // invalid
            row(2000, listOf("甲", "乙", "丙"), maxLines = 0), // clamped，不 folded
            row(2001, listOf("丁", "戊", "己", "庚", "辛"), maxLines = 2), // folded
            row(2003, listOf("壬")),
        )
        val buckets = YearBucket.bucket(rows, fillGaps = true, gapFillLimit = 20)
        val plan = PageBreak.breakPages(rows, pageHeightPx = 1000f, headerHeightPx = 20f)
        val stats = TimelineStats.summarize(rows, buckets, plan)

        assertEquals(10, stats.entryCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.foldedCount)
        assertEquals(1, stats.filledCount)
        assertEquals(1, stats.gapElidedCount)
        assertEquals(0, stats.movedCount)
        assertEquals(0, stats.oversizeCount)
        assertEquals(1, stats.pageCount)
        // 归格格数 = 4 个有纪年 + 1 空档 + 1 省略格。
        assertEquals(6, stats.yearCount)
    }

    // 补：纪年越界边界含端点；同年判定以公元年为准。
    @Test
    fun yearBounds_andSameYear() {
        assertTrue(anchor(-3000).invalid.not())
        assertTrue(anchor(-3001).invalid)
        assertTrue(anchor(3000).invalid.not())
        assertTrue(anchor(3001).invalid)
        assertTrue(anchor(2000).isSameYearAs(anchor(2000)))
        assertFalse(anchor(2000).isSameYearAs(anchor(2001)))
        assertEquals(2000, anchor(2000).sortKey)
    }
}
