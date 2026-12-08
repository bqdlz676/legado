package io.legado.app.core.host.inkpararealgar

import io.legado.app.core.host.inkpararealgar.InkpararealgarEvent
import io.legado.app.core.host.inkpararealgar.InkpararealgarHost
import io.legado.app.core.host.inkpararealgar.InkpararealgarMark
import io.legado.app.core.host.inkpararealgar.InkpararealgarStage
import io.legado.app.core.host.inkpararealgar.InkpararealgarStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雌黄显色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpararealgarHostTest {

    @Test
    fun `fresh host starts empty with zero yellow and no orange shift`() {
        val h = InkpararealgarHost()
        assertEquals(InkpararealgarStage.Empty, h.stage)
        assertEquals(0f, h.state.yellow, 1e-4f)
        assertFalse(h.state.orangeShift)
    }

    @Test
    fun `set powder seeds condition and leaves host non empty`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        assertTrue(h.stage != InkpararealgarStage.Empty)
        assertEquals(0.5f, h.state.spec.powderRatio, 1e-4f)
    }

    @Test
    fun `full powder and zero sun land ready without orange shift`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(1f))
        h.dispatch(InkpararealgarEvent.SetSun(0))
        // 1×0.75 + 24/24×0.25 = 0.75 + 0.25 = 1.0；日照 0 不大于 16，不转橙。
        assertEquals(1.0f, h.state.yellow, 1e-4f)
        assertFalse(h.state.orangeShift)
        assertEquals(InkpararealgarStage.Ready, h.stage)
    }

    @Test
    fun `yellow blends powder and sun parts`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(12))
        // 0.5×0.75 + (24-12)/24×0.25 = 0.375 + 0.125 = 0.5。
        assertEquals(0.5f, h.state.yellow, 1e-4f)
    }

    @Test
    fun `powder below zero clamps to zero and counts clamped`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(-0.2f))
        assertEquals(0f, h.state.spec.powderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpararealgarMark.CLAMPED, h.lastMark)
        assertEquals(InkpararealgarStage.Degraded, h.stage)
    }

    @Test
    fun `powder above one clamps to one`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(1.5f))
        assertEquals(1f, h.state.spec.powderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sun below zero clamps to zero`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(-5))
        assertEquals(0, h.state.spec.sunlightHours)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpararealgarMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `sun above twenty four clamps to twenty four`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(30))
        assertEquals(24, h.state.spec.sunlightHours)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `long sun hours are flagged orange shift`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(20))
        // 日照 20 > 16，判转橙。
        assertTrue(h.state.orangeShift)
        assertEquals(1, h.stats.orangeShiftCount)
        assertEquals(InkpararealgarMark.ORANGESHIFT, h.lastMark)
        assertEquals(InkpararealgarStage.Degraded, h.stage)
    }

    @Test
    fun `sun exactly sixteen does not shift orange`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(16))
        // 日照 16 不满足严格大于 16，不判转橙。
        assertFalse(h.state.orangeShift)
        assertEquals(0, h.stats.orangeShiftCount)
    }

    @Test
    fun `repeating same powder and sun is idempotent`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(12))
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(12))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkpararealgarMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.yellow, 1e-4f)
    }

    @Test
    fun `sun before powder is rejected and stays empty`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetSun(12))
        assertEquals(InkpararealgarStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpararealgarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite powder enters failed and later events are rejected`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(Float.NaN))
        assertEquals(InkpararealgarStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkpararealgarEvent.SetSun(5))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpararealgarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        h.dispatch(InkpararealgarEvent.SetSun(12))
        h.dispatch(InkpararealgarEvent.Reset)
        assertEquals(InkpararealgarStage.Empty, h.stage)
        assertEquals(0f, h.state.yellow, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(1.5f))
        h.dispatch(InkpararealgarEvent.SetPowder(0.5f))
        assertEquals(InkpararealgarStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(1.5f))
        h.dispatch(InkpararealgarEvent.SetSun(20))
        h.dispatch(InkpararealgarEvent.SetSun(20))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["orangeShiftCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkpararealgarStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names powder field`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(Float.NaN))
        assertTrue(h.reason!!.contains("矿粉"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpararealgarHost()
        h.dispatch(InkpararealgarEvent.SetPowder(Float.POSITIVE_INFINITY))
        h.dispatch(InkpararealgarEvent.Reset)
        assertEquals(InkpararealgarStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpararealgarMark.PLAIN, h.lastMark)
    }
}
