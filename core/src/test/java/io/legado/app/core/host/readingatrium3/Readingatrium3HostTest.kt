package io.legado.app.core.host.readingatrium3

import io.legado.app.core.host.readingatrium3.Atrium3State
import io.legado.app.core.host.readingatrium3.Readingatrium3Event
import io.legado.app.core.host.readingatrium3.Readingatrium3Host
import io.legado.app.core.host.readingatrium3.Readingatrium3Mark
import io.legado.app.core.host.readingatrium3.Readingatrium3Stage
import io.legado.app.core.host.readingatrium3.Readingatrium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 中庭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingatrium3HostTest {

    @Test
    fun `fresh host starts empty with zero airiness and not draughty`() {
        val h = Readingatrium3Host()
        assertEquals(Readingatrium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.airiness, 1e-6f)
        assertFalse(h.state.draughty)
    }

    @Test
    fun `set court lands ready with configured court`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        assertEquals(Readingatrium3Stage.Ready, h.stage)
        assertEquals(4000, h.state.spec.courtMm)
    }

    @Test
    fun `full court and full porticoes computes full airiness`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(8000))
        h.dispatch(Readingatrium3Event.SetPorticoes(8))
        assertEquals(1f, h.state.airiness, 1e-6f)
        assertEquals(Readingatrium3Stage.Degraded, h.stage)
    }

    @Test
    fun `min court and zero porticoes computes eight point two five hundredths`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(1200))
        h.dispatch(Readingatrium3Event.SetPorticoes(0))
        assertEquals(0.0825f, h.state.airiness, 1e-4f)
    }

    @Test
    fun `mid court and mid porticoes computes half airiness`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertEquals(0.5f, h.state.airiness, 1e-6f)
    }

    @Test
    fun `court seven thousand marks draughty`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(7000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertTrue(h.state.draughty)
        assertEquals(1, h.stats.draughtyCount)
        assertEquals(Readingatrium3Stage.Degraded, h.stage)
        assertEquals(Readingatrium3Mark.DRAUGHTY, h.lastMark)
    }

    @Test
    fun `court six thousand stays not draughty at gate`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(6000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertFalse(h.state.draughty)
        assertEquals(0, h.stats.draughtyCount)
    }

    @Test
    fun `court below twelve hundred and above eight thousand both clamp`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(300))
        assertEquals(1200, h.state.spec.courtMm)
        h.dispatch(Readingatrium3Event.SetCourt(9900))
        assertEquals(8000, h.state.spec.courtMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingatrium3Stage.Degraded, h.stage)
    }

    @Test
    fun `porticoes below zero and above eight both clamp`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        h.dispatch(Readingatrium3Event.SetPorticoes(-2))
        assertEquals(0, h.state.spec.porticoes)
        h.dispatch(Readingatrium3Event.SetPorticoes(12))
        assertEquals(8, h.state.spec.porticoes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `porticoes before court is rejected and stays empty`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertEquals(Readingatrium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingatrium3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeated same court is idempotent and unchanged`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        val before: Atrium3State = h.state
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingatrium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before.airiness, h.state.airiness, 1e-6f)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `repeated same porticoes is idempotent`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(4, h.state.spec.porticoes)
    }

    @Test
    fun `draughty flips off when court lowered below gate`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(7000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertTrue(h.state.draughty)
        h.dispatch(Readingatrium3Event.SetCourt(5000))
        assertFalse(h.state.draughty)
        assertEquals(1, h.stats.draughtyCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(300))
        h.dispatch(Readingatrium3Event.SetPorticoes(12))
        h.dispatch(Readingatrium3Event.Reset)
        assertEquals(Readingatrium3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.courtMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(300))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingatrium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `court only keeps zero airiness and judges draughty alone`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(7000))
        assertEquals(0f, h.state.airiness, 1e-6f)
        assertTrue(h.state.draughty)
        h.dispatch(Readingatrium3Event.SetCourt(5000))
        assertFalse(h.state.draughty)
        assertEquals(0f, h.state.airiness, 1e-6f)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(4000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `repeated porticoes event does not re-count draughty`() {
        val h = Readingatrium3Host()
        h.dispatch(Readingatrium3Event.SetCourt(7000))
        h.dispatch(Readingatrium3Event.SetPorticoes(4))
        assertTrue(h.state.draughty)
        assertEquals(1, h.stats.draughtyCount)
        h.dispatch(Readingatrium3Event.SetPorticoes(5))
        assertTrue(h.state.draughty)
        assertEquals(1, h.stats.draughtyCount)
    }
}
