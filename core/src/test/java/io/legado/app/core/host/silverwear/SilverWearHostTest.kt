package io.legado.app.core.host.silverwear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烫银边线·磨耗压痕单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilverWearHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = SilverWearHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["exposedCount"])
        assertEquals(0, snap["touchUpCount"])
    }

    @Test
    fun `zero friction and zero depth enter empty`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 0, indentDepth = 0, nowMs = 1000L))
        assertTrue(r is WearResult.Empty)
        assertEquals(SilverWearHost.KEY_NONE, (r as WearResult.Empty).reasonKey)
        assertEquals(SilverWearHost.SUG_KEEP, (r as WearResult.Empty).suggestionKey)
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `light wear stays ready`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 10, indentDepth = 10, nowMs = 1000L))
        assertTrue(r is WearResult.Ready)
        val s = (r as WearResult.Ready).snapshot
        assertEquals(50, s.wear)
        assertFalse(s.exposedBase)
        assertFalse(s.needTouchUp)
    }

    @Test
    fun `wear at touch up line seven hundred degrades`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 350, indentDepth = 0, nowMs = 1000L))
        assertTrue(r is WearResult.Degraded)
        val s = (r as WearResult.Degraded).snapshot
        assertEquals(700, s.wear)
        assertFalse(s.exposedBase)
        assertTrue(s.needTouchUp)
        assertEquals(SilverWearHost.KEY_TOUCHUP, (r as WearResult.Degraded).reasonKey)
        assertEquals(SilverWearHost.SUG_REGILD, (r as WearResult.Degraded).suggestionKey)
    }

    @Test
    fun `wear above eight twenty exposes base`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 409, indentDepth = 1, nowMs = 1000L))
        assertTrue(r is WearResult.Degraded)
        val s = (r as WearResult.Degraded).snapshot
        assertEquals(821, s.wear)
        assertTrue(s.exposedBase)
        assertTrue(s.needTouchUp)
        assertEquals(SilverWearHost.KEY_EXPOSED, (r as WearResult.Degraded).reasonKey)
        assertEquals(1, h.stats().exposedCount)
    }

    @Test
    fun `wear exactly eight twenty is not exposed`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 410, indentDepth = 0, nowMs = 1000L))
        val s = (r as WearResult.Degraded).snapshot
        assertEquals(820, s.wear)
        assertFalse(s.exposedBase)
        assertTrue(s.needTouchUp)
    }

    @Test
    fun `raw wear above thousand clamps to one thousand`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 1000, indentDepth = 100, nowMs = 1000L))
        val s = (r as WearResult.Degraded).snapshot
        assertEquals(1000, s.wear)
        assertTrue(s.exposedBase)
    }

    @Test
    fun `negative friction enters failed`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = -1, indentDepth = 5, nowMs = 1000L))
        assertTrue(r is WearResult.Failed)
        assertEquals(SilverWearHost.CODE_NEGATIVE, (r as WearResult.Failed).code)
        assertEquals(SilverWearHost.KEY_NEGATIVE, (r as WearResult.Failed).reasonKey)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative indent depth enters failed`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 5, indentDepth = -2, nowMs = 1000L))
        assertTrue(r is WearResult.Failed)
        assertEquals(SilverWearHost.CODE_NEGATIVE, (r as WearResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `friction only forty wear ready`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 200, indentDepth = 0, nowMs = 1000L))
        assertTrue(r is WearResult.Ready)
        assertEquals(400, (r as WearResult.Ready).snapshot.wear)
    }

    @Test
    fun `indent depth only three hundred wear ready`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 0, indentDepth = 100, nowMs = 1000L))
        assertTrue(r is WearResult.Ready)
        assertEquals(300, (r as WearResult.Ready).snapshot.wear)
    }

    @Test
    fun `touch up below exposed threshold degrades without exposing`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 375, indentDepth = 0, nowMs = 1000L))
        assertTrue(r is WearResult.Degraded)
        val s = (r as WearResult.Degraded).snapshot
        assertEquals(750, s.wear)
        assertFalse(s.exposedBase)
        assertTrue(s.needTouchUp)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 10, indentDepth = 10, nowMs = 1000L))
        assertEquals(SilverWearHost.KEY_OK, h.reasonOf(r))
        assertEquals(SilverWearHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = SilverWearHost()
        val r = h.diagnose(WearInput(frictionCount = 10, indentDepth = 10, nowMs = 975318642L))
        assertEquals(975318642L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready degraded empty failed buckets`() {
        val h = SilverWearHost()
        h.diagnose(WearInput(frictionCount = 10, indentDepth = 10, nowMs = 1L))
        h.diagnose(WearInput(frictionCount = 350, indentDepth = 0, nowMs = 2L))
        h.diagnose(WearInput(frictionCount = 0, indentDepth = 0, nowMs = 3L))
        h.diagnose(WearInput(frictionCount = -1, indentDepth = 0, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }

    @Test
    fun `exposed and touch up counters track separately`() {
        val h = SilverWearHost()
        h.diagnose(WearInput(frictionCount = 409, indentDepth = 1, nowMs = 1L))
        h.diagnose(WearInput(frictionCount = 375, indentDepth = 0, nowMs = 2L))
        assertEquals(1, h.stats().exposedCount)
        assertEquals(2, h.stats().touchUpCount)
    }
}
