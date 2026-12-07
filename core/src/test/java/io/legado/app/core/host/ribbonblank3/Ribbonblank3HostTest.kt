package io.legado.app.core.host.ribbonblank3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绸带空态状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Ribbonblank3HostTest {

    @Test
    fun `fresh host starts empty with none kind and blank keys`() {
        val h = Ribbonblank3Host()
        assertEquals(Ribbonblank3Stage.Empty, h.stage)
        assertEquals(Blank3Kind.None, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(0, h.state.reasonCode)
    }

    @Test
    fun `all valid positive inputs resolve to ready none state`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 3, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Ready, h.stage)
        assertEquals(Blank3Kind.None, h.state.kind)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `depth zero resolves to depth zero blank state`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 0, thickness = 5, opening = 3, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Empty, h.stage)
        assertEquals(Blank3Kind.DepthZero, h.state.kind)
        assertEquals("ribbon3.blank.depth_zero", h.state.copyKey)
        assertEquals(1, h.state.reasonCode)
    }

    @Test
    fun `zero thickness resolves to failed illegal state and later events rejected`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 0, opening = 3, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Failed, h.stage)
        assertEquals(Blank3Kind.ThicknessIllegal, h.state.kind)
        assertEquals("ribbon3.blank.thickness_illegal", h.state.copyKey)
        assertEquals(2, h.state.reasonCode)
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 3, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Ribbonblank3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative thickness resolves to failed`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = -2, opening = 3, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Failed, h.stage)
        assertEquals(Blank3Kind.ThicknessIllegal, h.state.kind)
    }

    @Test
    fun `opening zero resolves to opening zero blank state`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 0, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Empty, h.stage)
        assertEquals(Blank3Kind.OpeningZero, h.state.kind)
        assertEquals("ribbon3.blank.opening_zero", h.state.copyKey)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `thickness illegal wins over depth zero when both present`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 0, thickness = 0, opening = 3, nowMs = 1000L))
        assertEquals(Blank3Kind.ThicknessIllegal, h.state.kind)
        assertEquals(2, h.state.reasonCode)
    }

    @Test
    fun `depth zero wins over opening zero when both present`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 0, thickness = 5, opening = 0, nowMs = 1000L))
        assertEquals(Blank3Kind.DepthZero, h.state.kind)
        assertEquals(1, h.state.reasonCode)
    }

    @Test
    fun `negative depth enters failed`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = -1, thickness = 5, opening = 3, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Failed, h.stage)
        assertTrue(h.reason.contains("深度"))
    }

    @Test
    fun `negative opening enters failed`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = -1, nowMs = 1000L))
        assertEquals(Ribbonblank3Stage.Failed, h.stage)
        assertTrue(h.reason.contains("开口"))
    }

    @Test
    fun `oversized depth clamps and marks degraded invalid`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 500, thickness = 5, opening = 3, nowMs = 1000L))
        assertEquals(400, h.state.depth)
        assertEquals(Ribbonblank3Stage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(Ribbonblank3Mark.INVALID, h.lastMark)
    }

    @Test
    fun `oversized opening clamps and marks degraded invalid`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 300, nowMs = 1000L))
        assertEquals(200, h.state.opening)
        assertEquals(Ribbonblank3Stage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `repeated identical assess is idempotent`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 3, nowMs = 1000L))
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 3, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Ribbonblank3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 3, nowMs = 1000L))
        h.dispatch(Ribbonblank3Event.Reset)
        assertEquals(Ribbonblank3Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(Blank3Kind.None, h.state.kind)
    }

    @Test
    fun `blank suggestions carry exact guidance copy`() {
        val depth = Ribbonblank3Host()
        depth.dispatch(Ribbonblank3Event.Assess(depth = 0, thickness = 5, opening = 3, nowMs = 1000L))
        assertEquals("请将书签再向内夹入至少两页厚", depth.state.suggestion)
        val thick = Ribbonblank3Host()
        thick.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 0, opening = 3, nowMs = 1000L))
        assertEquals("页厚读数无效，请重新量取", thick.state.suggestion)
        val open = Ribbonblank3Host()
        open.dispatch(Ribbonblank3Event.Assess(depth = 10, thickness = 5, opening = 0, nowMs = 1000L))
        assertEquals("夹子开口为零，请松开后再量", open.state.suggestion)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = Ribbonblank3Host()
        h.dispatch(Ribbonblank3Event.Assess(depth = 0, thickness = 5, opening = 3, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["successCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = Ribbonblank3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
