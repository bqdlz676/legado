package io.legado.app.core.host.hmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 五种高亮参数单测：逐条对照派单判据，断言均为具体整数值——改坏行为即变红。
 */
class HmarkHostTest {

    private fun input(
        type: Int = 0,
        glyph: Int = 20,
        stroke: Int = 2,
        nowMs: Long = 1765123200000L,
    ) = MarkInput(type, glyph, stroke, nowMs)

    @Test
    fun `type zero underline uses stroke as height and sits near bottom`() {
        val h = HmarkHost()
        val r = h.evaluate(input(type = 0))
        assertTrue(r is MarkResult.Ready)
        val ready = r as MarkResult.Ready
        assertEquals(0, ready.markType)
        assertEquals(2, ready.markHeightPx)
        assertEquals(19, ready.upperOffsetPx)
        assertEquals(1, ready.lowerOffsetPx)
        assertEquals(0, ready.dotGapPx)
    }

    @Test
    fun `type one wave carries banded offsets`() {
        val h = HmarkHost()
        val ready = h.evaluate(input(type = 1)) as MarkResult.Ready
        assertEquals(3, ready.markHeightPx)
        assertEquals(16, ready.upperOffsetPx)
        assertEquals(2, ready.lowerOffsetPx)
        assertEquals(0, ready.dotGapPx)
    }

    @Test
    fun `type two shade covers almost full glyph body`() {
        val h = HmarkHost()
        val ready = h.evaluate(input(type = 2)) as MarkResult.Ready
        assertEquals(18, ready.markHeightPx)
        assertEquals(1, ready.upperOffsetPx)
        assertEquals(1, ready.lowerOffsetPx)
        assertEquals(0, ready.dotGapPx)
    }

    @Test
    fun `type three box wraps full glyph with even margin`() {
        val h = HmarkHost()
        val ready = h.evaluate(input(type = 3)) as MarkResult.Ready
        assertEquals(20, ready.markHeightPx)
        assertEquals(2, ready.upperOffsetPx)
        assertEquals(2, ready.lowerOffsetPx)
        assertEquals(0, ready.dotGapPx)
    }

    @Test
    fun `type four dotted carries twice stroke as dot gap`() {
        val h = HmarkHost()
        val ready = h.evaluate(input(type = 4)) as MarkResult.Ready
        assertEquals(2, ready.markHeightPx)
        assertEquals(19, ready.upperOffsetPx)
        assertEquals(1, ready.lowerOffsetPx)
        assertEquals(4, ready.dotGapPx)
    }

    @Test
    fun `type below zero enters failed without clamping`() {
        val h = HmarkHost()
        val r = h.evaluate(input(type = -1))
        assertTrue(r is MarkResult.Failed)
        assertEquals(HmarkHost.CODE_ILLEGAL_TYPE, h.codeOf(r))
        assertEquals(HmarkHost.KEY_TYPE_OUT_OF_RANGE, h.reasonOf(r))
    }

    @Test
    fun `type above four enters failed without clamping`() {
        val h = HmarkHost()
        val r = h.evaluate(input(type = 5))
        assertTrue(r is MarkResult.Failed)
        assertEquals(3, h.codeOf(r))
    }

    @Test
    fun `zero glyph height lands empty with geometry missing keys`() {
        val h = HmarkHost()
        val r = h.evaluate(input(glyph = 0))
        assertTrue(r is MarkResult.Empty)
        assertEquals(HmarkHost.KEY_GEOMETRY_MISSING, h.reasonOf(r))
        assertEquals(HmarkHost.SUG_SET_GEOMETRY, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `zero stroke width lands empty`() {
        val h = HmarkHost()
        val r = h.evaluate(input(stroke = 0))
        assertTrue(r is MarkResult.Empty)
        assertEquals(HmarkHost.SUG_SET_GEOMETRY, h.suggestionOf(r))
    }

    @Test
    fun `negative glyph height enters failed with code one`() {
        val h = HmarkHost()
        val r = h.evaluate(input(glyph = -2))
        assertTrue(r is MarkResult.Failed)
        assertEquals(HmarkHost.CODE_NEGATIVE, h.codeOf(r))
        assertEquals(HmarkHost.KEY_NEGATIVE, h.reasonOf(r))
    }

    @Test
    fun `negative stroke width enters failed`() {
        val h = HmarkHost()
        val r = h.evaluate(input(stroke = -1))
        assertTrue(r is MarkResult.Failed)
        assertEquals(1, h.codeOf(r))
    }

    @Test
    fun `stroke thicker than half glyph degrades with thick keys`() {
        val h = HmarkHost()
        val r = h.evaluate(input(glyph = 20, stroke = 12))
        assertTrue(r is MarkResult.Degraded)
        val d = r as MarkResult.Degraded
        assertEquals(12, d.markHeightPx)
        assertEquals(HmarkHost.KEY_THICK, d.reasonKey)
        assertEquals(HmarkHost.SUG_THIN, h.suggestionOf(r))
    }

    @Test
    fun `negative now ms enters failed with code two`() {
        val h = HmarkHost()
        val r = h.evaluate(input(nowMs = -1L))
        assertTrue(r is MarkResult.Failed)
        assertEquals(HmarkHost.CODE_NEGATIVE_MS, h.codeOf(r))
    }

    @Test
    fun `snapshot ms echoes input timestamp without clock`() {
        val h = HmarkHost()
        val r = h.evaluate(input())
        assertEquals(1765123200000L, h.snapshotMs(r))
    }

    @Test
    fun `stats of counts dotted and merge sums buckets`() {
        val h = HmarkHost()
        val dotted = h.evaluate(input(type = 4))
        val empty = h.evaluate(input(glyph = 0))
        val merged = HmarkStats.merge(HmarkStats.of(dotted), HmarkStats.of(empty))
        assertEquals(1, merged.readyCount)
        assertEquals(1, merged.emptyCount)
        assertEquals(1, merged.dottedCount)
        assertEquals(2, merged.total)
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        val snap = HmarkStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
        assertEquals(0, HmarkStats.Empty.total)
    }

    @Test
    fun `state of matches sealed variant`() {
        val h = HmarkHost()
        val ready = h.evaluate(input())
        val failed = h.evaluate(input(type = 9))
        assertEquals(HmarkStats.STATE_READY, HmarkStats.stateOf(ready))
        assertEquals(HmarkStats.STATE_FAILED, HmarkStats.stateOf(failed))
    }

    @Test
    fun `suggestion of ready carries none key`() {
        val h = HmarkHost()
        val r = h.evaluate(input())
        assertEquals(HmarkHost.SUG_NONE, h.suggestionOf(r))
        assertFalse(h.hasAction(r))
    }

    // 对账 · 状态名回查：过粗降级与缺参空态各自映射固定状态串。
    @Test
    fun `state of degraded and empty`() {
        val h = HmarkHost()
        val degraded = h.evaluate(input(glyph = 20, stroke = 12))
        val empty = h.evaluate(input(glyph = 0))
        assertEquals(HmarkStats.STATE_DEGRADED, HmarkStats.stateOf(degraded))
        assertEquals(HmarkStats.STATE_EMPTY, HmarkStats.stateOf(empty))
    }

    // 对账 · 非失败态错误码回零；空态时刻仍按入参回传。
    @Test
    fun `code zero for non failed and empty ms echoed`() {
        val h = HmarkHost()
        val ready = h.evaluate(input())
        val empty = h.evaluate(input(glyph = 0, nowMs = 4242L))
        assertEquals(0, h.codeOf(ready))
        assertEquals(0, h.codeOf(empty))
        assertEquals(4242L, h.snapshotMs(empty))
    }
}
