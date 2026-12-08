package io.legado.app.core.host.giltburnish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刷金打磨测算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GiltburnishHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = GiltburnishHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["belowCount"])
    }

    @Test
    fun `ready input meets threshold and keeps pressure`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 800, gloss = 900, nowMs = 1000L))
        assertTrue(r is BurnishResult.Ready)
        val s = (r as BurnishResult.Ready).snapshot
        assertEquals(720, s.reflect)
        assertTrue(s.met)
        assertEquals(800, s.suggestedPressure)
        assertEquals(0, s.avgPerUnit)
    }

    @Test
    fun `reflect exactly at threshold meets`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 700, gloss = 1000, nowMs = 1000L))
        assertTrue(r is BurnishResult.Ready)
        val s = (r as BurnishResult.Ready).snapshot
        assertEquals(700, s.reflect)
        assertTrue(s.met)
        assertEquals(700, s.suggestedPressure)
    }

    @Test
    fun `reflect one below threshold degrades`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 699, gloss = 1000, nowMs = 1000L))
        assertTrue(r is BurnishResult.Degraded)
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(699, s.reflect)
        assertFalse(s.met)
        assertEquals(1, h.stats().belowCount)
    }

    @Test
    fun `below threshold suggests capped pressure when gloss low`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 500, gloss = 600, nowMs = 1000L))
        assertTrue(r is BurnishResult.Degraded)
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(300, s.reflect)
        assertFalse(s.met)
        assertEquals(1000, s.suggestedPressure)
        assertEquals(GiltburnishHost.KEY_BELOW, (r as BurnishResult.Degraded).reasonKey)
        assertEquals(GiltburnishHost.SUG_RAISE_PRESSURE, (r as BurnishResult.Degraded).suggestionKey)
    }

    @Test
    fun `below threshold suggests exact ceil pressure`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 100, gloss = 1000, nowMs = 1000L))
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(100, s.reflect)
        assertEquals(700, s.suggestedPressure)
    }

    @Test
    fun `zero gloss still suggests capped pressure`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 400, gloss = 0, nowMs = 1000L))
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(0, s.reflect)
        assertFalse(s.met)
        assertEquals(1000, s.suggestedPressure)
        assertEquals(0, s.avgPerUnit)
    }

    @Test
    fun `zero pressure enters idle empty`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 0, gloss = 900, nowMs = 1000L))
        assertTrue(r is BurnishResult.Empty)
        assertEquals(GiltburnishHost.KEY_IDLE, (r as BurnishResult.Empty).reasonKey)
        assertEquals(GiltburnishHost.SUG_START, (r as BurnishResult.Empty).suggestionKey)
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `negative pressure enters failed`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = -1, gloss = 900, nowMs = 1000L))
        assertTrue(r is BurnishResult.Failed)
        assertEquals(GiltburnishHost.CODE_NEGATIVE, (r as BurnishResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative gloss enters failed`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 500, gloss = -4, nowMs = 1000L))
        assertTrue(r is BurnishResult.Failed)
        assertEquals(GiltburnishHost.CODE_NEGATIVE, (r as BurnishResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `over max pressure is clamped down`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 1200, gloss = 900, nowMs = 1000L))
        assertTrue(r is BurnishResult.Degraded)
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(1000, s.pressure)
        assertEquals(900, s.reflect)
        assertEquals(1, h.stats().clampedCount)
        assertEquals(GiltburnishHost.KEY_CLAMPED, (r as BurnishResult.Degraded).reasonKey)
    }

    @Test
    fun `over max gloss is clamped down`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 800, gloss = 1200, nowMs = 1000L))
        assertTrue(r is BurnishResult.Degraded)
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(1000, s.gloss)
        assertEquals(800, s.reflect)
        assertEquals(1, h.stats().clampedCount)
    }

    @Test
    fun `full scale reflect yields unit average one`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 1000, gloss = 1000, nowMs = 1000L))
        val s = (r as BurnishResult.Ready).snapshot
        assertEquals(1000, s.reflect)
        assertEquals(1, s.avgPerUnit)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 800, gloss = 900, nowMs = 1000L))
        assertEquals(GiltburnishHost.KEY_OK, h.reasonOf(r))
        assertEquals(GiltburnishHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 800, gloss = 900, nowMs = 246813579L))
        assertEquals(246813579L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready degraded empty failed buckets`() {
        val h = GiltburnishHost()
        h.diagnose(BurnishInput(pressure = 800, gloss = 900, nowMs = 1L))
        h.diagnose(BurnishInput(pressure = 500, gloss = 600, nowMs = 2L))
        h.diagnose(BurnishInput(pressure = 0, gloss = 600, nowMs = 3L))
        h.diagnose(BurnishInput(pressure = -1, gloss = 600, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }

    @Test
    fun `压力恰在上限不被钳制未达标反推`() {
        val h = GiltburnishHost()
        val r = h.diagnose(BurnishInput(pressure = 1000, gloss = 500, nowMs = 1000L))
        val s = (r as BurnishResult.Degraded).snapshot
        assertEquals(1000, s.pressure)
        assertEquals(500, s.reflect)
        assertFalse(s.met)
        assertEquals(0, h.stats().clampedCount)
    }

    @Test
    fun `综合批次就绪未达标钳制空态失败分项计数回查`() {
        val h = GiltburnishHost()
        h.diagnose(BurnishInput(pressure = 800, gloss = 900, nowMs = 1L))
        h.diagnose(BurnishInput(pressure = 500, gloss = 600, nowMs = 2L))
        h.diagnose(BurnishInput(pressure = 1200, gloss = 900, nowMs = 3L))
        h.diagnose(BurnishInput(pressure = 0, gloss = 600, nowMs = 4L))
        h.diagnose(BurnishInput(pressure = -1, gloss = 600, nowMs = 5L))
        val s = h.stats()
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.readyCount)
        assertEquals(2, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.belowCount)
    }
}
