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
 * 选区来源桥纯 JVM 单测：标题字 / 空白 / 换行 的「引擎字符流下标 ↔ 正文下标」换算。
 *
 * 对照《行为规格-选中段来源.md》§2 下标对齐、§3 字位表、§4 空态；断点来源见
 * `vertical/VerticalPaginator.kt:84-121`（流下标去空白、标题在前）与
 * `data/entities/BookHighlight.kt:86-95`（高亮用正文下标）。
 */
class InkSelectionSourceTest {

    private val bodyText = "子曰学而\n时习之"
    private val stream = InkSelectionSource.of("第一章", bodyText)

    /** 造一页：cell 顺序与流下标一一对应（0..cellCount-1），几何按 1em 见方排布。 */
    private fun pageOf(stream: InkSelectionSource.BodyStream, pageIndex: Int = 0): VerticalPage {
        val cells = (0 until stream.cellCount).map { offset ->
            CharCell(
                char = 'x',
                offset = offset,
                x = offset * 10f,
                y = 100f,
                width = 10f,
                height = 10f,
            )
        }
        return VerticalPage(
            columns = listOf(Column(cells = cells, left = 0f, top = 100f)),
            pageIndex = pageIndex,
            progress = 0f,
        )
    }

    @Test
    fun `标题字占流下标但不映射正文下标`() {
        assertEquals(3, stream.titleCellCount)
        assertEquals(10, stream.cellCount)
        assertTrue(stream.isTitle(0))
        assertTrue(stream.isTitle(2))
        assertFalse(stream.isTitle(3))
        assertEquals(-1, stream.bodyIndexOf(0))
        assertEquals(-1, stream.bodyIndexOf(2))
        assertEquals(0, stream.bodyIndexOf(3))
    }

    @Test
    fun `正文下标跳过换行靶位对齐流下标`() {
        // 正文 "子曰学而\n时习之"：0子 1曰 2学 3而 4\n 5时 6习 7之
        // 流 3..9 依次对应正文 0,1,2,3,5,6,7（换行不占靶位）
        assertEquals(1, stream.bodyIndexOf(4))
        assertEquals(3, stream.bodyIndexOf(6))
        assertEquals(7, stream.bodyIndexOf(9))
        assertEquals(-1, stream.bodyIndexOf(-1))
        assertEquals(-1, stream.bodyIndexOf(10))
        assertEquals(10, stream.cellCount)
    }

    @Test
    fun `段落表按正文坐标切段且跳过空段`() {
        assertEquals(
            listOf(
                InkSelectionSource.BodyParagraph(0, 4),
                InkSelectionSource.BodyParagraph(5, 8),
            ),
            stream.paragraphs,
        )
    }

    @Test
    fun `正文下标反查流下标跳过换行`() {
        assertEquals(3, stream.streamOfBody(0))
        // body 4 是换行（无字位），反查落到其后首个字位 body 5 → 流 7
        assertEquals(7, stream.streamOfBody(4))
        assertEquals(9, stream.streamOfBody(7))
        assertEquals(-1, stream.streamOfBody(8))
        assertEquals(-1, stream.streamOfBody(-1))
    }

    @Test
    fun `摘录跨段保留换行`() {
        assertEquals("子曰学而\n时习", stream.excerpt(0, 7))
        assertEquals("", stream.excerpt(3, 3))
        // 越界夹取不抛
        assertEquals(bodyText, stream.excerpt(-5, 999))
    }

    @Test
    fun `字位表偏移换成正文下标并带段界`() {
        val slots = InkSelectionSource.glyphsOf(pageOf(stream), stream)
        assertEquals(listOf(0, 1, 2, 3, 5, 6, 7), slots.map { it.offset })
        assertTrue(slots.all { !it.isTitle })
        assertTrue(slots.take(4).all { it.paragraphStart == 0 && it.paragraphEnd == 4 })
        assertTrue(slots.drop(4).all { it.paragraphStart == 5 && it.paragraphEnd == 8 })
    }

    @Test
    fun `字位矩形按正文下标回算`() {
        val page = pageOf(stream)
        val box = InkSelectionSource.boxOfBody(page, stream, 5)
        requireNotNull(box)
        // body 5 对应流下标 7 → 第 7 个 cell 的方框
        assertEquals(70f, box.left, 0.001f)
        assertEquals(80f, box.right, 0.001f)
        assertEquals(100f, box.top, 0.001f)
        assertEquals(110f, box.bottom, 0.001f)
        assertNull(InkSelectionSource.boxOfBody(null, stream, 5))
        assertNull(InkSelectionSource.boxOfBody(page, null, 5))
    }

    @Test
    fun `当前页正文区间只覆盖本页字位`() {
        val page = pageOf(stream)
        val range = InkSelectionSource.pageBodyRange(page, stream)
        requireNotNull(range)
        assertEquals(0, range.first)
        assertEquals(7, range.last)
        assertNull(InkSelectionSource.pageBodyRange(null, stream))
    }

    @Test
    fun `空章与纯空白章不产字位`() {
        val empty = InkSelectionSource.of(null, "")
        assertTrue(empty.isEmpty)
        assertEquals(0, empty.titleCellCount)
        assertTrue(empty.paragraphs.isEmpty())
        assertTrue(InkSelectionSource.glyphsOf(pageOf(empty), empty).isEmpty())
        assertNull(InkSelectionSource.pageBodyRange(pageOf(empty), empty))

        val blank = InkSelectionSource.of("标题", "\n\n   \n")
        assertTrue(blank.paragraphs.isEmpty())
        assertEquals(2, blank.cellCount)
        val slots = InkSelectionSource.glyphsOf(pageOf(blank), blank)
        assertTrue(slots.isEmpty())
        assertNull(blank.paragraphAt(0))
    }

    @Test
    fun `无标题时首字即正文首字`() {
        val noTitle = InkSelectionSource.of(null, "甲乙丙")
        assertEquals(0, noTitle.titleCellCount)
        assertEquals(0, noTitle.bodyIndexOf(0))
        assertEquals(2, noTitle.bodyIndexOf(2))
    }
}
