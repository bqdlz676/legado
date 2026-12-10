package io.legado.app.core.host.linemark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** linemark 批注线定位纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class LinemarkHostTest {

    @Test
    fun `middle offset maps to y inside text`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(40f), 20f, 20f, 20f, 200f, 1000L))
        val p = h.state.placements.first()
        assertEquals(60f, p.y, 0.0001f)
        assertFalse(p.needsAvoid)
        assertEquals("", p.reason)
        assertEquals(LinemarkStage.Ready, h.stage)
    }

    @Test
    fun `offset near head band flagged head`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(2f), 20f, 20f, 20f, 200f, 1000L))
        val p = h.state.placements.first()
        assertTrue(p.needsAvoid)
        assertEquals("head", p.reason)
        assertEquals(1, h.stats.avoidCount)
    }

    @Test
    fun `offset near foot band flagged foot`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(158f), 20f, 20f, 20f, 200f, 1000L))
        val p = h.state.placements.first()
        assertTrue(p.needsAvoid)
        assertEquals("foot", p.reason)
    }

    @Test
    fun `close anchors collide and degrade`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f, 12f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Degraded, h.stage)
        assertEquals(LinemarkMark.COLLIDE, h.lastMark)
        assertEquals("collision", h.state.placements[0].reason)
        assertEquals("collision", h.state.placements[1].reason)
        assertEquals(1, h.stats.collisionCount)
    }

    @Test
    fun `distant anchors no collision and ready`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f, 80f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Ready, h.stage)
        assertTrue(h.state.placements.none { it.needsAvoid })
    }

    @Test
    fun `empty offsets land empty`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(emptyList(), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Empty, h.stage)
        assertTrue(h.state.placements.isEmpty())
    }

    @Test
    fun `negative offset fails`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(-1f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `infinite page height fails`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f), 20f, 20f, 20f, Float.POSITIVE_INFINITY, 1000L))
        assertEquals(LinemarkStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        // -∞ 偏移同为非有限，同样拒收
        val neg = LinemarkHost()
        neg.dispatch(LinemarkEvent.Locate(listOf(Float.NEGATIVE_INFINITY), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Failed, neg.stage)
    }

    @Test
    fun `offset beyond text height fails`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(200f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `non positive page height fails`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f), 20f, 20f, 20f, 0f, 1000L))
        assertEquals(LinemarkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative margin fails`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f), -1f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `non positive line height fails`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f), 20f, 20f, 0f, 200f, 1000L))
        assertEquals(LinemarkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(40f), 20f, 20f, 20f, 200f, 1000L))
        h.dispatch(LinemarkEvent.Reset)
        assertEquals(LinemarkStage.Empty, h.stage)
        assertTrue(h.state.placements.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `placement index preserved in order`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(30f, 90f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(0, h.state.placements[0].index)
        assertEquals(1, h.state.placements[1].index)
    }

    @Test
    fun `stats snapshot baseline zeros and records avoid`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(2f), 20f, 20f, 20f, 200f, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["avoidCount"])
        assertTrue(LinemarkStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset keeps avoid and success tally`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(2f), 20f, 20f, 20f, 200f, 1000L))
        h.dispatch(LinemarkEvent.Reset)
        assertEquals(1, h.stats.avoidCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(40f), 20f, 20f, 20f, 200f, 1000L))
        h.dispatch(LinemarkEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty host snapshot all zero`() {
        val snap = LinemarkHost().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["avoidCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `failed stage rejects later locate without recompute`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(-1f), 20f, 20f, 20f, 200f, 1000L))
        h.dispatch(LinemarkEvent.Locate(listOf(40f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(LinemarkMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `snapshot exposes stable five keys`() {
        val snap = LinemarkHost().stats.snapshot()
        assertEquals(5, snap.size)
        assertTrue(snap.containsKey("collisionCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    @Test
    fun `collision batch tallies collision once`() {
        val h = LinemarkHost()
        h.dispatch(LinemarkEvent.Locate(listOf(10f, 12f), 20f, 20f, 20f, 200f, 1000L))
        assertEquals(1, h.stats.collisionCount)
    }
}
