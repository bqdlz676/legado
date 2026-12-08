package io.legado.app.core.host.chapterrule

import io.legado.app.core.host.chapterrule.ChapterRuleStyle
import io.legado.app.core.host.chapterrule.ChapterruleEvent
import io.legado.app.core.host.chapterrule.ChapterruleHost
import io.legado.app.core.host.chapterrule.ChapterruleStats
import io.legado.app.core.host.chapterrule.RuleRole
import io.legado.app.core.host.chapterrule.RuleStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节分隔线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapterruleHostTest {

    @Test
    fun `data ready with styles lands ready`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, 1f, true))))
        assertEquals(RuleStage.Ready, h.stage)
        assertEquals(1, h.state.styles.size)
        assertEquals(1, h.activeStyle?.level)
    }

    @Test
    fun `level out of range clamps to bounds`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(9, 1f, false))))
        assertEquals(4, h.state.styles.first().level)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RuleStage.Degraded, h.stage)
    }

    @Test
    fun `weight out of range clamps to bounds`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(
            ChapterRuleStyle(1, 9f, false),
            ChapterRuleStyle(2, -1f, false),
        )))
        assertEquals(3.0f, h.state.styles[0].weight, 1e-4f)
        assertEquals(0.5f, h.state.styles[1].weight, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `level three forces dashed true`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(3, 1.5f, false))))
        assertTrue(h.state.styles.first().dashed)
        assertEquals(1, h.stats.forcedCount)
        assertEquals(RuleRole.FORCED, h.lastMark)
    }

    @Test
    fun `level below three keeps provided dashed`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(2, 1f, false))))
        assertTrue(!h.state.styles.first().dashed)
        assertEquals(0, h.stats.forcedCount)
    }

    @Test
    fun `duplicate level dedupes keeping first`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(
            ChapterRuleStyle(2, 1f, false),
            ChapterRuleStyle(2, 2.5f, true),
        )))
        assertEquals(1, h.state.styles.size)
        assertEquals(1f, h.state.styles.first().weight, 1e-4f)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `set level matches exact style`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(
            ChapterRuleStyle(1, 1f, true),
            ChapterRuleStyle(2, 2f, false),
        )))
        h.dispatch(ChapterruleEvent.SetLevel(2))
        assertEquals(2, h.state.activeLevel)
        assertEquals(2, h.activeStyle?.level)
        assertEquals(0, h.stats.fallbackCount)
    }

    @Test
    fun `missing level falls back to level one`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(
            ChapterRuleStyle(1, 1f, true),
            ChapterRuleStyle(2, 2f, false),
        )))
        h.dispatch(ChapterruleEvent.SetLevel(3))
        assertEquals(1, h.activeStyle?.level)
        assertEquals(1, h.stats.fallbackCount)
        assertEquals(RuleRole.FALLBACK, h.lastMark)
        assertEquals(RuleStage.Degraded, h.stage)
    }

    @Test
    fun `no level one leaves active style null`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(2, 2f, false))))
        h.dispatch(ChapterruleEvent.SetLevel(3))
        assertNull(h.activeStyle)
    }

    @Test
    fun `set level on empty rejected`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.SetLevel(2))
        assertEquals(RuleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RuleRole.REJECTED, h.lastMark)
    }

    @Test
    fun `set level out of range clamps`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, 1f, true))))
        h.dispatch(ChapterruleEvent.SetLevel(9))
        assertEquals(4, h.state.activeLevel)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite weight fails`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, Float.NaN, true))))
        assertEquals(RuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, 1f, true))))
        h.dispatch(ChapterruleEvent.Reset)
        assertEquals(RuleStage.Empty, h.stage)
        assertTrue(h.state.styles.isEmpty())
        assertEquals(1, h.state.activeLevel)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(
            ChapterRuleStyle(3, 9f, false),
            ChapterRuleStyle(3, 1f, false),
        )))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["forcedCount"])
        assertEquals(1, snap["dedupedCount"])
        val emptySnap = ChapterruleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed stage rejects later level and data ready`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, Float.NaN, true))))
        h.dispatch(ChapterruleEvent.SetLevel(2))
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, 1f, true))))
        assertEquals(RuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertNull(h.activeStyle)
    }

    @Test
    fun `reset retains clamped and success counters`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(9, 1f, false))))
        h.dispatch(ChapterruleEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.successCount)
        assertTrue(h.state.styles.isEmpty())
        assertEquals(1, h.state.activeLevel)
    }

    @Test
    fun `clean ready snapshot marks success and zero rejected`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.DataReady(listOf(ChapterRuleStyle(1, 1f, true))))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `empty set level keeps active level one`() {
        val h = ChapterruleHost()
        h.dispatch(ChapterruleEvent.SetLevel(3))
        assertEquals(1, h.state.activeLevel)
    }
}
