package io.legado.app.core.host.inkmiltos

import io.legado.app.core.host.inkmiltos.InkmiltosEvent
import io.legado.app.core.host.inkmiltos.InkmiltosHost
import io.legado.app.core.host.inkmiltos.InkmiltosMark
import io.legado.app.core.host.inkmiltos.InkmiltosStage
import io.legado.app.core.host.inkmiltos.InkmiltosStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 红赭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmiltosHostTest {

    @Test
    fun `fresh host is empty with zero brick red`() {
        val h = InkmiltosHost()
        assertEquals(InkmiltosStage.Empty, h.stage)
        assertEquals(0f, h.state.brickRed, 1e-6f)
        assertFalse(h.state.dimmed)
    }

    @Test
    fun `set hematite lands ready with stored ratio`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        assertEquals(InkmiltosStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.hematiteRatio, 1e-6f)
    }

    @Test
    fun `minutes before hematite is rejected`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetMinutes(90))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmiltosMark.REJECTED, h.lastMark)
        assertEquals(InkmiltosStage.Empty, h.stage)
    }

    @Test
    fun `ratio below lower bound clamps to zero`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(-0.2f))
        assertEquals(0f, h.state.spec.hematiteRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmiltosMark.CLAMPED, h.lastMark)
        assertEquals(InkmiltosStage.Degraded, h.stage)
    }

    @Test
    fun `ratio above upper bound clamps to one`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(1.5f))
        assertEquals(1f, h.state.spec.hematiteRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes below lower bound clamps to zero`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(-10))
        assertEquals(0, h.state.spec.calcineMinutes)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmiltosMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `minutes above upper bound clamps to one eighty`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(200))
        assertEquals(180, h.state.spec.calcineMinutes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `minutes above one forty flags dimmed`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(141))
        assertTrue(h.state.dimmed)
        assertEquals(1, h.stats.dimmedCount)
        assertEquals(InkmiltosMark.DIMMED, h.lastMark)
        assertEquals(InkmiltosStage.Degraded, h.stage)
    }

    @Test
    fun `minutes at one forty does not dim`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(140))
        assertFalse(h.state.dimmed)
        assertEquals(0, h.stats.dimmedCount)
        assertEquals(InkmiltosStage.Ready, h.stage)
    }

    @Test
    fun `brick red formula matches manual value`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(90))
        assertEquals(0.5f, h.state.brickRed, 1e-6f)
        assertFalse(h.state.dimmed)
    }

    @Test
    fun `same ratio and minutes repeated is idempotent`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(90))
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkmiltosMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite hematite fails to failed`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(Float.NaN))
        assertEquals(InkmiltosStage.Failed, h.stage)
        assertEquals(InkmiltosMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.failedCount)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(Float.POSITIVE_INFINITY))
        h.dispatch(InkmiltosEvent.SetHematite(0.3f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmiltosMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        h.dispatch(InkmiltosEvent.SetMinutes(90))
        h.dispatch(InkmiltosEvent.Reset)
        assertEquals(InkmiltosStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.hematiteRatio, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `full range input saturates brick red to one`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(1f))
        h.dispatch(InkmiltosEvent.SetMinutes(180))
        assertEquals(1f, h.state.brickRed, 1e-6f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InkmiltosStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names hematite field`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(Float.NaN))
        assertTrue(h.reason!!.contains("含铁量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmiltosHost()
        h.dispatch(InkmiltosEvent.SetHematite(Float.POSITIVE_INFINITY))
        h.dispatch(InkmiltosEvent.Reset)
        assertEquals(InkmiltosStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmiltosMark.PLAIN, h.lastMark)
    }
}
