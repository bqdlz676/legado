package io.legado.app.core.host.embossblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压花空态纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbossblankHostTest {

    private fun host() = EmbossblankHost()

    private fun define(
        h: EmbossblankHost,
        depth: Int,
        rows: Int,
        cols: Int,
        frameWidth: Int,
        frameHeight: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(BlankEvent.Define(depth = depth, patternRows = rows, patternCols = cols, frameWidth = frameWidth, frameHeight = frameHeight, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with blank result`() {
        val h = host()
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(0, h.state.advisedDepth)
        assertFalse(h.state.viable)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `valid parameters report ready and viable`() {
        val h = host()
        define(h, 5, 2, 2, 100, 100)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("emboss.blank.none", h.state.copyKey)
        assertEquals("当前压花参数可用", h.state.suggestion)
        assertEquals(5, h.state.advisedDepth)
        assertTrue(h.state.viable)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `zero depth reports depth blank with advice three`() {
        val h = host()
        define(h, 0, 2, 2, 100, 100)
        assertEquals(BlankKind.DEPTH_ZERO, h.state.kind)
        assertEquals("emboss.blank.depth-zero", h.state.copyKey)
        assertEquals("加深压花深度至 3 以上", h.state.suggestion)
        assertEquals(3, h.state.advisedDepth)
        assertFalse(h.state.viable)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.BLANK_DEPTH_ZERO, h.lastMark)
    }

    @Test
    fun `zero rows reports pattern blank`() {
        val h = host()
        define(h, 5, 0, 2, 100, 100)
        assertEquals(BlankKind.PATTERN_EMPTY, h.state.kind)
        assertEquals("emboss.blank.pattern-empty", h.state.copyKey)
        assertEquals(BlankMark.BLANK_PATTERN_EMPTY, h.lastMark)
    }

    @Test
    fun `zero cols reports pattern blank`() {
        val h = host()
        define(h, 5, 2, 0, 100, 100)
        assertEquals(BlankKind.PATTERN_EMPTY, h.state.kind)
        assertFalse(h.state.viable)
    }

    @Test
    fun `narrow frame reports frame small`() {
        val h = host()
        define(h, 5, 2, 2, 20, 100)
        assertEquals(BlankKind.FRAME_SMALL, h.state.kind)
        assertEquals("emboss.blank.frame-small", h.state.copyKey)
        assertEquals(BlankMark.BLANK_FRAME_SMALL, h.lastMark)
    }

    @Test
    fun `short frame reports frame small`() {
        val h = host()
        define(h, 5, 2, 2, 100, 10)
        assertEquals(BlankKind.FRAME_SMALL, h.state.kind)
        assertEquals("放大版心或缩减图案间距", h.state.suggestion)
    }

    @Test
    fun `frame small wins over pattern and depth blanks`() {
        val h = host()
        define(h, 0, 0, 2, 20, 100)
        assertEquals(BlankKind.FRAME_SMALL, h.state.kind)
    }

    @Test
    fun `borderline frame stays viable but degrades`() {
        val h = host()
        define(h, 5, 2, 2, 50, 50)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertTrue(h.state.viable)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankMark.BORDERLINE, h.lastMark)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        define(h, -1, 2, 2, 100, 100)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative rows fails`() {
        val h = host()
        define(h, 5, -2, 2, 100, 100)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative frame width fails`() {
        val h = host()
        define(h, 5, 2, 2, -5, 100)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        define(h, 0, 2, 2, 100, 100)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(0, h.state.advisedDepth)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        define(h, 5, 2, 2, 100, 100)
        define(h, 0, 2, 2, 100, 100)
        define(h, 5, 2, 2, 20, 100)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["blankDepthZero"])
        assertEquals(1, snap["blankFrameSmall"])
        assertEquals(1, snap["viableCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `advised depth differs by blank kind`() {
        val h = host()
        define(h, 5, 2, 2, 20, 100)
        assertEquals(1, h.state.advisedDepth)
        h.dispatch(BlankEvent.Reset)
        define(h, 5, 0, 2, 100, 100)
        assertEquals(2, h.state.advisedDepth)
    }

    @Test
    fun `every blank kind carries non empty copy key`() {
        val h = host()
        define(h, 0, 2, 2, 100, 100)
        assertTrue(h.state.copyKey.isNotEmpty())
        h.dispatch(BlankEvent.Reset)
        define(h, 5, 0, 2, 100, 100)
        assertTrue(h.state.copyKey.isNotEmpty())
        h.dispatch(BlankEvent.Reset)
        define(h, 5, 2, 2, 20, 100)
        assertTrue(h.state.copyKey.isNotEmpty())
    }

    // 对账 · 复位只清判定面孔，事件总数与可用计数保留。
    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        define(h, 5, 2, 2, 100, 100)
        h.dispatch(BlankEvent.Reset)
        // Reset 事件自身也计入事件总数：Define+Reset 共 2 条（EmbossblankHost:45-49）
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.viableCount)
    }

    // 对账 · 可用件深度超上限夹紧到 10，事件时间戳原样打点。
    @Test
    fun `advised depth clamps to max and timestamp recorded`() {
        val h = host()
        define(h, 15, 2, 2, 100, 100, 5000L)
        assertEquals(10, h.state.advisedDepth)
        assertEquals(5000L, h.lastEventMs)
    }
}
