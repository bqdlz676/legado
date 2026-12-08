package io.legado.app.core.host.readingcubiculum2

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 阅览室卧读间状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CubiculumHostTest {

    private fun fresh() = Readingcubiculum2Host(CubiculumSpec(cotCount = 3, lampWarmth = 0.5f))

    @Test
    fun `判据6 初始为 Vacant 且暗度回读种子无人`() {
        val h = fresh()
        assertEquals(CubiculumStage.Vacant, h.stage)
        // 0.5×0.7 + 0×0.02 = 0.35
        assertEquals(0.35f, h.state.dim, 1e-6f)
        assertEquals(0, h.state.sleepers)
    }

    @Test
    fun `判据1 榻位小于一构造抛 IllegalArgumentException`() {
        var thrown = false
        try {
            CubiculumSpec(cotCount = 0, lampWarmth = 0.5f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据1 榻位大于二十构造抛 IllegalArgumentException`() {
        var thrown = false
        try {
            CubiculumSpec(cotCount = 21, lampWarmth = 0.5f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 暖度大于一构造抛 IllegalArgumentException`() {
        var thrown = false
        try {
            CubiculumSpec(cotCount = 3, lampWarmth = 1.2f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 暖度小于零构造抛 IllegalArgumentException`() {
        var thrown = false
        try {
            CubiculumSpec(cotCount = 3, lampWarmth = -0.3f)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 调光小于零钳到零`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Dim(-0.2f))
        assertEquals(0f, h.state.spec.lampWarmth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 调光大于一钳到一`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Dim(1.4f))
        assertEquals(1f, h.state.spec.lampWarmth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据3 入住多人封顶在榻位数`() {
        val h = fresh()
        repeat(5) { h.dispatch(CubiculumEvent.Occupy) }
        assertEquals(3, h.state.sleepers)
        assertTrue(h.state.sleepers <= h.state.spec.cotCount)
    }

    @Test
    fun `判据3 离开多人落地零`() {
        val h = fresh()
        repeat(3) { h.dispatch(CubiculumEvent.Occupy) }
        repeat(5) { h.dispatch(CubiculumEvent.Leave) }
        assertEquals(0, h.state.sleepers)
        assertTrue(h.state.sleepers >= 0)
    }

    @Test
    fun `判据4 在卧人数达到榻位入 Full`() {
        val h = fresh()
        repeat(3) { h.dispatch(CubiculumEvent.Occupy) }
        assertEquals(CubiculumStage.Full, h.stage)
        assertEquals(CubiculumMark.FULL, h.lastMark)
        assertEquals(1, h.stats.fullCount)
    }

    @Test
    fun `判据3 有人卧读留 Resting`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Occupy)
        assertEquals(CubiculumStage.Resting, h.stage)
        assertFalse(h.state.sleepers >= h.state.spec.cotCount)
    }

    @Test
    fun `判据5 满员后重复入住幂等`() {
        val h = fresh()
        repeat(3) { h.dispatch(CubiculumEvent.Occupy) }
        h.dispatch(CubiculumEvent.Occupy)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CubiculumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据5 空房后重复离开幂等`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Leave)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CubiculumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据5 连续同调光幂等`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Dim(0.4f))
        h.dispatch(CubiculumEvent.Dim(0.4f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CubiculumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据6 状态路径覆盖 Vacant Resting Full Closed`() {
        val h = fresh()
        assertEquals(CubiculumStage.Vacant, h.stage)
        h.dispatch(CubiculumEvent.Occupy)
        assertEquals(CubiculumStage.Resting, h.stage)
        h.dispatch(CubiculumEvent.Occupy)
        h.dispatch(CubiculumEvent.Occupy)
        assertEquals(CubiculumStage.Full, h.stage)
        h.dispatch(CubiculumEvent.Reset)
        assertEquals(CubiculumStage.Closed, h.stage)
    }

    @Test
    fun `暗度按暖度与在卧人数折算`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Dim(0.7f))
        h.dispatch(CubiculumEvent.Occupy)
        h.dispatch(CubiculumEvent.Occupy)
        // 0.7×0.7 + 2×0.02 = 0.49 + 0.04 = 0.53
        assertEquals(0.53f, h.state.dim, 1e-6f)
    }

    @Test
    fun `非有限调光进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.dim
        h.dispatch(CubiculumEvent.Dim(Float.NaN))
        assertEquals(CubiculumMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.dim, 1e-6f)
    }

    @Test
    fun `Reset 回种子但保留累计统计`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Occupy)
        h.dispatch(CubiculumEvent.Dim(0.8f))
        h.dispatch(CubiculumEvent.Reset)
        assertEquals(0.5f, h.state.spec.lampWarmth, 1e-6f)
        assertEquals(0, h.state.sleepers)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `统计快照计数且空基线为零`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Dim(-0.2f))
        h.dispatch(CubiculumEvent.Dim(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(Readingcubiculum2Stats.Empty.snapshot().values.all { it == 0 })
        val merged = Readingcubiculum2Stats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    // 主路径：入住 + 调光各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Occupy)
        h.dispatch(CubiculumEvent.Dim(0.4f))
        assertEquals(2, h.stats.successCount)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = fresh()
        h.dispatch(CubiculumEvent.Occupy)
        h.dispatch(CubiculumEvent.Leave)
        h.dispatch(CubiculumEvent.Dim(0.3f))
        assertEquals(3, h.stats.eventTotal)
    }
}
