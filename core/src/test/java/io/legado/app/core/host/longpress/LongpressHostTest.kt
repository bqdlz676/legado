package io.legado.app.core.host.longpress

import io.legado.app.core.host.longpress.LongpressEvent
import io.legado.app.core.host.longpress.LongpressHost
import io.legado.app.core.host.longpress.LongpressMark
import io.legado.app.core.host.longpress.LongpressStage
import io.legado.app.core.host.longpress.LongpressVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 长按判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 默认长按阈值 500 ms，允许漂移 10 px。
 */
class LongpressHostTest {

    private fun host() = LongpressHost()

    @Test
    fun `initial snapshot is unsettled and empty`() {
        val h = host()
        assertFalse(h.state.settled)
        assertEquals(LongpressVerdict.CANCEL, h.state.verdict)
        assertEquals(LongpressStage.Empty, h.stage)
    }

    @Test
    fun `long hold settles long hit`() {
        val h = host()
        h.down(100, 100, 0L)
        h.release(600L)
        assertEquals(LongpressVerdict.LONG_HIT, h.state.verdict)
        assertEquals(600L, h.state.holdMs)
        assertEquals(0, h.state.driftPx)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(LongpressStage.Ready, h.stage)
    }

    @Test
    fun `drift beyond threshold selects drag`() {
        val h = host()
        h.down(100, 100, 0L)
        h.move(120, 100, 100L)
        h.release(600L)
        assertEquals(LongpressVerdict.DRAG_SELECT, h.state.verdict)
        assertEquals(20, h.state.driftPx)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(LongpressStage.Degraded, h.stage)
    }

    @Test
    fun `short hold cancels`() {
        val h = host()
        h.down(100, 100, 0L)
        h.release(200L)
        assertEquals(LongpressVerdict.CANCEL, h.state.verdict)
        assertEquals(200L, h.state.holdMs)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `move before down rejects`() {
        val h = host()
        h.move(1, 1, 0L)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LongpressMark.CANCEL, h.lastMark)
    }

    @Test
    fun `release before down rejects`() {
        val h = host()
        h.release(0L)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LongpressStage.Degraded, h.stage)
    }

    @Test
    fun `negative down time fails invalid`() {
        val h = host()
        h.down(0, 0, -1L)
        assertEquals(LongpressMark.INVALID, h.lastMark)
        assertEquals(LongpressStage.Failed, h.stage)
    }

    @Test
    fun `release preceding down clock fails invalid`() {
        val h = host()
        h.down(100, 100, 1000L)
        h.release(500L)
        assertEquals(LongpressMark.INVALID, h.lastMark)
        assertEquals(LongpressStage.Failed, h.stage)
    }

    @Test
    fun `negative hold threshold configure fails invalid`() {
        val h = host()
        h.configure(-1L, 10)
        assertEquals(LongpressMark.INVALID, h.lastMark)
        assertEquals(LongpressStage.Failed, h.stage)
    }

    @Test
    fun `negative drift threshold configure fails invalid`() {
        val h = host()
        h.configure(500L, -1)
        assertEquals(LongpressMark.INVALID, h.lastMark)
        assertEquals(LongpressStage.Failed, h.stage)
    }

    @Test
    fun `drift exactly at threshold still long hit`() {
        val h = host()
        h.down(100, 100, 0L)
        h.move(110, 100, 100L)
        h.release(600L)
        assertEquals(10, h.state.driftPx)
        assertEquals(LongpressVerdict.LONG_HIT, h.state.verdict)
    }

    @Test
    fun `hold exactly at threshold still long hit`() {
        val h = host()
        h.down(100, 100, 0L)
        h.release(500L)
        assertEquals(500L, h.state.holdMs)
        assertEquals(LongpressVerdict.LONG_HIT, h.state.verdict)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.down(100, 100, 0L)
        h.release(600L)
        h.dispatch(LongpressEvent.Reset)
        assertFalse(h.state.settled)
        assertEquals(LongpressStage.Empty, h.stage)
        // reset 只清状态快照，累计统计 finishedCount 保留不复位（LongpressHost.kt onReset 未清 stats）。
        assertEquals(1, h.stats.finishedCount)
    }
}
