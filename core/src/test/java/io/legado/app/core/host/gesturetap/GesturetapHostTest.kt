package io.legado.app.core.host.gesturetap

import io.legado.app.core.host.gesturetap.GesturetapHost
import io.legado.app.core.host.gesturetap.TapDecision
import io.legado.app.core.host.gesturetap.TapMark
import io.legado.app.core.host.gesturetap.TapStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点击 / 长按判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GesturetapHostTest {

    private fun host() = GesturetapHost()

    @Test
    fun `initial state is empty pending false with tap default`() {
        val h = host()
        assertFalse(h.state.pending)
        assertEquals(TapDecision.TAP, h.state.decision)
        assertEquals(0L, h.state.durationMs)
        assertEquals(TapStage.Empty, h.stage)
    }

    @Test
    fun `short press within slop is a tap`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(102, 101, 120L))
        assertEquals(TapDecision.TAP, h.state.decision)
        assertEquals(120L, h.state.durationMs)
        assertEquals(TapMark.TAP, h.lastMark)
        assertEquals(TapStage.Ready, h.stage)
    }

    @Test
    fun `long press within slop counts long press`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(101, 101, 500L))
        assertEquals(TapDecision.LONG_PRESS, h.state.decision)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(TapStage.Ready, h.stage)
    }

    @Test
    fun `large displacement out of slop is jitter ignored`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(130, 100, 120L))
        assertEquals(TapDecision.JITTER_IGNORED, h.state.decision)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TapMark.JITTER, h.lastMark)
        assertEquals(TapStage.Degraded, h.stage)
    }

    @Test
    fun `jitter wins over long press when displacement exceeds slop`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(140, 120, 600L))
        assertEquals(TapDecision.JITTER_IGNORED, h.state.decision)
        assertEquals(0, h.stats.finishedCount)
    }

    @Test
    fun `custom thresholds narrow slop and long press window`() {
        val h = host()
        h.configure(longPressMs = 200L, slopPx = 4.0F)
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(101, 101, 300L))
        assertEquals(TapDecision.LONG_PRESS, h.state.decision)
        assertEquals(300L, h.state.durationMs)
    }

    @Test
    fun `displacement exactly equal to slop is still accepted`() {
        val h = host()
        h.configure(longPressMs = 400L, slopPx = 8.0F)
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(108, 100, 120L))
        assertEquals(TapDecision.TAP, h.state.decision)
        assertEquals(8.0F, h.state.displacementPx, 0.0001F)
    }

    @Test
    fun `duration exactly equal to long press threshold is long press`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(100, 100, 400L))
        assertEquals(TapDecision.LONG_PRESS, h.state.decision)
        assertEquals(400L, h.state.durationMs)
    }

    @Test
    fun `zero movement zero duration settles tap`() {
        val h = host()
        h.dispatch(TapEventDown(200, 200, 10L))
        h.dispatch(TapEventUp(200, 200, 10L))
        assertEquals(TapDecision.TAP, h.state.decision)
        assertEquals(0.0F, h.state.displacementPx, 0.0001F)
        assertEquals(0L, h.state.durationMs)
    }

    @Test
    fun `up without down is rejected and leaves snapshot`() {
        val h = host()
        h.dispatch(TapEventUp(50, 50, 20L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TapMark.REJECTED, h.lastMark)
        assertEquals(TapStage.Empty, h.stage)
    }

    @Test
    fun `up before down lands failed and counts invalid`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 100L))
        h.dispatch(TapEventUp(100, 100, 50L))
        assertEquals(TapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TapMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative long press threshold lands failed`() {
        val h = host()
        h.configure(longPressMs = -1L, slopPx = 8.0F)
        assertEquals(TapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative slop threshold lands failed`() {
        val h = host()
        h.configure(longPressMs = 400L, slopPx = -2.0F)
        assertEquals(TapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative down time lands failed`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, -5L))
        assertEquals(TapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(130, 100, 120L))
        h.dispatch(TapEventReset())
        assertFalse(h.state.pending)
        assertEquals(0L, h.state.durationMs)
        assertEquals(TapStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(102, 101, 120L))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    @Test
    fun `按下后挂起抬起后解除挂起`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        assertTrue(h.state.pending)
        h.dispatch(TapEventUp(102, 101, 120L))
        assertFalse(h.state.pending)
    }

    @Test
    fun `综合批次点击长按抖动拒收非法分项计数回查`() {
        val h = host()
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(102, 101, 120L))
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(101, 101, 500L))
        h.dispatch(TapEventDown(100, 100, 0L))
        h.dispatch(TapEventUp(130, 100, 120L))
        h.dispatch(TapEventUp(50, 50, 20L))
        h.dispatch(TapEventDown(100, 100, 100L))
        h.dispatch(TapEventUp(100, 100, 50L))
        val s = h.stats
        assertEquals(9, s.eventTotal)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
    }

    private fun TapEventDown(x: Int, y: Int, nowMs: Long) = TapEvent.Down(x, y, nowMs)

    private fun TapEventUp(x: Int, y: Int, nowMs: Long) = TapEvent.Up(x, y, nowMs)

    private fun TapEventReset() = TapEvent.Reset
}
