package io.legado.app.core.host.typeblank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排版空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Typeblank2HostTest {

    private fun host() = Typeblank2Host()

    private fun assess(h: Typeblank2Host, font: Int, ratio: Int, viewport: Int, nowMs: Long) {
        h.dispatch(Typeblank2Event.Assess(font, ratio, viewport, nowMs))
    }

    @Test
    fun `initial state is empty with placeholder result`() {
        val h = host()
        assertEquals(Typeblank2HostState.Empty, h.hostState)
        assertEquals(Typeblank2Scene.NONE, h.state.latest.scene)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `valid parameters resolve none and ready`() {
        val h = host()
        assess(h, 16, 1500, 480, 100L)
        assertEquals(Typeblank2Scene.NONE, h.state.latest.scene)
        assertEquals(Typeblank2HostState.Ready, h.hostState)
        assertEquals("type.blank.ok", h.state.latest.advice.copyKey)
        assertEquals("none", h.state.latest.advice.suggestion)
        assertEquals(0, h.state.latest.advice.severity)
        assertFalse(h.state.latest.advice.retryable)
    }

    @Test
    fun `font below minimum resolves font out of range`() {
        val h = host()
        assess(h, 8, 1500, 480, 110L)
        assertEquals(Typeblank2Scene.FONT_OUT_OF_RANGE, h.state.latest.scene)
        assertEquals(Typeblank2HostState.Empty, h.hostState)
        assertEquals("type.blank.font-range", h.state.latest.advice.copyKey)
        assertEquals("adjust-base-font-between-9-and-64", h.state.latest.advice.suggestion)
        assertEquals(2, h.state.latest.advice.severity)
        assertTrue(h.state.latest.advice.retryable)
    }

    @Test
    fun `font above maximum resolves font out of range`() {
        val h = host()
        assess(h, 65, 1500, 480, 120L)
        assertEquals(Typeblank2Scene.FONT_OUT_OF_RANGE, h.state.latest.scene)
        assertEquals("type.blank.font-range", h.state.latest.advice.copyKey)
    }

    @Test
    fun `ratio below minimum resolves line ratio invalid`() {
        val h = host()
        assess(h, 16, 799, 480, 130L)
        assertEquals(Typeblank2Scene.LINE_RATIO_INVALID, h.state.latest.scene)
        assertEquals(Typeblank2HostState.Empty, h.hostState)
        assertEquals("type.blank.line-ratio", h.state.latest.advice.copyKey)
        assertEquals("set-ratio-between-800-and-2000", h.state.latest.advice.suggestion)
    }

    @Test
    fun `ratio above maximum resolves line ratio invalid`() {
        val h = host()
        assess(h, 16, 2001, 480, 140L)
        assertEquals(Typeblank2Scene.LINE_RATIO_INVALID, h.state.latest.scene)
        assertEquals("type.blank.line-ratio", h.state.latest.advice.copyKey)
    }

    @Test
    fun `small viewport resolves viewport too small`() {
        val h = host()
        assess(h, 16, 1500, 23, 150L)
        assertEquals(Typeblank2Scene.VIEWPORT_TOO_SMALL, h.state.latest.scene)
        assertEquals(Typeblank2HostState.Empty, h.hostState)
        assertEquals("type.blank.viewport-small", h.state.latest.advice.copyKey)
        assertEquals("enlarge-area-or-shrink-font", h.state.latest.advice.suggestion)
        assertEquals(3, h.state.latest.advice.severity)
        assertTrue(h.state.latest.advice.retryable)
    }

    @Test
    fun `negative font lands failed as invalid input`() {
        val h = host()
        assess(h, -1, 1500, 480, 160L)
        assertEquals(Typeblank2HostState.Failed, h.hostState)
        assertEquals("type.input.invalid", h.state.latest.advice.copyKey)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative ratio lands failed as invalid input`() {
        val h = host()
        assess(h, 16, -1, 480, 170L)
        assertEquals(Typeblank2HostState.Failed, h.hostState)
        assertEquals("type.input.invalid", h.lastHint)
    }

    @Test
    fun `negative viewport lands failed as invalid input`() {
        val h = host()
        assess(h, 16, 1500, -1, 180L)
        assertEquals(Typeblank2HostState.Failed, h.hostState)
    }

    @Test
    fun `font out of range takes priority over ratio and viewport`() {
        val h = host()
        assess(h, 8, 700, 10, 190L)
        assertEquals(Typeblank2Scene.FONT_OUT_OF_RANGE, h.state.latest.scene)
    }

    @Test
    fun `ratio invalid takes priority over viewport too small`() {
        val h = host()
        assess(h, 16, 700, 10, 200L)
        assertEquals(Typeblank2Scene.LINE_RATIO_INVALID, h.state.latest.scene)
    }

    @Test
    fun `tight but valid viewport degrades`() {
        val h = host()
        assess(h, 16, 1500, 28, 210L)
        assertEquals(Typeblank2Scene.NONE, h.state.latest.scene)
        assertEquals(Typeblank2HostState.Degraded, h.hostState)
    }

    @Test
    fun `font scene increments its stat counter`() {
        val h = host()
        assess(h, 8, 1500, 480, 220L)
        assertEquals(1, h.stats.fontCount)
        assertEquals(0, h.stats.ratioCount)
        assertEquals(0, h.stats.viewportCount)
    }

    @Test
    fun `ratio scene increments its stat counter`() {
        val h = host()
        assess(h, 16, 799, 480, 230L)
        assertEquals(1, h.stats.ratioCount)
        assertEquals(0, h.stats.fontCount)
    }

    @Test
    fun `viewport scene increments its stat counter`() {
        val h = host()
        assess(h, 16, 1500, 23, 240L)
        assertEquals(1, h.stats.viewportCount)
        assertEquals(0, h.stats.noneCount)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        assess(h, 16, 1500, 480, 250L)
        assess(h, 8, 1500, 480, 260L)
        h.dispatch(Typeblank2Event.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(1, h.stats.noneCount)
        assertEquals(1, h.stats.fontCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        assess(h, 16, 1500, 480, 270L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["noneCount"])
        assertEquals(0, snap["fontCount"])
        assertEquals(0, snap["ratioCount"])
        assertEquals(0, snap["viewportCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["resetCount"])
    }
}
