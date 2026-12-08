package io.legado.app.core.host.inkorchid

import io.legado.app.core.host.inkorchid.InkorchidEvent
import io.legado.app.core.host.inkorchid.InkorchidHost
import io.legado.app.core.host.inkorchid.InkorchidMark
import io.legado.app.core.host.inkorchid.InkorchidStage
import io.legado.app.core.host.inkorchid.InkorchidStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨兰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkorchidHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkorchidHost()
        assertEquals(InkorchidStage.Empty, h.stage)
        assertEquals(0f, h.state.grace, 1e-4f)
        assertFalse(h.state.stiff)
    }

    @Test
    fun `moderate leaf and moisture land ready with computed grace`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        assertEquals(InkorchidStage.Ready, h.stage)
        assertEquals(0.75f, h.state.grace, 1e-4f)
        assertFalse(h.state.stiff)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `leaf below min and above max are clamped and degraded`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(-1f))
        assertEquals(2f, h.state.spec.leafWidthMm, 1e-4f)
        h.dispatch(InkorchidEvent.SetLeaf(25f))
        assertEquals(20f, h.state.spec.leafWidthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkorchidStage.Degraded, h.stage)
    }

    @Test
    fun `moisture below min and above max are clamped and degraded`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        h.dispatch(InkorchidEvent.SetMoisture(-0.2f))
        assertEquals(0f, h.state.spec.inkMoisture, 1e-4f)
        h.dispatch(InkorchidEvent.SetMoisture(1.5f))
        assertEquals(1f, h.state.spec.inkMoisture, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkorchidStage.Degraded, h.stage)
    }

    @Test
    fun `cramped dry orchid is stiff and degrades`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(20f))
        h.dispatch(InkorchidEvent.SetMoisture(0f))
        assertTrue(h.state.stiff)
        assertEquals(1, h.stats.stiffCount)
        // SetMoisture(0) 与当前规格完全相同判幂等早退，lastMark=IDEMPOTENT（Host.kt:幂等分支），覆盖前置 STIFF
        assertEquals(InkorchidMark.IDEMPOTENT, h.lastMark)
        assertEquals(InkorchidStage.Degraded, h.stage)
    }

    @Test
    fun `boundary excludes exactly zero three grace from stiff`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(20f))
        h.dispatch(InkorchidEvent.SetMoisture(0.6f))
        assertEquals(0.3f, h.state.grace, 1e-3f)
        assertFalse(h.state.stiff)
    }

    @Test
    fun `repeated identical leaf is idempotent`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkorchidMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical moisture is idempotent`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkorchidMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting moisture before leaf stays empty`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        assertEquals(InkorchidStage.Empty, h.stage)
        assertEquals(0.5f, h.state.spec.inkMoisture, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        h.dispatch(InkorchidEvent.Reset)
        assertEquals(InkorchidStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite leaf enters failed and later events are rejected`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(Float.NEGATIVE_INFINITY))
        assertEquals(InkorchidStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkorchidMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite moisture enters failed`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetMoisture(Float.NaN))
        assertEquals(InkorchidStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `fresh moist orchid is not stiff`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(8f))
        h.dispatch(InkorchidEvent.SetMoisture(1f))
        assertEquals(1f, h.state.grace, 1e-4f)
        assertFalse(h.state.stiff)
        assertEquals(0, h.stats.stiffCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(25f))
        h.dispatch(InkorchidEvent.SetMoisture(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkorchidStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names leaf field`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(Float.NEGATIVE_INFINITY))
        assertTrue(h.reason!!.contains("叶宽"))
    }

    @Test
    fun `failed reason names moisture field`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetMoisture(Float.NaN))
        assertTrue(h.reason!!.contains("墨润"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkorchidHost()
        h.dispatch(InkorchidEvent.SetLeaf(Float.POSITIVE_INFINITY))
        h.dispatch(InkorchidEvent.Reset)
        assertEquals(InkorchidStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkorchidMark.PLAIN, h.lastMark)
    }
}
