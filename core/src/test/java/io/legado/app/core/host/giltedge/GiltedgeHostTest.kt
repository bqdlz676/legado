package io.legado.app.core.host.giltedge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书口刷金测算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GiltedgeHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = GiltedgeHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["touchUpCount"])
    }

    @Test
    fun `ready input computes per pass total and average`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 24, passes = 2, nowMs = 1000L))
        assertTrue(r is EdgeResult.Ready)
        val s = (r as EdgeResult.Ready).snapshot
        assertEquals(72, s.perPassGold)
        assertEquals(144, s.totalGold)
        assertEquals(2, s.requiredPasses)
        assertEquals(6, s.avgGoldPerMm)
        assertFalse(s.needTouchUp)
    }

    @Test
    fun `required passes rounds up by cover unit`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 13, passes = 2, nowMs = 1000L))
        val s = (r as EdgeResult.Ready).snapshot
        assertEquals(2, s.requiredPasses)
        assertEquals(39, s.perPassGold)
        assertEquals(78, s.totalGold)
        assertEquals(6, s.avgGoldPerMm)
    }

    @Test
    fun `thin book one pass covers one unit`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 12, passes = 1, nowMs = 1000L))
        val s = (r as EdgeResult.Ready).snapshot
        assertEquals(36, s.perPassGold)
        assertEquals(36, s.totalGold)
        assertEquals(1, s.requiredPasses)
        assertEquals(3, s.avgGoldPerMm)
        assertFalse(s.needTouchUp)
    }

    @Test
    fun `under passes degrades with touch up flag`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 30, passes = 1, nowMs = 1000L))
        assertTrue(r is EdgeResult.Degraded)
        val s = (r as EdgeResult.Degraded).snapshot
        assertEquals(3, s.requiredPasses)
        assertTrue(s.needTouchUp)
        assertEquals(90, s.totalGold)
        assertEquals(1, h.stats().touchUpCount)
        assertEquals(GiltedgeHost.KEY_TOUCHUP, h.reasonOf(r))
        assertEquals(GiltedgeHost.SUG_REPASS, h.suggestionOf(r))
    }

    @Test
    fun `zero thickness enters empty with board hint`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 0, passes = 2, nowMs = 1000L))
        assertTrue(r is EdgeResult.Empty)
        assertEquals(GiltedgeHost.KEY_THICK_ZERO, h.reasonOf(r))
        assertEquals(GiltedgeHost.SUG_ADD_BOARD, h.suggestionOf(r))
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `zero passes enters empty with pass hint`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 24, passes = 0, nowMs = 1000L))
        assertTrue(r is EdgeResult.Empty)
        assertEquals(GiltedgeHost.KEY_PASS_ZERO, h.reasonOf(r))
        assertEquals(GiltedgeHost.SUG_ADD_PASS, h.suggestionOf(r))
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `negative thickness enters failed with code`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = -1, passes = 2, nowMs = 1000L))
        assertTrue(r is EdgeResult.Failed)
        assertEquals(GiltedgeHost.CODE_NEGATIVE, (r as EdgeResult.Failed).code)
        assertEquals(GiltedgeHost.KEY_NEGATIVE, h.reasonOf(r))
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative passes enters failed`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 24, passes = -3, nowMs = 1000L))
        assertTrue(r is EdgeResult.Failed)
        assertEquals(GiltedgeHost.CODE_NEGATIVE, (r as EdgeResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `over max thickness is clamped down`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 240, passes = 2, nowMs = 1000L))
        assertTrue(r is EdgeResult.Degraded)
        val s = (r as EdgeResult.Degraded).snapshot
        assertEquals(200, s.thickness)
        assertEquals(600, s.perPassGold)
        assertEquals(1200, s.totalGold)
        assertEquals(1, h.stats().clampedCount)
        assertEquals(GiltedgeHost.KEY_CLAMPED, h.reasonOf(r))
    }

    @Test
    fun `over max passes is clamped down`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 24, passes = 20, nowMs = 1000L))
        assertTrue(r is EdgeResult.Degraded)
        val s = (r as EdgeResult.Degraded).snapshot
        assertEquals(12, s.passes)
        assertEquals(72, s.perPassGold)
        assertEquals(864, s.totalGold)
        assertEquals(1, h.stats().clampedCount)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 24, passes = 2, nowMs = 1000L))
        assertEquals(GiltedgeHost.KEY_OK, h.reasonOf(r))
        assertEquals(GiltedgeHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 24, passes = 2, nowMs = 9876543210L))
        assertEquals(9876543210L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready empty failed buckets`() {
        val h = GiltedgeHost()
        h.diagnose(EdgeInput(thickness = 24, passes = 2, nowMs = 1L))
        h.diagnose(EdgeInput(thickness = 0, passes = 2, nowMs = 2L))
        h.diagnose(EdgeInput(thickness = -1, passes = 2, nowMs = 3L))
        val snap = h.stats().snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }

    @Test
    fun `boundary thickness divisible by cover unit stays ready`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 144, passes = 12, nowMs = 1000L))
        assertTrue(r is EdgeResult.Ready)
        val s = (r as EdgeResult.Ready).snapshot
        assertEquals(432, s.perPassGold)
        assertEquals(5184, s.totalGold)
        assertEquals(12, s.requiredPasses)
        assertFalse(s.needTouchUp)
    }

    @Test
    fun `zero pass with negative thickness reports failed first`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = -5, passes = 0, nowMs = 1000L))
        assertTrue(r is EdgeResult.Failed)
        assertEquals(0, h.stats().emptyCount)
    }

    @Test
    fun `书厚遍数恰在上限边界不被钳制`() {
        val h = GiltedgeHost()
        val r = h.diagnose(EdgeInput(thickness = 200, passes = 12, nowMs = 1000L))
        val s = (r as EdgeResult.Degraded).snapshot
        assertEquals(200, s.thickness)
        assertEquals(12, s.passes)
        assertEquals(0, h.stats().clampedCount)
    }

    @Test
    fun `综合批次就绪补刷钳制空态失败分项计数回查`() {
        val h = GiltedgeHost()
        h.diagnose(EdgeInput(thickness = 24, passes = 2, nowMs = 1L))
        h.diagnose(EdgeInput(thickness = 30, passes = 1, nowMs = 2L))
        h.diagnose(EdgeInput(thickness = 240, passes = 2, nowMs = 3L))
        h.diagnose(EdgeInput(thickness = 0, passes = 2, nowMs = 4L))
        h.diagnose(EdgeInput(thickness = -1, passes = 2, nowMs = 5L))
        val s = h.stats()
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.touchUpCount)
    }
}
