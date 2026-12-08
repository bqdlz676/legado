package io.legado.app.core.host.giltblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刷金空态诊断单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GiltblankHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = GiltblankHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["thickZeroCount"])
        assertEquals(0, snap["passZeroCount"])
        assertEquals(0, snap["pressureIllegalCount"])
    }

    @Test
    fun `valid input enters ready with normal copy keys`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 500, nowMs = 1000L))
        assertTrue(r is BlankResult.Ready)
        val ready = r as BlankResult.Ready
        assertEquals(GiltblankHost.KEY_OK_TITLE, ready.titleKey)
        assertEquals(GiltblankHost.KEY_OK_BODY, ready.bodyKey)
        assertEquals(GiltblankHost.SUG_NONE, ready.suggestionKey)
        assertFalse(h.hasAction(r))
    }

    @Test
    fun `zero thickness enters empty with board hint`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 0, passes = 2, pressure = 500, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(GiltblankHost.KEY_THICK_ZERO, h.reasonOf(r))
        assertEquals(GiltblankHost.SUG_ADD_BOARD, h.suggestionOf(r))
        assertEquals(1, h.stats().emptyCount)
        assertEquals(1, h.stats().thickZeroCount)
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `zero passes enters empty with pass hint`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 0, pressure = 500, nowMs = 1000L))
        assertTrue(r is BlankResult.Empty)
        assertEquals(GiltblankHost.KEY_PASS_ZERO, h.reasonOf(r))
        assertEquals(GiltblankHost.SUG_ADD_PASS, h.suggestionOf(r))
        assertEquals(1, h.stats().emptyCount)
        assertEquals(1, h.stats().passZeroCount)
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `negative pressure enters failed with code`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = -1, nowMs = 1000L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(GiltblankHost.CODE_PRESSURE_ILLEGAL, (r as BlankResult.Failed).code)
        assertEquals(GiltblankHost.KEY_PRESSURE_ILLEGAL, r.reasonKey)
        assertEquals(GiltblankHost.SUG_PICK_PRESSURE, r.suggestionKey)
        assertEquals(1, h.stats().failedCount)
        assertEquals(1, h.stats().pressureIllegalCount)
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `pressure above max enters failed`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 1200, nowMs = 1000L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(GiltblankHost.KEY_PRESSURE_ILLEGAL, h.reasonOf(r))
        assertEquals(1, h.stats().pressureIllegalCount)
    }

    @Test
    fun `pressure at upper bound stays valid ready`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 1000, nowMs = 1000L))
        assertTrue(r is BlankResult.Ready)
    }

    @Test
    fun `pressure zero is valid when book and passes exist`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 0, nowMs = 1000L))
        assertTrue(r is BlankResult.Ready)
    }

    @Test
    fun `over max thickness degrades with reduce hint`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 240, passes = 2, pressure = 500, nowMs = 1000L))
        assertTrue(r is BlankResult.Degraded)
        assertEquals(GiltblankHost.KEY_OVERSTOCK, h.reasonOf(r))
        assertEquals(GiltblankHost.SUG_REDUCE, h.suggestionOf(r))
        assertEquals(1, h.stats().degradedCount)
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `over max passes degrades with reduce hint`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 20, pressure = 500, nowMs = 1000L))
        assertTrue(r is BlankResult.Degraded)
        assertEquals(GiltblankHost.KEY_OVERSTOCK, h.reasonOf(r))
        assertEquals(1, h.stats().degradedCount)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 500, nowMs = 1000L))
        assertEquals(GiltblankHost.KEY_OK_TITLE, h.reasonOf(r))
        assertEquals(GiltblankHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 500, nowMs = 1122334455L))
        assertEquals(1122334455L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready empty failed buckets`() {
        val h = GiltblankHost()
        h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 500, nowMs = 1L))
        h.diagnose(BlankInput(thickness = 0, passes = 2, pressure = 500, nowMs = 2L))
        h.diagnose(BlankInput(thickness = 24, passes = 0, pressure = 500, nowMs = 3L))
        h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = -1, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(2, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
        assertEquals(1, snap["thickZeroCount"])
        assertEquals(1, snap["passZeroCount"])
        assertEquals(1, snap["pressureIllegalCount"])
    }

    @Test
    fun `illegal pressure wins over zero thickness`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 0, passes = 2, pressure = -1, nowMs = 1000L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(0, h.stats().emptyCount)
    }

    @Test
    fun `degraded action flag is true`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 240, passes = 2, pressure = 500, nowMs = 1000L))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `书厚遍数恰在上限边界仍判就绪`() {
        val h = GiltblankHost()
        val r = h.diagnose(BlankInput(thickness = 200, passes = 12, pressure = 500, nowMs = 1000L))
        assertTrue(r is BlankResult.Ready)
        assertEquals(1, h.stats().readyCount)
    }

    @Test
    fun `综合批次就绪空态失败降级分项计数回查`() {
        val h = GiltblankHost()
        h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = 500, nowMs = 1L))
        h.diagnose(BlankInput(thickness = 0, passes = 2, pressure = 500, nowMs = 2L))
        h.diagnose(BlankInput(thickness = 24, passes = 0, pressure = 500, nowMs = 3L))
        h.diagnose(BlankInput(thickness = 24, passes = 2, pressure = -1, nowMs = 4L))
        h.diagnose(BlankInput(thickness = 240, passes = 2, pressure = 500, nowMs = 5L))
        val s = h.stats()
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.thickZeroCount)
        assertEquals(1, s.passZeroCount)
        assertEquals(1, s.pressureIllegalCount)
    }

    @Test
    fun `negative thickness or passes enters failed with dimension illegal code`() {
        val h = GiltblankHost()
        val negThickness = h.diagnose(BlankInput(thickness = -1, passes = 2, pressure = 500, nowMs = 1000L))
        assertTrue(negThickness is BlankResult.Failed)
        assertEquals(GiltblankHost.CODE_DIMENSION_ILLEGAL, (negThickness as BlankResult.Failed).code)
        assertEquals(GiltblankHost.KEY_DIMENSION_NEG, negThickness.reasonKey)
        assertEquals(GiltblankHost.SUG_CHECK_DIMENSION, negThickness.suggestionKey)
        assertEquals(1, h.stats().failedCount)

        val negPasses = h.diagnose(BlankInput(thickness = 24, passes = -1, pressure = 500, nowMs = 1000L))
        assertTrue(negPasses is BlankResult.Failed)
        assertEquals(GiltblankHost.CODE_DIMENSION_ILLEGAL, (negPasses as BlankResult.Failed).code)
        assertEquals(GiltblankHost.KEY_DIMENSION_NEG, negPasses.reasonKey)
        assertEquals(GiltblankHost.SUG_CHECK_DIMENSION, negPasses.suggestionKey)
        assertEquals(2, h.stats().failedCount)
    }
}
