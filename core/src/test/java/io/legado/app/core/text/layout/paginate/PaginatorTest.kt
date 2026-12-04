package io.legado.app.core.text.layout.paginate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分页规则单测：等行高页数、页眉页脚占位、keepWithNext 同页、余量下推、超页高独占、
 * 两次一致、章节归属、行距入账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class PaginatorTest {

    /** 夹具：按行高表造输入；其余绑定/章节标记按需注入。 */
    private fun makeInput(
        heights: List<Int>,
        pageSize: Int = 100,
        lineGap: Int = 0,
        headerHeight: Int = 0,
        footerHeight: Int = 0,
        keepWithNext: Set<Int> = emptySet(),
        chapters: Map<Int, Int> = emptyMap(),
    ): PagedInput {
        val lines = heights.mapIndexed { idx, h ->
            PagedLine(
                text = "L$idx",
                height = h,
                isParagraphStart = true,
                keepWithNext = idx in keepWithNext,
                chapterIndex = chapters[idx],
            )
        }
        return PagedInput(
            lines = lines,
            pageSize = pageSize,
            headerHeight = headerHeight,
            footerHeight = footerHeight,
            lineGap = lineGap,
        )
    }

    /** ① 等行高：可用高 100、行高 10，每页 10 行；100 行切 10 页，序号连续不缺漏。 */
    @Test
    fun `equal line heights split into expected page count`() {
        val result = Paginator().paginate(makeInput(List(100) { 10 }))

        assertEquals(10, result.pageCount)
        result.pages.forEachIndexed { index, box ->
            assertEquals(10, box.lineCount)
            assertEquals(10 * index, box.firstLineOrdinal)
            assertEquals(10 * index + 9, box.lastLineOrdinal)
        }
        assertEquals(0, result.pages.first().firstLineOrdinal)
        assertEquals(99, result.pages.last().lastLineOrdinal)
    }

    /** ② 页眉页脚占位：可用高扣掉常驻带，每页容量下降；同行列页数多于无带版。 */
    @Test
    fun `header and footer bands reserve space`() {
        val banded = Paginator().paginate(
            makeInput(List(20) { 10 }, headerHeight = 20, footerHeight = 15),
        )
        val plain = Paginator().paginate(makeInput(List(20) { 10 }))

        // 带版可用高 65，每行 10：每页 6 行（60），7 行（70）放不下。
        assertEquals(4, banded.pageCount)
        banded.pages.forEach { assertTrue(it.lineCount <= 6) }
        // 无带版可用高 100：每页 10 行，20 行切 2 页。
        assertEquals(2, plain.pageCount)
    }

    /** ③ keepWithNext：锚行与跟随行同页；锚行不被留在上一页与跟随行分离。 */
    @Test
    fun `keepWithNext anchor and follower land on same page`() {
        // 可用高 60、行高 30：每页两行；锚行为序号 1，跟随行为序号 2。
        val result = Paginator().paginate(
            makeInput(List(4) { 30 }, pageSize = 60, keepWithNext = setOf(1)),
        )

        assertEquals(3, result.pageCount)
        assertEquals(listOf("L0"), result.pages[0].lines.map { it.text })
        val anchorPage = result.pages[1]
        assertEquals(1, anchorPage.firstLineOrdinal)
        assertEquals(2, anchorPage.lastLineOrdinal)
        assertTrue(anchorPage.lines.any { it.text == "L1" })
        assertTrue(anchorPage.lines.any { it.text == "L2" })
        assertEquals(listOf("L3"), result.pages[2].lines.map { it.text })
    }

    /** ④ 余量不足一行：剩余 10 容不下下一行（行高 30），下推次页，不留半行缝。 */
    @Test
    fun `insufficient footer margin pushes next line to next page`() {
        val result = Paginator().paginate(makeInput(List(4) { 30 }))

        assertEquals(2, result.pageCount)
        val first = result.pages[0]
        assertEquals(3, first.lineCount)
        assertEquals(100 - first.occupiedHeight, 10) // 余量 10 < 行高 30
        assertEquals(1, result.pages[1].lineCount)
    }

    /** ⑤ 超页高行：单行高过可用高，独占一页并标 oversize，不并其他行。 */
    @Test
    fun `oversize line takes its own page and is marked`() {
        val result = Paginator().paginate(makeInput(listOf(20, 120, 20)))

        assertEquals(3, result.pageCount)
        assertTrue(!result.pages[0].oversize)
        val oversizeBox = result.pages[1]
        assertTrue(oversizeBox.oversize)
        assertEquals(1, oversizeBox.lineCount)
        assertEquals(120, oversizeBox.yEnd)
        assertTrue(!result.pages[2].oversize)
        assertEquals(1, result.stats().oversizePageCount)
    }

    /** ⑥ 两次分页一致：同输入重复落版，页序号区间、行高、占用高、标记逐项相同。 */
    @Test
    fun `two pagination runs produce identical layout`() {
        val heights = listOf(20, 30, 20, 40, 20, 30)
        val first = Paginator().paginate(makeInput(heights))
        val second = Paginator().paginate(makeInput(heights))

        assertEquals(first.pageCount, second.pageCount)
        first.pages.zip(second.pages).forEach { (a, b) ->
            assertEquals(a.firstLineOrdinal, b.firstLineOrdinal)
            assertEquals(a.lastLineOrdinal, b.lastLineOrdinal)
            assertEquals(a.yEnd, b.yEnd)
            assertEquals(a.oversize, b.oversize)
            assertEquals(a.lines.map { it.height }, b.lines.map { it.height })
        }
    }

    /** ⑦ 章节归属：每页章节取首行章节；跨章页不拆分，留首章。 */
    @Test
    fun `chapter index follows first line of page`() {
        val result = Paginator().paginate(
            makeInput(
                heights = List(4) { 30 },
                chapters = mapOf(0 to 7, 1 to 7, 2 to 9, 3 to 9),
            ),
        )

        assertEquals(7, result.pages.first().chapterIndex)
        assertEquals(9, result.pages.last().chapterIndex)
        result.pages.forEach { box ->
            assertEquals(box.lines.first().chapterIndex, box.chapterIndex)
        }
    }

    /** ⑧ 行距入账：相邻行间加 lineGap；满页占用含行距，余量只算未用高。 */
    @Test
    fun `lineGap adds to occupied height`() {
        // 行高 20、行距 10：首行 20，此后每行 +30；三行占 80，第四行 110 放不下。
        val result = Paginator().paginate(makeInput(List(7) { 20 }, lineGap = 10))

        assertEquals(3, result.pageCount)
        val full = result.pages[0]
        assertEquals(80, full.occupiedHeight)
        assertEquals(3, full.lineCount)
        assertEquals(20, 100 - full.occupiedHeight)
        assertEquals(1, result.pages[2].lineCount)
    }
}
