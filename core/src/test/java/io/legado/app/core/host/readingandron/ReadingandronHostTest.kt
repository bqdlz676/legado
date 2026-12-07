package io.legado.app.core.host.readingandron

import io.legado.app.core.host.readingandron.AndronEvent
import io.legado.app.core.host.readingandron.AndronStage
import io.legado.app.core.host.readingandron.AndronVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读厅单测：正例（规格齐套落 Ready）/ 边界（钳制界、扰扰临界、幂等）/
 * 复位与统计口径三类齐，断言均为具体值。
 */
class ReadingandronHostTest {

    private fun host() = ReadingandronHost()

    @Test
    fun `initial state settles empty`() {
        val h = host()
        assertEquals(AndronStage.Empty, h.stage)
        assertEquals(0, h.state.spec.couches)
        assertEquals(0, h.state.spec.curtains)
        assertEquals(0f, h.state.privacy, 1e-6f)
        assertFalse(h.state.disturbed)
    }

    @Test
    fun `set couches only remains empty until curtains set`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        assertEquals(AndronStage.Empty, h.stage)
        assertFalse(h.state.disturbed)
    }

    @Test
    fun `set curtains only remains empty until couches set`() {
        val h = host()
        h.dispatch(AndronEvent.SetCurtains(6))
        assertEquals(AndronStage.Empty, h.stage)
    }

    @Test
    fun `plain full spec settles ready`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(2))
        h.dispatch(AndronEvent.SetCurtains(4))
        assertEquals(AndronStage.Ready, h.stage)
        assertEquals(AndronVerdict.PLAIN, h.lastMark)
        assertEquals(0.5924242f, h.state.privacy, 1e-6f)
        assertFalse(h.state.disturbed)
    }

    @Test
    fun `full spec at low couches and max curtains reaches one privacy`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(1))
        h.dispatch(AndronEvent.SetCurtains(12))
        assertEquals(AndronStage.Ready, h.stage)
        assertEquals(1f, h.state.privacy, 1e-6f)
    }

    @Test
    fun `couches below lower bound clamps to one`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(0))
        h.dispatch(AndronEvent.SetCurtains(6))
        assertEquals(AndronStage.Degraded, h.stage)
        assertEquals(AndronVerdict.CLAMPED, h.lastMark)
        assertEquals(1, h.state.spec.couches)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `couches above upper bound clamps to twelve`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(20))
        h.dispatch(AndronEvent.SetCurtains(6))
        assertEquals(12, h.state.spec.couches)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `curtains below zero clamps to zero`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(-3))
        assertEquals(0, h.state.spec.curtains)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `curtains above upper bound clamps to twelve`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(20))
        assertEquals(12, h.state.spec.curtains)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `few curtains marks disturbed and degrades`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(6))
        h.dispatch(AndronEvent.SetCurtains(2))
        assertEquals(AndronStage.Degraded, h.stage)
        assertEquals(AndronVerdict.DISTURB, h.lastMark)
        assertTrue(h.state.disturbed)
        assertEquals(1, h.stats.disturbCount)
    }

    @Test
    fun `curtains at half couches boundary is not disturbed`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(6))
        h.dispatch(AndronEvent.SetCurtains(3))
        assertFalse(h.state.disturbed)
        assertEquals(AndronStage.Ready, h.stage)
    }

    @Test
    fun `repeat couches event counts idempotent`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(6))
        h.dispatch(AndronEvent.SetCouches(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(AndronVerdict.IDLE, h.lastMark)
    }

    @Test
    fun `repeat curtains event counts idempotent`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(6))
        h.dispatch(AndronEvent.SetCurtains(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.settleCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(6))
        h.dispatch(AndronEvent.Reset)
        assertEquals(AndronStage.Empty, h.stage)
        assertEquals(0, h.state.spec.couches)
        assertEquals(0, h.state.spec.curtains)
    }

    @Test
    fun `valid settle never reaches failed`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(6))
        assertFalse(h.stage == AndronStage.Failed)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `reset keeps cumulative event total`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(6))
        h.dispatch(AndronEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(3, h.stats.snapshot()["eventTotal"])
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host()
        h.dispatch(AndronEvent.SetCouches(4))
        h.dispatch(AndronEvent.SetCurtains(6))
        val snap = h.stats.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("disturbCount"))
        assertTrue(snap.containsKey("idempotentCount"))
        assertEquals(2, snap["eventTotal"])
    }
}
