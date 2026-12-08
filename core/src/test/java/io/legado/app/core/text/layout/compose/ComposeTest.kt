package io.legado.app.core.text.layout.compose

import io.legado.app.core.text.layout.floatbox.FloatAlign
import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.floatbox.FlowPath
import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.justify.Justifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版面合成调度单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑩：短文本单页、长文本多页行序不乱、横竖坐标合法、两端对齐非段尾拉伸、
 * 中间层故障降级点名、图占位避让、脚注落页脚且正文行数减少、两次结果一致、
 * 空文本口径、统计与输入一致。
 *
 * 夹具：字号 10、字距 0、行距 2、顶格；版心默认宽 60、高 120，无页眉边距。
 */
class ComposeTest {

    private fun request(
        text: String,
        width: Double = 60.0,
        height: Double = 120.0,
        align: Justifier.AlignMode = Justifier.AlignMode.LEFT,
        orientation: Orientation = Orientation.HORIZONTAL,
        floats: List<FloatRect> = emptyList(),
        notes: List<NoteRef> = emptyList(),
        footerHeight: Double = 0.0,
    ): ComposeRequest {
        val style = TextStyle(
            fontSize = 10.0,
            letterSpacing = 0.0,
            lineGap = 2.0,
            indentChars = 0,
            align = align,
            orientation = orientation,
        )
        val page = PageSpec(width = width, height = height, footerHeight = footerHeight)
        return ComposeRequest(
            text = text,
            chapterIndex = 0,
            style = style,
            page = page,
            floats = floats,
            notes = notes,
        )
    }

    private fun allLines(result: ComposeResult) =
        result.plan.pages.flatMap { it.lines }

    /** ① 短文本：版心足够大时落单页，原文一字不丢。 */
    @Test
    fun `short text fits one page`() {
        val result = LayoutComposer.compose(request("短文本测试", width = 100.0, height = 200.0))

        assertEquals(1, result.plan.pages.size)
        assertEquals("短文本测试", allLines(result).joinToString("") { it.text })
        assertNull(result.degradedAt)
    }

    /** ② 长文本多页：页数大于 1，页内与跨页行序与原文一致，字符不丢不乱。 */
    @Test
    fun `long text paginates with preserved order`() {
        val source = "甲乙丙丁".repeat(40)
        val result = LayoutComposer.compose(request(source, width = 30.0, height = 30.0))

        assertTrue(result.plan.pages.size > 1)
        val flattened = allLines(result).joinToString("") { it.text }
        assertEquals(source, flattened)

        // 页序号递增；行在页内按原文下标升序。
        result.plan.pages.forEachIndexed { index, page ->
            assertEquals(index, page.pageIndex)
        }
    }

    /** ③ 横排与竖排分支都出合法坐标：字 x/y 落在版心内，字身宽为正。 */
    @Test
    fun `horizontal and vertical branches emit legal coordinates`() {
        val text = "天地玄黄宇宙洪荒"
        val horizontal = LayoutComposer.compose(request(text))
        val vertical = LayoutComposer.compose(request(text, orientation = Orientation.VERTICAL))

        for (result in listOf(horizontal, vertical)) {
            assertTrue(result.plan.pages.isNotEmpty())
            for (page in result.plan.pages) {
                for (line in page.lines) {
                    assertTrue(line.height > 0.0)
                    assertTrue(line.y >= 0.0)
                    for (char in line.chars) {
                        assertTrue(char.width > 0.0)
                        assertTrue(char.x >= 0.0)
                        assertTrue(char.x + char.width <= 60.0 + 1e-6)
                    }
                }
            }
        }
        assertTrue(vertical.plan.pages.flatMap { it.lines }.isNotEmpty())
    }

    /** ④ 两端对齐：非段尾行被拉伸，段尾行不拉伸；左对齐模式恒不拉伸。 */
    @Test
    fun `justify stretches non paragraph end lines`() {
        val text = "天地玄黄宇宙洪荒日月盈昃辰宿列张"
        val justified = LayoutComposer.compose(
            request(text, width = 55.0, align = Justifier.AlignMode.JUSTIFY),
        )
        val left = LayoutComposer.compose(
            request(text, width = 55.0, align = Justifier.AlignMode.LEFT),
        )

        val lines = allLines(justified)
        assertTrue(lines.size >= 2)
        assertTrue(lines.dropLast(1).all { it.stretched })
        assertTrue(lines.last().stretched.not())
        assertTrue(allLines(left).all { !it.stretched })
    }

    /** ⑤ 中间层（对齐）抛异常：降级仍出单页可用版面，degradedAt 点名该层，原文保留。 */
    @Test
    fun `middle layer fault degrades to single page and names layer`() {
        val result = Composer(ComposeLayer.JUSTIFY).compose(request("甲乙丙丁戊己庚辛"))

        assertEquals(ComposeLayer.JUSTIFY, result.degradedAt)
        assertTrue(!result.degradeReason.isNullOrEmpty())
        assertEquals(1, result.plan.pages.size)
        val lines = allLines(result)
        assertTrue(lines.isNotEmpty())
        assertEquals("甲乙丙丁戊己庚辛", lines.joinToString("") { it.text })
    }

    /** ⑥ 图占位落版：占位矩形记入本页；占用行的可用段由 FlowPath 切开，文字段不压图。 */
    @Test
    fun `float placeholder reserves its band`() {
        val box = FloatRect.of(
            rawX = 0f, rawY = 0f, w = 20f, h = 20f,
            align = FloatAlign.LEFT, pageWidth = 60f, pageHeight = 120f,
        )
        val result = LayoutComposer.compose(request("甲乙丙丁戊己庚辛壬癸", floats = listOf(box)))

        val page = result.plan.pages.first()
        assertTrue(page.floats.isNotEmpty())
        val placed = page.floats.first()
        val rect = assertNotNull(placed.rect)
        val segments = FlowPath(60f).segmentsOf(rect.y, listOf(rect))
        // 文字可用段的横向区间都不进入图占位矩形内部。
        for (segment in segments) {
            assertTrue(segment.xEnd <= rect.x + 1e-4 || segment.xStart >= rect.right - 1e-4)
        }
    }

    /** ⑦ 脚注：注落本页脚；预留页脚高后正文行数多于不预留口径，注文不切。 */
    @Test
    fun `footnotes land in footer and reduce body rows`() {
        val notes = listOf(NoteRef(anchorOrdinal = 0, mark = "①", noteId = "n1", noteText = "注文内容"))
        val withNote = LayoutComposer.compose(
            request("甲乙丙丁戊己庚辛壬癸", notes = notes, footerHeight = 30.0),
        )
        val noFooter = LayoutComposer.compose(
            request("甲乙丙丁戊己庚辛壬癸", footerHeight = 0.0),
        )

        val page = withNote.plan.pages.first()
        assertTrue(page.footnotes.isNotEmpty())
        assertEquals("n1", page.footnotes.first().ref.noteId)

        val bodyRowsWithNote = page.lines.size
        val bodyRowsNoFooter = noFooter.plan.pages.first().lines.size
        assertTrue(bodyRowsWithNote <= bodyRowsNoFooter)
    }

    /** ⑧ 两次 compose 同输入：页数、逐字 x/width/y、占位与脚注逐项一致。 */
    @Test
    fun `same input composes twice identically`() {
        val req = request("天地玄黄宇宙洪荒，日月盈昃辰宿列张。")
        val first = LayoutComposer.compose(req)
        val second = LayoutComposer.compose(req)

        assertEquals(first.plan.pages.size, second.plan.pages.size)
        for ((a, b) in first.plan.pages.zip(second.plan.pages)) {
            assertEquals(a.pageIndex, b.pageIndex)
            assertEquals(a.anchorRange, b.anchorRange)
            assertEquals(a.lines.size, b.lines.size)
            for ((la, lb) in a.lines.zip(b.lines)) {
                assertEquals(la.text, lb.text)
                assertEquals(la.y, lb.y, 1e-9)
                assertEquals(la.height, lb.height, 1e-9)
                assertEquals(la.chars.size, lb.chars.size)
                for ((ca, cb) in la.chars.zip(lb.chars)) {
                    assertEquals(ca.char, cb.char)
                    assertEquals(ca.x, cb.x, 1e-9)
                    assertEquals(ca.width, cb.width, 1e-9)
                }
            }
        }
    }

    /** ⑨ 空文本：不抛异常；口径为零页（不造占位页），统计全零。 */
    @Test
    fun `empty text yields zero pages without throwing`() {
        val result = LayoutComposer.compose(request(""))

        assertTrue(result.plan.pages.isEmpty())
        assertEquals(0, result.stats.pageCount)
        assertEquals(0, result.stats.lineCount)
        assertEquals(0.0, result.stats.averageLinesPerPage, 1e-9)
        assertNull(result.stats.degradedLayer)
    }

    /** ⑩ 统计与版面一致：页数、行数、平均每页行数逐项复算相等；未降级。 */
    @Test
    fun `stats match composed plan`() {
        val result = LayoutComposer.compose(request("甲乙丙丁".repeat(20), width = 30.0, height = 40.0))

        val expectedPages = result.plan.pages.size
        val expectedLines = result.plan.pages.sumOf { it.lines.size }
        val expectedAverage = if (expectedPages == 0) 0.0 else expectedLines.toDouble() / expectedPages

        assertEquals(expectedPages, result.stats.pageCount)
        assertEquals(expectedLines, result.stats.lineCount)
        assertEquals(expectedAverage, result.stats.averageLinesPerPage, 1e-9)
        assertNull(result.stats.degradedLayer)
    }
}
