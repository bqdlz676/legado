package io.legado.app.core.host.explorestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D21 发现页手卷步进纯 JVM 单测：逐条对照派单判据，断言均为具体整数——改坏行为即变红。
 */
class ExplorestepHostTest {

    private fun host() = ExplorestepHost()

    private fun probe(h: ExplorestepHost, offset: Int, drag: Int, content: Int, visible: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Probe(offset = offset, dragDelta = drag, contentWidth = content, visibleWidth = visible, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal forward stays inside range`() {
        val h = host()
        probe(h, 100, 200, 1200, 400)
        assertTrue(h.state.resolved)
        assertEquals(300, h.state.rawOffset)
        assertEquals(300, h.state.newOffset)
        assertEquals(800, h.state.maxOffset)
        assertEquals(500, h.state.trailing)
        assertFalse(h.state.reachedBottom)
        assertFalse(h.state.infiniteRight)
        assertEquals(1200, h.state.paddedContentWidth)
        assertEquals(3, h.state.padScreens)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("explorestep-ready", h.state.messageKey)
        assertEquals("explorestep-advice-none", h.state.adviceKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `upper overflow clamps to max offset and reaches bottom`() {
        val h = host()
        probe(h, 700, 300, 1200, 400)
        assertEquals(1000, h.state.rawOffset)
        assertEquals(800, h.state.newOffset)
        assertEquals(0, h.state.trailing)
        assertTrue(h.state.reachedBottom)
        assertEquals(StepReason.AT_BOTTOM, h.state.reason)
        assertEquals("explorestep-at-bottom", h.state.messageKey)
        assertEquals(StepMark.AT_BOTTOM, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `lower overflow clamps to zero`() {
        val h = host()
        probe(h, 100, -300, 1200, 400)
        assertEquals(-200, h.state.rawOffset)
        assertEquals(0, h.state.newOffset)
        assertEquals(800, h.state.trailing)
        assertFalse(h.state.reachedBottom)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `short content pads three screens for infinite right`() {
        val h = host()
        probe(h, 0, 0, 500, 400)
        // 最大偏移 = 内容宽−可视宽 = 500−400=100；infiniteRight 只决定是否补三屏，不把偏移上限清零
        assertEquals(100, h.state.maxOffset)
        assertEquals(0, h.state.newOffset)
        assertTrue(h.state.infiniteRight)
        assertEquals(1200, h.state.paddedContentWidth)
        assertFalse(h.state.reachedBottom)
        assertEquals(StepReason.PADDED, h.state.reason)
        assertEquals("explorestep-padded", h.state.messageKey)
        assertEquals("explorestep-advice-pad-three-screens", h.state.adviceKey)
        assertEquals(StepMark.PADDED, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `one screen content still pads three screens`() {
        val h = host()
        probe(h, 0, 0, 400, 400)
        assertEquals(0, h.state.maxOffset)
        assertTrue(h.state.infiniteRight)
        assertEquals(1200, h.state.paddedContentWidth)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `three screens content does not pad`() {
        val h = host()
        probe(h, 0, 0, 1200, 400)
        assertEquals(800, h.state.maxOffset)
        assertEquals(0, h.state.newOffset)
        assertFalse(h.state.infiniteRight)
        assertEquals(1200, h.state.paddedContentWidth)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `visible zero reports empty key`() {
        val h = host()
        probe(h, 0, 0, 1200, 0)
        assertEquals(StepReason.VISIBLE_ZERO, h.state.reason)
        assertEquals("explorestep-visible-zero", h.state.messageKey)
        assertEquals("explorestep-advice-set-viewport", h.state.adviceKey)
        assertEquals(StepMark.VISIBLE_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `content zero reports empty key`() {
        val h = host()
        probe(h, 0, 0, 0, 400)
        assertEquals(StepReason.CONTENT_ZERO, h.state.reason)
        assertEquals("explorestep-content-zero", h.state.messageKey)
        assertEquals("explorestep-advice-wait-feed", h.state.adviceKey)
        assertTrue(h.state.infiniteRight)
        assertEquals(1200, h.state.paddedContentWidth)
        assertEquals(StepMark.CONTENT_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative offset fails`() {
        val h = host()
        probe(h, -1, 0, 1200, 400)
        assertFalse(h.state.resolved)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("explorestep-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative content fails`() {
        val h = host()
        probe(h, 0, 0, -10, 400)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative visible fails`() {
        val h = host()
        probe(h, 0, 0, 1200, -40)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        probe(h, 100, 200, 1200, 400)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across probes`() {
        val h = host()
        probe(h, 100, 200, 1200, 400)
        probe(h, 200, 100, 1200, 400)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `bottom count accumulates`() {
        val h = host()
        probe(h, 700, 300, 1200, 400)
        probe(h, 800, 0, 1200, 400)
        assertEquals(2, h.stats.bottomCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `padded count accumulates`() {
        val h = host()
        probe(h, 0, 0, 500, 400)
        probe(h, 0, 0, 300, 400)
        assertEquals(2, h.stats.paddedCount)
        assertEquals(2, h.stats.degradedCount)
    }

    @Test
    fun `large content does not overflow`() {
        val h = host()
        probe(h, 0, 0, 100000, 400)
        assertEquals(99600, h.state.maxOffset)
        assertEquals(0, h.state.newOffset)
        assertFalse(h.state.infiniteRight)
        assertEquals(100000, h.state.paddedContentWidth)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `big drag beyond bottom clamps and bottoms out`() {
        val h = host()
        probe(h, 0, 2000, 1200, 400)
        assertEquals(800, h.state.newOffset)
        assertTrue(h.state.reachedBottom)
        assertEquals(StepMark.AT_BOTTOM, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        probe(h, 100, 200, 1200, 400)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["bottomCount"])
        assertEquals(0, snap["paddedCount"])
        assertEquals(0, snap["visibleZeroCount"])
        assertEquals(0, snap["contentZeroCount"])
    }

    // 对账 · 可视零与内容零分别进各自计数器，空态累计两次。
    @Test
    fun `two zero kinds tally separately`() {
        val h = host()
        probe(h, 0, 0, 1200, 0)
        probe(h, 0, 0, 0, 400)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["visibleZeroCount"])
        assertEquals(1, snap["contentZeroCount"])
        assertEquals(2, snap["emptyCount"])
    }

    // 对账 · 铺底件同时进降级与铺底计数。
    @Test
    fun `padded probe tallies degraded and padded`() {
        val h = host()
        probe(h, 0, 0, 500, 400)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.paddedCount)
    }
}
