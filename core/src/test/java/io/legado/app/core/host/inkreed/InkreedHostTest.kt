package io.legado.app.core.host.inkreed

import io.legado.app.core.host.inkreed.InkreedEvent
import io.legado.app.core.host.inkreed.InkreedHost
import io.legado.app.core.host.inkreed.InkreedMark
import io.legado.app.core.host.inkreed.InkreedStage
import io.legado.app.core.host.inkreed.InkreedStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨苇状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkreedHostTest {

    @Test
    fun `fresh host starts empty with zero sparse`() {
        val h = InkreedHost()
        assertEquals(InkreedStage.Empty, h.stage)
        assertEquals(0f, h.state.sparse, 0.0001f)
        assertFalse(h.state.messy)
    }

    @Test
    fun `moderate stalks and wetness land ready with computed sparse`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        assertEquals(InkreedStage.Ready, h.stage)
        assertEquals(0.5f, h.state.sparse, 0.0001f)
        assertFalse(h.state.messy)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stalks above twenty clamps to max`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(30))
        assertEquals(20, h.state.spec.stalkCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stalks below three clamps to min`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(0))
        assertEquals(3, h.state.spec.stalkCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wetness above one clamps to max`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(1.5f))
        assertEquals(1f, h.state.spec.inkWetness, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wetness below zero clamps to min`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(-0.2f))
        assertEquals(0f, h.state.spec.inkWetness, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `crowded sparse reed marks messy and degrades`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(3))
        h.dispatch(InkreedEvent.SetWetness(1f))
        assertEquals(0.91f, h.state.sparse, 0.0001f)
        assertTrue(h.state.messy)
        assertEquals(1, h.stats.messyCount)
        assertEquals(InkreedStage.Degraded, h.stage)
    }

    @Test
    fun `sparse exactly eighty five does not mark messy`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(3))
        h.dispatch(InkreedEvent.SetWetness(0.85f))
        assertEquals(0.85f, h.state.sparse, 0.0001f)
        assertFalse(h.state.messy)
        assertEquals(0, h.stats.messyCount)
        assertEquals(InkreedStage.Ready, h.stage)
    }

    @Test
    fun `repeated stalks event is idempotent`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        h.dispatch(InkreedEvent.SetStalks(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkreedMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated wetness event is idempotent`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        val before = h.stats.successCount
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkreedMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        h.dispatch(InkreedEvent.Reset)
        assertEquals(InkreedStage.Empty, h.stage)
        assertEquals(0f, h.state.sparse, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(30))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkreedStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set wetness before stalks is rejected`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        assertEquals(InkreedStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkreedMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite wetness lands failed and rejected`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(Float.NaN))
        assertEquals(InkreedStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkreedEvent.SetWetness(0.5f))
        assertEquals(InkreedStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `dense dry reed has zero sparse and is not messy`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(20))
        h.dispatch(InkreedEvent.SetWetness(0f))
        assertEquals(0f, h.state.sparse, 0.0001f)
        assertFalse(h.state.messy)
        assertEquals(0, h.stats.messyCount)
    }

    @Test
    fun `failed reason names wetness field`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names wetness field 用例应产出 reason" }
        assertTrue(reason.contains("墨润"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkreedHost()
        h.dispatch(InkreedEvent.SetStalks(10))
        h.dispatch(InkreedEvent.SetWetness(Float.POSITIVE_INFINITY))
        h.dispatch(InkreedEvent.Reset)
        assertEquals(InkreedStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkreedMark.PLAIN, h.lastMark)
    }
}
