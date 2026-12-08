package io.legado.app.core.host.inkbilberry

import io.legado.app.core.host.inkbilberry.InkbilberryEvent
import io.legado.app.core.host.inkbilberry.InkbilberryHost
import io.legado.app.core.host.inkbilberry.InkbilberryMark
import io.legado.app.core.host.inkbilberry.InkbilberryStage
import io.legado.app.core.host.inkbilberry.InkbilberryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 扩散曲线单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbilberryHostTest {

    private fun host() = InkbilberryHost()

    @Test
    fun `initial state is empty with zero radius and decay`() {
        val h = host()
        assertNull(h.state.seed)
        assertEquals(0f, h.state.radius, 0.0001f)
        assertEquals(0f, h.state.decay, 0.0001f)
        assertEquals(0L, h.state.elapsedMs)
        assertEquals(InkbilberryStage.Empty, h.stage)
    }

    @Test
    fun `plant stores seed and ready with born radius`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 1000L, bornRadius = 10f, maxRadius = 100f))
        assertNotNull(h.state.seed)
        assertEquals(10f, h.state.radius, 0.0001f)
        assertEquals(1f, h.state.decay, 0.0001f)
        assertEquals(InkbilberryMark.PLAIN, h.lastMark)
        assertEquals(InkbilberryStage.Ready, h.stage)
    }

    @Test
    fun `grow at zero elapsed keeps born radius and full decay`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 1000L, bornRadius = 10f, maxRadius = 100f))
        h.dispatch(InkbilberryEvent.Grow(nowMs = 1000L))
        assertEquals(10f, h.state.radius, 0.0001f)
        assertEquals(1f, h.state.decay, 0.0001f)
        assertEquals(0L, h.state.elapsedMs)
    }

    @Test
    fun `grow one time constant reaches sixty three percent`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 1000L, bornRadius = 10f, maxRadius = 100f))
        h.dispatch(InkbilberryEvent.Grow(nowMs = 1400L))
        // 100 × (1 − e^(−1)) ≈ 63.21
        assertEquals(63.21f, h.state.radius, 0.01f)
        // e^(−400/1200) ≈ 0.7165
        assertEquals(0.7165f, h.state.decay, 0.001f)
        assertEquals(400L, h.state.elapsedMs)
    }

    @Test
    fun `long elapsed reaches max radius and decay hits floor zero`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 1000L, bornRadius = 10f, maxRadius = 100f))
        h.dispatch(InkbilberryEvent.Grow(nowMs = 13000L))
        assertEquals(100f, h.state.radius, 0.0001f)
        assertEquals(0f, h.state.decay, 0.0001f)
    }

    @Test
    fun `negative elapsed rejected and snapshot untouched`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 1000L, bornRadius = 10f, maxRadius = 100f))
        h.dispatch(InkbilberryEvent.Grow(nowMs = 900L))
        assertEquals(10f, h.state.radius, 0.0001f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbilberryMark.REJECTED, h.lastMark)
        assertEquals(InkbilberryStage.Degraded, h.stage)
    }

    @Test
    fun `nan born radius rejected`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 0L, bornRadius = Float.NaN, maxRadius = 50f))
        assertNull(h.state.seed)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbilberryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `out of range radii clamped and max raised to born`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 0L, bornRadius = 300f, maxRadius = -5f))
        assertEquals(200f, h.state.radius, 0.0001f)
        assertEquals(200f, h.state.seed?.maxRadius)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbilberryMark.CLAMPED, h.lastMark)
        assertEquals(InkbilberryStage.Degraded, h.stage)
    }

    @Test
    fun `decay monotonically decreases over time`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 1000L, bornRadius = 10f, maxRadius = 100f))
        h.dispatch(InkbilberryEvent.Grow(nowMs = 1100L))
        val first = h.state.decay
        h.dispatch(InkbilberryEvent.Grow(nowMs = 2000L))
        val second = h.state.decay
        assertTrue(second < first)
        // elapsed=nowMs-startMs=2000-1000=1000（Host.kt:85）
        assertEquals(1000L, h.state.elapsedMs)
    }

    @Test
    fun `grow before plant rejected and stays empty`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Grow(nowMs = 500L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbilberryStage.Empty, h.stage)
    }

    @Test
    fun `reset restores empty snapshot and keeps stats`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 0L, bornRadius = 10f, maxRadius = 100f))
        h.dispatch(InkbilberryEvent.Grow(nowMs = 800L))
        h.dispatch(InkbilberryEvent.Reset)
        assertNull(h.state.seed)
        assertEquals(0f, h.state.radius, 0.0001f)
        assertEquals(InkbilberryMark.CLEARED, h.lastMark)
        assertEquals(InkbilberryStage.Empty, h.stage)
        assertFalse(h.stats.eventTotal == 0)
    }

    @Test
    fun `stats snapshot keys and empty stats`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 0L, bornRadius = 10f, maxRadius = 100f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = InkbilberryStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `infinite max radius rejected`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 0L, bornRadius = 10f, maxRadius = Float.POSITIVE_INFINITY))
        assertNull(h.state.seed)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbilberryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset after rejected keeps degraded stage`() {
        val h = host()
        h.dispatch(InkbilberryEvent.Plant(startMs = 0L, bornRadius = Float.NaN, maxRadius = 50f))
        h.dispatch(InkbilberryEvent.Reset)
        assertNull(h.state.seed)
        assertEquals(InkbilberryMark.CLEARED, h.lastMark)
        // 现状口径：degradedSeen 一经置位 Reset 不清，复位后仍保持 Degraded。
        assertEquals(InkbilberryStage.Degraded, h.stage)
    }
}
