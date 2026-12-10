package io.legado.app.core.host.inkslab

import io.legado.app.core.host.inkslab.InkslabEvent
import io.legado.app.core.host.inkslab.InkslabHost
import io.legado.app.core.host.inkslab.InkslabMark
import io.legado.app.core.host.inkslab.InkslabStage
import io.legado.app.core.host.inkslab.InkslabStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨石台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkslabHostTest {

    @Test
    fun `fresh host starts empty with zero density and not needing water`() {
        val h = InkslabHost()
        assertEquals(InkslabStage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-4f)
        assertFalse(h.state.needWater)
        assertEquals(0f, h.state.spec.waterMl, 1e-4f)
        assertEquals(0, h.state.spec.grindTurns)
    }

    @Test
    fun `set water seeds condition and lands ready`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(10f))
        assertEquals(InkslabStage.Ready, h.stage)
        assertEquals(10f, h.state.spec.waterMl, 1e-4f)
        assertEquals(0.2f, h.state.density, 1e-4f)
    }

    @Test
    fun `negative water clamps to zero and counts clamped`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(-3f))
        assertEquals(0f, h.state.spec.waterMl, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkslabStage.Degraded, h.stage)
        assertEquals(InkslabMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `water above thirty clamps to thirty`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(40f))
        assertEquals(30f, h.state.spec.waterMl, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turns out of range clamp to bounds`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(10f))
        h.dispatch(InkslabEvent.SetTurns(-5))
        assertEquals(0, h.state.spec.grindTurns)
        h.dispatch(InkslabEvent.SetTurns(700))
        assertEquals(600, h.state.spec.grindTurns)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `dry heavy grinding flags need water and counts it`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(1f))
        h.dispatch(InkslabEvent.SetTurns(150))
        assertTrue(h.state.needWater)
        assertEquals(1, h.stats.needWaterCount)
        assertEquals(InkslabMark.NEED_WATER, h.lastMark)
        assertEquals(InkslabStage.Degraded, h.stage)
    }

    @Test
    fun `set turns before water set is rejected and stays empty`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetTurns(120))
        assertEquals(InkslabStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkslabMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.grindTurns)
    }

    @Test
    fun `repeating same water and turns is idempotent and keeps state`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(10f))
        h.dispatch(InkslabEvent.SetTurns(300))
        h.dispatch(InkslabEvent.SetWater(10f))
        h.dispatch(InkslabEvent.SetTurns(300))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkslabMark.IDEMPOTENT, h.lastMark)
        assertEquals(300, h.state.spec.grindTurns)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(-3f))
        h.dispatch(InkslabEvent.SetWater(-3f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `density blends water and turns contributions`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(10f))
        h.dispatch(InkslabEvent.SetTurns(300))
        assertEquals(0.5f, h.state.density, 1e-4f)
    }

    @Test
    fun `sufficient water suppresses need water`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(10f))
        h.dispatch(InkslabEvent.SetTurns(150))
        assertFalse(h.state.needWater)
        assertEquals(0, h.stats.needWaterCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(1f))
        h.dispatch(InkslabEvent.SetTurns(150))
        h.dispatch(InkslabEvent.Reset)
        assertEquals(InkslabStage.Empty, h.stage)
        assertFalse(h.state.needWater)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite water enters failed and later events are rejected`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(Float.NaN))
        assertEquals(InkslabStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkslabEvent.SetTurns(200))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkslabMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(-3f))
        h.dispatch(InkslabEvent.SetWater(-3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = InkslabStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names water field`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names water field 用例应产出 reason" }
        assertTrue(reason.contains("水量"))
    }

    @Test
    fun `dry gate equal boundaries do not need water`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(2f))
        h.dispatch(InkslabEvent.SetTurns(100))
        // 水量严格 <2 且圈数严格 >100 才需续水，两等号边界都不入。
        assertFalse(h.state.needWater)
        assertEquals(0, h.stats.needWaterCount)
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkslabHost()
        h.dispatch(InkslabEvent.SetWater(Float.POSITIVE_INFINITY))
        h.dispatch(InkslabEvent.Reset)
        assertEquals(InkslabStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkslabMark.PLAIN, h.lastMark)
    }
}
