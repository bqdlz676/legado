package io.legado.app.core.host.inkcochineal

import io.legado.app.core.host.inkcochineal.InkcochinealEvent
import io.legado.app.core.host.inkcochineal.InkcochinealHost
import io.legado.app.core.host.inkcochineal.InkcochinealMark
import io.legado.app.core.host.inkcochineal.InkcochinealStage
import io.legado.app.core.host.inkcochineal.InkcochinealStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胭脂虫墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcochinealHostTest {

    @Test
    fun `fresh host starts empty with zero vividness and no precipitate`() {
        val h = InkcochinealHost()
        assertEquals(InkcochinealStage.Empty, h.stage)
        assertEquals(0f, h.state.vividness, 1e-4f)
        assertFalse(h.state.precipitated)
    }

    @Test
    fun `set lac seeds condition and leaves host non empty`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        assertTrue(h.stage != InkcochinealStage.Empty)
        assertEquals(0.6f, h.state.spec.lacRatio, 1e-4f)
    }

    @Test
    fun `moderate lac and alum land ready without precipitate`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        // 0.6×0.7 + 0.3/0.6×0.3 = 0.42 + 0.15 = 0.57，明矾 0.30 不大于 0.35。
        assertEquals(0.57f, h.state.vividness, 1e-4f)
        assertFalse(h.state.precipitated)
        assertEquals(InkcochinealStage.Ready, h.stage)
    }

    @Test
    fun `vividness blends lac and alum parts`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.9f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        // 0.9×0.7 + 0.3/0.6×0.3 = 0.63 + 0.15 = 0.78。
        assertEquals(0.78f, h.state.vividness, 1e-4f)
    }

    @Test
    fun `lac below zero clamps to zero and counts clamped`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(-0.2f))
        assertEquals(0f, h.state.spec.lacRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcochinealMark.CLAMPED, h.lastMark)
        assertEquals(InkcochinealStage.Degraded, h.stage)
    }

    @Test
    fun `lac above one clamps to one`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(1.5f))
        assertEquals(1f, h.state.spec.lacRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum below zero clamps to zero`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(-0.1f))
        assertEquals(0f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum above zero point six clamps to zero point six`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.8f))
        assertEquals(0.6f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum above zero point three five is flagged precipitated`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.4f))
        assertTrue(h.state.precipitated)
        assertEquals(1, h.stats.precipitatedCount)
        assertEquals(InkcochinealMark.PRECIPITATED, h.lastMark)
        assertEquals(InkcochinealStage.Degraded, h.stage)
    }

    @Test
    fun `alum exactly zero point three five does not precipitate`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.35f))
        assertFalse(h.state.precipitated)
        assertEquals(0, h.stats.precipitatedCount)
    }

    @Test
    fun `repeating same lac and alum is idempotent`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkcochinealMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.57f, h.state.vividness, 1e-4f)
    }

    @Test
    fun `alum before lac is rejected and stays empty`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        assertEquals(InkcochinealStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcochinealMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite lac enters failed and later events are rejected`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(Float.NaN))
        assertEquals(InkcochinealStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcochinealMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite alum enters failed`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(Float.POSITIVE_INFINITY))
        assertEquals(InkcochinealStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        h.dispatch(InkcochinealEvent.Reset)
        assertEquals(InkcochinealStage.Empty, h.stage)
        assertEquals(0f, h.state.vividness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(1.5f))
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        assertEquals(InkcochinealStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(1.5f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        h.dispatch(InkcochinealEvent.SetAlum(0.3f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkcochinealStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names lac field`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(Float.NaN))
        assertTrue(h.reason!!.contains("虫胶"))
    }

    @Test
    fun `failed reason names alum field`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(Float.POSITIVE_INFINITY))
        assertTrue(h.reason!!.contains("明矾"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(Float.NEGATIVE_INFINITY))
        h.dispatch(InkcochinealEvent.Reset)
        assertEquals(InkcochinealStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcochinealMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second lac dispatch does not double count precipitated`() {
        val h = InkcochinealHost()
        h.dispatch(InkcochinealEvent.SetLac(0.6f))
        h.dispatch(InkcochinealEvent.SetAlum(0.4f))
        assertEquals(1, h.stats.precipitatedCount)
        h.dispatch(InkcochinealEvent.SetLac(0.8f))
        assertEquals(1, h.stats.precipitatedCount)
    }
}
