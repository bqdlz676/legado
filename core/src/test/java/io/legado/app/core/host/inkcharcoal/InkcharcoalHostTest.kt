package io.legado.app.core.host.inkcharcoal

import io.legado.app.core.host.inkcharcoal.InkcharcoalEvent
import io.legado.app.core.host.inkcharcoal.InkcharcoalHost
import io.legado.app.core.host.inkcharcoal.InkcharcoalMark
import io.legado.app.core.host.inkcharcoal.InkcharcoalStage
import io.legado.app.core.host.inkcharcoal.InkcharcoalStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨炭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcharcoalHostTest {

    @Test
    fun `fresh host starts empty with zero density and no scorch`() {
        val h = InkcharcoalHost()
        assertEquals(InkcharcoalStage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-4f)
        assertFalse(h.state.scorched)
    }

    @Test
    fun `set blocks seeds condition and leaves host non empty`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        assertTrue(h.stage != InkcharcoalStage.Empty)
        assertEquals(8, h.state.spec.carbonBlockCount)
    }

    @Test
    fun `full blocks and moderate blackness reach high density without scorch`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(20))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.9f))
        // 20/20×0.5 + 0.9×0.5 = 0.5 + 0.45 = 0.95；0.9 ≤ 0.95 不判焦死。
        assertEquals(0.95f, h.state.density, 1e-3f)
        assertFalse(h.state.scorched)
        assertEquals(InkcharcoalStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `full blackness is flagged scorched`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(20))
        h.dispatch(InkcharcoalEvent.SetBlackness(1f))
        // 0.5 + 1×0.5 = 1.0；1.0 > 0.95 判焦死。
        assertEquals(1f, h.state.density, 1e-3f)
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.scorchedCount)
        assertEquals(InkcharcoalMark.SCORCHED, h.lastMark)
        assertEquals(InkcharcoalStage.Degraded, h.stage)
    }

    @Test
    fun `blackness exactly zero point nine five does not scorch`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(20))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.95f))
        // 0.5 + 0.95×0.5 = 0.975；闸门严格大于，等号不成立。
        assertEquals(0.975f, h.state.density, 1e-3f)
        assertFalse(h.state.scorched)
    }

    @Test
    fun `blackness just above gate scorches`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(20))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.96f))
        assertTrue(h.state.scorched)
        assertEquals(1, h.stats.scorchedCount)
    }

    @Test
    fun `blocks below one clamp to one and counts clamped`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(-3))
        assertEquals(1, h.state.spec.carbonBlockCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcharcoalMark.CLAMPED, h.lastMark)
        assertEquals(InkcharcoalStage.Degraded, h.stage)
    }

    @Test
    fun `blocks above twenty clamp to twenty`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(40))
        assertEquals(20, h.state.spec.carbonBlockCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `blackness below zero clamps to zero`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(-0.2f))
        assertEquals(0f, h.state.spec.inkBlackness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcharcoalMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `blackness above one clamps to one`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(1.3f))
        assertEquals(1f, h.state.spec.inkBlackness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same blocks and blackness is idempotent`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.6f))
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkcharcoalMark.IDEMPOTENT, h.lastMark)
        // 8/20×0.5 + 0.6×0.5 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.density, 1e-3f)
    }

    @Test
    fun `blackness before blocks is rejected and stays empty`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlackness(0.6f))
        assertEquals(InkcharcoalStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcharcoalMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite blackness enters failed and later events are rejected`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(Float.NaN))
        assertEquals(InkcharcoalStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcharcoalEvent.SetBlocks(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcharcoalMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite blackness enters failed`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(Float.POSITIVE_INFINITY))
        assertEquals(InkcharcoalStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(20))
        h.dispatch(InkcharcoalEvent.SetBlackness(1f))
        h.dispatch(InkcharcoalEvent.Reset)
        assertEquals(InkcharcoalStage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(-3))
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        assertEquals(InkcharcoalStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(-3))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.6f))
        h.dispatch(InkcharcoalEvent.SetBlackness(0.6f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkcharcoalStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names blackness field`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(Float.NaN))
        assertTrue(h.reason!!.contains("墨黑度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcharcoalHost()
        h.dispatch(InkcharcoalEvent.SetBlocks(8))
        h.dispatch(InkcharcoalEvent.SetBlackness(Float.POSITIVE_INFINITY))
        h.dispatch(InkcharcoalEvent.Reset)
        assertEquals(InkcharcoalStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcharcoalMark.PLAIN, h.lastMark)
    }
}
