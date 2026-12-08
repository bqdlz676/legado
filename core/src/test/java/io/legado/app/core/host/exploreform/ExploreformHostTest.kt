package io.legado.app.core.host.exploreform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D21 发现页手卷槽位排布纯 JVM 单测：逐条对照派单判据，断言均为具体整数——改坏行为即变红。
 */
class ExploreformHostTest {

    private fun host() = ExploreformHost()

    private fun inspect(h: ExploreformHost, count: Int, width: Int, gap: Int, visible: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(cardCount = count, cardWidth = width, cardGap = gap, visibleWidth = visible, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `six cards fill beyond viewport ready`() {
        val h = host()
        inspect(h, 6, 200, 24, 720)
        assertTrue(h.state.resolved)
        assertEquals(224, h.state.step)
        assertEquals(0, h.state.firstX)
        assertEquals(1320, h.state.lastRightEdge)
        assertEquals(0, h.state.trailingWidth)
        assertEquals(4, h.state.visibleCount)
        assertFalse(h.state.needFiller)
        assertEquals(0, h.state.advisedFiller)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("exploreform-ready", h.state.messageKey)
        assertEquals("exploreform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `three cards leave trailing gap need filler`() {
        val h = host()
        inspect(h, 3, 200, 24, 672)
        assertFalse(h.state.resolved)
        assertEquals(648, h.state.lastRightEdge)
        assertEquals(24, h.state.trailingWidth)
        assertEquals(3, h.state.visibleCount)
        assertTrue(h.state.needFiller)
        assertEquals(1, h.state.advisedFiller)
        assertEquals(FormReason.NEED_FILLER, h.state.reason)
        assertEquals("exploreform-need-filler", h.state.messageKey)
        assertEquals("exploreform-advice-pad-skeleton", h.state.adviceKey)
        assertEquals(FormMark.NEED_FILLER, h.lastMark)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `single card wide viewport pads three skeleton cards`() {
        val h = host()
        inspect(h, 1, 200, 24, 720)
        assertEquals(200, h.state.lastRightEdge)
        assertEquals(520, h.state.trailingWidth)
        assertEquals(1, h.state.visibleCount)
        assertTrue(h.state.needFiller)
        assertEquals(3, h.state.advisedFiller)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `card zero reports empty key`() {
        val h = host()
        inspect(h, 0, 200, 24, 720)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.COUNT_ZERO, h.state.reason)
        assertEquals("exploreform-count-zero", h.state.messageKey)
        assertEquals("exploreform-advice-wait-feed", h.state.adviceKey)
        assertEquals(0, h.state.cardCount)
        assertEquals(200, h.state.cardWidth)
        assertEquals(720, h.state.visibleWidth)
        assertEquals(0, h.state.visibleCount)
        assertEquals(1, h.state.advisedFiller)
        assertEquals(FormMark.COUNT_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `width zero reports empty key`() {
        val h = host()
        inspect(h, 6, 0, 24, 720)
        assertEquals(FormReason.WIDTH_ZERO, h.state.reason)
        assertEquals("exploreform-width-zero", h.state.messageKey)
        assertEquals("exploreform-advice-set-width", h.state.adviceKey)
        assertEquals(0, h.state.cardWidth)
        assertEquals(FormMark.WIDTH_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `visible zero reports empty key and zero count`() {
        val h = host()
        inspect(h, 6, 200, 24, 0)
        assertEquals(FormReason.VISIBLE_ZERO, h.state.reason)
        assertEquals("exploreform-visible-zero", h.state.messageKey)
        assertEquals("exploreform-advice-set-viewport", h.state.adviceKey)
        assertEquals(0, h.state.visibleCount)
        assertFalse(h.state.needFiller)
        assertEquals(FormMark.VISIBLE_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        inspect(h, -1, 200, 24, 720)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("exploreform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, 6, -5, 24, 720)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative gap fails`() {
        val h = host()
        inspect(h, 6, 200, -3, 720)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative visible fails`() {
        val h = host()
        inspect(h, 6, 200, 24, -80)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 200, 24, 720)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 6, 200, 24, 720)
        inspect(h, 5, 200, 24, 720)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 200, 24, 720)
        inspect(h, 6, -1, 24, 720)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `filler count accumulates`() {
        val h = host()
        inspect(h, 1, 200, 24, 720)
        inspect(h, 2, 200, 24, 720)
        assertEquals(2, h.stats.fillerCount)
        assertEquals(2, h.stats.degradedCount)
    }

    @Test
    fun `large dimensions do not overflow`() {
        val h = host()
        inspect(h, 100, 200, 24, 100000)
        assertEquals(22376, h.state.lastRightEdge)
        assertEquals(77624, h.state.trailingWidth)
        assertEquals(100, h.state.visibleCount)
        assertEquals(347, h.state.advisedFiller)
        assertTrue(h.state.needFiller)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `left edge exactly at viewport edge counts out`() {
        val h = host()
        inspect(h, 3, 200, 24, 224)
        assertEquals(648, h.state.lastRightEdge)
        assertEquals(1, h.state.visibleCount)
        assertFalse(h.state.needFiller)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `zero gap layout step equals card width`() {
        val h = host()
        inspect(h, 3, 200, 0, 500)
        assertEquals(200, h.state.step)
        assertEquals(600, h.state.lastRightEdge)
        assertEquals(3, h.state.visibleCount)
        assertFalse(h.state.needFiller)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 200, 24, 720)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["widthZeroCount"])
        assertEquals(0, snap["visibleZeroCount"])
        assertEquals(0, snap["fillerCount"])
    }

    // 对账 · 三类零值分别进各自计数器，空态累计三次。
    @Test
    fun `three zero kinds tally separately`() {
        val h = host()
        inspect(h, 0, 200, 24, 720)
        inspect(h, 6, 0, 24, 720)
        inspect(h, 6, 200, 24, 0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["countZeroCount"])
        assertEquals(1, snap["widthZeroCount"])
        assertEquals(1, snap["visibleZeroCount"])
        assertEquals(3, snap["emptyCount"])
    }

    // 对账 · 补位件同时进降级与骨架补位计数。
    @Test
    fun `filler inspect tallies degraded and filler`() {
        val h = host()
        inspect(h, 1, 200, 24, 720)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.fillerCount)
    }
}
