package io.legado.app.core.host.readingbasilica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 大厅纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbasilicaHostTest {

    private fun host() = ReadingbasilicaHost()

    private fun naves(h: ReadingbasilicaHost, n: Int) {
        h.dispatch(ReadingbasilicaEvent.SetNaves(n))
    }

    private fun aisles(h: ReadingbasilicaHost, k: Int) {
        h.dispatch(ReadingbasilicaEvent.SetAisles(k))
    }

    @Test
    fun `initial state empty with zero spaciousness`() {
        val h = host()
        assertFalse(h.state.cramped)
        assertEquals(0f, h.state.spaciousness, 1e-6f)
        assertEquals(1, h.state.spec.naves)
        assertEquals(0, h.state.spec.aisles)
        assertEquals(ReadingbasilicaStage.Empty, h.stage)
    }

    @Test
    fun `set naves ready with plain mark`() {
        val h = host()
        naves(h, 4)
        assertEquals(4, h.state.spec.naves)
        assertEquals(ReadingbasilicaMark.PLAIN, h.lastMark)
        assertEquals(ReadingbasilicaStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.22222222f, h.state.spaciousness, 1e-6f)
    }

    @Test
    fun `set aisles after naves ready`() {
        val h = host()
        naves(h, 4)
        aisles(h, 4)
        assertEquals(4, h.state.spec.aisles)
        assertEquals(ReadingbasilicaMark.PLAIN, h.lastMark)
        assertEquals(ReadingbasilicaStage.Ready, h.stage)
        assertEquals(0.47222222f, h.state.spaciousness, 1e-6f)
    }

    @Test
    fun `naves below min clamped to one`() {
        val h = host()
        naves(h, 0)
        assertEquals(1, h.state.spec.naves)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbasilicaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbasilicaStage.Degraded, h.stage)
    }

    @Test
    fun `naves above max clamped to nine`() {
        val h = host()
        naves(h, 20)
        assertEquals(9, h.state.spec.naves)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbasilicaStage.Degraded, h.stage)
    }

    @Test
    fun `aisles below min clamped to zero`() {
        val h = host()
        naves(h, 4)
        aisles(h, -3)
        assertEquals(0, h.state.spec.aisles)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbasilicaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbasilicaStage.Degraded, h.stage)
    }

    @Test
    fun `aisles above max clamped to eight`() {
        val h = host()
        naves(h, 4)
        aisles(h, 12)
        assertEquals(8, h.state.spec.aisles)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbasilicaStage.Degraded, h.stage)
    }

    @Test
    fun `aisles below gate cramps and degrades`() {
        val h = host()
        naves(h, 4)
        aisles(h, 1)
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ReadingbasilicaMark.CRAMPED, h.lastMark)
        assertEquals(ReadingbasilicaStage.Degraded, h.stage)
    }

    @Test
    fun `aisles equal gate stays uncramped`() {
        val h = host()
        naves(h, 4)
        aisles(h, 2)
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
        assertEquals(ReadingbasilicaStage.Ready, h.stage)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        naves(h, 4)
        aisles(h, 4)
        naves(h, 4)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ReadingbasilicaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `aisles before naves rejected stays empty`() {
        val h = host()
        aisles(h, 4)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbasilicaMark.REJECTED, h.lastMark)
        assertEquals(ReadingbasilicaStage.Empty, h.stage)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        naves(h, 4)
        aisles(h, 1)
        h.dispatch(ReadingbasilicaEvent.Reset)
        assertFalse(h.state.cramped)
        assertEquals(0f, h.state.spaciousness, 1e-6f)
        assertEquals(ReadingbasilicaStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `max spaciousness reaches one`() {
        val h = host()
        naves(h, 9)
        aisles(h, 8)
        assertEquals(1f, h.state.spaciousness, 1e-6f)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        naves(h, 4)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["crampedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    @Test
    fun `cramped clears when aisles raised`() {
        val h = host()
        naves(h, 4)
        aisles(h, 1)
        assertTrue(h.state.cramped)
        aisles(h, 4)
        assertFalse(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(0.47222222f, h.state.spaciousness, 1e-6f)
        assertEquals(ReadingbasilicaStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = host()
        naves(h, 4)
        aisles(h, 4)
        aisles(h, 4)
        assertEquals(3, h.stats.eventTotal)
    }
}
