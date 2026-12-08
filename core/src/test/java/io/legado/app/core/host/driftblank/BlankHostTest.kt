package io.legado.app.core.host.driftblank

import io.legado.app.core.host.driftblank.BlankEvent
import io.legado.app.core.host.driftblank.BlankHost
import io.legado.app.core.host.driftblank.BlankKind
import io.legado.app.core.host.driftblank.BlankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态分流单测：正例（三种已知空态出文案键与建议）/ 边界（空明细、附明细降级、复位）/
 * 非法（未识别分类落 Failed）三类齐，断言均为具体值。
 */
class BlankHostTest {

    private fun host() = BlankHost()

    @Test
    fun `angle missing yields dedicated text key and empty stage`() {
        val h = host()
        h.dispatch(BlankEvent.AngleMissing(1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("drift.blank.angle_missing", h.state.textKey)
        assertTrue(h.state.suggestion.isNotEmpty())
    }

    @Test
    fun `max zero yields dedicated text key and empty stage`() {
        val h = host()
        h.dispatch(BlankEvent.MaxZero(1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("drift.blank.max_zero", h.state.textKey)
        assertTrue(h.state.suggestion.isNotEmpty())
    }

    @Test
    fun `negative damping illegal carries detail string`() {
        val h = host()
        h.dispatch(BlankEvent.DampingIllegal(-5, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("drift.blank.damping_illegal", h.state.textKey)
        assertEquals("-5", h.state.detail)
    }

    @Test
    fun `over limit damping illegal carries detail string`() {
        val h = host()
        h.dispatch(BlankEvent.DampingIllegal(2000, 1000L))
        assertEquals("drift.blank.damping_illegal", h.state.textKey)
        assertEquals("2000", h.state.detail)
    }

    @Test
    fun `unknown kind resolve enters failed state`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.UNKNOWN, "unrecognized", 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("drift.blank.unknown", h.state.textKey)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `known kind with blank detail stays empty`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.ANGLE_MISSING, "", 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("drift.blank.angle_missing", h.state.textKey)
    }

    @Test
    fun `known kind with detail degrades stage`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.MAX_ZERO, "extra context", 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals("drift.blank.max_zero", h.state.textKey)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `angle missing suggestion describes recovery action`() {
        val h = host()
        h.dispatch(BlankEvent.AngleMissing(1000L))
        assertTrue(h.state.suggestion.contains("回正"))
    }

    @Test
    fun `stats count angle missing event`() {
        val h = host()
        h.dispatch(BlankEvent.AngleMissing(1000L))
        assertEquals(1, h.stats.angleMissingCount)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `stats count max zero event`() {
        val h = host()
        h.dispatch(BlankEvent.MaxZero(1000L))
        assertEquals(1, h.stats.maxZeroCount)
    }

    @Test
    fun `stats count damping illegal event`() {
        val h = host()
        h.dispatch(BlankEvent.DampingIllegal(-1, 1000L))
        assertEquals(1, h.stats.dampingIllegalCount)
    }

    @Test
    fun `text key stable across repeated angle missing events`() {
        val h = host()
        h.dispatch(BlankEvent.AngleMissing(1000L))
        val first = h.state.textKey
        h.dispatch(BlankEvent.AngleMissing(2000L))
        assertEquals(first, h.state.textKey)
        assertEquals(2, h.stats.angleMissingCount)
    }

    @Test
    fun `snapshot map carries accumulated counters`() {
        val h = host()
        h.dispatch(BlankEvent.AngleMissing(1000L))
        h.dispatch(BlankEvent.MaxZero(1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["angleMissingCount"])
        assertEquals(1, snap["maxZeroCount"])
    }

    @Test
    fun `last text key matches latest blank event`() {
        val h = host()
        h.dispatch(BlankEvent.MaxZero(1000L))
        h.dispatch(BlankEvent.AngleMissing(2000L))
        assertEquals("drift.blank.angle_missing", h.stats.lastTextKey)
    }

    @Test
    fun `reset returns ready sentinel with empty key`() {
        val h = host()
        h.dispatch(BlankEvent.MaxZero(1000L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals("", h.state.textKey)
        assertEquals("", h.state.detail)
    }

    @Test
    fun `generic resolve of damping illegal keeps illegal key`() {
        val h = host()
        h.dispatch(BlankEvent.Resolve(BlankKind.DAMPING_ILLEGAL, "999", 1000L))
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals("drift.blank.damping_illegal", h.state.textKey)
        assertEquals("999", h.state.detail)
    }

    // 对账 · 复位只清空态面孔，累计事件量与分类计数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.dispatch(BlankEvent.MaxZero(1000L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.maxZeroCount)
    }

    // 对账 · 事件时间戳原样带入，复位后最近时间戳仍保留。
    @Test
    fun `event timestamp carried through`() {
        val h = host()
        h.dispatch(BlankEvent.AngleMissing(2000L))
        assertEquals(2000L, h.lastEventMs)
        h.dispatch(BlankEvent.Reset)
        assertEquals(2000L, h.lastEventMs)
    }
}
