package io.legado.app.core.text.layout.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选区命中内核单测：命中置信度、行最近邻、选区归一化、词界扩选、手柄吸附钳制、
 * 跨行跨页统计。纯 JVM 夹具，不读资产、不联网、不引用 core 任何兄弟包。
 */
class SelectionKernelTest {

    // —— 夹具：三行两页横排几何，字宽 40、行高 40，行缝 10。 ——

    private fun horizontalGrid(): HitGrid {
        val line0 = LineFrame(
            lineOrdinal = 0, pageOrdinal = 0, top = 0f, bottom = 40f,
            cells = listOf(
                box(0, 0, 0, 0, 0f, 0f, 40f, 40f, "春"),
                box(1, 0, 0, 0, 40f, 0f, 80f, 40f, "风"),
                box(2, 0, 0, 0, 80f, 0f, 120f, 40f, "得"),
                box(3, 0, 0, 0, 120f, 0f, 160f, 40f, "意"),
            ),
        )
        val line1 = LineFrame(
            lineOrdinal = 1, pageOrdinal = 0, top = 50f, bottom = 90f,
            cells = listOf(
                box(4, 1, 0, 0, 0f, 50f, 40f, 90f, "东"),
                box(5, 1, 0, 0, 40f, 50f, 80f, 90f, "山"),
            ),
        )
        val line2 = LineFrame(
            lineOrdinal = 2, pageOrdinal = 1, top = 100f, bottom = 140f,
            cells = listOf(
                box(6, 2, 1, 0, 0f, 100f, 40f, 140f, "西"),
            ),
        )
        return HitGrid(listOf(line0, line1, line2))
    }

    private fun box(
        ordinal: Int, line: Int, page: Int, col: Int,
        left: Float, top: Float, right: Float, bottom: Float, char: String,
    ) = CharBox(ordinal, line, page, col, left, top, right, bottom, char)

    private fun tok(
        ordinal: Int, char: String, line: Int, col: Int, kind: TokenKind,
    ) = BoundaryToken(ordinal, char, line, col, kind)

    /** ① 字内命中：压在字身矩形内，置信度 1.0、inside 为真。 */
    @Test
    fun `hit inside glyph has full confidence`() {
        val hit = horizontalGrid().hitTest(20f, 20f)
        assertEquals(0, hit.ordinal)
        assertEquals(0, hit.lineOrdinal)
        assertEquals(0, hit.pageOrdinal)
        assertTrue(hit.inside)
        assertEquals(1.0f, hit.confidence, 1e-6f)
    }

    /** ② 行间命中：落点在行缝里，取纵向缺口更小的最近邻行，置信度衰减但不归零。 */
    @Test
    fun `hit between lines picks nearest line`() {
        val hit = horizontalGrid().hitTest(20f, 44f)
        assertEquals(0, hit.lineOrdinal)
        assertEquals(0, hit.ordinal)
        assertFalse(hit.inside)
        assertTrue(hit.confidence > 0f && hit.confidence < 1.0f)
    }

    /** ③ 起止颠倒：normalize 后自动换位，lo / hi 归一。 */
    @Test
    fun `reversed range normalizes by swapping ends`() {
        val range = SelectRange(7, 2).normalize()
        assertEquals(2, range.lo)
        assertEquals(7, range.hi)
        assertEquals(2, range.startOrdinal)
        assertEquals(7, range.endOrdinal)
    }

    /** ④ 空选区：两端序号相等 isEmpty 为真；一字长选区不为空。 */
    @Test
    fun `empty range reports isEmpty`() {
        assertTrue(SelectRange(3, 3).isEmpty)
        assertFalse(SelectRange(3, 4).isEmpty)
        assertTrue(SelectRange.EMPTY.isEmpty)
    }

    /** ⑤ 中文双击扩选：连续汉字成串，虚词表命中的单字自成边界不并入。 */
    @Test
    fun `cjk double tap expands to word with stopword boundary`() {
        val tokens = listOf(
            tok(0, "山", 0, 0, TokenKind.CJK),
            tok(1, "色", 0, 0, TokenKind.CJK),
            tok(2, "空", 0, 0, TokenKind.CJK),
            tok(3, "蒙", 0, 0, TokenKind.CJK),
            tok(4, "亦", 0, 0, TokenKind.CJK),
            tok(5, "奇", 0, 0, TokenKind.CJK),
        )
        val boundary = WordBoundary(tokens, stopwords = setOf("亦"))

        val span = boundary.wordSpanAt(2)
        assertEquals(0, span.first)
        assertEquals(3, span.last)

        // 落点本身是虚词：只选单字，不向外并。
        val stop = boundary.wordSpanAt(4)
        assertEquals(4, stop.first)
        assertEquals(4, stop.last)
    }

    /** ⑥ 西文双击扩选：字母数字连续段成词，空格与标点断开。 */
    @Test
    fun `western double tap expands to space boundary`() {
        val tokens = listOf(
            tok(0, "h", 0, 0, TokenKind.LATIN),
            tok(1, "e", 0, 0, TokenKind.LATIN),
            tok(2, "l", 0, 0, TokenKind.LATIN),
            tok(3, "l", 0, 0, TokenKind.LATIN),
            tok(4, "o", 0, 0, TokenKind.LATIN),
            tok(5, " ", 0, 0, TokenKind.WHITESPACE),
            tok(6, "w", 0, 0, TokenKind.LATIN),
            tok(7, "o", 0, 0, TokenKind.LATIN),
            tok(8, "r", 0, 0, TokenKind.LATIN),
            tok(9, "l", 0, 0, TokenKind.LATIN),
            tok(10, "d", 0, 0, TokenKind.LATIN),
        )
        val boundary = WordBoundary(tokens)

        assertEquals(0..4, boundary.wordSpanAt(1))
        assertEquals(6..10, boundary.wordSpanAt(7))
    }

    /** ⑦ 竖排扩选：沿列序上下走，跨列即断，不并入相邻列。 */
    @Test
    fun `vertical expansion follows column order`() {
        val tokens = listOf(
            tok(0, "山", 0, 0, TokenKind.CJK),
            tok(1, "花", 0, 0, TokenKind.CJK),
            tok(2, "红", 0, 0, TokenKind.CJK),
            tok(3, "江", 0, 1, TokenKind.CJK),
            tok(4, "水", 0, 1, TokenKind.CJK),
            tok(5, "绿", 0, 1, TokenKind.CJK),
        )
        val boundary = WordBoundary(tokens, vertical = true)

        val span = boundary.wordSpanAt(1)
        assertEquals(0, span.first)
        assertEquals(2, span.last)
        assertFalse(span.contains(3))
    }

    /** ⑧ 手柄吸附：字外触点吸到最近邻字边界并标 snapped；字内直取对齐边界、不纠正。 */
    @Test
    fun `handle snaps to glyph edge with snapped marker`() {
        val grid = horizontalGrid()
        val snap = HandleSnap(grid)

        // 行缝触点：衰减命中首字，起始端吸字左沿，标记吸附纠正。
        val start = snap.snapHit(20f, 44f, HandleSide.START)
        assertEquals(0, start.ordinal)
        assertTrue(start.snapped)
        assertEquals(0f, start.x, 1e-6f)
        assertEquals(20f, start.y, 1e-6f)

        // 字内触点：结束端吸字右沿，inside 直取不标纠正。
        val end = snap.snapHit(60f, 20f, HandleSide.END)
        assertEquals(1, end.ordinal)
        assertFalse(end.snapped)
        assertEquals(80f, end.x, 1e-6f)
        assertEquals(20f, end.y, 1e-6f)
    }

    /** ⑨ 落点越行范围：钳到首 / 末字符，atFirst / atLast 置位并标 snapped。 */
    @Test
    fun `out-of-range ordinal clamps to first and last char`() {
        val snap = HandleSnap(horizontalGrid())

        val beforeFirst = snap.snap(-10, HandleSide.START)
        assertEquals(0, beforeFirst.ordinal)
        assertTrue(beforeFirst.snapped)
        assertTrue(beforeFirst.atFirst)
        assertFalse(beforeFirst.atLast)

        val afterLast = snap.snap(99, HandleSide.END)
        assertEquals(6, afterLast.ordinal)
        assertTrue(afterLast.snapped)
        assertTrue(afterLast.atLast)
        assertFalse(afterLast.atFirst)
    }

    /** ⑩ 跨行 / 跨页选区：按两端端点所属行、页分别计数；空选区不计。 */
    @Test
    fun `cross-line and cross-page selections are counted`() {
        val stats = SelectionStats()

        val acrossLine = SelectRange(0, 5)
        stats.recordSelection(acrossLine, startLine = 0, endLine = 1, startPage = 0, endPage = 0)

        val acrossPage = SelectRange(5, 6)
        stats.recordSelection(acrossPage, startLine = 1, endLine = 2, startPage = 0, endPage = 1)

        stats.recordSelection(SelectRange(2, 2), startLine = 0, endLine = 2, startPage = 0, endPage = 1)

        val snap = stats.snapshot()
        assertEquals(2, snap.crossLineSelections)
        assertEquals(1, snap.crossPageSelections)
    }

    /** ⑪ 统计与输入一致：按命中 / 吸附 / 选区序列回放，快照与独立复算逐项相等。 */
    @Test
    fun `stats match recorded operation sequence`() {
        val stats = SelectionStats()

        stats.recordHit()
        stats.recordHit()
        stats.recordHit()
        stats.recordSnap()
        stats.recordSnap()
        stats.recordSelection(SelectRange(0, 3), 0, 0, 0, 0)
        stats.recordSelection(SelectRange(3, 6), 0, 1, 0, 1)

        val snapshot = stats.snapshot()
        assertEquals(3, snapshot.hits)
        assertEquals(2, snapshot.snaps)
        assertEquals(1, snapshot.crossLineSelections)
        assertEquals(1, snapshot.crossPageSelections)
    }

    /** 附：词界并入选区取并集，不向内收缩已选内容。 */
    @Test
    fun `expand to word unions without shrinking selection`() {
        val range = SelectRange(1, 2)
        val expanded = range.expandToWord(wordFirst = 6, wordLast = 10)
        assertEquals(1, expanded.lo)
        assertEquals(11, expanded.hi)
    }

    /** 附：空网格命中不抛异常，返回 ordinal=-1 零置信结果。 */
    @Test
    fun `empty grid hit returns zero confidence`() {
        val hit = HitGrid(emptyList()).hitTest(10f, 10f)
        assertEquals(-1, hit.ordinal)
        assertFalse(hit.inside)
        assertEquals(0f, hit.confidence, 1e-6f)
    }

    /** 附：标点自成单点边界，不并入相邻词。 */
    @Test
    fun `punctuation stands alone as boundary`() {
        val tokens = listOf(
            tok(0, "a", 0, 0, TokenKind.LATIN),
            tok(1, "，", 0, 0, TokenKind.PUNCTUATION),
            tok(2, "b", 0, 0, TokenKind.LATIN),
        )
        val boundary = WordBoundary(tokens)
        assertEquals(1..1, boundary.wordSpanAt(1))
        assertEquals(0..0, boundary.wordSpanAt(0))
        assertEquals(2..2, boundary.wordSpanAt(2))
    }
}
