package io.legado.app.core.host.giltline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书口描线排布单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GiltlineHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = GiltlineHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["offsetCount"])
    }

    @Test
    fun `divisible width lays symmetric lines ready`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 96, spacing = 12, nowMs = 1000L))
        assertTrue(r is LineResult.Ready)
        val s = (r as LineResult.Ready).snapshot
        assertEquals(8, s.lines)
        assertEquals(0, s.remainder)
        assertEquals(0, s.headMargin)
        assertEquals(0, s.tailMargin)
        assertEquals(0, s.centerOffset)
        assertFalse(s.needCenter)
    }

    @Test
    fun `even remainder splits margins and flags offset`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 100, spacing = 12, nowMs = 1000L))
        assertTrue(r is LineResult.Degraded)
        val s = (r as LineResult.Degraded).snapshot
        assertEquals(8, s.lines)
        assertEquals(4, s.remainder)
        assertEquals(2, s.headMargin)
        assertEquals(2, s.tailMargin)
        assertEquals(2, s.centerOffset)
        assertTrue(s.needCenter)
        assertEquals(1, h.stats().offsetCount)
        assertEquals(GiltlineHost.KEY_OFFSET, r.reasonKey)
        assertEquals(GiltlineHost.SUG_CENTER, r.suggestionKey)
    }

    @Test
    fun `odd remainder gives two three split margins`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 101, spacing = 12, nowMs = 1000L))
        val s = (r as LineResult.Degraded).snapshot
        assertEquals(8, s.lines)
        assertEquals(5, s.remainder)
        assertEquals(2, s.headMargin)
        assertEquals(3, s.tailMargin)
        assertEquals(2, s.centerOffset)
        assertTrue(s.needCenter)
    }

    @Test
    fun `single line fits one spacing`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 12, spacing = 12, nowMs = 1000L))
        assertTrue(r is LineResult.Ready)
        val s = (r as LineResult.Ready).snapshot
        assertEquals(1, s.lines)
        assertEquals(0, s.remainder)
    }

    @Test
    fun `five lines across fifty width`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 50, spacing = 10, nowMs = 1000L))
        assertTrue(r is LineResult.Ready)
        val s = (r as LineResult.Ready).snapshot
        assertEquals(5, s.lines)
        assertEquals(0, s.remainder)
        assertFalse(s.needCenter)
    }

    @Test
    fun `zero width enters empty with width hint`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 0, spacing = 12, nowMs = 1000L))
        assertTrue(r is LineResult.Empty)
        assertEquals(GiltlineHost.KEY_WIDTH_ZERO, h.reasonOf(r))
        assertEquals(GiltlineHost.SUG_ADD_WIDTH, h.suggestionOf(r))
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `zero spacing enters failed as divide guard`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 10, spacing = 0, nowMs = 1000L))
        assertTrue(r is LineResult.Failed)
        assertEquals(GiltlineHost.CODE_ZERO_SPACING, (r as LineResult.Failed).code)
        assertEquals(GiltlineHost.KEY_ZERO_SPACING, r.reasonKey)
        assertEquals(GiltlineHost.SUG_PICK_SPACING, r.suggestionKey)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative width enters failed`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = -1, spacing = 12, nowMs = 1000L))
        assertTrue(r is LineResult.Failed)
        assertEquals(GiltlineHost.CODE_NEGATIVE, (r as LineResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative spacing enters failed`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 100, spacing = -5, nowMs = 1000L))
        assertTrue(r is LineResult.Failed)
        assertEquals(GiltlineHost.CODE_NEGATIVE, (r as LineResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `over max spacing is clamped down`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 100, spacing = 60, nowMs = 1000L))
        assertTrue(r is LineResult.Degraded)
        val s = (r as LineResult.Degraded).snapshot
        assertEquals(50, s.spacing)
        assertEquals(2, s.lines)
        assertEquals(0, s.remainder)
        assertEquals(1, h.stats().clampedCount)
        assertEquals(GiltlineHost.KEY_CLAMPED, r.reasonKey)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 96, spacing = 12, nowMs = 1000L))
        assertEquals(GiltlineHost.KEY_OK, h.reasonOf(r))
        assertEquals(GiltlineHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 96, spacing = 12, nowMs = 1357924680L))
        assertEquals(1357924680L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready degraded empty failed buckets`() {
        val h = GiltlineHost()
        h.diagnose(LineInput(width = 96, spacing = 12, nowMs = 1L))
        h.diagnose(LineInput(width = 100, spacing = 12, nowMs = 2L))
        h.diagnose(LineInput(width = 0, spacing = 12, nowMs = 3L))
        h.diagnose(LineInput(width = 10, spacing = 0, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }

    @Test
    fun `clamped spacing still reports original width`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 77, spacing = 80, nowMs = 1000L))
        val s = (r as LineResult.Degraded).snapshot
        assertEquals(77, s.width)
        assertEquals(50, s.spacing)
        assertEquals(1, s.lines)
        assertEquals(27, s.remainder)
        assertEquals(13, s.headMargin)
        assertEquals(14, s.tailMargin)
    }

    @Test
    fun `间距恰在上限边界不被钳制`() {
        val h = GiltlineHost()
        val r = h.diagnose(LineInput(width = 100, spacing = 50, nowMs = 1000L))
        assertTrue(r is LineResult.Ready)
        assertEquals(0, h.stats().clampedCount)
    }

    @Test
    fun `综合批次就绪偏移钳制空态失败分项计数回查`() {
        val h = GiltlineHost()
        h.diagnose(LineInput(width = 96, spacing = 12, nowMs = 1L))
        h.diagnose(LineInput(width = 100, spacing = 12, nowMs = 2L))
        h.diagnose(LineInput(width = 100, spacing = 60, nowMs = 3L))
        h.diagnose(LineInput(width = 0, spacing = 12, nowMs = 4L))
        h.diagnose(LineInput(width = 10, spacing = 0, nowMs = 5L))
        val s = h.stats()
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.offsetCount)
    }
}
