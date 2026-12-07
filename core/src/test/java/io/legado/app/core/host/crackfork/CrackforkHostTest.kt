package io.legado.app.core.host.crackfork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冰裂纹分叉单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CrackforkHostTest {

    @Test
    fun `fresh host starts empty with zero fork snapshot`() {
        val h = CrackforkHost()
        assertEquals(CrackforkStage.Empty, h.stage)
        assertEquals(0, h.state.mainLen)
        assertEquals(0, h.state.forkAngle)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.forkPoints)
        assertEquals(0, h.state.segmentLen)
        assertFalse(h.state.needDepthLimit)
    }

    @Test
    fun `ready crack divides length by spacing`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 60, 1000L))
        assertEquals(CrackforkStage.Ready, h.stage)
        assertEquals(40, h.state.spacing)
        assertEquals(3, h.state.forkPoints)
        assertEquals(30, h.state.segmentLen)
        assertFalse(h.state.needDepthLimit)
        assertEquals(1, h.stats.successCount)
        assertEquals(CrackforkMark.PLAIN, h.lastMark)
    }

    @Test
    fun `long but moderate angle stays within depth`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(180, 120, 1000L))
        assertEquals(50, h.state.spacing)
        assertEquals(3, h.state.forkPoints)
        assertEquals(45, h.state.segmentLen)
        assertFalse(h.state.needDepthLimit)
    }

    @Test
    fun `long wide angle flags depth limit`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(240, 120, 1000L))
        assertEquals(50, h.state.spacing)
        assertEquals(4, h.state.forkPoints)
        assertEquals(48, h.state.segmentLen)
        assertTrue(h.state.needDepthLimit)
        assertEquals(1, h.stats.limitedCount)
    }

    @Test
    fun `wide angle one eighty gives widest spacing`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 180, 1000L))
        assertEquals(60, h.state.spacing)
        assertEquals(2, h.state.forkPoints)
        assertEquals(40, h.state.segmentLen)
    }

    @Test
    fun `narrow angle degrades as unreadable fork`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 6, 1000L))
        assertEquals(31, h.state.spacing)
        assertEquals(3, h.state.forkPoints)
        assertEquals(CrackforkStage.Degraded, h.stage)
        assertEquals(CrackforkMark.NARROW, h.lastMark)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `short crack yields sparse zero fork points`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(25, 180, 1000L))
        assertEquals(60, h.state.spacing)
        assertEquals(0, h.state.forkPoints)
        assertEquals(25, h.state.segmentLen)
        assertEquals(CrackforkStage.Degraded, h.stage)
        assertEquals(CrackforkMark.SPARSE, h.lastMark)
    }

    @Test
    fun `zero main length lands empty`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(0, 60, 1000L))
        assertEquals(CrackforkStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(CrackforkMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative main length enters failed`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(-1, 60, 1000L))
        assertEquals(CrackforkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(CrackforkMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative angle enters failed`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, -5, 1000L))
        assertEquals(CrackforkStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `angle over one eighty enters failed`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 181, 1000L))
        assertEquals(CrackforkStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(-1, 60, 1000L))
        h.dispatch(CrackforkEvent.ForkSet(120, 60, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CrackforkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 60, 1000L))
        h.dispatch(CrackforkEvent.ForkSet(120, 60, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CrackforkMark.IDEMPOTENT, h.lastMark)
        assertEquals(3, h.state.forkPoints)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 60, 1000L))
        h.dispatch(CrackforkEvent.Reset)
        assertEquals(CrackforkStage.Empty, h.stage)
        assertEquals(0, h.state.forkPoints)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(CrackforkMark.RESET, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = CrackforkHost()
        h.dispatch(CrackforkEvent.ForkSet(120, 60, 1000L))
        h.dispatch(CrackforkEvent.ForkSet(120, 6, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = CrackforkStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
