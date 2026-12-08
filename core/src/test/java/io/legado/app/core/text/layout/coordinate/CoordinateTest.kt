package io.legado.app.core.text.layout.coordinate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字符坐标系与跨包自洽检查单测（纯 JVM，只用 org.junit）。
 *
 * 夹具段长表：第 0 章两段 3、2 字，第 1 章一段 4 字，全书 9 字；
 * 全局序 0-2 属 (0,0)，3-4 属 (0,1)，5-8 属 (1,0)。
 * 每条用例标注改坏哪条生产规则会让它红。
 */
class CoordinateTest {

    private val table = SegmentTable(listOf(listOf(3, 2), listOf(4)))

    /** 全局序号夹具字坐标。 */
    private fun ord(g: Int): Ordinal = Ordinal.fromGlobal(table, g)

    /** 半开区间尾端夹具：等于总字数时取末段段长哨兵。 */
    private fun endOrdinal(g: Int): Ordinal {
        if (g == table.totalChars) {
            val lastCh = table.chapters.lastIndex
            val lastP = table.chapters[lastCh].lastIndex
            return Ordinal(lastCh, lastP, table.chapters[lastCh][lastP])
        }
        return ord(g)
    }

    private fun span(g0: Int, g1: Int) = SpanRange(endOrdinal(g0), endOrdinal(g1))

    /** ① 三段式与全局互转往返一致：全局 → 三段 → 全局不得漂移。 */
    @Test
    fun `three segment and global round trip agree`() {
        // 改坏：段长前缀和漏算上一段长度，或反查回退一段 → 本用例红。
        assertEquals(Ordinal(0, 1, 1), ord(4))
        assertEquals(4, Ordinal(0, 1, 1).toGlobal(table))
        assertEquals(Ordinal(1, 0, 2), ord(7))
        assertEquals(7, Ordinal(1, 0, 2).toGlobal(table))
    }

    /** ② 越界钳制并标 clamped：负序、超尾序、非法段全部钳到合法边界且带位。 */
    @Test
    fun `out of range clamps and marks clamped`() {
        // 改坏：越界不钳制直接返边界外值，或钳了不置 clamped → 本用例红。
        val low = Ordinal.fromGlobal(table, -1)
        assertTrue(low.clamped)
        assertEquals(Ordinal(0, 0, 0, clamped = true), low)

        val high = Ordinal.fromGlobal(table, table.totalChars)
        assertTrue(high.clamped)
        assertEquals(Ordinal(1, 0, 3, clamped = true), high)

        val far = Ordinal.fromGlobal(table, 100)
        assertTrue(far.clamped)

        val norm = Ordinal(5, 9, 9).normalized(table)
        assertTrue(norm.clamped)
        assertEquals(1, norm.chapter)
        assertEquals(0, norm.paragraph)
        assertTrue(norm.charInParagraph in 0..4)
    }

    /** ③ 区间含首不含尾：首字在区间内，尾字（下一段首字）不在。 */
    @Test
    fun `span contains head but not tail half open`() {
        // 改坏：尾端按闭区间判等，把 end 字也算进来 → 本用例红。
        val r = span(0, 3)
        assertFalse(r.isEmpty(table))
        assertTrue(r.contains(ord(0), table))
        assertTrue(r.contains(ord(2), table))
        assertFalse(r.contains(ord(3), table))
    }

    /** ④ 重叠判定与合并：真重叠检出，首尾相接不叠；并集取最左最右。 */
    @Test
    fun `overlap detection and merge`() {
        // 改坏：相接判成重叠，或并集起点 / 终点取反 → 本用例红。
        assertTrue(span(0, 3).overlaps(span(1, 5), table))
        assertFalse(span(0, 3).overlaps(span(3, 5), table))

        val merged = span(0, 3).merge(span(1, 5), table)
        assertEquals(0, merged.start.toGlobal(table))
        assertEquals(5, merged.end.toGlobal(table))
    }

    /** ⑤ 起止颠倒自动换位并标 swapped：构造后 start ≤ end，标记如实。 */
    @Test
    fun `swapped endpoints auto reorder and flag`() {
        // 改坏：颠倒不换位，或换位不置 swapped → 本用例红。
        val r = SpanRange.of(ord(4), ord(1))
        assertTrue(r.swapped)
        assertEquals(ord(1), r.start)
        assertEquals(ord(4), r.end)
    }

    /** ⑥ 页行表互转正确：字 → 页行 → 行首字；查不到返 null 不猜。 */
    @Test
    fun `page line table round trip ordinal to locator`() {
        // 改坏：命中错行，或落空时就近补一行 → 本用例红。
        val pageTable = PageLineTable(
            listOf(
                PageLineTable.Entry(0, 0, span(0, 3)),
                PageLineTable.Entry(0, 1, span(3, 5)),
                PageLineTable.Entry(1, 0, span(5, 9)),
            ),
        )
        val loc = assertNotNull(PageLocator.fromOrdinal(ord(4), pageTable, table))
        assertEquals(0, loc.pageOrdinal)
        assertEquals(1, loc.lineInPage)
        assertEquals(ord(3), loc.toOrdinal())

        assertNull(PageLocator.fromOrdinal(Ordinal(9, 9, 9), pageTable, table))
        val entry = assertNotNull(pageTable.entry(0, 1))
        assertEquals(0, entry.pageOrdinal)
    }

    /** ⑦ 三组映射一致时 ok：锚点段式相符、区间相接不丢不叠、总字数守恒。 */
    @Test
    fun `three consistent sources report ok`() {
        // 改坏：一致输入被误报问题，或对账口径漏一组来源 → 本用例红。
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "pagination",
                anchors = listOf(
                    ConsistencyCheck.AnchorEntry("page-0", ord(0)),
                    ConsistencyCheck.AnchorEntry("page-1", ord(5)),
                ),
                spans = listOf(span(0, 5), span(5, 9)),
            ),
            ConsistencyCheck.SourceMapping(
                name = "align",
                anchors = listOf(
                    ConsistencyCheck.AnchorEntry("line-0", ord(0)),
                    ConsistencyCheck.AnchorEntry("line-1", ord(3)),
                    ConsistencyCheck.AnchorEntry("line-2", ord(5)),
                ),
            ),
            ConsistencyCheck.SourceMapping(
                name = "note",
                anchors = listOf(ConsistencyCheck.AnchorEntry("note-1", ord(4))),
            ),
        )
        val report = ConsistencyCheck.check(sources, table)
        assertTrue(report.ok)
        assertTrue(report.issues.isEmpty())
        assertEquals(8, report.checkedItems)
    }

    /** ⑧ 段不一致被检出：同一 ref 两来源记成不同三段式，记 SEGMENT_MISMATCH。 */
    @Test
    fun `segment mismatch detected`() {
        // 改坏：同 ref 段式不符被当成两条独立锚点放行 → 本用例红。
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "align",
                anchors = listOf(ConsistencyCheck.AnchorEntry("line-1", ord(3))),
            ),
            ConsistencyCheck.SourceMapping(
                name = "note",
                anchors = listOf(ConsistencyCheck.AnchorEntry("line-1", ord(4))),
            ),
        )
        val report = ConsistencyCheck.check(sources, table)
        assertFalse(report.ok)
        assertTrue(report.issues.any { it.kind == ConsistencyCheck.Kind.SEGMENT_MISMATCH })
    }

    /** ⑨ 区间重叠被检出：两段在全局 [2,3) 交叠，记 OVERLAP。 */
    @Test
    fun `overlapping spans detected`() {
        // 改坏：重叠区间被判成相接或并集 → 本用例红。
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "pagination",
                spans = listOf(span(0, 3), span(2, 5)),
            ),
        )
        val report = ConsistencyCheck.check(sources, table)
        assertFalse(report.ok)
        assertTrue(report.issues.any { it.kind == ConsistencyCheck.Kind.OVERLAP })
    }

    /** ⑩ 总字数不守恒被检出：并集只覆盖 7 字，表内总字数 9，记 TOTAL_MISMATCH。 */
    @Test
    fun `non conserved total detected`() {
        // 改坏：覆盖字数与总字数不等仍判守恒 → 本用例红。
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "pagination",
                spans = listOf(span(0, 7)),
            ),
        )
        val report = ConsistencyCheck.check(sources, table)
        assertFalse(report.ok)
        assertTrue(report.issues.any { it.kind == ConsistencyCheck.Kind.TOTAL_MISMATCH })
    }

    /** ⑪ 统计与输入一致：回放转换 / 钳制 / 换位 / 检查项 / 问题五口径，快照逐项对账。 */
    @Test
    fun `stats reconcile with recorded input`() {
        // 改坏：计数器漏加、快照回改内部计数或口径串位 → 本用例红。
        val stats = CoordinateStats()
        repeat(3) { stats.recordConversion() }
        repeat(2) { stats.recordClamped() }
        stats.recordSwapped()
        stats.recordCheck(5)
        stats.recordIssues(2)

        val snap = stats.snapshot()
        assertEquals(3, snap.conversions)
        assertEquals(2, snap.clamped)
        assertEquals(1, snap.swapped)
        assertEquals(5, snap.checkedItems)
        assertEquals(2, snap.issues)
    }

    /** 附：检查器把核对条目数与问题数回放进统计句柄。 */
    @Test
    fun `checker feeds checked items and issues into stats`() {
        val stats = CoordinateStats()
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "pagination",
                spans = listOf(span(0, 3), span(2, 5)),
            ),
        )
        val report = ConsistencyCheck.check(sources, table, stats)
        val snap = stats.snapshot()
        assertEquals(report.checkedItems, snap.checkedItems)
        assertEquals(report.issues.size, snap.issues)
    }

    /** 附：区间之间丢字被检出：[0,3) 与 [4,7) 之间缺全局 3 这一字，记 GAP。 */
    @Test
    fun `gap between spans detected`() {
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "pagination",
                spans = listOf(span(0, 3), span(4, 7)),
            ),
        )
        val report = ConsistencyCheck.check(sources, table)
        assertTrue(report.issues.any { it.kind == ConsistencyCheck.Kind.GAP })
    }

    /** 附：越界锚点被检出并标 OUT_OF_RANGE，不混入段式不符。 */
    @Test
    fun `out of range anchor detected`() {
        val sources = listOf(
            ConsistencyCheck.SourceMapping(
                name = "note",
                anchors = listOf(ConsistencyCheck.AnchorEntry("note-1", Ordinal(9, 9, 9))),
            ),
        )
        val report = ConsistencyCheck.check(sources, table)
        assertTrue(report.issues.any { it.kind == ConsistencyCheck.Kind.OUT_OF_RANGE })
    }
}
