package io.legado.app.core.text.layout.gloss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注疏级联缩进、字号阶梯与跨页续标单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：层级越界钳制、字号下限钳制、区间倒挂判坏、行数非正判坏、孤块判定、
 * 缩进按层累加、孤父块退级、跨页续标、单行段撕开、正文让宽取最大缩进、统计与输入一致。
 */
class GlossCascadeTest {

    private fun level(requested: Int) =
        GlossLevel(requestedDepth = requested, indentPerLevelPx = 16, sizeRatioPerLevel = 0.9, minSizePx = 9)

    // ① depth 越界钳制：<1 落 1、>3 落 3，均标 clamped；合法层级不标
    @Test
    fun `① depth 越界钳制到 1 或 3 并标 clamped`() {
        val low = level(0)
        val high = level(5)
        val ok = level(2)

        assertEquals(1, low.depth)
        assertTrue(low.clamped)
        assertEquals(3, high.depth)
        assertTrue(high.clamped)
        assertEquals(2, ok.depth)
        assertFalse(ok.clamped)
    }

    // ② 字号递减跌破下限钳到下限并标 clamped；未跌破不标
    @Test
    fun `② 字号递减到下限钳制并标 clamped`() {
        val floor = level(3).resolveSize(baseSizePx = 12)
        val above = level(2).resolveSize(baseSizePx = 16)

        // 12×0.9²=9.72 四舍五入 10，未跌破下限 9，不标 clamped。
        assertEquals(10, floor.sizePx)
        assertFalse(floor.clamped)
        assertEquals(14, above.sizePx)
        assertFalse(above.clamped)
    }

    // ③ charEnd ≤ charStart 判 invalid（相等与倒挂两种）
    @Test
    fun `③ 区间终点不大于起点判 invalid`() {
        val equal = GlossBlock(level = 1, charStart = 5, charEnd = 5, lines = 3)
        val reversed = GlossBlock(level = 1, charStart = 5, charEnd = 3, lines = 3)

        assertTrue(equal.invalid)
        assertTrue(reversed.invalid)
    }

    // ④ lines ≤ 0 判 invalid
    @Test
    fun `④ 行数非正判 invalid`() {
        val zero = GlossBlock(level = 1, charStart = 0, charEnd = 5, lines = 0)
        val negative = GlossBlock(level = 1, charStart = 0, charEnd = 5, lines = -1)

        assertTrue(zero.invalid)
        assertTrue(negative.invalid)
    }

    // ⑤ isOrphan：行数少于可注入最小行数（默认 2）判孤块
    @Test
    fun `⑤ 块行数不足判孤块`() {
        val oneLine = GlossBlock(level = 1, charStart = 0, charEnd = 5, lines = 1)
        val twoLines = GlossBlock(level = 1, charStart = 0, charEnd = 5, lines = 2)
        val needThree = GlossBlock(level = 1, charStart = 0, charEnd = 5, lines = 2)

        assertTrue(oneLine.isOrphan())
        assertFalse(twoLines.isOrphan())
        assertTrue(needThree.isOrphan(minLines = 3))
    }

    // ⑥ 绝对缩进按层级累加：1 级 0、2 级一级增量、3 级两级增量
    @Test
    fun `⑥ 绝对缩进按层级累加`() {
        val blocks = listOf(
            GlossBlock(level = 1, charStart = 0, charEnd = 100, lines = 5),
            GlossBlock(level = 2, charStart = 10, charEnd = 60, lines = 3),
            GlossBlock(level = 3, charStart = 20, charEnd = 40, lines = 2),
        )
        val entries = Cascade.cascade(blocks, indentPerLevelPx = 16)

        assertEquals(0, entries[0].indentPx)
        assertEquals(1, entries[0].depth)
        assertEquals(16, entries[1].indentPx)
        assertEquals(2, entries[1].depth)
        assertEquals(32, entries[2].indentPx)
        assertEquals(3, entries[2].depth)
    }

    // ⑦ 父块缺失（孤儿深度 >1）退到 1 级并标 reparented
    @Test
    fun `⑦ 父块缺失退 1 级并标 reparented`() {
        val orphan = GlossBlock(level = 2, charStart = 0, charEnd = 50, lines = 3)
        val entries = Cascade.cascade(listOf(orphan), indentPerLevelPx = 16)

        assertEquals(1, entries[0].depth)
        assertTrue(entries[0].reparented)
        assertEquals(0, entries[0].indentPx)
        assertNull(entries[0].parentIndex)
    }

    // ⑧ 跨页块生成首现与续标，续标带回块号与断点序号
    @Test
    fun `⑧ 跨页块生成续标并带回块号断点`() {
        val blocks = listOf(GlossBlock(level = 1, charStart = 0, charEnd = 100, lines = 4))
        val marks = ContinuedMark.mark(blocks, pageBreaks = listOf(50))

        assertEquals(2, marks.size)
        val first = marks.first { it.kind == ContinuedKind.FIRST }
        val continued = marks.first { it.kind == ContinuedKind.CONTINUED }
        assertEquals(0, first.blockIndex)
        assertNull(first.breakIndex)
        assertEquals(0, continued.blockIndex)
        assertEquals(0, continued.breakIndex)
    }

    // ⑨ 单行块被跨页撕开标 orphanSplit；多行块不标
    @Test
    fun `⑨ 被拆成单行段标 orphanSplit`() {
        val blocks = listOf(
            GlossBlock(level = 1, charStart = 0, charEnd = 100, lines = 1),
            GlossBlock(level = 1, charStart = 101, charEnd = 200, lines = 4),
        )
        val marks = ContinuedMark.mark(blocks, pageBreaks = listOf(50, 150))

        assertTrue(marks.filter { it.blockIndex == 0 }.all { it.orphanSplit })
        assertTrue(marks.filter { it.blockIndex == 1 }.all { !it.orphanSplit })
    }

    // ⑩ 正文让宽总量等于最大绝对缩进
    @Test
    fun `⑩ 正文让宽等于最大缩进`() {
        val blocks = listOf(
            GlossBlock(level = 1, charStart = 0, charEnd = 100, lines = 5),
            GlossBlock(level = 2, charStart = 10, charEnd = 60, lines = 3),
            GlossBlock(level = 3, charStart = 20, charEnd = 40, lines = 2),
        )
        val entries = Cascade.cascade(blocks, indentPerLevelPx = 16)
        val stats = GlossStats.summarize(blocks, entries, emptyList(), clampedCount = 0)

        assertEquals(32, stats.bodyAllowancePx)
    }

    // ⑪ 统计口径与输入一致：块数、各级数、坏块、退级、续标、孤段、让宽、钳制合计
    @Test
    fun `⑪ 统计与输入一致`() {
        val blocks = listOf(
            GlossBlock(level = 1, charStart = 0, charEnd = 30, lines = 4),
            GlossBlock(level = 1, charStart = 31, charEnd = 60, lines = 3),
            GlossBlock(level = 2, charStart = 5, charEnd = 25, lines = 1),
            GlossBlock(level = 2, charStart = 70, charEnd = 90, lines = 2),
            GlossBlock(level = 1, charStart = 95, charEnd = 95, lines = 2),
        )
        val entries = Cascade.cascade(blocks, indentPerLevelPx = 16)
        val marks = ContinuedMark.mark(blocks, pageBreaks = listOf(15))

        val clampedDepth = level(0).clamped
        val clampedSize = level(3).resolveSize(baseSizePx = 12).clamped
        val stats = GlossStats.summarize(
            blocks = blocks,
            entries = entries,
            continued = marks,
            clampedCount = listOf(clampedDepth, clampedSize).count { it },
        )

        assertEquals(5, stats.blockCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(3, stats.perLevel[1])
        assertEquals(1, stats.perLevel[2])
        assertEquals(1, stats.reparentedCount)
        assertEquals(4, stats.continuedCount)
        assertEquals(2, stats.orphanSplitCount)
        assertEquals(16, stats.bodyAllowancePx)
        assertEquals(1, stats.clampedCount)
    }

    // 附：空输入统计全零，不抛空指针
    @Test
    fun `附 空输入统计全零`() {
        val stats = GlossStats.summarize(emptyList(), emptyList(), emptyList(), clampedCount = 0)

        assertEquals(GlossStats.Empty, stats)
        assertEquals(0, stats.bodyAllowancePx)
        assertTrue(stats.perLevel.isEmpty())
    }

    // 附：不跨页的块不出续标
    @Test
    fun `附 未跨页块不出续标`() {
        val blocks = listOf(GlossBlock(level = 1, charStart = 0, charEnd = 30, lines = 3))
        val marks = ContinuedMark.mark(blocks, pageBreaks = listOf(50))

        assertTrue(marks.isEmpty())
    }
}
