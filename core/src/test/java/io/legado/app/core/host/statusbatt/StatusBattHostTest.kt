package io.legado.app.core.host.statusbatt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏电量单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StatusBattHostTest {

    private fun host() = StatusBattHost()

    @Test
    fun `full battery tier four normal no warn`() {
        val h = host()
        val out = h.resolve(100, charging = false)
        assertTrue(out is BattOutcome.Ready)
        val ready = out as BattOutcome.Ready
        assertEquals(4, ready.iconTier)
        assertFalse(ready.lowWarn)
        assertEquals("batt.normal", ready.textKey)
    }

    @Test
    fun `eighty percent tier three`() {
        val h = host()
        val ready = h.resolve(80, charging = false) as BattOutcome.Ready
        assertEquals(3, ready.iconTier)
    }

    @Test
    fun `fifty percent tier two`() {
        val h = host()
        val ready = h.resolve(50, charging = false) as BattOutcome.Ready
        assertEquals(2, ready.iconTier)
    }

    @Test
    fun `twenty five percent tier one`() {
        val h = host()
        val ready = h.resolve(25, charging = false) as BattOutcome.Ready
        assertEquals(1, ready.iconTier)
    }

    @Test
    fun `five percent tier zero low warn low key`() {
        val h = host()
        val ready = h.resolve(5, charging = false) as BattOutcome.Ready
        assertEquals(0, ready.iconTier)
        assertTrue(ready.lowWarn)
        assertEquals("batt.low", ready.textKey)
    }

    @Test
    fun `fifteen percent boundary warns`() {
        val h = host()
        val ready = h.resolve(15, charging = false) as BattOutcome.Ready
        assertTrue(ready.lowWarn)
    }

    @Test
    fun `sixteen percent does not warn`() {
        val h = host()
        val ready = h.resolve(16, charging = false) as BattOutcome.Ready
        assertFalse(ready.lowWarn)
        assertEquals("batt.normal", ready.textKey)
    }

    @Test
    fun `charging reports charging key`() {
        val h = host()
        val ready = h.resolve(50, charging = true) as BattOutcome.Ready
        assertEquals("batt.charging", ready.textKey)
        assertFalse(ready.lowWarn)
    }

    @Test
    fun `charging low battery still charging key`() {
        val h = host()
        val ready = h.resolve(5, charging = true) as BattOutcome.Ready
        assertEquals("batt.charging", ready.textKey)
        assertTrue(ready.lowWarn)
    }

    @Test
    fun `unknown level reports empty`() {
        val h = host()
        val out = h.resolve(-1, charging = false)
        assertTrue(out is BattOutcome.Empty)
        val empty = out as BattOutcome.Empty
        assertEquals("batt.unknown", empty.reasonKey)
        assertTrue(empty.suggestion.isNotBlank())
    }

    @Test
    fun `one hundred one degrades clamped to full`() {
        val h = host()
        val out = h.resolve(101, charging = false)
        assertTrue(out is BattOutcome.Degraded)
        val degraded = out as BattOutcome.Degraded
        assertEquals(100, degraded.level)
        assertEquals(4, degraded.iconTier)
        assertEquals("level-clamped", degraded.note)
    }

    @Test
    fun `corrupt level below unknown sentinel fails`() {
        val h = host()
        val out = h.resolve(-2, charging = false)
        assertTrue(out is BattOutcome.Failed)
        val failed = out as BattOutcome.Failed
        assertEquals("batt.level-corrupt", failed.errorKey)
    }

    @Test
    fun `twenty four percent stays tier zero`() {
        val h = host()
        val ready = h.resolve(24, charging = false) as BattOutcome.Ready
        assertEquals(0, ready.iconTier)
    }

    @Test
    fun `ninety nine percent tier three`() {
        val h = host()
        val ready = h.resolve(99, charging = false) as BattOutcome.Ready
        assertEquals(3, ready.iconTier)
        assertEquals("batt.normal", ready.textKey)
    }

    @Test
    fun `stats accumulate ready empty failed`() {
        val h = host()
        h.resolve(5, charging = false)
        h.resolve(-1, charging = false)
        h.resolve(-3, charging = false)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.warnCount)
    }
}
