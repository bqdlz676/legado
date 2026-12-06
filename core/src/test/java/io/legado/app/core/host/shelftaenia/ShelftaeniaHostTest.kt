package io.legado.app.core.host.shelftaenia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 带饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelftaeniaHostTest {

    @Test
    fun `fresh host starts empty with zero rhythm and no looseness`() {
        val h = ShelftaeniaHost()
        assertEquals(ShelftaeniaStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.loosened)
    }

    @Test
    fun `set band seeds condition and lands ready`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        assertEquals(ShelftaeniaStage.Ready, h.stage)
        assertEquals(20f, h.state.spec.bandWidthMm, 1e-4f)
    }

    @Test
    fun `standard band and turns compute half rhythm without looseness`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(4))
        // 20/40×0.5 + 4/8×0.5 = 0.25 + 0.25 = 0.5，圈数 4 不判松脱。
        assertEquals(0.5f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.loosened)
        assertEquals(ShelftaeniaStage.Ready, h.stage)
    }

    @Test
    fun `band below two clamps to two and counts clamped`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(0.5f))
        assertEquals(2f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftaeniaMark.CLAMPED, h.lastMark)
        assertEquals(ShelftaeniaStage.Degraded, h.stage)
    }

    @Test
    fun `band above forty clamps to forty`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(60f))
        assertEquals(40f, h.state.spec.bandWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turns below one clamps to one and turns above eight clamps to eight`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(-3))
        assertEquals(1, h.state.spec.wrapTurns)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelftaeniaEvent.SetTurns(20))
        assertEquals(8, h.state.spec.wrapTurns)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `one turn marks loosened and degrades`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(1))
        assertTrue(h.state.loosened)
        assertEquals(1, h.stats.loosenedCount)
        assertEquals(ShelftaeniaMark.LOOSENED, h.lastMark)
        assertEquals(ShelftaeniaStage.Degraded, h.stage)
    }

    @Test
    fun `two turns does not loosen`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(2))
        assertFalse(h.state.loosened)
        assertEquals(ShelftaeniaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max band and turns yield full rhythm`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(40f))
        h.dispatch(ShelftaeniaEvent.SetTurns(8))
        assertEquals(1f, h.state.rhythm, 1e-4f)
        assertFalse(h.state.loosened)
    }

    @Test
    fun `repeating same band and turns is idempotent`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(4))
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelftaeniaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.rhythm, 1e-4f)
    }

    @Test
    fun `set turns before band is rejected and stays empty`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetTurns(4))
        assertEquals(ShelftaeniaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftaeniaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite band enters failed and later events are rejected`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(Float.POSITIVE_INFINITY))
        assertEquals(ShelftaeniaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelftaeniaEvent.SetTurns(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftaeniaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(20f))
        h.dispatch(ShelftaeniaEvent.SetTurns(4))
        h.dispatch(ShelftaeniaEvent.Reset)
        assertEquals(ShelftaeniaStage.Empty, h.stage)
        assertEquals(0f, h.state.rhythm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelftaeniaHost()
        h.dispatch(ShelftaeniaEvent.SetBand(0.5f))
        h.dispatch(ShelftaeniaEvent.SetBand(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelftaeniaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
