package io.legado.app.core.host.inkosmanthus

import io.legado.app.core.host.inkosmanthus.InkosmanthusEvent
import io.legado.app.core.host.inkosmanthus.InkosmanthusHost
import io.legado.app.core.host.inkosmanthus.InkosmanthusMark
import io.legado.app.core.host.inkosmanthus.InkosmanthusStage
import io.legado.app.core.host.inkosmanthus.InkosmanthusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 辉光环序单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkosmanthusHostTest {

    private fun host() = InkosmanthusHost()

    @Test
    fun `initial state is empty with zero brightness`() {
        val h = host()
        assertNull(h.state.last)
        assertEquals(0f, h.state.brightness, 0.0001f)
        assertEquals(InkosmanthusStage.Empty, h.stage)
    }

    @Test
    fun `ring zero takes full brightness`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 6, ring = 0))
        assertEquals(1f, h.state.brightness, 0.0001f)
        assertEquals(InkosmanthusMark.PLAIN, h.lastMark)
        assertEquals(InkosmanthusStage.Ready, h.stage)
    }

    @Test
    fun `ring one decays to eighty five percent`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 6, ring = 1))
        assertEquals(0.85f, h.state.brightness, 0.0001f)
    }

    @Test
    fun `ring two decays to seventy two point two five percent`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 6, ring = 2))
        assertEquals(0.7225f, h.state.brightness, 0.0001f)
    }

    @Test
    fun `brightness is monotonic non increasing over rings`() {
        val h = host()
        var previous = 1f
        for (ring in 0..4) {
            h.dispatch(InkosmanthusEvent.Query(maxRings = 6, ring = ring))
            assertTrue(h.state.brightness <= previous + 0.0001f)
            previous = h.state.brightness
        }
        assertEquals(5, h.state.history.size)
    }

    @Test
    fun `ring beyond max rings falls back to floor brightness`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 3, ring = 5))
        assertEquals(0.12f, h.state.brightness, 0.0001f)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(InkosmanthusMark.DEGRADED, h.lastMark)
        assertEquals(InkosmanthusStage.Degraded, h.stage)
    }

    @Test
    fun `negative ring rejected with zero brightness`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 3, ring = -1))
        assertEquals(0f, h.state.brightness, 0.0001f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkosmanthusMark.REJECTED, h.lastMark)
        assertEquals(InkosmanthusStage.Degraded, h.stage)
    }

    @Test
    fun `non positive max rings lands failed`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 0, ring = 0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkosmanthusStage.Failed, h.stage)
    }

    @Test
    fun `brightness always within zero one`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 8, ring = 0))
        assertTrue(h.state.brightness >= 0f)
        assertTrue(h.state.brightness <= 1f)
    }

    @Test
    fun `single ring pack returns full brightness`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 1, ring = 0))
        assertEquals(1f, h.state.brightness, 0.0001f)
    }

    @Test
    fun `reset clears history and releases failed stage`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 0, ring = 0))
        h.dispatch(InkosmanthusEvent.Reset)
        assertNull(h.state.last)
        assertEquals(0, h.state.history.size)
        assertEquals(InkosmanthusMark.CLEARED, h.lastMark)
        assertEquals(InkosmanthusStage.Empty, h.stage)
        assertFalse(h.stats.eventTotal == 0)
    }

    @Test
    fun `stats snapshot keys and empty stats`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 4, ring = 1))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = InkosmanthusStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `ring equal to max rings falls back to floor brightness`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 3, ring = 3))
        assertEquals(0.12f, h.state.brightness, 0.0001f)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(InkosmanthusMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `valid query after failed keeps host failed`() {
        val h = host()
        h.dispatch(InkosmanthusEvent.Query(maxRings = 0, ring = 0))
        h.dispatch(InkosmanthusEvent.Query(maxRings = 6, ring = 0))
        assertEquals(InkosmanthusStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }
}
