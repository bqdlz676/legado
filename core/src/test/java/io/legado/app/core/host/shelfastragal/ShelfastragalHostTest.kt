package io.legado.app.core.host.shelfastragal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架半圆线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfastragalHostTest {

    @Test
    fun `fresh host starts empty with zero roundness and no blunted`() {
        val h = ShelfastragalHost()
        assertEquals(ShelfastragalStage.Empty, h.stage)
        assertEquals(0f, h.state.roundness, 1e-4f)
        assertFalse(h.state.blunted)
    }

    @Test
    fun `set radius seeds condition and lands ready`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        assertEquals(ShelfastragalStage.Ready, h.stage)
        assertEquals(10f, h.state.spec.mouldRadiusMm, 1e-4f)
    }

    @Test
    fun `standard radius and grooves compute half roundness without blunted`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        // 10/20×0.6 + 3/6×0.4 = 0.3 + 0.2 = 0.5，不判断圆。
        assertEquals(0.5f, h.state.roundness, 1e-4f)
        assertFalse(h.state.blunted)
        assertEquals(ShelfastragalStage.Ready, h.stage)
    }

    @Test
    fun `radius below one clamps to one and counts clamped`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(0.5f))
        assertEquals(1f, h.state.spec.mouldRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfastragalMark.CLAMPED, h.lastMark)
        assertEquals(ShelfastragalStage.Degraded, h.stage)
    }

    @Test
    fun `radius above twenty clamps to twenty`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(30f))
        assertEquals(20f, h.state.spec.mouldRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grooves below zero clamps to zero and above six clamps to six`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        h.dispatch(ShelfastragalEvent.SetGrooves(-2))
        assertEquals(0, h.state.spec.grooveCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfastragalEvent.SetGrooves(9))
        assertEquals(6, h.state.spec.grooveCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `small radius marks blunted and degrades`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(2.5f))
        assertTrue(h.state.blunted)
        assertEquals(1, h.stats.bluntedCount)
        assertEquals(ShelfastragalMark.BLUNTED, h.lastMark)
        assertEquals(ShelfastragalStage.Degraded, h.stage)
    }

    @Test
    fun `radius exactly three does not blunt`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(3f))
        // 严格小于 3 才判断圆，临界值 3 不判。
        assertFalse(h.state.blunted)
        assertEquals(0.09f, h.state.roundness, 1e-4f)
    }

    @Test
    fun `groove event reads back blunted without double counting`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(2f))
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        assertTrue(h.state.blunted)
        assertEquals(1, h.stats.bluntedCount)
        assertEquals(ShelfastragalMark.PLAIN, h.lastMark)
    }

    @Test
    fun `roundness never exceeds one even at full radius and grooves`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(20f))
        h.dispatch(ShelfastragalEvent.SetGrooves(6))
        assertEquals(1f, h.state.roundness, 1e-4f)
        assertTrue(h.state.roundness <= 1f)
    }

    @Test
    fun `repeating same radius and grooves is idempotent`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfastragalMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.roundness, 1e-4f)
    }

    @Test
    fun `set grooves before radius is rejected and stays empty`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        assertEquals(ShelfastragalStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfastragalMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan radius enters failed and later events are rejected`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(Float.NaN))
        assertEquals(ShelfastragalStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfastragalMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(ShelfastragalStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        h.dispatch(ShelfastragalEvent.SetGrooves(3))
        h.dispatch(ShelfastragalEvent.Reset)
        assertEquals(ShelfastragalStage.Empty, h.stage)
        assertEquals(0f, h.state.roundness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(0.5f))
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        assertEquals(ShelfastragalStage.Degraded, h.stage)
        assertEquals(10f, h.state.spec.mouldRadiusMm, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(0.5f))
        h.dispatch(ShelfastragalEvent.SetRadius(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfastragalStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：半径等于下限 1mm 不钳制，回读 1、不计 clamped（磨圆闸门另判，不臆断标记方向）。
    @Test
    fun `radius equal lower bound clamps neither`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(1f))
        assertEquals(1f, h.state.spec.mouldRadiusMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：凹槽数等于上限 6 不钳制，不计 clamped。
    @Test
    fun `grooves equal upper bound clamps neither`() {
        val h = ShelfastragalHost()
        h.dispatch(ShelfastragalEvent.SetRadius(10f))
        h.dispatch(ShelfastragalEvent.SetGrooves(6))
        assertEquals(6, h.state.spec.grooveCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
