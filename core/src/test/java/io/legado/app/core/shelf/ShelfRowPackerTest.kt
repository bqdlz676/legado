package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架网格架位排布器单测（WB223，纯 JVM，无 android / androidx / ui 依赖）。
 *
 * 覆盖分组：正常满页 / 单页不满 / 多页整除 / 多页末页不满；空集；总数负、列数越界、行数越界
 * 拒绝；页索引负向夹首页、超界夹末页、区间内不夹；逐行区间首尾与不相交；本页余位 / 末页余位；
 * 幂等；阈值上下限。单测只写不跑，编译与断言真值留云端 CI / B 段。
 */
class ShelfRowPackerTest {

    /** 取排布完成分支；非该分支直接失败，避免断言落空到 null。 */
    private fun asPacked(state: ShelfRowPackState): ShelfRowPackState.Packed = when (state) {
        is ShelfRowPackState.Packed -> state
        else -> error("期望 Packed，实际：${state::class.simpleName}")
    }

    /** 取拒绝分支；非该分支直接失败。 */
    private fun asRejected(state: ShelfRowPackState): ShelfRowPackState.Rejected = when (state) {
        is ShelfRowPackState.Rejected -> state
        else -> error("期望 Rejected，实际：${state::class.simpleName}")
    }

    // ── 拒绝分支 ────────────────────────────────────────────────────────

    /** 总数为负：落 TOTAL_COUNT_NEGATIVE，原始入参原样带回。 */
    @Test
    fun negative_total_rejected() {
        val state = ShelfRowPacker.pack(totalCount = -1, columns = 3, rowsPerPage = 2, pageIndex = 0)
        val rejected = asRejected(state)
        assertEquals(ShelfRowPackRejectReason.TOTAL_COUNT_NEGATIVE, rejected.reason)
        assertEquals(-1, rejected.totalCount)
        assertEquals(3, rejected.columns)
        assertEquals(2, rejected.rowsPerPage)
        assertEquals(0, rejected.requestedPage)
    }

    /** 列数为 0：落 COLUMNS_OUT_OF_RANGE。 */
    @Test
    fun columns_zero_rejected() {
        val state = ShelfRowPacker.pack(totalCount = 6, columns = 0, rowsPerPage = 2, pageIndex = 0)
        assertEquals(ShelfRowPackRejectReason.COLUMNS_OUT_OF_RANGE, asRejected(state).reason)
    }

    /** 列数超上限 8：落 COLUMNS_OUT_OF_RANGE。 */
    @Test
    fun columns_above_max_rejected() {
        val state = ShelfRowPacker.pack(totalCount = 6, columns = 9, rowsPerPage = 2, pageIndex = 0)
        assertEquals(ShelfRowPackRejectReason.COLUMNS_OUT_OF_RANGE, asRejected(state).reason)
    }

    /** 列数为负：落 COLUMNS_OUT_OF_RANGE。 */
    @Test
    fun columns_negative_rejected() {
        val state = ShelfRowPacker.pack(totalCount = 6, columns = -2, rowsPerPage = 2, pageIndex = 0)
        assertEquals(ShelfRowPackRejectReason.COLUMNS_OUT_OF_RANGE, asRejected(state).reason)
    }

    /** 每页行数为 0：落 ROWS_PER_PAGE_OUT_OF_RANGE。 */
    @Test
    fun rows_zero_rejected() {
        val state = ShelfRowPacker.pack(totalCount = 6, columns = 3, rowsPerPage = 0, pageIndex = 0)
        assertEquals(ShelfRowPackRejectReason.ROWS_PER_PAGE_OUT_OF_RANGE, asRejected(state).reason)
    }

    /** 每页行数超上限 8：落 ROWS_PER_PAGE_OUT_OF_RANGE。 */
    @Test
    fun rows_above_max_rejected() {
        val state = ShelfRowPacker.pack(totalCount = 6, columns = 3, rowsPerPage = 9, pageIndex = 0)
        assertEquals(ShelfRowPackRejectReason.ROWS_PER_PAGE_OUT_OF_RANGE, asRejected(state).reason)
    }

    /** 每页行数为负：落 ROWS_PER_PAGE_OUT_OF_RANGE。 */
    @Test
    fun rows_negative_rejected() {
        val state = ShelfRowPacker.pack(totalCount = 6, columns = 3, rowsPerPage = -1, pageIndex = 0)
        assertEquals(ShelfRowPackRejectReason.ROWS_PER_PAGE_OUT_OF_RANGE, asRejected(state).reason)
    }

    /** 拒绝态原样带回请求页索引，便于接入层对账手势态。 */
    @Test
    fun rejected_state_preserves_requested_page() {
        val state = ShelfRowPacker.pack(totalCount = -5, columns = 3, rowsPerPage = 2, pageIndex = 7)
        assertEquals(7, asRejected(state).requestedPage)
    }

    // ── 空集 ────────────────────────────────────────────────────────────

    /** 总数为 0：落 Empty，不按单页空态兜底。 */
    @Test
    fun empty_total_returns_empty() {
        val state = ShelfRowPacker.pack(totalCount = 0, columns = 3, rowsPerPage = 2, pageIndex = 0)
        assertTrue(state is ShelfRowPackState.Empty)
    }

    // ── 正常排布 ────────────────────────────────────────────────────────

    /** 单页恰好装满：页容量 6，6 条；页数 1，本页 / 末页余位皆 0。 */
    @Test
    fun single_page_full_fit() {
        val packed = asPacked(ShelfRowPacker.pack(6, columns = 3, rowsPerPage = 2, pageIndex = 0))
        assertEquals(1, packed.pageCount)
        assertEquals(6, packed.capacityPerPage)
        assertEquals(6, packed.pageFilledCount)
        assertEquals(0, packed.pageTrailingSlots)
        assertEquals(0, packed.lastPageTrailingSlots)
        assertEquals(2, packed.rows.size)
        assertEquals(3, packed.rows[0].filledCount)
        assertEquals(3, packed.rows[1].filledCount)
    }

    /** 单页不满：4 条装 6 格；末页余位 2，次行 1 实 2 空。 */
    @Test
    fun single_page_partial() {
        val packed = asPacked(ShelfRowPacker.pack(4, columns = 3, rowsPerPage = 2, pageIndex = 0))
        assertEquals(1, packed.pageCount)
        assertEquals(2, packed.lastPageTrailingSlots)
        assertEquals(2, packed.pageTrailingSlots)
        assertEquals(3, packed.rows[0].filledCount)
        assertEquals(1, packed.rows[1].filledCount)
        assertEquals(2, packed.rows[1].emptySlots)
    }

    /** 多页整除：12 条、页容量 6；共 2 页，末页装满余位 0。 */
    @Test
    fun multi_page_exact_fit() {
        val packed = asPacked(ShelfRowPacker.pack(12, columns = 3, rowsPerPage = 2, pageIndex = 0))
        assertEquals(2, packed.pageCount)
        assertEquals(0, packed.lastPageTrailingSlots)
    }

    /** 多页末页不满：13 条、页容量 6；共 3 页，末页 1 条、余位 5。 */
    @Test
    fun multi_page_partial_last() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 2))
        assertEquals(3, packed.pageCount)
        val lastPageFilled = packed.totalCount - (packed.pageCount - 1) * packed.capacityPerPage
        assertEquals(1, lastPageFilled)
        assertEquals(5, packed.lastPageTrailingSlots)
    }

    // ── 夹取 ────────────────────────────────────────────────────────────

    /** 请求页 < 0：夹到首页，方向 TO_FIRST，clamped 留痕。 */
    @Test
    fun negative_page_clamps_to_first() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = -4))
        assertEquals(0, packed.currentPage)
        assertTrue(packed.clamped)
        assertEquals(ShelfRowPackClampDirection.TO_FIRST, packed.clampDirection)
    }

    /** 请求页 ≥ 总页数：夹到末页，方向 TO_LAST。 */
    @Test
    fun overflow_page_clamps_to_last() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 99))
        assertEquals(2, packed.currentPage)
        assertTrue(packed.clamped)
        assertEquals(ShelfRowPackClampDirection.TO_LAST, packed.clampDirection)
    }

    /** 请求页在区间内：不夹取，方向 NONE，clamped 为 false。 */
    @Test
    fun in_range_page_not_clamped() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 1))
        assertEquals(1, packed.currentPage)
        assertFalse(packed.clamped)
        assertEquals(ShelfRowPackClampDirection.NONE, packed.clampDirection)
    }

    // ── 逐行区间 ────────────────────────────────────────────────────────

    /** 首页区间从 0 起，两行各 3 条，半开区间首尾相接。 */
    @Test
    fun first_page_intervals_start_at_zero_and_cover() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 0))
        assertEquals(0, packed.rows[0].startIndex)
        assertEquals(3, packed.rows[0].endIndex)
        assertEquals(3, packed.rows[1].startIndex)
        assertEquals(6, packed.rows[1].endIndex)
        assertEquals(6, packed.pageFilledCount)
    }

    /** 末页首行仅 1 条，次行整行为空；空行区间两端相同、余位满格。 */
    @Test
    fun last_page_partial_row() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 2))
        val first = packed.rows[0]
        val second = packed.rows[1]
        assertEquals(12, first.startIndex)
        assertEquals(13, first.endIndex)
        assertEquals(1, first.filledCount)
        assertEquals(2, first.emptySlots)
        assertEquals(0, second.filledCount)
        assertEquals(3, second.emptySlots)
        assertEquals(second.startIndex, second.endIndex)
    }

    /** 各行区间不相交、单调递增，且全部落在 [0, totalCount) 内。 */
    @Test
    fun intervals_within_bounds_and_disjoint() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 1))
        var cursor = packed.rows[0].startIndex
        for (row in packed.rows) {
            assertTrue(row.startIndex >= 0)
            assertTrue(row.endIndex <= packed.totalCount)
            assertTrue(row.startIndex <= row.endIndex)
            assertEquals(cursor, row.startIndex)
            cursor = row.endIndex
        }
    }

    // ── 余位 ────────────────────────────────────────────────────────────

    /** 中间满页：本页余位 0；末页余位仍按全量末页口径给出。 */
    @Test
    fun page_trailing_slots_on_full_middle_page() {
        val packed = asPacked(ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 1))
        assertEquals(0, packed.pageTrailingSlots)
        assertEquals(5, packed.lastPageTrailingSlots)
    }

    /** 整除装满的末页：末页余位为 0。 */
    @Test
    fun last_page_trailing_slots_zero_when_full() {
        val packed = asPacked(ShelfRowPacker.pack(12, columns = 3, rowsPerPage = 2, pageIndex = 1))
        assertEquals(0, packed.lastPageTrailingSlots)
        assertEquals(0, packed.pageTrailingSlots)
    }

    // ── 幂等与阈值 ──────────────────────────────────────────────────────

    /** 同输入两次排布逐字段一致（幂等）。 */
    @Test
    fun determinism_same_input_twice_equal() {
        val first = ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 2)
        val second = ShelfRowPacker.pack(13, columns = 3, rowsPerPage = 2, pageIndex = 2)
        assertEquals(first, second)
    }

    /** 阈值上下限锚定 1..8。 */
    @Test
    fun threshold_constants_bounds() {
        assertEquals(1, ShelfRowPackThresholds.COLUMNS_MIN)
        assertEquals(8, ShelfRowPackThresholds.COLUMNS_MAX)
        assertEquals(1, ShelfRowPackThresholds.ROWS_PER_PAGE_MIN)
        assertEquals(8, ShelfRowPackThresholds.ROWS_PER_PAGE_MAX)
    }
}
