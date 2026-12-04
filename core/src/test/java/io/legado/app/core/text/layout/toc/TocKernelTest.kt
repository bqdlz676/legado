package io.legado.app.core.text.layout.toc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录版式内核单测：逐级缩进、级别钳制、引导点占余量 / 退化空格、页码右对齐、
 * 前缀不压缩进、折行对齐、条目不跨页下推、超页高拆分标记、空目录兜底、统计一致。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class TocKernelTest {

    private val indent = TocIndent(charWidth = 10, stepsPerLevel = 1)
    private val dots = LeaderDots(dotWidth = 6, dotSpacing = 4)

    /** ① 逐级缩进递增：首级 0，二级 +1 字宽，三级再 +1 字宽。 */
    @Test
    fun `indent grows level by level`() {
        val r1 = indent.indentOf(1)
        val r2 = indent.indentOf(2)
        val r3 = indent.indentOf(3)
        assertEquals(0, r1.indent)
        assertEquals(10, r2.indent)
        assertEquals(20, r3.indent)
        assertTrue(r2.indent > r1.indent)
        assertTrue(r3.indent > r2.indent)
    }

    /** ② 级别越界钳制并标记：0 / 负数钳到 1，4 以上钳到 3，正常级别不标 clamped。 */
    @Test
    fun `out of range level clamps and flags`() {
        val low = indent.indentOf(0)
        assertEquals(1, low.level)
        assertTrue(low.clamped)
        assertEquals(0, low.indent)

        val high = indent.indentOf(5)
        assertEquals(3, high.level)
        assertTrue(high.clamped)
        assertEquals(20, high.indent)

        val neg = indent.indentOf(-2)
        assertEquals(1, neg.level)
        assertTrue(neg.clamped)

        val ok = indent.indentOf(2)
        assertFalse(ok.clamped)

        // 条目侧同样钳制：原始级别留痕，归一化级别进缩进与统计。
        val entry = TocEntry(4, "标题", 1)
        assertEquals(3, entry.level)
        assertTrue(entry.clamped)
    }

    /** ③ 引导点占满余量：12 个点正好占满 116px 余量，再多点一个放不进，零头在半点宽内。 */
    @Test
    fun `leader dots fill remainder within half dot width`() {
        // 余量 = 196 − 60（题宽）− 20（页码宽）= 116
        val layout = dots.layout(titleWidth = 60, pageWidth = 20, contentWidth = 196)
        assertEquals(12, layout.dots)
        assertEquals(116, layout.dotRunWidth)
        // 13 个点占宽 = 13·6 + 12·4 = 126 > 116，故 12 为最大可放量。
        val thirteenWidth = 13 * 6 + 12 * 4
        assertTrue(thirteenWidth > layout.gapWidth)
        val unused = layout.gapWidth - layout.dotRunWidth - layout.trailWidth
        assertEquals(0, unused)
        assertTrue(layout.gapWidth - layout.dotRunWidth <= 0.5 * 6)
        assertFalse(layout.noDots)
    }

    /** ④ 余量不足一个点宽：点数为 0，退化为空格间隙并标 noDots。 */
    @Test
    fun `insufficient remainder degrades to no dots`() {
        // 余量 = 200 − 180 − 15 = 5 < 点宽 6
        val layout = dots.layout(titleWidth = 180, pageWidth = 15, contentWidth = 200)
        assertEquals(0, layout.dots)
        assertTrue(layout.noDots)
        assertEquals(5, layout.trailWidth)
        assertEquals(0, layout.dotRunWidth)
    }

    /** ⑤ 页码右对齐到版心右缘：页码左缘 = 版心宽 − 页码宽，右缘贴版心右缘。 */
    @Test
    fun `page number right aligned to content edge`() {
        val layout = dots.layout(titleWidth = 60, pageWidth = 20, contentWidth = 200)
        assertEquals(180, layout.pageLeft)
        assertEquals(200, layout.pageLeft + 20)
    }

    /** ⑥ 首行含 lead 前缀：前缀自缩进处起排，不压缩进区，也不顶到页码。 */
    @Test
    fun `lead prefix sits after indent and clears page number`() {
        val spec = TocSpec(contentWidth = 160, lineHeight = 20, charWidth = 10)
        val pager = TocPager(spec)
        val entry = TocEntry(rawLevel = 2, title = "桃园三结义", pageOrdinal = 1, lead = "第一回")
        val result = pager.layout(listOf(entry))
        val line = result.entries.first().lines.first()
        val expectedIndent = indent.indentOf(2).indent
        assertEquals(expectedIndent, line.x)
        assertTrue(line.text.startsWith("第一回"))
        // 文本右缘 = 缩进 + 9 字宽（前缀 + 空格 + 标题），仍在页码左缘之前。
        val textRight = line.x + line.text.length * spec.charWidth
        assertTrue(textRight <= 160 - 10)
    }

    /** ⑦ 标题折行：第二行与首行标题起点同缩进，不顶格。 */
    @Test
    fun `wrapped second line aligns to title start`() {
        val spec = TocSpec(contentWidth = 120, lineHeight = 20, charWidth = 10)
        val pager = TocPager(spec)
        val title = "秋风萧瑟天气凉草木摇落露为霜"
        val result = pager.layout(listOf(TocEntry(1, title, 1)))
        val lines = result.entries.first().lines
        assertTrue(lines.size >= 2)
        assertEquals(lines.first().x, lines[1].x)
        assertTrue(lines[1].wrapped)
        assertFalse(lines[1].carriesPage)
    }

    /** ⑧ 条目不跨页：整条放不下当前页即整条下推，两条各占一页，无拆分标记。 */
    @Test
    fun `entry never split and pushed whole to next page`() {
        val spec = TocSpec(contentWidth = 120, lineHeight = 20, charWidth = 10)
        val pager = TocPager(spec)
        val entries = listOf(TocEntry(1, "甲篇", 1), TocEntry(1, "乙篇", 2))
        val layout = pager.layout(entries)
        val result = pager.paginate(layout, pageHeight = 20)
        assertEquals(2, result.pageCount)
        assertEquals(1, result.pages[0].lines.size)
        assertEquals(1, result.pages[1].lines.size)
        assertTrue(result.pages.flatMap { it.splitEntries }.isEmpty())
        assertFalse(layout.entries.any { it.entrySplit })
    }

    /** ⑨ 单条超页高：降级允许跨页拆分，条目上标 entrySplit，页上记拆分序号。 */
    @Test
    fun `oversize entry degrades to split and flagged`() {
        val spec = TocSpec(contentWidth = 120, lineHeight = 20, charWidth = 10)
        val pager = TocPager(spec)
        val layout = pager.layout(listOf(TocEntry(1, "甲".repeat(50), 1)))
        val result = pager.paginate(layout, pageHeight = 30)
        assertTrue(result.pageCount >= 2)
        assertTrue(layout.entries.first().entrySplit)
        assertTrue(result.pages.any { it.splitEntries.contains(0) })
    }

    /** ⑩ 空目录：不抛异常，零页、统计全零。 */
    @Test
    fun `empty catalog yields zero pages and zero stats`() {
        val pager = TocPager(TocSpec(contentWidth = 120))
        val layout = pager.layout(emptyList())
        val result = pager.paginate(layout, pageHeight = 20)
        assertEquals(0, result.pageCount)
        assertEquals(0, layout.lineCount)
        assertEquals(TocStats.Empty, TocStats.of(layout))
    }

    /** ⑪ 统计与输入一致：级别计数、折行条目数与手数一致；低点 / 拆分标记同样计入。 */
    @Test
    fun `stats match input entries`() {
        val spec = TocSpec(contentWidth = 120, lineHeight = 20, charWidth = 10)
        val pager = TocPager(spec)
        val raw = listOf(
            TocEntry(1, "卷首", 1, lead = "卷上"),
            TocEntry(2, "秋风萧瑟天气凉草木摇落露为霜", 2),
            TocEntry(3, "小节", 3),
        )
        val layout = pager.layout(raw)
        val stats = TocStats.of(layout)
        assertEquals(3, stats.entryCount)
        assertEquals(1, stats.levelCounts[1])
        assertEquals(1, stats.levelCounts[2])
        assertEquals(1, stats.levelCounts[3])
        assertEquals(1, stats.wrappedEntryCount)

        // 低点与拆分标记在排版条目上置位后，统计同样如实汇总。
        val hand = TocLayoutResult(
            spec,
            listOf(
                TocEntryLayout(raw[0], layout.entries[0].lines, 1, noDots = true),
                TocEntryLayout(raw[1], layout.entries[1].lines, 2, noDots = false, entrySplit = true),
            ),
        )
        val handStats = TocStats.of(hand)
        assertEquals(2, handStats.entryCount)
        assertEquals(1, handStats.lowDotEntryCount)
        assertEquals(1, handStats.entrySplitCount)
    }
}
