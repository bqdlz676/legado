package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体预览网格排布器单测（WB29）。
 *
 * 覆盖：空集、单件、按宽推列数、列数上下限钳制、极窄降级单列、页数向上取整、
 * 切页越界钳回、重排保留当前页、重排页数收缩后页号钳回、超量截断与恰好上限不截断、
 * 字号档 / 预览文案循环取样稳定、重复排布与重复切页幂等、几何非法拒绝、分页切片口径、
 * 截断态可翻页、空态 / 拒绝态重排不迁移。
 * 纯 JVM 驱动 [FontPreviewGridLayout]，不依赖 Robolectric 与 Android 框架。
 */
class FontPreviewGridLayoutTest {

    private companion object {
        const val WIDE = 720
        const val NARROW = 200
        const val TINY = 30
        const val ROWS = FontPreviewGridSpec.DEFAULT_ROWS_PER_PAGE
    }

    private fun fonts(count: Int): List<FontPreviewInput> =
        List(count) { FontPreviewInput(id = "font-$it", name = "字体$it") }

    private fun arrange(
        count: Int,
        width: Int = WIDE,
        rows: Int = ROWS,
    ): FontPreviewGridState = FontPreviewGridLayout.arrange(fonts(count), width, rows)

    // ---------- 空集 / 单件 ----------

    @Test
    fun `empty font set returns empty state`() {
        val state = arrange(0)

        assertTrue(state is FontPreviewGridState.Empty)
    }

    @Test
    fun `single font arranged on one page`() {
        val state = arrange(1)

        assertTrue(state is FontPreviewGridState.Arranged)
        val arranged = state as FontPreviewGridState.Arranged
        assertEquals(1, arranged.totalCount)
        assertEquals(1, arranged.pages)
        assertEquals(1, arranged.cells.size)
        assertFalse(arranged.capped)
    }

    // ---------- 按宽推列数与钳制 ----------

    @Test
    fun `wide width derives five columns`() {
        val state = arrange(4) as FontPreviewGridState.Arranged

        assertEquals(5, state.columns)
    }

    @Test
    fun `medium width derives two columns`() {
        val state = arrange(4, width = 360) as FontPreviewGridState.Arranged

        assertEquals(2, state.columns)
    }

    @Test
    fun `column count capped at upper bound six`() {
        val state = arrange(4, width = 2000) as FontPreviewGridState.Arranged

        assertEquals(FontPreviewGridSpec.MAX_COLUMNS, state.columns)
        assertEquals(6, state.columns)
    }

    @Test
    fun `column count floored at one even for zero width`() {
        val state = arrange(4, width = 0) as FontPreviewGridState.Arranged

        assertEquals(FontPreviewGridSpec.MIN_COLUMNS, state.columns)
        assertEquals(1, state.columns)
    }

    @Test
    fun `width below min cell degrades to single column`() {
        val state = arrange(4, width = TINY) as FontPreviewGridState.Arranged

        assertEquals(1, state.columns)
    }

    @Test
    fun `width exactly min cell width yields one column`() {
        val state = arrange(4, width = FontPreviewGridSpec.MIN_CELL_WIDTH_DP)
            as FontPreviewGridState.Arranged

        assertEquals(1, state.columns)
    }

    // ---------- 页数计算 ----------

    @Test
    fun `pages round up by page capacity`() {
        // 宽 720 → 5 列 × 4 行 = 20 / 页；21 条须 2 页。
        val state = arrange(21) as FontPreviewGridState.Arranged

        assertEquals(2, state.pages)
    }

    @Test
    fun `exactly capacity fills one page`() {
        // 5 列 × 4 行 = 20 / 页；20 条恰好 1 页。
        val state = arrange(20) as FontPreviewGridState.Arranged

        assertEquals(1, state.pages)
    }

    @Test
    fun `single column narrow layout pages by four rows`() {
        // 窄宽 → 1 列 × 4 行 = 4 / 页；21 条须 6 页。
        val state = arrange(21, width = NARROW) as FontPreviewGridState.Arranged

        assertEquals(1, state.columns)
        assertEquals(6, state.pages)
    }

    // ---------- 切页越界钳回 ----------

    @Test
    fun `over page request clamps to last page`() {
        val arranged = arrange(21)
        val paged = FontPreviewGridLayout.reduce(
            arranged,
            FontPreviewGridEvent.PageRequested(99),
        ) as FontPreviewGridState.Paged

        assertEquals(1, paged.pages - 1)
        assertEquals(paged.pages - 1, paged.currentPage)
    }

    @Test
    fun `negative page request clamps to first page`() {
        val arranged = arrange(21)
        val paged = FontPreviewGridLayout.reduce(
            arranged,
            FontPreviewGridEvent.PageRequested(-3),
        ) as FontPreviewGridState.Paged

        assertEquals(0, paged.currentPage)
    }

    @Test
    fun `page slice matches capacity and last page shorter`() {
        val arranged = arrange(21)
        val first = FontPreviewGridLayout.reduce(
            arranged,
            FontPreviewGridEvent.PageRequested(0),
        ) as FontPreviewGridState.Paged
        val last = FontPreviewGridLayout.reduce(
            arranged,
            FontPreviewGridEvent.PageRequested(1),
        ) as FontPreviewGridState.Paged

        assertEquals(20, first.pageCells.size)
        assertEquals(1, last.pageCells.size)
    }

    // ---------- 重排 ----------

    @Test
    fun `relayout keeps current page within new valid range`() {
        val paged = FontPreviewGridLayout.reduce(
            arrange(21),
            FontPreviewGridEvent.PageRequested(1),
        ) as FontPreviewGridState.Paged

        val relaid = FontPreviewGridLayout.reduce(
            paged,
            FontPreviewGridEvent.RelayoutRequested(NARROW, ROWS),
        ) as FontPreviewGridState.Paged

        assertEquals(1, relaid.columns)
        assertEquals(6, relaid.pages)
        assertEquals(1, relaid.currentPage)
    }

    @Test
    fun `relayout shrinking pages clamps page back down`() {
        val paged = FontPreviewGridLayout.reduce(
            arrange(21, width = NARROW),
            FontPreviewGridEvent.PageRequested(5),
        ) as FontPreviewGridState.Paged

        val relaid = FontPreviewGridLayout.reduce(
            paged,
            FontPreviewGridEvent.RelayoutRequested(2000, ROWS),
        ) as FontPreviewGridState.Paged

        assertEquals(6, relaid.columns)
        assertEquals(1, relaid.pages)
        assertEquals(0, relaid.currentPage)
    }

    @Test
    fun `relayout arranged state keeps arranged branch`() {
        val arranged = arrange(21, width = NARROW)

        val relaid = FontPreviewGridLayout.reduce(
            arranged,
            FontPreviewGridEvent.RelayoutRequested(WIDE, ROWS),
        ) as FontPreviewGridState.Arranged

        assertEquals(5, relaid.columns)
        assertEquals(2, relaid.pages)
    }

    // ---------- 超量截断 ----------

    @Test
    fun `over two hundred entries truncated and capped`() {
        val state = arrange(201)

        assertTrue(state is FontPreviewGridState.Truncated)
        val truncated = state as FontPreviewGridState.Truncated
        assertEquals(201, truncated.originalCount)
        assertEquals(200, truncated.keptCount)
        assertEquals(FontPreviewGridSpec.PREVIEW_CAP, truncated.cap)
        assertTrue(truncated.capped)
        assertEquals(200, truncated.cells.size)
    }

    @Test
    fun `exactly two hundred entries not capped`() {
        val state = arrange(200)

        assertTrue(state is FontPreviewGridState.Arranged)
        val arranged = state as FontPreviewGridState.Arranged
        assertEquals(200, arranged.totalCount)
        assertFalse(arranged.capped)
    }

    @Test
    fun `truncated state can be paged`() {
        val truncated = arrange(201)
        val paged = FontPreviewGridLayout.reduce(
            truncated,
            FontPreviewGridEvent.PageRequested(0),
        ) as FontPreviewGridState.Paged

        assertTrue(paged.capped)
        assertEquals(200, paged.cells.size)
        assertEquals(0, paged.currentPage)
    }

    // ---------- 取样稳定 ----------

    @Test
    fun `size tier and preview text sampled in cyclic order`() {
        val state = arrange(5) as FontPreviewGridState.Arranged
        val cells = state.cells

        assertEquals(14, cells[0].sizeSp)
        assertEquals(12, cells[1].sizeSp)
        assertEquals(10, cells[2].sizeSp)
        assertEquals(14, cells[3].sizeSp)
        assertEquals(12, cells[4].sizeSp)

        assertEquals("永字八法", cells[0].previewText)
        assertEquals("山水清音", cells[1].previewText)
        assertEquals("笔墨丹青", cells[2].previewText)
        assertEquals("明月清风", cells[3].previewText)
        assertEquals("永字八法", cells[4].previewText)
    }

    @Test
    fun `same index samples stable across repeated layout`() {
        val first = arrange(7) as FontPreviewGridState.Arranged
        val second = arrange(7) as FontPreviewGridState.Arranged

        assertEquals(first.cells[3].sizeSp, second.cells[3].sizeSp)
        assertEquals(first.cells[3].previewText, second.cells[3].previewText)
        assertEquals(first.cells[3].sizeTierIndex, second.cells[3].sizeTierIndex)
    }

    // ---------- 幂等 ----------

    @Test
    fun `layout twice is idempotent`() {
        val first = arrange(13)
        val second = arrange(13)

        assertEquals(first, second)
    }

    @Test
    fun `repeat same page request is idempotent`() {
        val arranged = arrange(13)
        val once = FontPreviewGridLayout.reduce(
            arranged,
            FontPreviewGridEvent.PageRequested(1),
        )
        val twice = FontPreviewGridLayout.reduce(
            once,
            FontPreviewGridEvent.PageRequested(1),
        )

        assertEquals(once, twice)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `negative width rejected with reason`() {
        val state = FontPreviewGridLayout.arrange(fonts(3), -1, ROWS)

        assertTrue(state is FontPreviewGridState.Rejected)
        val rejected = state as FontPreviewGridState.Rejected
        assertEquals(GridRejectReason.NEGATIVE_AVAILABLE_WIDTH, rejected.reason)
        assertEquals(-1, rejected.availableWidth)
    }

    @Test
    fun `non positive rows per page rejected`() {
        val state = FontPreviewGridLayout.arrange(fonts(3), WIDE, 0)

        assertTrue(state is FontPreviewGridState.Rejected)
        assertEquals(
            GridRejectReason.NON_POSITIVE_ROWS_PER_PAGE,
            (state as FontPreviewGridState.Rejected).reason,
        )
    }

    @Test
    fun `rejected state stays rejected on relayout`() {
        val rejected = FontPreviewGridLayout.arrange(fonts(3), -1, ROWS)
        val relaid = FontPreviewGridLayout.reduce(
            rejected,
            FontPreviewGridEvent.RelayoutRequested(WIDE, ROWS),
        )

        assertTrue(relaid is FontPreviewGridState.Rejected)
    }

    @Test
    fun `empty state stays empty on relayout`() {
        val relaid = FontPreviewGridLayout.reduce(
            FontPreviewGridState.Empty,
            FontPreviewGridEvent.RelayoutRequested(WIDE, ROWS),
        )

        assertTrue(relaid is FontPreviewGridState.Empty)
    }
}
