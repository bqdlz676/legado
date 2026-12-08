package io.legado.app.core.host.silverseg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烫银边线·线段转折单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilverSegHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = SilverSegHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["remainderCount"])
        assertEquals(0, snap["shortCount"])
    }

    @Test
    fun `even split three segments ready`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 90, turns = 2, nowMs = 1000L))
        assertTrue(r is SegResult.Ready)
        val s = (r as SegResult.Ready).snapshot
        assertEquals(3, s.segmentCount)
        assertEquals(30, s.segmentLength)
        assertEquals(0, s.remainder)
        assertEquals(180, s.totalAngleDeg)
    }

    @Test
    fun `one turn splits two segments ready`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 40, turns = 1, nowMs = 1000L))
        assertTrue(r is SegResult.Ready)
        val s = (r as SegResult.Ready).snapshot
        assertEquals(2, s.segmentCount)
        assertEquals(20, s.segmentLength)
        assertEquals(0, s.remainder)
        assertEquals(90, s.totalAngleDeg)
    }

    @Test
    fun `zero turns keeps single segment ready`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 30, turns = 0, nowMs = 1000L))
        assertTrue(r is SegResult.Ready)
        val s = (r as SegResult.Ready).snapshot
        assertEquals(1, s.segmentCount)
        assertEquals(30, s.segmentLength)
        assertEquals(0, s.remainder)
        assertEquals(0, s.totalAngleDeg)
    }

    @Test
    fun `remainder degrades with one tail unit`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 100, turns = 2, nowMs = 1000L))
        assertTrue(r is SegResult.Degraded)
        val s = (r as SegResult.Degraded).snapshot
        assertEquals(3, s.segmentCount)
        assertEquals(33, s.segmentLength)
        assertEquals(1, s.remainder)
        assertEquals(180, s.totalAngleDeg)
        assertEquals(1, h.stats().remainderCount)
        assertEquals(SilverSegHost.KEY_REMAINDER, (r as SegResult.Degraded).reasonKey)
        assertEquals(SilverSegHost.SUG_ADJUST_LENGTH, (r as SegResult.Degraded).suggestionKey)
    }

    @Test
    fun `odd remainder leaves two tail units`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 101, turns = 2, nowMs = 1000L))
        val s = (r as SegResult.Degraded).snapshot
        assertEquals(33, s.segmentLength)
        assertEquals(2, s.remainder)
    }

    @Test
    fun `too many turns shrink every segment to zero`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 3, turns = 5, nowMs = 1000L))
        assertTrue(r is SegResult.Degraded)
        val s = (r as SegResult.Degraded).snapshot
        assertEquals(6, s.segmentCount)
        assertEquals(0, s.segmentLength)
        assertEquals(3, s.remainder)
        assertEquals(450, s.totalAngleDeg)
        assertEquals(1, h.stats().shortCount)
        assertEquals(SilverSegHost.KEY_SHORT, (r as SegResult.Degraded).reasonKey)
    }

    @Test
    fun `zero length enters empty`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 0, turns = 2, nowMs = 1000L))
        assertTrue(r is SegResult.Empty)
        assertEquals(SilverSegHost.KEY_LEN_ZERO, (r as SegResult.Empty).reasonKey)
        assertEquals(SilverSegHost.SUG_ADD_LENGTH, (r as SegResult.Empty).suggestionKey)
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `negative length enters failed`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = -1, turns = 2, nowMs = 1000L))
        assertTrue(r is SegResult.Failed)
        assertEquals(SilverSegHost.CODE_NEGATIVE, (r as SegResult.Failed).code)
        assertEquals(SilverSegHost.KEY_NEGATIVE, (r as SegResult.Failed).reasonKey)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative turns enters failed`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 40, turns = -1, nowMs = 1000L))
        assertTrue(r is SegResult.Failed)
        assertEquals(SilverSegHost.CODE_NEGATIVE, (r as SegResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `four turns sweep total angle three sixty`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 120, turns = 4, nowMs = 1000L))
        assertTrue(r is SegResult.Ready)
        val s = (r as SegResult.Ready).snapshot
        assertEquals(5, s.segmentCount)
        assertEquals(24, s.segmentLength)
        assertEquals(360, s.totalAngleDeg)
    }

    @Test
    fun `three turns give four segments and two seventy degrees`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 60, turns = 3, nowMs = 1000L))
        assertTrue(r is SegResult.Ready)
        val s = (r as SegResult.Ready).snapshot
        assertEquals(4, s.segmentCount)
        assertEquals(15, s.segmentLength)
        assertEquals(270, s.totalAngleDeg)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 90, turns = 2, nowMs = 1000L))
        assertEquals(SilverSegHost.KEY_OK, h.reasonOf(r))
        assertEquals(SilverSegHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = SilverSegHost()
        val r = h.diagnose(SegInput(totalLength = 90, turns = 2, nowMs = 246813579L))
        assertEquals(246813579L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready degraded empty failed buckets`() {
        val h = SilverSegHost()
        h.diagnose(SegInput(totalLength = 90, turns = 2, nowMs = 1L))
        h.diagnose(SegInput(totalLength = 100, turns = 2, nowMs = 2L))
        h.diagnose(SegInput(totalLength = 0, turns = 2, nowMs = 3L))
        h.diagnose(SegInput(totalLength = -1, turns = 2, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }

    @Test
    fun `remainder counter accumulates across calls`() {
        val h = SilverSegHost()
        h.diagnose(SegInput(totalLength = 100, turns = 2, nowMs = 1L))
        h.diagnose(SegInput(totalLength = 101, turns = 2, nowMs = 2L))
        assertEquals(2, h.stats().remainderCount)
        assertEquals(0, h.stats().shortCount)
    }
}
