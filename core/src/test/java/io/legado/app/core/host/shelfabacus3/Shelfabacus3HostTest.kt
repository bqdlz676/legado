package io.legado.app.core.host.shelfabacus3

import io.legado.app.core.host.shelfabacus3.Shelfabacus3Event
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Host
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Mark
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Stage
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfabacus3HostTest {

    @Test
    fun `fresh host starts empty with zero crisp and not chipped`() {
        val h = Shelfabacus3Host()
        assertEquals(Shelfabacus3Stage.Empty, h.stage)
        assertEquals(0f, h.state.crisp, 1e-6f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `full pillar and four mouldings computes full crisp`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(60))
        h.dispatch(Shelfabacus3Event.SetMouldings(4))
        assertEquals(1f, h.state.crisp, 1e-6f)
        assertEquals(Shelfabacus3Stage.Ready, h.stage)
    }

    @Test
    fun `narrowest pillar and no mouldings computes low crisp`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(8))
        h.dispatch(Shelfabacus3Event.SetMouldings(0))
        assertEquals(0.0533f, h.state.crisp, 1e-3f)
    }

    @Test
    fun `mid pillar and two mouldings computes half crisp`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        h.dispatch(Shelfabacus3Event.SetMouldings(2))
        assertEquals(0.5f, h.state.crisp, 1e-3f)
    }

    @Test
    fun `pillar ten marks chipped and counts`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(10))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(Shelfabacus3Mark.CHIPPED, h.lastMark)
        assertEquals(Shelfabacus3Stage.Degraded, h.stage)
    }

    @Test
    fun `pillar fourteen stays not chipped`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(14))
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `mouldings event keeps chipped mark without double count`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(10))
        assertTrue(h.state.chipped)
        h.dispatch(Shelfabacus3Event.SetMouldings(2))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
    }

    @Test
    fun `pillar below eight clamps to eight`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(3))
        assertEquals(8, h.state.spec.pillarMm)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Shelfabacus3Mark.CLAMPED, h.lastMark)
        assertEquals(Shelfabacus3Stage.Degraded, h.stage)
    }

    @Test
    fun `pillar above sixty clamps to sixty`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(80))
        assertEquals(60, h.state.spec.pillarMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `mouldings below zero clamps to zero`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        h.dispatch(Shelfabacus3Event.SetMouldings(-2))
        assertEquals(0, h.state.spec.mouldings)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `mouldings above four clamps to four`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        h.dispatch(Shelfabacus3Event.SetMouldings(9))
        assertEquals(4, h.state.spec.mouldings)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting mouldings before pillar stays empty and rejected`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetMouldings(2))
        assertEquals(Shelfabacus3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfabacus3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical pillar is idempotent`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        h.dispatch(Shelfabacus3Event.SetMouldings(2))
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfabacus3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical mouldings is idempotent`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        h.dispatch(Shelfabacus3Event.SetMouldings(2))
        h.dispatch(Shelfabacus3Event.SetMouldings(2))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfabacus3Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(80))
        h.dispatch(Shelfabacus3Event.SetMouldings(9))
        h.dispatch(Shelfabacus3Event.Reset)
        assertEquals(Shelfabacus3Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(80))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfabacus3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：柱宽等于下限 8 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `pillar equal lower bound clamps neither`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(8))
        assertEquals(8, h.state.spec.pillarMm)
        assertEquals(Shelfabacus3Mark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：线脚等于上限 4 不钳制，不计 clamped。
    @Test
    fun `mouldings equal upper bound clamps neither`() {
        val h = Shelfabacus3Host()
        h.dispatch(Shelfabacus3Event.SetPillar(30))
        h.dispatch(Shelfabacus3Event.SetMouldings(4))
        assertEquals(4, h.state.spec.mouldings)
        assertEquals(0, h.stats.clampedCount)
    }
}
