package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.vertical.CharCell
import io.legado.app.ui.book.read.vertical.Column
import io.legado.app.ui.book.read.vertical.VerticalPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkSelectionSource] 边界 / 守卫纯 JVM 单测（W5-A）。
 *
 * 本批不重复 happy path，专门钉死七类边界：空与退化、null 与越界下标、标题隔离、
 * 逐行字框（新能力）、章末夹取、含端 ↔ 不含端往返恒等、空白靶位不撑框。
 * 被测件为纯函数桥，输入手工构造最小 [VerticalPage] / [Column] / [CharCell]，
 * 不触 `InkSelectionHost`（其依赖 `ReadBook` / Android，写不出纯 JVM 测试）。
 */
class InkSelectionBoundsTest {

    private fun cell(char: Char, offset: Int, x: Float, y: Float, width: Float = 10f, height: Float = 10f) =
        CharCell(char = char, offset = offset, x = x, y = y, width = width, height = height)

    private fun singleColumnPage(cells: List<CharCell>, pageIndex: Int = 0): VerticalPage =
        VerticalPage(
            columns = listOf(Column(cells = cells, left = 0f, top = 0f)),
            pageIndex = pageIndex,
            progress = 0f,
        )

    // ------------------------------------------------------------------
    // 1. 空与退化
    // ------------------------------------------------------------------

    @Test
    fun `空正文：字位表 区间 逐行框全空`() {
        val stream = InkSelectionSource.of(null, "")
        val page = singleColumnPage(emptyList())

        assertTrue(stream.isEmpty)
        assertTrue(InkSelectionSource.glyphsOf(page, stream).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(page, stream))
        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 0, 1).isEmpty())
    }

    @Test
    fun `只有换行：折叠后无任何字位`() {
        val stream = InkSelectionSource.of(null, "\n")

        assertTrue(stream.isEmpty)
        assertTrue(stream.paragraphs.isEmpty())
        val page = singleColumnPage(emptyList())
        assertTrue(InkSelectionSource.glyphsOf(page, stream).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(page, stream))
        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 0, 1).isEmpty())
    }

    @Test
    fun `只有标题无正文：标题字位不产生可选槽`() {
        val stream = InkSelectionSource.of("第一章", "")
        val page = singleColumnPage(
            cells = listOf(
                cell('第', 0, 0f, 0f, 10f, 10f),
                cell('一', 1, 0f, 10f, 10f, 10f),
                cell('章', 2, 0f, 20f, 10f, 10f),
            ),
        )

        assertEquals(3, stream.titleCellCount)
        assertEquals(3, stream.cellCount)
        assertTrue(InkSelectionSource.glyphsOf(page, stream).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(page, stream))
        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 0, 3).isEmpty())
    }

    @Test
    fun `正文全为空白：段落表与字位表均空`() {
        val stream = InkSelectionSource.of(null, "   \t　\n ")
        val page = singleColumnPage(emptyList())

        assertTrue(stream.paragraphs.isEmpty())
        assertTrue(InkSelectionSource.glyphsOf(page, stream).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(page, stream))
        assertTrue(InkSelectionSource.lineRectsOf(page, stream, 0, 1).isEmpty())
    }

    @Test
    fun `toExclusive 空正文不炸且两端夹到 0`() {
        val draft = InkSelectionDraft(
            start = InkSelectionAnchor(-5, 0),
            end = InkSelectionAnchor(99, 0),
            level = InkSelectionLevel.GLYPH,
            selectedText = "",
        )

        val out = InkSelectionSource.toExclusive(draft, "")
        assertEquals(0, out.start.offset)
        assertEquals(0, out.end.offset)
        assertEquals("", out.selectedText)
    }

    // ------------------------------------------------------------------
    // 2. 越界（null 入参 / 负下标 / 超尾下标）
    // ------------------------------------------------------------------

    @Test
    fun `null 页与 null 流一律落空表或 null`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁")
        val page = singleColumnPage(
            cells = (0 until 4).map { offset -> cell('x', offset, offset * 10f, 0f) },
        )

        assertTrue(InkSelectionSource.glyphsOf(null, stream).isEmpty())
        assertTrue(InkSelectionSource.glyphsOf(page, null).isEmpty())
        assertTrue(InkSelectionSource.lineRectsOf(null, stream, 0, 1).isEmpty())
        assertTrue(InkSelectionSource.lineRectsOf(page, null, 0, 1).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(null, stream))
        assertNull(InkSelectionSource.pageBodyRange(page, null))
    }

    @Test
    fun `boxOfBody 负下标就近首字且不抛`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁")
        val page = singleColumnPage(
            cells = (0 until 4).map { offset -> cell('x', offset, offset * 10f, 0f) },
        )

        // 前提：四格正文非空，负下标就近首字必有字位；requireNotNull 给可读失败信息，比 !! 报错可定位。
        val box = requireNotNull(InkSelectionSource.boxOfBody(page, stream, -1)) { "负下标就近首字应命中首字位" }
        assertEquals(0f, box.left, 0.001f)
        assertEquals(10f, box.right, 0.001f)
    }

    @Test
    fun `boxOfBody 超尾下标就近末字且不抛`() {
        val bodyText = "甲乙丙丁"
        val stream = InkSelectionSource.of(null, bodyText)
        val page = singleColumnPage(
            cells = (0 until 4).map { offset -> cell('x', offset, offset * 10f, 0f) },
        )

        // 前提：四格正文非空，超尾下标就近末字必有字位；requireNotNull 给可读失败信息。
        val box = requireNotNull(InkSelectionSource.boxOfBody(page, stream, bodyText.length + 5)) { "超尾下标就近末字应命中末字位" }
        assertEquals(30f, box.left, 0.001f)
        assertEquals(40f, box.right, 0.001f)
    }

    @Test
    fun `boxOfBody 空页无正文字位返回 null`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁")
        val emptyPage = singleColumnPage(emptyList())

        assertNull(InkSelectionSource.boxOfBody(emptyPage, stream, 0))
    }

    // ------------------------------------------------------------------
    // 3. 标题隔离
    // ------------------------------------------------------------------

    @Test
    fun `标题流下标映射正文下标为 -1`() {
        val stream = InkSelectionSource.of("第一章", "甲乙丙")

        assertTrue(stream.isTitle(0))
        assertTrue(stream.isTitle(2))
        assertFalse(stream.isTitle(3))
        assertEquals(-1, stream.bodyIndexOf(0))
        assertEquals(-1, stream.bodyIndexOf(2))
        assertEquals(0, stream.bodyIndexOf(3))
    }

    @Test
    fun `glyphsOf 不产出标题槽且槽偏移均为正文下标`() {
        val stream = InkSelectionSource.of("第一章", "甲乙丙")
        val page = singleColumnPage(
            cells = (0 until stream.cellCount).map { offset -> cell('x', offset, offset * 10f, 0f) },
        )

        val slots = InkSelectionSource.glyphsOf(page, stream)
        assertEquals(listOf(0, 1, 2), slots.map { it.offset })
        assertTrue(slots.all { !it.isTitle })
        assertTrue(slots.all { it.offset >= 0 })
    }

    // ------------------------------------------------------------------
    // 4. 逐行字框（本批新能力）：一页 3 列、每列 3 字
    // ------------------------------------------------------------------

    /** 正文 9 字无标题；列 A=0,1,2；列 B=3,4,5；列 C=6,7,8，字框 20×30。 */
    private fun threeColumnPage(): VerticalPage {
        val columnA = Column(
            cells = listOf(
                cell('甲', 0, 100f, 0f, 20f, 30f),
                cell('乙', 1, 100f, 30f, 20f, 30f),
                cell('丙', 2, 100f, 60f, 20f, 30f),
            ),
            left = 100f,
            top = 0f,
        )
        val columnB = Column(
            cells = listOf(
                cell('丁', 3, 70f, 0f, 20f, 30f),
                cell('戊', 4, 70f, 30f, 20f, 30f),
                cell('己', 5, 70f, 60f, 20f, 30f),
            ),
            left = 70f,
            top = 0f,
        )
        val columnC = Column(
            cells = listOf(
                cell('庚', 6, 40f, 0f, 20f, 30f),
                cell('辛', 7, 40f, 30f, 20f, 30f),
                cell('壬', 8, 40f, 60f, 20f, 30f),
            ),
            left = 40f,
            top = 0f,
        )
        return VerticalPage(columns = listOf(columnA, columnB, columnC), pageIndex = 0, progress = 0f)
    }

    @Test
    fun `逐行框：选中中间一列只回该列三字并集框`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val rects = InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 3, 6)

        assertEquals(1, rects.size)
        val box = rects.first()
        assertEquals(70f, box.left, 0.001f)
        assertEquals(0f, box.top, 0.001f)
        assertEquals(90f, box.right, 0.001f)
        assertEquals(90f, box.bottom, 0.001f)
    }

    @Test
    fun `逐行框：跨两列回两个各自并集框`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")
        val rects = InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 0, 6)

        assertEquals(2, rects.size)
        val first = rects[0]
        assertEquals(100f, first.left, 0.001f)
        assertEquals(120f, first.right, 0.001f)
        assertEquals(0f, first.top, 0.001f)
        assertEquals(90f, first.bottom, 0.001f)
        val second = rects[1]
        assertEquals(70f, second.left, 0.001f)
        assertEquals(90f, second.right, 0.001f)
    }

    @Test
    fun `逐行框：空区间 start 等于 end 返回空表`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")

        assertTrue(InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 3, 3).isEmpty())
    }

    @Test
    fun `逐行框：区间全落在页外返回空表`() {
        val stream = InkSelectionSource.of(null, "甲乙丙丁戊己庚辛壬")

        assertTrue(InkSelectionSource.lineRectsOf(threeColumnPage(), stream, 9, 10).isEmpty())
    }

    // ------------------------------------------------------------------
    // 5. 章末夹取
    // ------------------------------------------------------------------

    @Test
    fun `toExclusive 终点超长度夹到 length 且摘录等于尾部切片`() {
        val bodyText = "甲乙丙丁"
        val raw = InkSelectionDraft(
            start = InkSelectionAnchor(1, 0),
            end = InkSelectionAnchor(99, 0),
            level = InkSelectionLevel.GLYPH,
            selectedText = "",
        )

        val exclusive = InkSelectionSource.toExclusive(raw, bodyText)
        assertEquals(1, exclusive.start.offset)
        assertEquals(4, exclusive.end.offset)
        assertEquals("乙丙丁", exclusive.selectedText)
        assertEquals(bodyText.substring(1, 4), exclusive.selectedText)
    }

    // ------------------------------------------------------------------
    // 6. 往返恒等
    // ------------------------------------------------------------------

    @Test
    fun `开区间草稿经归一化夹取与含端回退往返`() {
        val bodyText = "子曰学而时习之"
        // 核心件产出的已是开区间 [start, end)：toExclusive 只夹进正文长度并重取摘录，
        // 不再做含端 → 不含端的 +1 换算；toInclusive 回含端时 end = 开区间末位 - 1。
        val draft = InkSelectionDraft(
            start = InkSelectionAnchor(2, 0),
            end = InkSelectionAnchor(4, 0),
            level = InkSelectionLevel.WORD,
            selectedText = "",
        )

        val exclusive = InkSelectionSource.toExclusive(draft, bodyText)
        assertEquals(2, exclusive.start.offset)
        assertEquals(4, exclusive.end.offset)
        assertEquals(exclusive.end.offset - exclusive.start.offset, exclusive.selectedText.length)

        val back = InkSelectionSource.toInclusive(exclusive)
        assertEquals(2, back.start.offset)
        assertEquals(3, back.end.offset)
        assertEquals(0, back.start.pageIndex)
        assertEquals(0, back.end.pageIndex)
    }

    // ------------------------------------------------------------------
    // 7. 空白靶位（全角空格 / 制表位）
    // ------------------------------------------------------------------

    @Test
    fun `空白靶位不产额外框也不把框扩到空白处`() {
        // 甲(0) 　(1) 乙(2) \t(3) 丙(4)：空白不占流下标
        val stream = InkSelectionSource.of(null, "甲　乙\t丙")
        val page = singleColumnPage(
            cells = listOf(
                cell('甲', 0, 0f, 0f, 20f, 30f),
                cell('乙', 1, 0f, 30f, 20f, 30f),
                cell('丙', 2, 0f, 60f, 20f, 30f),
            ),
        )

        val slots = InkSelectionSource.glyphsOf(page, stream)
        assertEquals(listOf(0, 2, 4), slots.map { it.offset })

        val rects = InkSelectionSource.lineRectsOf(page, stream, 0, 5)
        assertEquals(1, rects.size)
        val box = rects.first()
        assertEquals(0f, box.left, 0.001f)
        assertEquals(0f, box.top, 0.001f)
        assertEquals(20f, box.right, 0.001f)
        assertEquals(90f, box.bottom, 0.001f)
    }
}
