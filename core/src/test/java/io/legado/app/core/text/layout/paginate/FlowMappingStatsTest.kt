package io.legado.app.core.text.layout.paginate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行页映射与统计单测：互逆含端点、progressOf 首末、空输入不抛、统计与逐页独立复算一致。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class FlowMappingStatsTest {

    /** 夹具：23 行等行高，可用高 100，每页 10 行，共 3 页。 */
    private fun fixture(): PaginationResult {
        val lines = List(23) { idx ->
            PagedLine(text = "L$idx", height = 10, isParagraphStart = true, keepWithNext = false)
        }
        val input = PagedInput(lines = lines, pageSize = 100)
        return Paginator().paginate(input)
    }

    /** ⑨ 互逆含端点：任一序号落页后，页首行反查回同页；首序号落首页、末序号落末页。 */
    @Test
    fun `mapping inverse including endpoints`() {
        val result = fixture()
        val mapping = result.mapping()

        assertEquals(0, mapping.ordinalToPage(0))
        assertEquals(2, mapping.ordinalToPage(22))
        assertEquals(0, mapping.pageToFirstLine(0))
        assertEquals(20, mapping.pageToFirstLine(2))

        for (ordinal in 0 until result.lineCount) {
            val page = mapping.ordinalToPage(ordinal)
            assertTrue(page != null)
            val first = mapping.pageToFirstLine(page!!)
            assertTrue(first != null)
            assertTrue(first!! <= ordinal)
            assertEquals(page, mapping.ordinalToPage(first))
        }

        // 越界返 null，不夹到首末页。
        assertNull(mapping.ordinalToPage(-1))
        assertNull(mapping.ordinalToPage(23))
        assertNull(mapping.pageToFirstLine(-1))
        assertNull(mapping.pageToFirstLine(3))
    }

    /** ⑩ progressOf：首行 0.0、末行 1.0，内部值落在 (0,1)；空输入 0.0。 */
    @Test
    fun `progressOf is zero at first and one at last`() {
        val result = fixture()
        val mapping = result.mapping()

        assertEquals(0.0, mapping.progressOf(0), 1e-9)
        assertEquals(1.0, mapping.progressOf(22), 1e-9)
        for (ordinal in 1 until 22) {
            val p = mapping.progressOf(ordinal)
            assertTrue(p > 0.0 && p < 1.0)
        }

        val emptyInput = PagedInput(lines = emptyList(), pageSize = 100)
        val emptyMapping = Paginator().paginate(emptyInput).mapping()
        assertEquals(0.0, emptyMapping.progressOf(0), 1e-9)
    }

    /** ⑪ 空输入不抛：零页、零统计；映射查不到返 null，进度 0.0，不造占位页。 */
    @Test
    fun `empty input does not throw`() {
        val result = Paginator().paginate(PagedInput(lines = emptyList(), pageSize = 100))

        assertEquals(0, result.pageCount)
        assertEquals(0, result.lineCount)

        val stats = result.stats()
        assertEquals(0, stats.pageCount)
        assertEquals(0, stats.oversizePageCount)
        assertEquals(0, stats.totalLines)
        assertEquals(0.0, stats.averageLinesPerPage, 1e-9)
        assertEquals(0, stats.fullestPageSlack)

        val mapping = result.mapping()
        assertNull(mapping.ordinalToPage(0))
        assertNull(mapping.pageToFirstLine(0))
        assertEquals(0.0, mapping.progressOf(0), 1e-9)
    }

    /** ⑫ 统计一致：页数/超页高数/平均行/最满页余量与逐页独立复算逐项相等。 */
    @Test
    fun `stats match independent per-page computation`() {
        // 行高表含一条超页高（120 > 100），其余两行一组。
        val lines = listOf(20, 120, 30, 30, 20).mapIndexed { idx, h ->
            PagedLine(text = "L$idx", height = h, isParagraphStart = true, keepWithNext = false)
        }
        val result = Paginator().paginate(PagedInput(lines = lines, pageSize = 100))
        val stats = result.stats()

        assertEquals(result.pageCount, stats.pageCount)
        assertEquals(result.lineCount, stats.totalLines)

        val expectedOversize = result.pages.count { it.oversize }
        assertEquals(expectedOversize, stats.oversizePageCount)

        val expectedAverage = result.lineCount.toDouble() / result.pageCount
        assertEquals(expectedAverage, stats.averageLinesPerPage, 1e-9)

        val expectedSlack = result.pages.minOf { 100 - it.occupiedHeight }
        assertEquals(expectedSlack, stats.fullestPageSlack)

        // 超页高页余量为负，最满页即该页。
        assertEquals(-20, stats.fullestPageSlack)
    }
}
