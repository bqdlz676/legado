package io.legado.app.core.host.frameweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 框线压重单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FrameWeightHostTest {

    @Test
    fun `fresh host starts empty with zero weight`() {
        val h = FrameWeightHost()
        assertEquals(FrameWeightStage.Empty, h.stage)
        assertEquals(0, h.state.stroke)
        assertEquals(0, h.state.depth)
        assertEquals(0, h.state.margin)
        assertEquals(0, h.state.stereo)
        assertFalse(h.state.broken)
        assertEquals(0, h.state.suggestedStroke)
    }

    @Test
    fun `normal weight computes stereo and keeps ready`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1000L))
        assertEquals(FrameWeightStage.Ready, h.stage)
        assertEquals(500, h.state.stereo)
        assertFalse(h.state.broken)
        assertEquals(10, h.state.suggestedStroke)
    }

    @Test
    fun `stereo multiplies depth by factor then divides stroke`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(5, 30, 20, 1000L))
        assertEquals(600, h.state.stereo)
    }

    @Test
    fun `thick stroke beyond half margin marks broken degraded`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(12, 20, 20, 1000L))
        assertTrue(h.state.broken)
        assertEquals(FrameWeightStage.Degraded, h.stage)
        assertEquals(FrameWeightMark.BROKEN, h.lastMark)
        assertEquals(1, h.stats.brokenCount)
    }

    @Test
    fun `stroke equal to half margin does not break`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(10, 20, 20, 1000L))
        assertFalse(h.state.broken)
        assertEquals(FrameWeightStage.Ready, h.stage)
    }

    @Test
    fun `suggested stroke halves margin with integer division`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 21, 1000L))
        assertEquals(10, h.state.suggestedStroke)
    }

    @Test
    fun `zero stroke guards division and stereo stays zero`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(0, 10, 10, 1000L))
        assertEquals(0, h.state.stereo)
        assertFalse(h.state.broken)
        assertEquals(5, h.state.suggestedStroke)
    }

    @Test
    fun `negative stroke enters failed`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(-1, 20, 20, 1000L))
        assertEquals(FrameWeightStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FrameWeightMark.INVALID, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative depth enters failed`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, -2, 20, 1000L))
        assertEquals(FrameWeightStage.Failed, h.stage)
    }

    @Test
    fun `negative margin enters failed`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, -3, 1000L))
        assertEquals(FrameWeightStage.Failed, h.stage)
    }

    @Test
    fun `stereo integer division truncates toward zero`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(3, 10, 20, 1000L))
        assertEquals(333, h.state.stereo)
    }

    @Test
    fun `repeated same weight is idempotent`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1000L))
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FrameWeightMark.IDEMPOTENT, h.lastMark)
        assertEquals(500, h.state.stereo)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1000L))
        h.dispatch(FrameWeightEvent.Reset)
        assertEquals(FrameWeightStage.Empty, h.stage)
        assertEquals(0, h.state.stroke)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FrameWeightMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(-1, 20, 20, 1000L))
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FrameWeightMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(12, 20, 20, 1000L))
        h.dispatch(FrameWeightEvent.SetWeight(12, 20, 20, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["brokenCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FrameWeightStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `线粗刚超半距判压断建议粗回查`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(11, 20, 20, 1000L))
        assertTrue(h.state.broken)
        assertEquals(FrameWeightStage.Degraded, h.stage)
        assertEquals(10, h.state.suggestedStroke)
    }

    @Test
    fun `综合批次压断幂等失败拒收计数时刻回查`() {
        val h = FrameWeightHost()
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1000L))
        h.dispatch(FrameWeightEvent.SetWeight(12, 20, 20, 1001L))
        h.dispatch(FrameWeightEvent.SetWeight(12, 20, 20, 1002L))
        h.dispatch(FrameWeightEvent.SetWeight(-1, 20, 20, 1003L))
        h.dispatch(FrameWeightEvent.SetWeight(4, 20, 20, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(2, s.successCount)
        assertEquals(1, s.brokenCount)
        assertEquals(1, s.idempotentCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1002L, s.lastSeenMs)

        h.dispatch(FrameWeightEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(FrameWeightStage.Empty, h.stage)
    }
}
