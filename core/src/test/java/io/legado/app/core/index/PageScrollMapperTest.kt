package io.legado.app.core.index

import io.legado.app.core.index.PageScrollState.PageScrollClampDirection
import io.legado.app.core.index.PageScrollState.PageScrollModel
import io.legado.app.core.index.PageScrollState.PageScrollRejectReason
import io.legado.app.core.index.PageScrollState.PageScrollResult
import io.legado.app.core.index.PageScrollState.PAGE_COUNT_MAX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PageScrollMapper] 滚动偏移 ↔ 页码双向换算纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：首页零偏移、整页边界、页中偏移、末页不满按剩余条目算上限、
 * 超内容高度夹取末页底、负偏移夹首页顶并标方向、页码越界拒绝回传请求页与最大页、每页高度 /
 * 每页条目数 / 总条目数非法拒绝、页数超上限拒绝、内容高度超 Int 范围拒绝、往返互逆、跨页
 * 边界互逆、幂等、大样本抽样、确定序。
 */
class PageScrollMapperTest {

    /** 常规夹具：满页高 400px、每页 20 条、共 55 条 → 3 页，内容高 1100px。 */
    private val fixture = PageScrollModel(pageHeightPx = 400, entriesPerPage = 20, totalEntries = 55)

    private fun convertedOf(result: PageScrollResult) = result as PageScrollResult.Converted

    private fun rejectedOf(result: PageScrollResult) = result as PageScrollResult.Rejected

    @Test
    fun `首页偏移零落第零页且页内偏移零`() {
        val state = convertedOf(PageScrollMapper.offsetToPage(fixture, offsetPx = 0))

        assertEquals(0, state.page)
        assertEquals(0, state.scrollOffsetPx)
        assertEquals(0, state.inPageOffsetPx)
        assertFalse(state.clamped)
        assertNull(state.direction)
    }

    @Test
    fun `整页边界偏移落下一页页内偏移零`() {
        val state = convertedOf(PageScrollMapper.offsetToPage(fixture, offsetPx = 400))

        assertEquals(1, state.page)
        assertEquals(400, state.scrollOffsetPx)
        assertEquals(0, state.inPageOffsetPx)
        assertFalse(state.clamped)
    }

    @Test
    fun `页中偏移留在首页并带页内偏移`() {
        val state = convertedOf(PageScrollMapper.offsetToPage(fixture, offsetPx = 160))

        assertEquals(0, state.page)
        assertEquals(160, state.inPageOffsetPx)
        assertFalse(state.clamped)
    }

    @Test
    fun `末页不满页内偏移上限按剩余条目折算`() {
        // 25 条 / 每页 20 条 → 2 页，末页 5 条，末页高 5×400/20=100px（不按满页 400px 算）。
        val model = PageScrollModel(pageHeightPx = 400, entriesPerPage = 20, totalEntries = 25)
        val state = convertedOf(PageScrollMapper.offsetToPage(model, offsetPx = 500))

        assertEquals(1, state.page)
        assertEquals(100, state.inPageOffsetPx)
        assertEquals(500, state.scrollOffsetPx)
        assertFalse(state.clamped)
    }

    @Test
    fun `偏移超内容高度夹取末页底并标底方向`() {
        val state = convertedOf(PageScrollMapper.offsetToPage(fixture, offsetPx = 9999))

        assertTrue(state.clamped)
        assertEquals(PageScrollClampDirection.TO_BOTTOM, state.direction)
        assertEquals(2, state.page)
        assertEquals(1100, state.scrollOffsetPx)
        assertEquals(300, state.inPageOffsetPx)
    }

    @Test
    fun `负偏移夹取首页顶并标顶方向`() {
        val state = convertedOf(PageScrollMapper.offsetToPage(fixture, offsetPx = -30))

        assertTrue(state.clamped)
        assertEquals(PageScrollClampDirection.TO_TOP, state.direction)
        assertEquals(0, state.page)
        assertEquals(0, state.scrollOffsetPx)
        assertEquals(0, state.inPageOffsetPx)
    }

    @Test
    fun `页码越界负页拒绝并回传请求页与最大页`() {
        val state = rejectedOf(PageScrollMapper.pageToOffset(fixture, page = -1))

        assertEquals(PageScrollRejectReason.PAGE_OUT_OF_BOUNDS, state.reason)
        val oob = state as PageScrollResult.PageOutOfBoundsRejected
        assertEquals(-1, oob.requestedPage)
        assertEquals(2, oob.maxPage)
        assertTrue(oob.detail.isNotBlank())
    }

    @Test
    fun `页码超末页拒绝并回传请求页与最大页`() {
        val state = rejectedOf(PageScrollMapper.pageToOffset(fixture, page = 3))

        assertEquals(PageScrollRejectReason.PAGE_OUT_OF_BOUNDS, state.reason)
        val oob = state as PageScrollResult.PageOutOfBoundsRejected
        assertEquals(3, oob.requestedPage)
        assertEquals(2, oob.maxPage)
    }

    @Test
    fun `每页高度零拒绝`() {
        val model = PageScrollModel(pageHeightPx = 0, entriesPerPage = 20, totalEntries = 55)
        val state = rejectedOf(PageScrollMapper.offsetToPage(model, offsetPx = 0))

        assertEquals(PageScrollRejectReason.PAGE_HEIGHT_NON_POSITIVE, state.reason)
        assertEquals(0, (state as PageScrollResult.PageHeightNonPositiveRejected).pageHeightPx)
    }

    @Test
    fun `每页条目数零拒绝`() {
        val model = PageScrollModel(pageHeightPx = 400, entriesPerPage = 0, totalEntries = 55)
        val state = rejectedOf(PageScrollMapper.pageToOffset(model, page = 0))

        assertEquals(PageScrollRejectReason.ENTRIES_PER_PAGE_NON_POSITIVE, state.reason)
        assertEquals(0, (state as PageScrollResult.EntriesPerPageNonPositiveRejected).entriesPerPage)
    }

    @Test
    fun `总条目数为空拒绝负数同样拒绝`() {
        val emptyModel = PageScrollModel(pageHeightPx = 400, entriesPerPage = 20, totalEntries = 0)
        val emptyState = rejectedOf(PageScrollMapper.offsetToPage(emptyModel, offsetPx = 0))
        assertEquals(PageScrollRejectReason.TOTAL_ENTRIES_EMPTY, emptyState.reason)

        val negModel = PageScrollModel(pageHeightPx = 400, entriesPerPage = 20, totalEntries = -4)
        val negState = rejectedOf(PageScrollMapper.pageToOffset(negModel, page = 0))
        assertEquals(PageScrollRejectReason.TOTAL_ENTRIES_EMPTY, negState.reason)
        assertEquals(-4, (negState as PageScrollResult.TotalEntriesEmptyRejected).totalEntries)
    }

    @Test
    fun `页数超上限拒绝并带上限值`() {
        val model = PageScrollModel(pageHeightPx = 20, entriesPerPage = 1, totalEntries = PAGE_COUNT_MAX + 5)
        val state = rejectedOf(PageScrollMapper.offsetToPage(model, offsetPx = 0))

        assertEquals(PageScrollRejectReason.PAGE_COUNT_EXCEEDS_LIMIT, state.reason)
        val over = state as PageScrollResult.PageCountExceedsLimitRejected
        assertEquals(PAGE_COUNT_MAX + 5, over.pageCount)
        assertEquals(PAGE_COUNT_MAX, over.limit)
    }

    @Test
    fun `内容高度超Int可表示范围拒绝`() {
        // 1000 页不触页数闸；单页高 300 万 px，内容高 30 亿 px 超出 Int.MAX_VALUE。
        val model = PageScrollModel(pageHeightPx = 3_000_000, entriesPerPage = 1, totalEntries = 1000)
        val state = rejectedOf(PageScrollMapper.offsetToPage(model, offsetPx = 0))

        assertEquals(PageScrollRejectReason.OFFSET_OUT_OF_RANGE, state.reason)
        val oob = state as PageScrollResult.OffsetOutOfRangeRejected
        assertTrue(oob.contentHeightPx > Int.MAX_VALUE)
    }

    @Test
    fun `页起点偏移往返互逆`() {
        for (page in 0..2) {
            val forward = convertedOf(PageScrollMapper.pageToOffset(fixture, page))
            assertEquals(page, forward.page)
            assertEquals(page * 400, forward.scrollOffsetPx)

            val back = convertedOf(PageScrollMapper.offsetToPage(fixture, forward.scrollOffsetPx))
            assertEquals(page, back.page)
            assertEquals(0, back.inPageOffsetPx)
            assertFalse(back.clamped)
        }
    }

    @Test
    fun `跨页边界偏移往返一致`() {
        val boundaries = listOf(0, 400, 800)
        for (offset in boundaries) {
            val direct = convertedOf(PageScrollMapper.offsetToPage(fixture, offset))
            val viaPage = convertedOf(PageScrollMapper.pageToOffset(fixture, direct.page))
            assertEquals(direct.page, viaPage.page)
            assertEquals(direct.scrollOffsetPx, viaPage.scrollOffsetPx)
        }
    }

    @Test
    fun `同输入两次换算幂等`() {
        val first = PageScrollMapper.offsetToPage(fixture, offsetPx = 520)
        val second = PageScrollMapper.offsetToPage(fixture, offsetPx = 520)
        assertEquals(first, second)

        val firstPage = PageScrollMapper.pageToOffset(fixture, page = 1)
        val secondPage = PageScrollMapper.pageToOffset(fixture, page = 1)
        assertEquals(firstPage, secondPage)
    }

    @Test
    fun `大样本抽样页号与分页算术一致`() {
        val sample = listOf(0, 1, 199, 200, 399, 400, 401, 799, 800, 1099, 1100)
        for (offset in sample) {
            val state = convertedOf(PageScrollMapper.offsetToPage(fixture, offset))
            val expectedPage = minOf(offset / 400, 2)
            assertEquals(expectedPage, state.page)
        }
    }

    @Test
    fun `换算结果确定且事件保序不依赖遍历序`() {
        val left = PageScrollMapper.offsetToPage(fixture, offsetPx = 600)
        val right = PageScrollMapper.offsetToPage(fixture, offsetPx = 600)

        assertEquals(left, right)
        assertEquals(left.events, right.events)
        assertTrue(left.events.first() is PageScrollState.PageScrollEvent.OffsetRequested)
        assertTrue(left.events.any { it is PageScrollState.PageScrollEvent.MetricsSnapshot })
    }

    @Test
    fun `末页不满页起点换算落末页页内零`() {
        val model = PageScrollModel(pageHeightPx = 400, entriesPerPage = 20, totalEntries = 25)
        val state = convertedOf(PageScrollMapper.pageToOffset(model, page = 1))

        assertEquals(1, state.page)
        assertEquals(400, state.scrollOffsetPx)
        assertEquals(0, state.inPageOffsetPx)
        assertFalse(state.clamped)
    }
}
