package io.legado.app.core.text.layout.dirtyrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 增量重排影响面计算单测（纯 JVM，只用 org.junit）。
 *
 * 夹具：4 页，每页 100 字，页 i 覆盖 [i*100, (i+1)*100)。
 * 每条用例标注改坏哪条生产规则会让它红。
 */
class DirtyRangeTest {

    private fun page(index: Int, start: Int, end: Int) = Page(index, start, end)

    /** 标准四页夹具。 */
    private fun fourPages(): List<Page> = listOf(
        page(0, 0, 100),
        page(1, 100, 200),
        page(2, 200, 300),
        page(3, 300, 400),
    )

    /** ① 页 endChar < startChar 判 invalid，定位时跳过，不把脏页算进区间。 */
    @Test
    fun `invalid page is skipped by locate`() {
        // 改坏：invalid 页参与包含判定，或被当成首有效页 → 本用例红。
        val pages = listOf(page(0, 90, 10), page(1, 0, 100))
        val range = Range.pages(pages, Edit.of(0, 5, 15, 1), 100)
        assertEquals(1, range.startPage)
        assertEquals(1, range.endPage)
        assertFalse(range.allPages)
    }

    /** ② endChar == startChar 标 emptyPage：可留表，但不承接字符。 */
    @Test
    fun `equal endpoints mark empty page`() {
        // 改坏：空页被当成有效区间，或误标 invalid → 本用例红。
        val empty = page(5, 5, 5)
        assertTrue(empty.emptyPage)
        assertFalse(empty.invalid)
        assertFalse(empty.contains(5))
    }

    /** ③ edit fromChar <0 钳 0 并标 clamped（同时记 invalid）。 */
    @Test
    fun `negative from char clamps to zero and flags clamped`() {
        // 改坏：负偏移不钳制，或钳了不置 clamped → 本用例红。
        val edit = Edit.of(chapterIndex = 0, fromChar = -3, toChar = 10, deltaChars = 2)
        assertTrue(edit.clamped)
        assertTrue(edit.invalid)
        assertEquals(0, edit.fromChar)
        assertEquals(10, edit.toChar)
    }

    /** ④ toChar < fromChar 交换两端并标 reversed，交换后两端内容不丢。 */
    @Test
    fun `reversed endpoints swap and flag`() {
        // 改坏：颠倒不换位，或换位丢端 → 本用例红。
        val edit = Edit.of(chapterIndex = 0, fromChar = 20, toChar = 5, deltaChars = -1)
        assertTrue(edit.reversed)
        assertEquals(5, edit.fromChar)
        assertEquals(20, edit.toChar)
    }

    /** ⑤ deltaChars 0 标 inPlace：纯格式改，仍要算出受影响页区间。 */
    @Test
    fun `in place edit still computes range`() {
        // 改坏：inPlace 直接返空段，或不置 inPlace → 本用例红。
        val edit = Edit.of(chapterIndex = 0, fromChar = 5, toChar = 15, deltaChars = 0)
        assertTrue(edit.inPlace)
        val range = Range.pages(fourPages(), edit, 100)
        assertEquals(0, range.startPage)
        assertEquals(1, range.endPage)
    }

    /** ⑥ 区间含终点后一页：spillNext 置位，后页随位移漂移必须一并重排。 */
    @Test
    fun `range spills into next page and flags spill next`() {
        // 改坏：漏算后一页，或置位但终点不抬 → 本用例红。
        val range = Range.pages(fourPages(), Edit.of(0, 5, 15, 1), 100)
        assertTrue(range.spillNext)
        assertEquals(0, range.startPage)
        assertEquals(1, range.endPage)
    }

    /** ⑦ 字符跨度折算页数超全表：标 allPages，整本重排兜底，不漏排。 */
    @Test
    fun `span wider than whole table flags all pages`() {
        // 改坏：超宽区间仍按局部页算，或不置 allPages → 本用例红。
        val range = Range.pages(fourPages(), Edit.of(0, 0, 3999, 1), 100)
        assertTrue(range.allPages)
        assertEquals(0, range.startPage)
        assertEquals(3, range.endPage)
    }

    /** ⑧ merge：相邻 / 重叠并入标 merged；间隔 ≤2 就近并入标 nearMerge；包含短段丢弃标 contained。 */
    @Test
    fun `merge adjacent overlap near gap and contained`() {
        // 改坏：相邻不并、就近不并、包含段被抬终点 → 本用例红。
        val adjacent = Merge.merge(
            listOf(AffectedRange(0, 1), AffectedRange(2, 3)),
        )
        assertEquals(1, adjacent.ranges.size)
        assertEquals(1, adjacent.merged)
        assertEquals(0, adjacent.nearMerge)

        val near = Merge.merge(
            listOf(AffectedRange(0, 0), AffectedRange(2, 2)),
        )
        assertEquals(1, near.ranges.size)
        assertEquals(1, near.nearMerge)
        assertTrue(near.ranges.first().nearMerge)

        val contained = Merge.merge(
            listOf(AffectedRange(0, 5), AffectedRange(1, 3)),
        )
        assertEquals(1, contained.ranges.size)
        assertEquals(1, contained.contained)
        assertEquals(0, contained.ranges.first().startPage)
        assertEquals(5, contained.ranges.first().endPage)
    }

    /** ⑨ invalidate：跨段重复键去重；作废键超总量一半标 mostlyInvalid。 */
    @Test
    fun `invalidate dedupes keys and flags mostly invalid`() {
        // 改坏：重复键重复计数，或过半不置 mostlyInvalid → 本用例红。
        val ranges = listOf(AffectedRange(0, 1))
        val keys = mapOf(
            0 to setOf("a", "b"),
            1 to setOf("b", "c"),
            2 to setOf("d", "e"),
        )
        val result = Invalidate.invalidate(ranges, keys)
        assertEquals(setOf("a", "b", "c"), result.keys)
        assertEquals(3, result.invalidatedCount)
        assertTrue(result.mostlyInvalid)
        assertFalse(result.noKeys)
    }

    /** ⑩ pageCapacity ≤0 标 assumed；页表空标 noPages；两类都返空段。 */
    @Test
    fun `zero capacity assumed and empty table no pages`() {
        // 改坏：容量坏仍硬推区间，或空表不置 noPages → 本用例红。
        val assumed = Range.pages(fourPages(), Edit.of(0, 5, 15, 1), 0)
        assertTrue(assumed.assumed)
        assertTrue(assumed.invalid)
        assertEquals(0, assumed.span)

        val noPages = Range.pages(emptyList(), Edit.of(0, 5, 15, 1), 100)
        assertTrue(noPages.noPages)
        assertEquals(0, noPages.span)
    }

    /** ⑪ 统计快照与录入逐项对账；Empty 快照全部归零。 */
    @Test
    fun `stats match input and empty snapshot is zeroed`() {
        // 改坏：计数漏记 / 串口径，或 Empty 带非零基线 → 本用例红。
        val stats = DirtyStats()
        Range.pages(fourPages(), Edit.of(0, 5, 15, 1), 100, stats)
        Range.pages(fourPages(), Edit.of(0, 120, 160, 0), 100, stats)
        val merged = Merge.merge(
            listOf(AffectedRange(0, 1), AffectedRange(3, 3)),
            stats,
        )
        Invalidate.invalidate(
            merged.ranges.map { AffectedRange(it.startPage, it.endPage) },
            mapOf(0 to setOf("k0")),
            stats,
        )

        val snap = stats.snapshot()
        assertEquals(2, snap.edits)
        assertEquals(1, snap.inPlace)
        assertEquals(2, snap.spillNext)
        assertTrue(snap.maxSpan >= 1)
        assertTrue(snap.avgPages > 0.0)
        assertEquals(1, snap.invalidatedKeys)

        val empty = DirtyStats.EMPTY
        assertEquals(0, empty.edits)
        assertEquals(0, empty.invalid)
        assertEquals(0, empty.clamped)
        assertEquals(0, empty.reversed)
        assertEquals(0, empty.inPlace)
        assertEquals(0, empty.spillNext)
        assertEquals(0, empty.allPages)
        assertEquals(0, empty.noPages)
        assertEquals(0, empty.assumed)
        assertEquals(0, empty.merged)
        assertEquals(0, empty.nearMerge)
        assertEquals(0, empty.contained)
        assertEquals(0, empty.noKeys)
        assertEquals(0, empty.mostlyInvalid)
        assertEquals(0, empty.maxSpan)
        assertEquals(0, empty.invalidatedKeys)
        assertEquals(0.0, empty.avgPages, 0.0)
    }
}
