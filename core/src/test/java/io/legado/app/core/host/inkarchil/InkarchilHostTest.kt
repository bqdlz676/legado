package io.legado.app.core.host.inkarchil

import io.legado.app.core.host.inkarchil.InkarchilEvent
import io.legado.app.core.host.inkarchil.InkarchilHost
import io.legado.app.core.host.inkarchil.InkarchilMark
import io.legado.app.core.host.inkarchil.InkarchilStage
import io.legado.app.core.host.inkarchil.InkarchilStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纤维取样单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkarchilHostTest {

    private fun host() = InkarchilHost()

    @Test
    fun `initial state is empty with zero strength`() {
        val h = host()
        assertEquals(0, h.state.samples.size)
        assertEquals(0f, h.state.lastStrength, 0.0001f)
        assertEquals(InkarchilStage.Empty, h.stage)
    }

    @Test
    fun `sampled strength lies within zero one`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 7L, x = 3, y = 9))
        assertTrue(h.state.lastStrength >= 0f)
        assertTrue(h.state.lastStrength <= 1f)
    }

    @Test
    fun `same seed and coordinate repeat inside one host`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 42L, x = 11, y = 22))
        val first = h.state.lastStrength
        h.dispatch(InkarchilEvent.Sample(seed = 42L, x = 11, y = 22))
        assertEquals(first, h.state.lastStrength, 0f)
    }

    @Test
    fun `same seed and coordinate repeat across hosts`() {
        val a = host()
        val b = host()
        val va = a.strength(seed = 42L, x = 11, y = 22)
        val vb = b.strength(seed = 42L, x = 11, y = 22)
        assertEquals(va, vb, 0f)
    }

    @Test
    fun `coordinate perturbation changes strength`() {
        val h = host()
        val base = h.strength(seed = 7L, x = 0, y = 0)
        val varied = listOf(1 to 0, 0 to 1, 100 to 200, -3 to 9)
        assertTrue(varied.any { (x, y) -> h.strength(seed = 7L, x = x, y = y) != base })
    }

    @Test
    fun `seed change alters strength at same coordinate`() {
        val h = host()
        val base = h.strength(seed = 7L, x = 5, y = 8)
        assertTrue(listOf(1L, 2L, 99L, -1L).any { h.strength(seed = it, x = 5, y = 8) != base })
    }

    @Test
    fun `out of range coordinate rejected and not recorded`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 5L, x = Int.MAX_VALUE, y = 0))
        assertEquals(0, h.state.samples.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkarchilMark.REJECTED, h.lastMark)
        assertEquals(InkarchilStage.Degraded, h.stage)
    }

    @Test
    fun `negative coordinates sample within range`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 5L, x = -12, y = -34))
        assertTrue(h.state.lastStrength >= 0f)
        assertTrue(h.state.lastStrength <= 1f)
    }

    @Test
    fun `samples accumulate in order`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = 0, y = 0))
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = 1, y = 1))
        assertEquals(2, h.state.samples.size)
        assertEquals(2, h.stats.sampledCount)
    }

    @Test
    fun `over capacity trims oldest and marks degraded`() {
        val h = host()
        repeat(InkarchilHost.MAX_SAMPLES) {
            h.dispatch(InkarchilEvent.Sample(seed = it.toLong(), x = it, y = it))
        }
        h.dispatch(InkarchilEvent.Sample(seed = 100L, x = 100, y = 100))
        assertEquals(InkarchilHost.MAX_SAMPLES, h.state.samples.size)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(InkarchilMark.TRIMMED, h.lastMark)
        assertEquals(InkarchilStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears samples and keeps stats`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = 2, y = 3))
        h.dispatch(InkarchilEvent.Reset)
        assertEquals(0, h.state.samples.size)
        assertEquals(0f, h.state.lastStrength, 0.0001f)
        assertEquals(InkarchilMark.CLEARED, h.lastMark)
        assertEquals(InkarchilStage.Empty, h.stage)
        assertFalse(h.stats.eventTotal == 0)
    }

    @Test
    fun `last strength equals latest recorded sample`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 3L, x = 4, y = 5))
        h.dispatch(InkarchilEvent.Sample(seed = 3L, x = 6, y = 7))
        val latest = h.state.samples.last()
        assertEquals(latest.strength, h.state.lastStrength, 0f)
    }

    @Test
    fun `strength function is pure across repeated calls`() {
        val h = host()
        val first = h.strength(seed = 2024L, x = -7, y = 13)
        val second = h.strength(seed = 2024L, x = -7, y = 13)
        assertEquals(first, second, 0f)
    }

    @Test
    fun `stats snapshot keys and empty stats`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = 2, y = 3))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = InkarchilStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `coordinate at limit accepted just beyond rejected`() {
        val h = host()
        val limit = InkarchilHost.COORD_LIMIT
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = limit, y = 0))
        assertEquals(1, h.state.samples.size)
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = limit + 1, y = 0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkarchilMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset keeps degraded flag after earlier rejection`() {
        val h = host()
        h.dispatch(InkarchilEvent.Sample(seed = 1L, x = Int.MAX_VALUE, y = 0))
        h.dispatch(InkarchilEvent.Reset)
        assertEquals(0, h.state.samples.size)
        // 现状口径：degradedSeen 一经置位 Reset 不清，复位后仍保持 Degraded。
        assertEquals(InkarchilStage.Degraded, h.stage)
    }
}
