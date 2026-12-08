package io.legado.app.core.host.silverrule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烫银边线·版心排规单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilverRuleHostTest {

    @Test
    fun `fresh host starts with all zero counters`() {
        val h = SilverRuleHost()
        val snap = h.stats().snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["shrinkCount"])
    }

    @Test
    fun `exact fit has zero side margin and degrades shrink`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 96, lineGap = 12, nowMs = 1000L))
        assertTrue(r is RuleResult.Degraded)
        val s = (r as RuleResult.Degraded).snapshot
        assertEquals(8, s.lines)
        assertEquals(0, s.remainder)
        assertEquals(0, s.headMargin)
        assertEquals(0, s.tailMargin)
        assertEquals(0, s.sideMargin)
        assertTrue(s.needShrinkGap)
        assertEquals(1, h.stats().shrinkCount)
    }

    @Test
    fun `even remainder degrades with two two side margins`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 100, lineGap = 12, nowMs = 1000L))
        assertTrue(r is RuleResult.Degraded)
        val s = (r as RuleResult.Degraded).snapshot
        assertEquals(8, s.lines)
        assertEquals(4, s.remainder)
        assertEquals(2, s.headMargin)
        assertEquals(2, s.tailMargin)
        assertEquals(2, s.sideMargin)
        assertTrue(s.needShrinkGap)
    }

    @Test
    fun `odd remainder splits two three margins`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 101, lineGap = 12, nowMs = 1000L))
        val s = (r as RuleResult.Degraded).snapshot
        assertEquals(8, s.lines)
        assertEquals(5, s.remainder)
        assertEquals(2, s.headMargin)
        assertEquals(3, s.tailMargin)
        assertEquals(2, s.sideMargin)
    }

    @Test
    fun `wide side margin reaches ready`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 119, lineGap = 20, nowMs = 1000L))
        assertTrue(r is RuleResult.Ready)
        val s = (r as RuleResult.Ready).snapshot
        assertEquals(5, s.lines)
        assertEquals(19, s.remainder)
        assertEquals(9, s.headMargin)
        assertEquals(10, s.tailMargin)
        assertEquals(9, s.sideMargin)
        assertFalse(s.needShrinkGap)
    }

    @Test
    fun `side margin exactly eight stays ready boundary`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 116, lineGap = 20, nowMs = 1000L))
        assertTrue(r is RuleResult.Ready)
        val s = (r as RuleResult.Ready).snapshot
        assertEquals(5, s.lines)
        assertEquals(16, s.remainder)
        assertEquals(8, s.headMargin)
        assertEquals(8, s.tailMargin)
        assertEquals(8, s.sideMargin)
        assertFalse(s.needShrinkGap)
    }

    @Test
    fun `side margin seven degrades boundary`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 115, lineGap = 20, nowMs = 1000L))
        assertTrue(r is RuleResult.Degraded)
        val s = (r as RuleResult.Degraded).snapshot
        assertEquals(5, s.lines)
        assertEquals(15, s.remainder)
        assertEquals(7, s.headMargin)
        assertEquals(8, s.tailMargin)
        assertEquals(7, s.sideMargin)
        assertTrue(s.needShrinkGap)
    }

    @Test
    fun `gap larger than width yields zero lines degraded`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 10, lineGap = 30, nowMs = 1000L))
        val s = (r as RuleResult.Degraded).snapshot
        assertEquals(0, s.lines)
        assertEquals(10, s.remainder)
        assertEquals(5, s.headMargin)
        assertEquals(5, s.tailMargin)
        assertEquals(5, s.sideMargin)
    }

    @Test
    fun `single line exact fit still degrades zero margin`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 12, lineGap = 12, nowMs = 1000L))
        val s = (r as RuleResult.Degraded).snapshot
        assertEquals(1, s.lines)
        assertEquals(0, s.remainder)
        assertEquals(0, s.sideMargin)
    }

    @Test
    fun `zero width enters empty with width hint`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 0, lineGap = 12, nowMs = 1000L))
        assertTrue(r is RuleResult.Empty)
        assertEquals(SilverRuleHost.KEY_WIDTH_ZERO, (r as RuleResult.Empty).reasonKey)
        assertEquals(SilverRuleHost.SUG_ADD_WIDTH, (r as RuleResult.Empty).suggestionKey)
        assertEquals(1, h.stats().emptyCount)
    }

    @Test
    fun `zero gap enters failed as divide guard`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 10, lineGap = 0, nowMs = 1000L))
        assertTrue(r is RuleResult.Failed)
        assertEquals(SilverRuleHost.CODE_ZERO_GAP, (r as RuleResult.Failed).code)
        assertEquals(SilverRuleHost.KEY_ZERO_GAP, (r as RuleResult.Failed).reasonKey)
        assertEquals(SilverRuleHost.SUG_PICK_GAP, (r as RuleResult.Failed).suggestionKey)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative width enters failed`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = -1, lineGap = 12, nowMs = 1000L))
        assertTrue(r is RuleResult.Failed)
        assertEquals(SilverRuleHost.CODE_NEGATIVE, (r as RuleResult.Failed).code)
        assertEquals(SilverRuleHost.KEY_NEGATIVE, (r as RuleResult.Failed).reasonKey)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `negative gap enters failed`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 100, lineGap = -5, nowMs = 1000L))
        assertTrue(r is RuleResult.Failed)
        assertEquals(SilverRuleHost.CODE_NEGATIVE, (r as RuleResult.Failed).code)
        assertEquals(1, h.stats().failedCount)
    }

    @Test
    fun `reason and suggestion keys for ready are defaults`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 119, lineGap = 20, nowMs = 1000L))
        assertEquals(SilverRuleHost.KEY_OK, h.reasonOf(r))
        assertEquals(SilverRuleHost.SUG_NONE, h.suggestionOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp`() {
        val h = SilverRuleHost()
        val r = h.diagnose(RuleInput(pageWidth = 119, lineGap = 20, nowMs = 1357924680L))
        assertEquals(1357924680L, h.snapshotMs(r))
    }

    @Test
    fun `stats snapshot accumulates ready degraded empty failed buckets`() {
        val h = SilverRuleHost()
        h.diagnose(RuleInput(pageWidth = 119, lineGap = 20, nowMs = 1L))
        h.diagnose(RuleInput(pageWidth = 100, lineGap = 12, nowMs = 2L))
        h.diagnose(RuleInput(pageWidth = 0, lineGap = 12, nowMs = 3L))
        h.diagnose(RuleInput(pageWidth = 10, lineGap = 0, nowMs = 4L))
        val snap = h.stats().snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["degradedCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(1, snap["failedCount"])
    }
}
