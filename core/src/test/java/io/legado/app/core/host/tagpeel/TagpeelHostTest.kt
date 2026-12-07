package io.legado.app.core.host.tagpeel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 粘力损耗单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TagpeelHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = TagpeelHost()
        assertEquals(PeelStage.Empty, h.stage)
        assertEquals(0, h.state.adhesion)
        assertEquals(0, h.state.flips)
        assertEquals(0, h.state.residual)
        assertFalse(h.state.detached)
        assertFalse(h.state.replaceRecommended)
    }

    @Test
    fun `strong adhesion stays ready`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(1000, 0, 1000L))
        assertEquals(PeelStage.Ready, h.stage)
        assertEquals(1000, h.state.residual)
        assertFalse(h.state.detached)
        assertFalse(h.state.replaceRecommended)
    }

    @Test
    fun `residual subtracts per flip loss`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(400, 5, 1000L))
        assertEquals(340, h.state.residual)
        assertFalse(h.state.detached)
    }

    @Test
    fun `loose band is detached but not yet replacement`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(250, 5, 1000L))
        assertEquals(190, h.state.residual)
        assertTrue(h.state.detached)
        assertFalse(h.state.replaceRecommended)
        assertEquals(PeelStage.Degraded, h.stage)
        assertEquals(PeelMark.LOOSE, h.lastMark)
        assertEquals(1, h.stats.looseCount)
    }

    @Test
    fun `below replace threshold recommends replacement`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(150, 5, 1000L))
        assertEquals(90, h.state.residual)
        assertTrue(h.state.detached)
        assertTrue(h.state.replaceRecommended)
        assertEquals(PeelMark.REPLACE, h.lastMark)
        assertEquals(1, h.stats.replaceCount)
    }

    @Test
    fun `residual at detach threshold stays ready`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(200, 0, 1000L))
        assertEquals(200, h.state.residual)
        assertFalse(h.state.detached)
        assertEquals(PeelStage.Ready, h.stage)
    }

    @Test
    fun `residual at replace threshold does not replace`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(100, 0, 1000L))
        assertEquals(100, h.state.residual)
        assertFalse(h.state.replaceRecommended)
        assertTrue(h.state.detached)
        assertEquals(PeelStage.Degraded, h.stage)
    }

    @Test
    fun `residual clamps at zero`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(50, 10, 1000L))
        assertEquals(0, h.state.residual)
        assertTrue(h.state.detached)
        assertTrue(h.state.replaceRecommended)
    }

    @Test
    fun `zero adhesion lands empty`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(0, 0, 1000L))
        assertEquals(PeelStage.Empty, h.stage)
        assertEquals(0, h.state.residual)
        assertTrue(h.state.detached)
    }

    @Test
    fun `negative adhesion enters failed`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(-1, 0, 1000L))
        assertEquals(PeelStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(PeelMark.INVALID, h.lastMark)
    }

    @Test
    fun `over max adhesion enters failed`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(1001, 0, 1000L))
        assertEquals(PeelStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative flips enters failed`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(100, -2, 1000L))
        assertEquals(PeelStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `repeated same input is idempotent`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(400, 5, 1000L))
        h.dispatch(PeelEvent.Peel(400, 5, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(PeelMark.IDEMPOTENT, h.lastMark)
        assertEquals(340, h.state.residual)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(400, 5, 1000L))
        h.dispatch(PeelEvent.Reset)
        assertEquals(PeelStage.Empty, h.stage)
        assertEquals(0, h.state.adhesion)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(PeelMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(-1, 0, 1000L))
        h.dispatch(PeelEvent.Peel(400, 5, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PeelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = TagpeelHost()
        h.dispatch(PeelEvent.Peel(250, 5, 1000L))
        h.dispatch(PeelEvent.Peel(150, 5, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["looseCount"])
        assertEquals(1, snap["replaceCount"])
        val emptySnap = TagpeelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
