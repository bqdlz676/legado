package io.legado.app.core.host.inklace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 紫胶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InklaceHostTest {

    @Test
    fun `fresh host starts empty with zero purple and no scorched`() {
        val h = InklaceHost()
        assertEquals(InklaceStage.Empty, h.stage)
        assertEquals(0f, h.state.purple, 1e-4f)
        assertFalse(h.state.scorched)
        assertEquals(0f, h.state.spec.shellacRatio, 1e-4f)
        assertEquals(0, h.state.spec.boilMinutes)
    }

    @Test
    fun `set ratio seeds condition and lands ready`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        assertEquals(InklaceStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.shellacRatio, 1e-4f)
    }

    @Test
    fun `standard ratio and boil compute purple without scorched`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(30))
        // 0.5×0.8 + 30/90×0.2 = 0.4 + 0.0667 = 0.4667，30 分钟不判焦化。
        assertEquals(0.4667f, h.state.purple, 1e-3f)
        assertFalse(h.state.scorched)
        assertEquals(InklaceStage.Ready, h.stage)
    }

    @Test
    fun `ratio below zero clamps to zero and above one clamps to one`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(-0.2f))
        assertEquals(0f, h.state.spec.shellacRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InklaceEvent.SetRatio(1.5f))
        assertEquals(1f, h.state.spec.shellacRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `boil below zero clamps to zero and above ninety clamps to ninety`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(-5))
        assertEquals(0, h.state.spec.boilMinutes)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InklaceEvent.SetBoil(120))
        assertEquals(90, h.state.spec.boilMinutes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high boil marks scorched and degrades`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(80))
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.scorchedCount)
        assertEquals(InklaceMark.SCORCHED, h.lastMark)
        assertEquals(InklaceStage.Degraded, h.stage)
    }

    @Test
    fun `boil exactly seventy five does not scorched`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(75))
        // 严格大于 75 才判焦化，临界值 75 不判。
        assertFalse(h.state.scorched)
    }

    @Test
    fun `boil seventy six scorched`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(76))
        assertTrue(h.state.scorched)
    }

    @Test
    fun `ratio event reads back scorched without double counting`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(80))
        h.dispatch(InklaceEvent.SetRatio(0.6f))
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.scorchedCount)
        assertEquals(InklaceMark.PLAIN, h.lastMark)
    }

    @Test
    fun `purple reaches one at full ratio and longest boil`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(1f))
        h.dispatch(InklaceEvent.SetBoil(90))
        assertEquals(1f, h.state.purple, 1e-4f)
        assertTrue(h.state.purple <= 1f)
    }

    @Test
    fun `purple stays zero at bare ratio and zero boil`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0f))
        h.dispatch(InklaceEvent.SetBoil(0))
        assertEquals(0f, h.state.purple, 1e-4f)
        assertTrue(h.state.purple >= 0f)
    }

    @Test
    fun `repeating same ratio and boil is idempotent`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(30))
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(30))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InklaceMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.4667f, h.state.purple, 1e-3f)
    }

    @Test
    fun `set boil before ratio is rejected and stays empty`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetBoil(30))
        assertEquals(InklaceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklaceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan ratio enters failed and later events are rejected`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(Float.NaN))
        assertEquals(InklaceStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InklaceEvent.SetBoil(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklaceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite ratio enters failed`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(Float.POSITIVE_INFINITY))
        assertEquals(InklaceStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        h.dispatch(InklaceEvent.SetBoil(30))
        h.dispatch(InklaceEvent.Reset)
        assertEquals(InklaceStage.Empty, h.stage)
        assertEquals(0f, h.state.purple, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(-0.2f))
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        assertEquals(InklaceStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.shellacRatio, 1e-4f)
    }

    @Test
    fun `clamped high boil still reads scorched`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(0.5f))
        // 原始 120 夹回上限 90，90 > 75 仍判焦化；钳制与焦化两条判定独立。
        h.dispatch(InklaceEvent.SetBoil(120))
        assertEquals(90, h.state.spec.boilMinutes)
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(-0.2f))
        h.dispatch(InklaceEvent.SetRatio(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InklaceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ratio field`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(Float.NaN))
        assertTrue(h.reason!!.contains("占比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InklaceHost()
        h.dispatch(InklaceEvent.SetRatio(Float.POSITIVE_INFINITY))
        h.dispatch(InklaceEvent.Reset)
        assertEquals(InklaceStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InklaceMark.PLAIN, h.lastMark)
    }
}
