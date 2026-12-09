package io.legado.app.core.host.silverblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烫银边线·空态分诊单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilverBlankHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = SilverBlankHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["gapInvalidCount"])
        assertEquals(0, snap["widthZeroCount"])
        assertEquals(0, snap["turnZeroCount"])
    }

    @Test
    fun `all valid inputs reach ready`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Ready)
        val s = (r as BlankResult.Ready).snapshot
        assertEquals(100, s.pageWidth)
        assertEquals(12, s.lineGap)
        assertEquals(2, s.turns)
        assertTrue(s.valid)
    }

    @Test
    fun `zero gap enters empty as invalid`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = 0, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(SilverBlankHost.KEY_GAP_INVALID, (r as BlankResult.Empty).reasonKey)
        assertEquals(SilverBlankHost.SUG_PICK_GAP, (r as BlankResult.Empty).suggestionKey)
        assertEquals(1, h.stats().gapInvalidCount)
    }

    @Test
    fun `negative gap enters failed`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = -1, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(SilverBlankHost.CODE_NEGATIVE, (r as BlankResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `zero width enters empty`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 0, lineGap = 12, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(SilverBlankHost.KEY_WIDTH_ZERO, (r as BlankResult.Empty).reasonKey)
        assertEquals(SilverBlankHost.SUG_ADD_WIDTH, (r as BlankResult.Empty).suggestionKey)
        assertEquals(1, h.stats().widthZeroCount)
    }

    @Test
    fun `zero turns enters empty`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = 0, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(SilverBlankHost.KEY_TURN_ZERO, (r as BlankResult.Empty).reasonKey)
        assertEquals(SilverBlankHost.SUG_ADD_TURN, (r as BlankResult.Empty).suggestionKey)
        assertEquals(1, h.stats().turnZeroCount)
    }

    @Test
    fun `negative width enters failed`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = -3, lineGap = 12, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(SilverBlankHost.CODE_NEGATIVE, (r as BlankResult.Failed).code)
        assertEquals(SilverBlankHost.KEY_NEGATIVE, (r as BlankResult.Failed).reasonKey)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative turns enters failed`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = -1, nowMs = 1000L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(SilverBlankHost.CODE_NEGATIVE, (r as BlankResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `narrow width degrades with low width hint`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 8, lineGap = 12, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Degraded)
        assertEquals(SilverBlankHost.KEY_LOW_WIDTH, (r as BlankResult.Degraded).reasonKey)
        assertEquals(SilverBlankHost.SUG_CHECK_RANGE, (r as BlankResult.Degraded).suggestionKey)
        assertEquals(1, h.stats().degradedCount)
    }

    @Test
    fun `width exactly sixteen reaches ready boundary`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 16, lineGap = 12, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Ready)
        assertEquals(16, (r as BlankResult.Ready).snapshot.pageWidth)
    }

    @Test
    fun `gap invalid takes priority over width zero`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 0, lineGap = 0, turns = 2, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(SilverBlankHost.KEY_GAP_INVALID, (r as BlankResult.Empty).reasonKey)
        assertEquals(0, h.stats().widthZeroCount)
        assertEquals(1, h.stats().gapInvalidCount)
    }

    @Test
    fun `width zero takes priority over turn zero`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 0, lineGap = 12, turns = 0, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(SilverBlankHost.KEY_WIDTH_ZERO, (r as BlankResult.Empty).reasonKey)
        assertEquals(0, h.stats().turnZeroCount)
        assertEquals(1, h.stats().widthZeroCount)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = 2, nowMs = 1000L))
        assertEquals(SilverBlankHost.KEY_OK, h.reasonOf(r))
        assertEquals(SilverBlankHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = SilverBlankHost()
        val r = h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = 2, nowMs = 1122334455L))
        assertEquals(1122334455L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready degraded empty failed buckets`() {
        val h = SilverBlankHost()
        h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = 2, nowMs = 1L))
        h.diagnose(BlankInput(pageWidth = 8, lineGap = 12, turns = 2, nowMs = 2L))
        h.diagnose(BlankInput(pageWidth = 0, lineGap = 12, turns = 2, nowMs = 3L))
        h.diagnose(BlankInput(pageWidth = -1, lineGap = 12, turns = 2, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }

    @Test
    fun `three empty kinds counters accumulate separately`() {
        val h = SilverBlankHost()
        h.diagnose(BlankInput(pageWidth = 100, lineGap = 0, turns = 2, nowMs = 1L))
        h.diagnose(BlankInput(pageWidth = 0, lineGap = 12, turns = 2, nowMs = 2L))
        h.diagnose(BlankInput(pageWidth = 100, lineGap = 12, turns = 0, nowMs = 3L))
        assertEquals(3, h.stats().emptyCount)
        assertEquals(1, h.stats().gapInvalidCount)
        assertEquals(1, h.stats().widthZeroCount)
        assertEquals(1, h.stats().turnZeroCount)
    }
}
