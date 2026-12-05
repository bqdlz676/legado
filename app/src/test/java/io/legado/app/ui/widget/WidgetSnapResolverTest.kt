package io.legado.app.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 部件吸附落位解析器单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：同行吸附主路径、跨行前移重排、跨行后移重排、稳固 / 弱吸附留痕；六类拒绝分支
 * （槽位为零、槽位为负、列数为零、列数为负、拖拽点 X 负、拖拽点 Y 负、末行越界、末列
 * 越界、同槽重复落位、源索引倒挂两种形态）；同输入幂等、结果不依赖调用序、原始输入留痕、
 * 集中阈值锚值、空事件序列与末事件胜出、末行不满格槽位行列映射、前移邻件平移区间。
 */
class WidgetSnapResolverTest {

    private fun request(
        itemCount: Int = 9,
        columns: Int = 3,
        sourceIndex: Int = 0,
        centerX: Double = 2.5 / 3.0,
        centerY: Double = 0.5 / 3.0,
    ) = WidgetSnapRequest(
        itemCount = itemCount,
        columns = columns,
        sourceIndex = sourceIndex,
        centerX = centerX,
        centerY = centerY,
    )

    private fun landed(state: WidgetSnapState): WidgetSnapState.Landed {
        assertTrue("应已落位：$state", state is WidgetSnapState.Landed)
        return state as WidgetSnapState.Landed
    }

    private fun rejected(
        state: WidgetSnapState,
        reason: WidgetSnapRejectReason,
    ): WidgetSnapState.Rejected {
        assertTrue("应被拒绝：$state", state is WidgetSnapState.Rejected)
        val rejected = state as WidgetSnapState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 主路径：吸附与重排 ───────────────────────────

    @Test
    fun `snaps to nearest slot within same row`() {
        val state = landed(WidgetSnapResolver.resolve(request()))

        assertEquals(2, state.targetSlot)
        assertEquals(0, state.targetRow)
        assertEquals(2, state.targetColumn)
        assertEquals(2, state.landIndex)
        assertEquals(WidgetSnapShiftDirection.NEIGHBORS_SHIFT_TOWARD_FRONT, state.shiftDirection)
        assertEquals(1..2, state.shiftedRange)
    }

    @Test
    fun `cross row forward move computes land index and front shift`() {
        val state = landed(
            WidgetSnapResolver.resolve(
                request(sourceIndex = 2, centerX = 0.5 / 3.0, centerY = 2.5 / 3.0),
            ),
        )

        assertEquals(6, state.targetSlot)
        assertEquals(2, state.targetRow)
        assertEquals(0, state.targetColumn)
        assertEquals(6, state.landIndex)
        assertEquals(WidgetSnapShiftDirection.NEIGHBORS_SHIFT_TOWARD_FRONT, state.shiftDirection)
        assertEquals(3..6, state.shiftedRange)
    }

    @Test
    fun `cross row backward move computes land index and back shift`() {
        val state = landed(
            WidgetSnapResolver.resolve(
                request(sourceIndex = 8, centerX = 2.5 / 3.0, centerY = 0.5 / 3.0),
            ),
        )

        assertEquals(2, state.targetSlot)
        assertEquals(0, state.targetRow)
        assertEquals(2, state.targetColumn)
        assertEquals(2, state.landIndex)
        assertEquals(WidgetSnapShiftDirection.NEIGHBORS_SHIFT_TOWARD_BACK, state.shiftDirection)
        assertEquals(2..7, state.shiftedRange)
    }

    @Test
    fun `firm snap flagged inside tolerance band`() {
        val state = landed(WidgetSnapResolver.resolve(request()))

        assertTrue(state.firmSnap)
    }

    @Test
    fun `weak snap flagged outside tolerance band`() {
        val state = landed(
            WidgetSnapResolver.resolve(
                request(centerX = 1.0 / 3.0, centerY = 0.5 / 3.0),
            ),
        )

        assertEquals(1, state.targetSlot)
        assertFalse(state.firmSnap)
    }

    // ─────────────────────────── 拒绝分支：槽位 / 列数 ───────────────────────────

    @Test
    fun `zero slot count rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(itemCount = 0)),
            WidgetSnapRejectReason.SLOT_COUNT_ZERO,
        )
        assertEquals(0, state.request.itemCount)
    }

    @Test
    fun `negative slot count rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(itemCount = -2)),
            WidgetSnapRejectReason.SLOT_COUNT_ZERO,
        )
        assertEquals(-2, state.request.itemCount)
    }

    @Test
    fun `zero columns rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(columns = 0)),
            WidgetSnapRejectReason.COLUMNS_NOT_POSITIVE,
        )
        assertEquals(0, state.request.columns)
    }

    @Test
    fun `negative columns rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(columns = -3)),
            WidgetSnapRejectReason.COLUMNS_NOT_POSITIVE,
        )
        assertEquals(-3, state.request.columns)
    }

    // ─────────────────────────── 拒绝分支：拖拽点 / 越界 ───────────────────────────

    @Test
    fun `negative drag x rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(centerX = -0.01)),
            WidgetSnapRejectReason.DRAG_POINT_NEGATIVE,
        )
        assertEquals(-0.01, state.request.centerX, 1e-9)
    }

    @Test
    fun `negative drag y rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(centerY = -0.2)),
            WidgetSnapRejectReason.DRAG_POINT_NEGATIVE,
        )
        assertEquals(-0.2, state.request.centerY, 1e-9)
    }

    @Test
    fun `target slot beyond last row rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(centerX = 0.5 / 3.0, centerY = 1.0)),
            WidgetSnapRejectReason.TARGET_SLOT_OUT_OF_BOUNDS,
        )
        assertEquals(1.0, state.request.centerY, 1e-9)
    }

    @Test
    fun `target slot beyond last column rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(centerX = 1.0, centerY = 0.5 / 3.0)),
            WidgetSnapRejectReason.TARGET_SLOT_OUT_OF_BOUNDS,
        )
        assertEquals(1.0, state.request.centerX, 1e-9)
    }

    @Test
    fun `same slot drop rejected`() {
        val state = rejected(
            WidgetSnapResolver.resolve(
                request(sourceIndex = 1, centerX = 1.5 / 3.0, centerY = 0.5 / 3.0),
            ),
            WidgetSnapRejectReason.SAME_SLOT_DROP,
        )
        assertEquals(1, state.request.sourceIndex)
    }

    // ─────────────────────────── 拒绝分支：索引倒挂 ───────────────────────────

    @Test
    fun `source index below zero rejected as inverted`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(sourceIndex = -1)),
            WidgetSnapRejectReason.REORDER_INDEX_INVERTED,
        )
        assertEquals(-1, state.request.sourceIndex)
    }

    @Test
    fun `source index at count rejected as inverted`() {
        val state = rejected(
            WidgetSnapResolver.resolve(request(sourceIndex = 9)),
            WidgetSnapRejectReason.REORDER_INDEX_INVERTED,
        )
        assertEquals(9, state.request.sourceIndex)
    }

    // ─────────────────────────── 幂等 / 确定序 / 留痕 ───────────────────────────

    @Test
    fun `same input resolved twice idempotent field by field`() {
        val req = request(itemCount = 9, sourceIndex = 4, centerX = 1.5 / 3.0, centerY = 2.5 / 3.0)
        val first = WidgetSnapResolver.resolve(req)
        val second = WidgetSnapResolver.resolve(req)

        assertEquals(first, second)
    }

    @Test
    fun `results deterministic regardless of call order`() {
        val first = request(sourceIndex = 4, centerX = 1.5 / 3.0, centerY = 2.5 / 3.0)
        val second = request(sourceIndex = 1, centerX = 0.5 / 3.0, centerY = 1.5 / 3.0)

        val forward = listOf(WidgetSnapResolver.resolve(first), WidgetSnapResolver.resolve(second))
        val backward = listOf(WidgetSnapResolver.resolve(second), WidgetSnapResolver.resolve(first))

        assertEquals(forward[1], backward[0])
        assertEquals(forward[0], backward[1])
    }

    @Test
    fun `landed state carries original request unchanged`() {
        val req = request(sourceIndex = 4, centerX = 1.5 / 3.0, centerY = 2.5 / 3.0)
        val state = landed(WidgetSnapResolver.resolve(req))

        assertEquals(req, state.request)
    }

    @Test
    fun `threshold constants anchor fallback values`() {
        assertEquals(0.15, WidgetSnapThresholds.DEFAULT_SNAP_BAND_FRACTION, 1e-9)
        assertEquals(5, WidgetSnapThresholds.REFERENCE_MAX_COLUMNS)
    }

    // ─────────────────────────── 事件序列归约 / 边界网格 ───────────────────────────

    @Test
    fun `empty event sequence returns null and last event wins`() {
        assertNull(WidgetSnapResolver.resolveAll(emptyList()))

        val first = request(sourceIndex = 4, centerX = 1.5 / 3.0, centerY = 2.5 / 3.0)
        val second = request(sourceIndex = 1, centerX = 0.5 / 3.0, centerY = 1.5 / 3.0)
        val outcome = WidgetSnapResolver.resolveAll(
            listOf(WidgetSnapEvent.Snap(first), WidgetSnapEvent.Snap(second)),
        )

        val state = landed(outcome!!)
        assertEquals(3, state.targetSlot)
        assertEquals(second, state.request)
    }

    @Test
    fun `partial last row slot maps to row and column`() {
        val state = landed(
            WidgetSnapResolver.resolve(
                request(itemCount = 8, sourceIndex = 0, centerX = 1.5 / 3.0, centerY = 2.5 / 3.0),
            ),
        )

        assertEquals(7, state.targetSlot)
        assertEquals(2, state.targetRow)
        assertEquals(1, state.targetColumn)
    }

    @Test
    fun `forward move shifted range excludes source`() {
        val state = landed(
            WidgetSnapResolver.resolve(
                request(sourceIndex = 1, centerX = 2.5 / 3.0, centerY = 1.5 / 3.0),
            ),
        )

        assertEquals(5, state.targetSlot)
        assertEquals(WidgetSnapShiftDirection.NEIGHBORS_SHIFT_TOWARD_FRONT, state.shiftDirection)
        assertEquals(2..5, state.shiftedRange)
    }
}
