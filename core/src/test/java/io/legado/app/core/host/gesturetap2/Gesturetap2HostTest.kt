package io.legado.app.core.host.gesturetap2

import io.legado.app.core.host.gesturetap2.Gesturetap2Host
import io.legado.app.core.host.gesturetap2.Tap2Decision
import io.legado.app.core.host.gesturetap2.Tap2Event
import io.legado.app.core.host.gesturetap2.Tap2Mark
import io.legado.app.core.host.gesturetap2.Tap2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点按手势判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Gesturetap2HostTest {

    private fun host() = Gesturetap2Host()

    @Test
    fun `initial state is none and empty`() {
        val h = host()
        assertEquals(Tap2Decision.NONE, h.state.decision)
        assertEquals(0, h.state.offsetPx)
        assertEquals(0L, h.state.durationMs)
        assertFalse(h.state.insideRegion)
        assertEquals(Tap2Stage.Empty, h.stage)
    }

    @Test
    fun `short settled press resolves single tap inside region`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 52, 48, 100L, 0, 0, 100, 100))
        assertEquals(Tap2Decision.SINGLE_TAP, h.state.decision)
        assertEquals(2, h.state.offsetPx)
        assertEquals(100L, h.state.durationMs)
        assertTrue(h.state.insideRegion)
        assertEquals(Tap2Stage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `held press resolves long press`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 50, 50, 500L, 0, 0, 100, 100))
        assertEquals(Tap2Decision.LONG_PRESS, h.state.decision)
        assertEquals(Tap2Mark.HOLD, h.lastMark)
        assertTrue(h.state.insideRegion)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `slid beyond slop resolves accidental`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 70, 50, 100L, 0, 0, 100, 100))
        assertEquals(Tap2Decision.ACCIDENTAL, h.state.decision)
        assertEquals(20, h.state.offsetPx)
        assertEquals(Tap2Mark.SLID, h.lastMark)
        assertEquals(Tap2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `offset exactly slop still counts as tap`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 58, 50, 100L, 0, 0, 100, 100))
        assertEquals(8, h.state.offsetPx)
        assertEquals(Tap2Decision.SINGLE_TAP, h.state.decision)
    }

    @Test
    fun `point outside region is flagged outside`() {
        val h = host()
        h.handle(Tap2Event.Press(150, 150, 0L, 150, 150, 100L, 0, 0, 100, 100))
        assertFalse(h.state.insideRegion)
        assertEquals(Tap2Decision.SINGLE_TAP, h.state.decision)
    }

    @Test
    fun `zero sized region never counts inside`() {
        val h = host()
        h.handle(Tap2Event.Press(10, 10, 0L, 10, 10, 100L, 0, 0, 0, 0))
        assertFalse(h.state.insideRegion)
    }

    @Test
    fun `zero duration fails as invalid`() {
        val h = host()
        h.handle(Tap2Event.Press(10, 10, 100L, 10, 10, 100L, 0, 0, 100, 100))
        assertEquals(Tap2Stage.Failed, h.stage)
        assertEquals(Tap2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative duration fails as invalid`() {
        val h = host()
        h.handle(Tap2Event.Press(10, 10, 200L, 10, 10, 100L, 0, 0, 100, 100))
        assertEquals(Tap2Stage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `duration exactly long press threshold counts long press`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 50, 50, 400L, 0, 0, 100, 100))
        assertEquals(Tap2Decision.LONG_PRESS, h.state.decision)
        assertEquals(400L, h.state.durationMs)
    }

    @Test
    fun `half open right edge of region is outside`() {
        val h = host()
        h.handle(Tap2Event.Press(100, 50, 0L, 100, 50, 100L, 0, 0, 100, 100))
        assertFalse(h.state.insideRegion)
    }

    @Test
    fun `reset clears snapshot but keeps totals`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 52, 48, 100L, 0, 0, 100, 100))
        h.handle(Tap2Event.Reset)
        assertEquals(Tap2Stage.Empty, h.stage)
        assertEquals(Tap2Decision.NONE, h.state.decision)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `negative configuration is ignored and defaults stand`() {
        val h = host()
        h.configure(-1, -400)
        h.handle(Tap2Event.Press(50, 50, 0L, 52, 48, 100L, 0, 0, 100, 100))
        assertEquals(Tap2Decision.SINGLE_TAP, h.state.decision)
        assertEquals(Tap2Stage.Ready, h.stage)
    }

    @Test
    fun `区域左上角边界含等号判定在内`() {
        val h = host()
        h.handle(Tap2Event.Press(0, 0, 0L, 0, 0, 100L, 0, 0, 100, 100))
        assertTrue(h.state.insideRegion)
    }

    @Test
    fun `综合批次单击长按误触非法分项计数回查`() {
        val h = host()
        h.handle(Tap2Event.Press(50, 50, 0L, 52, 48, 100L, 0, 0, 100, 100))
        h.handle(Tap2Event.Press(50, 50, 0L, 50, 50, 500L, 0, 0, 100, 100))
        h.handle(Tap2Event.Press(50, 50, 0L, 70, 50, 100L, 0, 0, 100, 100))
        h.handle(Tap2Event.Press(10, 10, 100L, 10, 10, 100L, 0, 0, 100, 100))
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(2, s.finishedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
    }
}
