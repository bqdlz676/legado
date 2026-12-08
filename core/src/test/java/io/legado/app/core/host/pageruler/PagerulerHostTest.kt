package io.legado.app.core.host.pageruler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 行标尺状态机单测：断言均为具体值——改坏行为即变红。 */
class PagerulerHostTest {

    private fun host() = PagerulerHost()

    private fun readySpec() = RulerSpec(
        charHeight = 40,
        lineGap = 10,
        paraGap = 20,
        topPadding = 20,
        bottomPadding = 20,
        viewportHeight = 320,
    )

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(RulerStage.Empty, h.stage)
        assertTrue(h.state.baselines.isEmpty())
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ready spec yields five lines per screen`() {
        val h = host()
        h.dispatch(RulerEvent.Measure(readySpec(), 1000L))
        assertEquals(RulerStage.Ready, h.stage)
        assertEquals(5, h.state.linesPerScreen)
    }

    @Test
    fun `baseline coordinates follow one line step`() {
        val h = host()
        h.dispatch(RulerEvent.Measure(readySpec(), 1000L))
        assertEquals(5, h.state.baselines.size)
        assertEquals(60, h.state.baselines[0])
        assertEquals(110, h.state.baselines[1])
        assertEquals(260, h.state.baselines[4])
    }

    @Test
    fun `step and leftover match integer arithmetic`() {
        val h = host()
        h.dispatch(RulerEvent.Measure(readySpec(), 1000L))
        assertEquals(50, h.state.stepPx)
        assertEquals(30, h.state.leftoverPx)
    }

    @Test
    fun `tail margin below half char degrades`() {
        val h = host()
        val spec = readySpec().copy(viewportHeight = 300)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Degraded, h.stage)
        assertEquals(RulerMark.DEGRADED, h.lastMark)
        assertEquals(10, h.state.leftoverPx)
    }

    @Test
    fun `para gap exceeding line step degrades`() {
        val h = host()
        val spec = readySpec().copy(paraGap = 60)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Degraded, h.stage)
        assertTrue(h.lastHint.contains("para-gap"))
    }

    @Test
    fun `no full line fits degrades`() {
        val h = host()
        val spec = readySpec().copy(viewportHeight = 60)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Degraded, h.stage)
        assertEquals(0, h.state.linesPerScreen)
    }

    @Test
    fun `zero char height rejects as invalid`() {
        val h = host()
        val spec = readySpec().copy(charHeight = 0)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Failed, h.stage)
        assertEquals(RulerMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative viewport height rejects as invalid`() {
        val h = host()
        val spec = readySpec().copy(viewportHeight = -8)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Failed, h.stage)
        assertTrue(h.reason.isNotBlank())
    }

    @Test
    fun `padding exceeding viewport rejects as invalid`() {
        val h = host()
        val spec = readySpec().copy(topPadding = 200, bottomPadding = 200)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Failed, h.stage)
        assertEquals("padding-exceeds-viewport", h.reason)
    }

    @Test
    fun `fail event lands in failed stage`() {
        val h = host()
        h.dispatch(RulerEvent.Fail("measure-crash"))
        assertEquals(RulerStage.Failed, h.stage)
        assertEquals("measure-crash", h.reason)
        assertEquals(RulerMark.FAILED, h.lastMark)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(RulerEvent.Measure(readySpec(), 1000L))
        h.dispatch(RulerEvent.Reset)
        assertEquals(RulerStage.Empty, h.stage)
        assertTrue(h.state.baselines.isEmpty())
        assertEquals(0, h.state.linesPerScreen)
    }

    @Test
    fun `snapshot accumulates measured lines`() {
        val h = host()
        h.dispatch(RulerEvent.Measure(readySpec(), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(5, snap["linesMeasured"])
        assertEquals(30, snap["leftoverPxTotal"])
    }

    @Test
    fun `zero line gap is accepted`() {
        val h = host()
        val spec = readySpec().copy(lineGap = 0, viewportHeight = 340)
        h.dispatch(RulerEvent.Measure(spec, 1000L))
        assertEquals(RulerStage.Ready, h.stage)
        assertEquals(40, h.state.stepPx)
        assertEquals(7, h.state.linesPerScreen)
    }

    @Test
    fun `ready clears hint and reason`() {
        val h = host()
        h.dispatch(RulerEvent.Measure(readySpec(), 1000L))
        assertEquals(RulerMark.PLAIN, h.lastMark)
        assertEquals("", h.lastHint)
        assertEquals("", h.reason)
    }

    @Test
    fun `fail reset clear hint and invalid count`() {
        val failed = host()
        failed.dispatch(RulerEvent.Fail("measure-crash"))
        assertEquals(RulerMark.FAILED, failed.lastMark)
        assertEquals("ruler-failed", failed.lastHint)

        failed.dispatch(RulerEvent.Reset)
        assertEquals(RulerMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)

        val bad = host()
        bad.dispatch(RulerEvent.Measure(readySpec().copy(charHeight = 0), 1000L))
        assertEquals(1, bad.stats.invalidCount)
    }
}
