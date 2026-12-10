package io.legado.app.core.host.inkpit

import io.legado.app.core.host.inkpit.InkpitEvent
import io.legado.app.core.host.inkpit.InkpitHost
import io.legado.app.core.host.inkpit.InkpitMark
import io.legado.app.core.host.inkpit.InkpitStage
import io.legado.app.core.host.inkpit.InkpitStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨池坑状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpitHostTest {

    @Test
    fun `fresh host starts empty with zero reserve`() {
        val h = InkpitHost()
        assertEquals(InkpitStage.Empty, h.stage)
        assertEquals(0f, h.state.reserve, 0.0001f)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `moderate depth and water lands ready with computed reserve`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(9f))
        assertEquals(InkpitStage.Ready, h.stage)
        assertEquals(0.5f, h.state.reserve, 0.0001f)
        assertFalse(h.state.overflow)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `depth above twelve clamps to max`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(20f))
        assertEquals(12f, h.state.spec.depthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpitStage.Degraded, h.stage)
    }

    @Test
    fun `depth below one clamps to one`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(-2f))
        assertEquals(1f, h.state.spec.depthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `water above forty clamps to max`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(50f))
        assertEquals(40f, h.state.spec.waterMl, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `water below zero clamps to zero`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(-5f))
        assertEquals(0f, h.state.spec.waterMl, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `water over capacity marks overflow`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(4f))
        h.dispatch(InkpitEvent.SetWater(13f))
        assertTrue(h.state.overflow)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(InkpitStage.Degraded, h.stage)
    }

    @Test
    fun `repeated depth event is idempotent`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(9f))
        h.dispatch(InkpitEvent.SetDepth(6f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpitMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated water event is idempotent`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(9f))
        val before = h.stats.successCount
        h.dispatch(InkpitEvent.SetWater(9f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkpitMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(9f))
        h.dispatch(InkpitEvent.Reset)
        assertEquals(InkpitStage.Empty, h.stage)
        assertEquals(0f, h.state.reserve, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(20f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkpitStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `water event before depth is rejected`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetWater(5f))
        assertEquals(InkpitStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpitMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth lands failed and rejected`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(Float.NaN))
        assertEquals(InkpitStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkpitEvent.SetDepth(6f))
        assertEquals(InkpitStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reserve caps at one when water reaches capacity`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(2f))
        h.dispatch(InkpitEvent.SetWater(6f))
        assertEquals(1f, h.state.reserve, 0.0001f)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `failed reason names depth field`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(Float.NaN))
        assertTrue(h.reason!!.contains("坑深"))
    }

    @Test
    fun `failed reason names water field`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(6f))
        h.dispatch(InkpitEvent.SetWater(Float.NaN))
        assertTrue(h.reason!!.contains("水量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpitHost()
        h.dispatch(InkpitEvent.SetDepth(Float.POSITIVE_INFINITY))
        h.dispatch(InkpitEvent.Reset)
        assertEquals(InkpitStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpitMark.PLAIN, h.lastMark)
    }
}
