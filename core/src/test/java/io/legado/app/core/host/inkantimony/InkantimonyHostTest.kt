package io.legado.app.core.host.inkantimony

import io.legado.app.core.host.inkantimony.InkantimonyEvent
import io.legado.app.core.host.inkantimony.InkantimonyHost
import io.legado.app.core.host.inkantimony.InkantimonyMark
import io.legado.app.core.host.inkantimony.InkantimonyStage
import io.legado.app.core.host.inkantimony.InkantimonyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锑黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkantimonyHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkantimonyHost()
        assertEquals(InkantimonyStage.Empty, h.stage)
        assertEquals(0f, h.state.coverage, 1e-4f)
        assertFalse(h.state.exuded)
    }

    @Test
    fun `normal pair forty powder five hundred temp keeps ready`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(500))
        assertEquals(InkantimonyStage.Ready, h.stage)
        assertEquals(0.48044f, h.state.coverage, 1e-3f)
        assertFalse(h.state.exuded)
        assertEquals(0, h.stats.exudedCount)
    }

    @Test
    fun `powder below minimum clamps to one`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(0f))
        assertEquals(1f, h.state.spec.powderMicron, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkantimonyMark.CLAMPED, h.lastMark)
        assertEquals(InkantimonyStage.Degraded, h.stage)
    }

    @Test
    fun `powder above maximum clamps to eighty`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(100f))
        assertEquals(80f, h.state.spec.powderMicron, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp below minimum clamps to two hundred`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(100))
        assertEquals(200, h.state.spec.fireTempC)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp above maximum clamps to eleven hundred`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(1300))
        assertEquals(1100, h.state.spec.fireTempC)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oven above nine hundred triggers exuded and degrades`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(1000))
        assertTrue(h.state.exuded)
        assertEquals(1, h.stats.exudedCount)
        assertEquals(InkantimonyMark.EXUDED, h.lastMark)
        assertEquals(InkantimonyStage.Degraded, h.stage)
    }

    @Test
    fun `powder event after exuded does not double count`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(1000))
        h.dispatch(InkantimonyEvent.SetPowder(30f))
        assertEquals(1, h.stats.exudedCount)
    }

    @Test
    fun `oven within range keeps exuded false`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(850))
        assertFalse(h.state.exuded)
        assertEquals(0, h.stats.exudedCount)
    }

    @Test
    fun `repeated identical powder is idempotent`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(500))
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkantimonyMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical temp is idempotent`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(500))
        h.dispatch(InkantimonyEvent.SetTemp(500))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkantimonyMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting temp before powder stays empty and rejected`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetTemp(500))
        assertEquals(InkantimonyStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkantimonyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite powder enters failed and later events are rejected`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(Float.NaN))
        assertEquals(InkantimonyStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkantimonyMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(500))
        h.dispatch(InkantimonyEvent.Reset)
        assertEquals(InkantimonyStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `coverage saturates at one for finest powder and hottest oven`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(1f))
        h.dispatch(InkantimonyEvent.SetTemp(1100))
        assertEquals(1f, h.state.coverage, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(100f))
        h.dispatch(InkantimonyEvent.SetTemp(500))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkantimonyStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names powder field`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(Float.NaN))
        assertTrue(h.reason!!.contains("矿粉细度"))
    }

    @Test
    fun `reset clears failed reason and mark`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(Float.NaN))
        h.dispatch(InkantimonyEvent.Reset)
        assertEquals(InkantimonyStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkantimonyMark.PLAIN, h.lastMark)
    }

    @Test
    fun `oven exactly nine hundred does not exude`() {
        val h = InkantimonyHost()
        h.dispatch(InkantimonyEvent.SetPowder(40f))
        h.dispatch(InkantimonyEvent.SetTemp(900))
        assertFalse(h.state.exuded)
        assertEquals(0, h.stats.exudedCount)
    }
}
