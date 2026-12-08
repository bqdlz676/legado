package io.legado.app.core.host.shelfconsole2

import io.legado.app.core.host.shelfconsole2.Console2Mark
import io.legado.app.core.host.shelfconsole2.Console2Stage
import io.legado.app.core.host.shelfconsole2.Shelfconsole2Event
import io.legado.app.core.host.shelfconsole2.Shelfconsole2Host
import io.legado.app.core.host.shelfconsole2.Shelfconsole2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 涡卷托座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfconsole2HostTest {

    @Test
    fun `fresh host starts straight with zero curl`() {
        val h = Shelfconsole2Host()
        assertEquals(Console2Stage.Straight, h.stage)
        // 默认 scrolls=1 即贡献 scrolls×0.03；volute 默认 0，curl = 0×0.8 + 1×0.03 = 0.03。
        assertEquals(0.03f, h.state.curl, 1e-6f)
        assertEquals(1, h.state.scrolls)
    }

    @Test
    fun `volute below zero clamps to min`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(-0.4f))
        assertEquals(0f, h.state.spec.voluteDepth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `volute above one clamps to max`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(1.6f))
        assertEquals(1f, h.state.spec.voluteDepth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scrolls below one clamps to min`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetScrolls(0))
        assertEquals(1, h.state.spec.scrollCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scrolls above six clamps to max`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetScrolls(9))
        assertEquals(6, h.state.spec.scrollCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `curl follows depth and scrolls formula`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(0.5f))
        h.dispatch(Shelfconsole2Event.SetScrolls(3))
        // 0.5×0.8 + 3×0.03 = 0.40 + 0.09 = 0.49
        assertEquals(0.49f, h.state.curl, 1e-6f)
    }

    @Test
    fun `full inputs saturate curl below one`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(1f))
        h.dispatch(Shelfconsole2Event.SetScrolls(6))
        // 1×0.8 + 6×0.03 = 0.80 + 0.18 = 0.98
        assertEquals(0.98f, h.state.curl, 1e-6f)
    }

    @Test
    fun `low curl lands curled not overcurled`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(0.2f))
        h.dispatch(Shelfconsole2Event.SetScrolls(1))
        h.dispatch(Shelfconsole2Event.Curl)
        assertEquals(Console2Stage.Curled, h.stage)
        assertFalse(h.lastMark == Console2Mark.OVERCURLED)
    }

    @Test
    fun `high curl lands overcurled`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(1f))
        h.dispatch(Shelfconsole2Event.SetScrolls(6))
        h.dispatch(Shelfconsole2Event.Curl)
        assertEquals(Console2Stage.Overcurled, h.stage)
        assertEquals(1, h.stats.overcurledCount)
        assertEquals(Console2Mark.OVERCURLED, h.lastMark)
    }

    @Test
    fun `curl exactly gate stays curled`() {
        val h = Shelfconsole2Host()
        // 0.875×0.8 + 5×0.03 = 0.70 + 0.15 = 0.85，贴边不判过卷
        h.dispatch(Shelfconsole2Event.SetVolute(0.875f))
        h.dispatch(Shelfconsole2Event.SetScrolls(5))
        h.dispatch(Shelfconsole2Event.Curl)
        assertEquals(0.85f, h.state.curl, 1e-6f)
        assertEquals(Console2Stage.Curled, h.stage)
        assertEquals(0, h.stats.overcurledCount)
    }

    @Test
    fun `repeated volute event is idempotent`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(0.5f))
        h.dispatch(Shelfconsole2Event.SetScrolls(3))
        val before = h.state.curl
        h.dispatch(Shelfconsole2Event.SetVolute(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Console2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.curl, 1e-6f)
    }

    @Test
    fun `repeated scrolls event is idempotent`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(0.5f))
        h.dispatch(Shelfconsole2Event.SetScrolls(3))
        h.dispatch(Shelfconsole2Event.SetScrolls(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.state.scrolls)
    }

    @Test
    fun `reset lands reset stage but keeps accumulated stats`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(1f))
        h.dispatch(Shelfconsole2Event.SetScrolls(6))
        h.dispatch(Shelfconsole2Event.Curl)
        h.dispatch(Shelfconsole2Event.Reset)
        assertEquals(Console2Stage.Reset, h.stage)
        assertEquals(0f, h.state.curl, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite volute is rejected and state unchanged`() {
        val h = Shelfconsole2Host()
        h.dispatch(Shelfconsole2Event.SetVolute(Float.NaN))
        assertEquals(Console2Stage.Straight, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Console2Mark.REJECTED, h.lastMark)
        h.dispatch(Shelfconsole2Event.SetVolute(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats merge is associative and commutative`() {
        val a = Shelfconsole2Stats.Empty.bump(eventTotal = 2, success = 1)
        val b = Shelfconsole2Stats.Empty.bump(eventTotal = 3, rejected = 1)
        val c = Shelfconsole2Stats.Empty.bump(clamped = 2, idempotent = 1)
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a.merge(b), b.merge(a))
        assertEquals(Shelfconsole2Stats.Empty.merge(a), a)
    }
}
