package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架网格列数自适应解析器单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：两列 / 三列 / 四列主路径、列数夹取上界与下界、实际卡宽反算、间距为 0、
 * 屏宽 0 拒绝、目标卡宽 0 拒绝、间距负拒绝、列数区间非法两种形态拒绝、同输入幂等、
 * 极窄屏单列、极宽屏触上限、大样本抽样对拍参考公式、结论确定不依赖调用序、原始输入原样
 * 保留、集中阈值常量锚值、空事件序列与末事件胜出。
 */
class GridColumnResolverTest {

    private fun request(
        screenWidth: Double = 360.0,
        targetCardWidth: Double = 100.0,
        spacing: Double = 12.0,
        minColumns: Int = 1,
        maxColumns: Int = 5,
    ) = GridColumnRequest(
        screenWidth = screenWidth,
        targetCardWidth = targetCardWidth,
        spacing = spacing,
        minColumns = minColumns,
        maxColumns = maxColumns,
    )

    private fun resolved(state: GridColumnState): GridColumnState.Resolved {
        assertTrue("应已定列：$state", state is GridColumnState.Resolved)
        return state as GridColumnState.Resolved
    }

    private fun clamped(state: GridColumnState): GridColumnState.Clamped {
        assertTrue("应已夹取：$state", state is GridColumnState.Clamped)
        return state as GridColumnState.Clamped
    }

    private fun rejected(
        state: GridColumnState,
        reason: GridColumnRejectReason,
    ): GridColumnState.Rejected {
        assertTrue("应被拒绝：$state", state is GridColumnState.Rejected)
        val rejected = state as GridColumnState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 主路径：两 / 三 / 四列 ───────────────────────────

    @Test
    fun `two columns fit for wider target card`() {
        val state = resolved(GridColumnResolver.resolve(request(targetCardWidth = 160.0)))

        assertEquals(2, state.columns)
        assertEquals(174.0, state.actualCardWidth, 1e-9)
        assertEquals(14.0, state.cardWidthDelta, 1e-9)
    }

    @Test
    fun `three columns fit baseline shelf width`() {
        val state = resolved(GridColumnResolver.resolve(request()))

        assertEquals(3, state.columns)
        assertEquals(112.0, state.actualCardWidth, 1e-9)
        assertEquals(12.0, state.cardWidthDelta, 1e-9)
    }

    @Test
    fun `four columns fit wide screen`() {
        val state = resolved(
            GridColumnResolver.resolve(
                request(screenWidth = 480.0, targetCardWidth = 110.0),
            ),
        )

        assertEquals(4, state.columns)
        assertEquals(111.0, state.actualCardWidth, 1e-9)
        assertEquals(1.0, state.cardWidthDelta, 1e-9)
    }

    // ─────────────────────────── 夹取：上界 / 下界 ───────────────────────────

    @Test
    fun `raw count over upper limit clamped to max and keeps raw trace`() {
        val state = clamped(
            GridColumnResolver.resolve(
                request(screenWidth = 1000.0, maxColumns = 4),
            ),
        )

        assertEquals(9, state.rawColumns)
        assertEquals(4, state.finalColumns)
        assertEquals(ClampDirection.CLAMPED_TO_MAX, state.direction)
        assertEquals(241.0, state.actualCardWidth, 1e-9)
        assertEquals(141.0, state.cardWidthDelta, 1e-9)
    }

    @Test
    fun `raw count under lower limit clamped to min and keeps raw trace`() {
        val state = clamped(
            GridColumnResolver.resolve(
                request(screenWidth = 120.0, minColumns = 2),
            ),
        )

        assertEquals(1, state.rawColumns)
        assertEquals(2, state.finalColumns)
        assertEquals(ClampDirection.CLAMPED_TO_MIN, state.direction)
        assertEquals(54.0, state.actualCardWidth, 1e-9)
        assertEquals(-46.0, state.cardWidthDelta, 1e-9)
    }

    // ─────────────────────────── 实际卡宽反算 ───────────────────────────

    @Test
    fun `actual card width back calculated from remaining width after gaps`() {
        val state = resolved(GridColumnResolver.resolve(request()))

        // (360 − 2×12) / 3 = 112；补偿量 112 − 100 = 12。
        assertEquals(112.0, state.actualCardWidth, 1e-9)
        assertEquals(12.0, state.cardWidthDelta, 1e-9)
    }

    @Test
    fun `zero spacing allowed and actual card width equals target`() {
        val state = resolved(
            GridColumnResolver.resolve(
                request(screenWidth = 300.0, spacing = 0.0),
            ),
        )

        assertEquals(3, state.columns)
        assertEquals(100.0, state.actualCardWidth, 1e-9)
        assertEquals(0.0, state.cardWidthDelta, 1e-9)
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `zero screen width rejected`() {
        val state = rejected(
            GridColumnResolver.resolve(request(screenWidth = 0.0)),
            GridColumnRejectReason.SCREEN_WIDTH_NOT_POSITIVE,
        )
        assertEquals(0.0, state.request.screenWidth, 1e-9)
    }

    @Test
    fun `non positive target card width rejected`() {
        val state = rejected(
            GridColumnResolver.resolve(request(targetCardWidth = 0.0)),
            GridColumnRejectReason.TARGET_CARD_WIDTH_NOT_POSITIVE,
        )
        assertEquals(0.0, state.request.targetCardWidth, 1e-9)
    }

    @Test
    fun `negative spacing rejected`() {
        val state = rejected(
            GridColumnResolver.resolve(request(spacing = -1.0)),
            GridColumnRejectReason.NEGATIVE_SPACING,
        )
        assertEquals(-1.0, state.request.spacing, 1e-9)
    }

    @Test
    fun `column range min greater than max rejected`() {
        val state = rejected(
            GridColumnResolver.resolve(request(minColumns = 3, maxColumns = 2)),
            GridColumnRejectReason.INVALID_COLUMN_RANGE,
        )
        assertEquals(3, state.request.minColumns)
        assertEquals(2, state.request.maxColumns)
    }

    @Test
    fun `column range min non positive rejected`() {
        val state = rejected(
            GridColumnResolver.resolve(request(minColumns = 0, maxColumns = 5)),
            GridColumnRejectReason.INVALID_COLUMN_RANGE,
        )
        assertEquals(0, state.request.minColumns)
    }

    // ─────────────────────────── 幂等 / 确定序 ───────────────────────────

    @Test
    fun `same input resolved twice idempotent field by field`() {
        val req = request(screenWidth = 420.0, targetCardWidth = 130.0)
        val first = GridColumnResolver.resolve(req)
        val second = GridColumnResolver.resolve(req)

        assertEquals(first, second)
    }

    @Test
    fun `results deterministic regardless of call order`() {
        val first = request(screenWidth = 390.0, targetCardWidth = 120.0, spacing = 10.0)
        val second = request(screenWidth = 480.0, targetCardWidth = 110.0)

        val forward = listOf(GridColumnResolver.resolve(first), GridColumnResolver.resolve(second))
        val backward = listOf(GridColumnResolver.resolve(second), GridColumnResolver.resolve(first))

        assertEquals(forward[1], backward[0])
        assertEquals(forward[0], backward[1])
    }

    // ─────────────────────────── 极端屏宽 ───────────────────────────

    @Test
    fun `very narrow screen degrades to single clamped column`() {
        val state = clamped(
            GridColumnResolver.resolve(request(screenWidth = 80.0)),
        )

        assertEquals(0, state.rawColumns)
        assertEquals(1, state.finalColumns)
        assertEquals(ClampDirection.CLAMPED_TO_MIN, state.direction)
        assertEquals(80.0, state.actualCardWidth, 1e-9)
    }

    @Test
    fun `very wide screen hits upper column limit`() {
        val state = clamped(
            GridColumnResolver.resolve(request(screenWidth = 2000.0)),
        )

        assertEquals(17, state.rawColumns)
        assertEquals(5, state.finalColumns)
        assertEquals(ClampDirection.CLAMPED_TO_MAX, state.direction)
        assertEquals(390.4, state.actualCardWidth, 1e-9)
    }

    // ─────────────────────────── 大样本抽样对拍 ───────────────────────────

    @Test
    fun `large sample sampling matches reference formula`() {
        val samples = listOf(
            // W, 目标卡宽, 间距, 下限, 上限, 原算列, 最终列, 实际卡宽
            Sample(390.0, 120.0, 10.0, 1, 6, 3, 3, 123.333333),
            Sample(420.0, 140.0, 8.0, 2, 5, 2, 2, 206.0),
            Sample(250.0, 90.0, 12.0, 1, 4, 2, 2, 119.0),
            Sample(600.0, 130.0, 12.0, 2, 6, 4, 4, 141.0),
        )

        for (sample in samples) {
            val req = request(
                screenWidth = sample.screenWidth,
                targetCardWidth = sample.targetCardWidth,
                spacing = sample.spacing,
                minColumns = sample.minColumns,
                maxColumns = sample.maxColumns,
            )
            val state = GridColumnResolver.resolve(req)
            val actual = when (state) {
                is GridColumnState.Resolved -> state.actualCardWidth
                is GridColumnState.Clamped -> state.actualCardWidth
                is GridColumnState.Rejected -> error("样本不应被拒绝：$state")
            }
            val columns = when (state) {
                is GridColumnState.Resolved -> state.columns
                is GridColumnState.Clamped -> state.finalColumns
                is GridColumnState.Rejected -> error("样本不应被拒绝：$state")
            }
            assertEquals(sample.expectedColumns, columns)
            assertEquals(sample.expectedCardWidth, actual, 1e-6)
        }
    }

    // ─────────────────────────── 输入留痕 / 阈值常量 ───────────────────────────

    @Test
    fun `resolved state carries original request unchanged`() {
        val req = request(screenWidth = 360.0, targetCardWidth = 100.0)
        val state = resolved(GridColumnResolver.resolve(req))

        assertEquals(req, state.request)
    }

    @Test
    fun `threshold constants anchor spec fallback values`() {
        assertEquals(0.28, GridColumnThresholds.DEFAULT_TARGET_CARD_WIDTH_RATIO, 1e-9)
        assertEquals(12.0, GridColumnThresholds.DEFAULT_SPACING, 1e-9)
        assertEquals(1, GridColumnThresholds.DEFAULT_MIN_COLUMNS)
        assertEquals(5, GridColumnThresholds.DEFAULT_MAX_COLUMNS)
        assertEquals(48.0, GridColumnThresholds.MIN_CARD_WIDTH, 1e-9)
    }

    @Test
    fun `default request fills thresholds by screen width ratio`() {
        val req = GridColumnRequest.defaultRequest(360.0)

        assertEquals(360.0, req.screenWidth, 1e-9)
        assertEquals(100.8, req.targetCardWidth, 1e-9)
        assertEquals(12.0, req.spacing, 1e-9)
        assertEquals(1, req.minColumns)
        assertEquals(5, req.maxColumns)
    }

    // ─────────────────────────── 事件序列归约 ───────────────────────────

    @Test
    fun `empty event sequence returns null and last event wins`() {
        assertNull(GridColumnResolver.resolveAll(emptyList()))

        val first = request(screenWidth = 300.0)
        val second = request(screenWidth = 480.0, targetCardWidth = 110.0)
        val outcome = GridColumnResolver.resolveAll(
            listOf(GridColumnEvent.Resolve(first), GridColumnEvent.Resolve(second)),
        )

        val state = resolved(outcome!!)
        assertEquals(4, state.columns)
        assertEquals(second, state.request)
    }

    /** 大样本抽样夹具：一行一组输入与参考公式期望值。 */
    private data class Sample(
        val screenWidth: Double,
        val targetCardWidth: Double,
        val spacing: Double,
        val minColumns: Int,
        val maxColumns: Int,
        val expectedRawColumns: Int,
        val expectedColumns: Int,
        val expectedCardWidth: Double,
    )
}
