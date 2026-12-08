package io.legado.app.core.host.bracketslide

import io.legado.app.core.host.bracketslide.SlideEvent
import io.legado.app.core.host.bracketslide.SlideHost
import io.legado.app.core.host.bracketslide.SlideIssue
import io.legado.app.core.host.bracketslide.SlideStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑轨单测：正例（顺畅滑行出位移/剩余行程）/ 边界（位移 <1 卡顿、满行程、零位置）/
 * 非法（位置越界、阻尼越界、未识别分类）三类齐，断言均为具体值。
 */
class SlideHostTest {

    private fun host() = SlideHost()

    @Test
    fun `free travel reports displacement and remaining stroke`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(500, 0, 1000L))
        assertEquals(500, h.state.displacement)
        assertEquals(500, h.state.remaining)
        assertFalse(h.state.stuck)
        assertEquals(SlideStage.Ready, h.stage)
        assertEquals("bracket.slide.ok_smooth", h.state.textKey)
    }

    @Test
    fun `heavy damping yields sub one displacement and stuck flag`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(10, 999, 1000L))
        assertEquals(0, h.state.displacement)
        assertTrue(h.state.stuck)
        assertEquals("bracket.slide.ok_stuck", h.state.textKey)
    }

    @Test
    fun `half damping halves displacement`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(100, 500, 1000L))
        assertEquals(50, h.state.displacement)
        assertEquals(900, h.state.remaining)
        assertFalse(h.state.stuck)
    }

    @Test
    fun `full damping blocks all travel`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(800, 1000, 1000L))
        assertEquals(0, h.state.displacement)
        assertTrue(h.state.stuck)
        assertEquals(200, h.state.remaining)
    }

    @Test
    fun `zero position still reports full remaining stroke`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(0, 0, 1000L))
        assertEquals(0, h.state.displacement)
        assertEquals(1000, h.state.remaining)
        assertTrue(h.state.stuck)
    }

    @Test
    fun `full stroke leaves zero remaining`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(1000, 0, 1000L))
        assertEquals(1000, h.state.displacement)
        assertEquals(0, h.state.remaining)
        assertFalse(h.state.stuck)
    }

    @Test
    fun `negative position enters illegal state`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(-5, 100, 1000L))
        assertEquals(SlideStage.Empty, h.stage)
        assertEquals("bracket.slide.position_illegal", h.state.textKey)
        assertEquals("-5", h.state.detail)
    }

    @Test
    fun `over range position enters illegal state`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(1001, 100, 1000L))
        assertEquals("bracket.slide.position_illegal", h.state.textKey)
        assertEquals("1001", h.state.detail)
        assertEquals(1, h.stats.issueCount)
    }

    @Test
    fun `negative damping enters illegal state`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(100, -1, 1000L))
        assertEquals(SlideStage.Empty, h.stage)
        assertEquals("bracket.slide.damping_illegal", h.state.textKey)
        assertEquals("-1", h.state.detail)
    }

    @Test
    fun `over range damping enters illegal state`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(100, 1001, 1000L))
        assertEquals("bracket.slide.damping_illegal", h.state.textKey)
        assertEquals("1001", h.state.detail)
    }

    @Test
    fun `unknown resolve enters failed state`() {
        val h = host()
        h.dispatch(SlideEvent.Resolve(SlideIssue.UNKNOWN, "unrecognized", 1000L))
        assertEquals(SlideStage.Failed, h.stage)
        assertEquals("bracket.slide.unknown", h.state.textKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `known issue with detail degrades stage`() {
        val h = host()
        h.dispatch(SlideEvent.Resolve(SlideIssue.POSITION_ILLEGAL, "extra context", 1000L))
        assertEquals(SlideStage.Degraded, h.stage)
        assertEquals("bracket.slide.position_illegal", h.state.textKey)
    }

    @Test
    fun `known issue with blank detail stays empty`() {
        val h = host()
        h.dispatch(SlideEvent.Resolve(SlideIssue.DAMPING_ILLEGAL, "", 1000L))
        assertEquals(SlideStage.Empty, h.stage)
        assertEquals("bracket.slide.damping_illegal", h.state.textKey)
    }

    @Test
    fun `stats count slide and stuck events`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(500, 0, 1000L))
        h.dispatch(SlideEvent.Slide(10, 999, 1000L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.slideCount)
        assertEquals(1, h.stats.stuckCount)
    }

    @Test
    fun `last displacement and remaining match latest travel`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(500, 0, 1000L))
        h.dispatch(SlideEvent.Slide(100, 500, 2000L))
        assertEquals(50, h.stats.lastDisplacement)
        assertEquals(900, h.stats.lastRemaining)
        assertEquals("bracket.slide.ok_smooth", h.stats.lastTextKey)
    }

    @Test
    fun `snapshot map carries accumulated counters`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(500, 0, 1000L))
        h.dispatch(SlideEvent.Slide(10, 999, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["slideCount"])
        assertEquals(1, snap["stuckCount"])
        assertEquals(0, snap["lastDisplacement"])
    }

    @Test
    fun `text key stable across repeated smooth slides`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(500, 0, 1000L))
        val first = h.state.textKey
        h.dispatch(SlideEvent.Slide(600, 100, 2000L))
        assertEquals(first, h.state.textKey)
        assertEquals(2, h.stats.slideCount)
    }

    @Test
    fun `reset returns ready sentinel with empty key`() {
        val h = host()
        h.dispatch(SlideEvent.Slide(500, 0, 1000L))
        h.dispatch(SlideEvent.Reset)
        assertEquals(SlideStage.Ready, h.stage)
        assertEquals("", h.state.textKey)
        assertEquals(0, h.state.displacement)
        assertEquals(0, h.state.remaining)
    }
}
