package io.legado.app.core.host.flapfold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护封折口几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FlapfoldHostTest {

    @Test
    fun `fresh host starts empty with zero geometry`() {
        val h = FlapfoldHost()
        assertEquals(FlapfoldStage.Empty, h.stage)
        assertEquals(0, h.state.coverW)
        assertEquals(0, h.state.flapW)
        assertEquals(0, h.state.totalW)
        assertEquals(0, h.state.leftFoldX)
        assertEquals(0, h.state.rightFoldX)
        assertFalse(h.state.scoreNeeded)
        assertFalse(h.state.oversize)
    }

    @Test
    fun `set cover seeds ready with expanded total width`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        assertEquals(FlapfoldStage.Ready, h.stage)
        assertEquals(300, h.state.coverW)
        assertEquals(40, h.state.flapW)
        assertEquals(380, h.state.totalW)
    }

    @Test
    fun `left fold line sits at flap width`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        assertEquals(40, h.state.leftFoldX)
    }

    @Test
    fun `right fold line sits at flap plus cover`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        assertEquals(340, h.state.rightFoldX)
    }

    @Test
    fun `small flap below score threshold needs no line`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 8, 1000L))
        assertFalse(h.state.scoreNeeded)
    }

    @Test
    fun `flap above threshold needs score line`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        assertTrue(h.state.scoreNeeded)
    }

    @Test
    fun `flap wider than cover clamps and degrades`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 500, 1000L))
        assertEquals(300, h.state.flapW)
        assertEquals(900, h.state.totalW)
        assertEquals(300, h.state.leftFoldX)
        assertEquals(600, h.state.rightFoldX)
        assertTrue(h.state.oversize)
        assertEquals(FlapfoldStage.Degraded, h.stage)
        assertEquals(FlapfoldMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative cover enters failed and later events are rejected`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(-1, 40, 1000L))
        assertEquals(FlapfoldStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FlapfoldMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative flap enters failed`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, -5, 1000L))
        assertEquals(FlapfoldStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FlapfoldMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero cover lands empty and counts empty`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(0, 40, 1000L))
        assertEquals(FlapfoldStage.Empty, h.stage)
        assertEquals(0, h.state.flapW)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(FlapfoldMark.EMPTY, h.lastMark)
    }

    @Test
    fun `repeated same pair is idempotent`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FlapfoldMark.IDEMPOTENT, h.lastMark)
        assertEquals(380, h.state.totalW)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        h.dispatch(FlapfoldEvent.Reset)
        assertEquals(FlapfoldStage.Empty, h.stage)
        assertEquals(0, h.state.coverW)
        assertEquals(0, h.state.flapW)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FlapfoldMark.RESET, h.lastMark)
    }

    @Test
    fun `plain follow-up cover leaves degraded state ready`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 500, 1000L))
        assertEquals(FlapfoldStage.Degraded, h.stage)
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1001L))
        assertEquals(FlapfoldStage.Ready, h.stage)
        assertFalse(h.state.oversize)
    }

    @Test
    fun `score line false when cover vanishes`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(0, 40, 1000L))
        assertFalse(h.state.scoreNeeded)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 500, 1000L))
        h.dispatch(FlapfoldEvent.SetCover(300, 500, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FlapfoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `plain accepted event counts success`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        assertEquals(1, h.stats.successCount)
        assertEquals(FlapfoldMark.PLAIN, h.lastMark)
    }

    @Test
    fun `综合批次分项计数快照键与打点时间戳`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1000L))
        h.dispatch(FlapfoldEvent.SetCover(0, 40, 1001L))
        h.dispatch(FlapfoldEvent.SetCover(300, 500, 1002L))
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1003L))
        h.dispatch(FlapfoldEvent.SetCover(300, 40, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        // success 落在非幂等且 cover≠0 的第 1、3、4 条，共 3 次；第 2 条 cover=0 记 empty，第 5 条幂等
        assertEquals(3, s.successCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.idempotentCount)
        assertEquals(0, s.failedCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(1004L, s.lastSeenMs)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("idempotentCount"))
    }

    @Test
    fun `压线阈值恰为十二复位保留计数挡回不改时间戳`() {
        val h = FlapfoldHost()
        h.dispatch(FlapfoldEvent.SetCover(300, 12, 2000L))
        assertTrue(h.state.scoreNeeded)
        h.dispatch(FlapfoldEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
        assertEquals(2000L, h.stats.lastSeenMs)

        val h2 = FlapfoldHost()
        h2.dispatch(FlapfoldEvent.SetCover(-1, 40, 3000L))
        h2.dispatch(FlapfoldEvent.SetCover(300, 40, 3001L))
        assertEquals(1, h2.stats.rejectedCount)
        assertEquals(FlapfoldStage.Failed, h2.stage)
        assertEquals(0L, h2.stats.lastSeenMs)
    }
}
