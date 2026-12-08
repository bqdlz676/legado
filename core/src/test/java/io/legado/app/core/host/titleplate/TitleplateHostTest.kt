package io.legado.app.core.host.titleplate

import io.legado.app.core.host.titleplate.TitleplateEvent
import io.legado.app.core.host.titleplate.TitleplateHost
import io.legado.app.core.host.titleplate.TitleplateMark
import io.legado.app.core.host.titleplate.TitleplateStage
import io.legado.app.core.host.titleplate.TitleplateStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 题牌状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TitleplateHostTest {

    @Test
    fun `fresh host is empty with default spacing and no columns`() {
        val h = TitleplateHost()
        assertEquals(TitleplateStage.Empty, h.stage)
        assertEquals("", h.state.spec.title)
        assertEquals(2f, h.state.spec.charSpacing, 1e-4f)
        assertEquals(0, h.state.columns)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `short title lands ready in one column`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("卷首"))
        assertEquals(TitleplateStage.Ready, h.stage)
        assertEquals(1, h.state.columns)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `blank title is rejected and stays empty`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("   "))
        assertEquals(TitleplateStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TitleplateMark.REJECTED, h.lastMark)
    }

    @Test
    fun `spacing clamps to zero eight both sides`() {
        val h = TitleplateHost()
        // 前置喂标题：否则无题 Empty 守卫（refreshStage 172）遮蔽 degraded，字距降级不可达。
        h.dispatch(TitleplateEvent.SetTitle("标题"))
        h.dispatch(TitleplateEvent.SetSpacing(-3f))
        assertEquals(0f, h.state.spec.charSpacing, 1e-4f)
        h.dispatch(TitleplateEvent.SetSpacing(20f))
        assertEquals(8f, h.state.spec.charSpacing, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(TitleplateStage.Degraded, h.stage)
    }

    @Test
    fun `columns ceil divides by eight`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("一二三四五六七八"))
        assertEquals(1, h.state.columns)
        h.dispatch(TitleplateEvent.SetTitle("一二三四五六七八九"))
        assertEquals(2, h.state.columns)
    }

    @Test
    fun `more than four columns marks overflow and degrades`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("字".repeat(33)))
        assertEquals(5, h.state.columns)
        assertTrue(h.state.overflow)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(TitleplateMark.OVERFLOW, h.lastMark)
        assertEquals(TitleplateStage.Degraded, h.stage)
    }

    @Test
    fun `second title keeps previous spacing and counts kept`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetSpacing(5f))
        h.dispatch(TitleplateEvent.SetTitle("甲"))
        h.dispatch(TitleplateEvent.SetTitle("乙"))
        assertEquals(5f, h.state.spec.charSpacing, 1e-4f)
        assertEquals(1, h.stats.keptCount)
        assertEquals(TitleplateMark.KEPT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("题目"))
        h.dispatch(TitleplateEvent.Reset)
        assertEquals(TitleplateStage.Empty, h.stage)
        assertEquals("", h.state.spec.title)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `long title columns capped at eight`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("字".repeat(100)))
        assertEquals(8, h.state.columns)
        assertTrue(h.state.overflow)
    }

    @Test
    fun `thirty two columns worth of title stays non overflow`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetTitle("字".repeat(32)))
        assertEquals(4, h.state.columns)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `default spacing survives before any title`() {
        val h = TitleplateHost()
        assertEquals(2f, h.state.spec.charSpacing, 1e-4f)
    }

    @Test
    fun `non finite spacing enters failed and later events are rejected`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetSpacing(Float.NaN))
        assertEquals(TitleplateStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(TitleplateEvent.SetTitle("补救"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TitleplateMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetSpacing(20f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = TitleplateStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：字距恰为下限 0f 等号，不触发钳制，常规 PLAIN 落账。
    @Test
    fun `spacing zero equal lower bound not clamped`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetSpacing(0f))
        assertEquals(0f, h.state.spec.charSpacing, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(TitleplateMark.PLAIN, h.lastMark)
    }

    // 边界：字距恰为上限 8f 等号，不触发钳制，常规 PLAIN 落账。
    @Test
    fun `spacing eight equal upper bound not clamped`() {
        val h = TitleplateHost()
        h.dispatch(TitleplateEvent.SetSpacing(8f))
        assertEquals(8f, h.state.spec.charSpacing, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
