package io.legado.app.core.host.swiperule

import io.legado.app.core.host.swiperule.RuleDir
import io.legado.app.core.host.swiperule.RuleEvent
import io.legado.app.core.host.swiperule.RuleMark
import io.legado.app.core.host.swiperule.RuleStage
import io.legado.app.core.host.swiperule.RuleVerdict
import io.legado.app.core.host.swiperule.SwiperuleHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑动判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 默认最小位移 30 px，斜滑千分比 300。
 */
class SwiperuleHostTest {

    private fun host() = SwiperuleHost()

    @Test
    fun `initial snapshot is idle and empty`() {
        val h = host()
        assertEquals(RuleDir.NONE, h.state.dir)
        assertEquals(RuleVerdict.IGNORE_IDLE, h.state.verdict)
        assertFalse(h.state.effective)
        assertEquals(RuleStage.Empty, h.stage)
    }

    @Test
    fun `right fling flips previous`() {
        val h = host()
        h.fling(100, 200, 300, 200, 200L, 0L)
        assertEquals(RuleDir.RIGHT, h.state.dir)
        assertEquals(RuleVerdict.FLIP_PREV, h.state.verdict)
        assertTrue(h.state.effective)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(RuleStage.Ready, h.stage)
    }

    @Test
    fun `left fling flips next`() {
        val h = host()
        h.fling(300, 200, 100, 200, 200L, 0L)
        assertEquals(RuleDir.LEFT, h.state.dir)
        assertEquals(RuleVerdict.FLIP_NEXT, h.state.verdict)
        assertTrue(h.state.effective)
    }

    @Test
    fun `up fling flips next`() {
        val h = host()
        h.fling(200, 300, 200, 100, 200L, 0L)
        assertEquals(RuleDir.UP, h.state.dir)
        assertEquals(RuleVerdict.FLIP_NEXT, h.state.verdict)
    }

    @Test
    fun `down fling flips previous`() {
        val h = host()
        h.fling(200, 100, 200, 300, 200L, 0L)
        assertEquals(RuleDir.DOWN, h.state.dir)
        assertEquals(RuleVerdict.FLIP_PREV, h.state.verdict)
    }

    @Test
    fun `short swipe ignored by distance`() {
        val h = host()
        h.fling(100, 200, 120, 200, 100L, 0L)
        assertEquals(RuleVerdict.IGNORE_SHORT, h.state.verdict)
        assertFalse(h.state.effective)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RuleStage.Degraded, h.stage)
    }

    @Test
    fun `diagonal swipe ignored`() {
        val h = host()
        h.fling(0, 0, 100, 60, 200L, 0L)
        assertEquals(RuleVerdict.IGNORE_DIAGONAL, h.state.verdict)
        assertEquals(RuleMark.DIAG, h.lastMark)
        assertFalse(h.state.effective)
    }

    @Test
    fun `idle motion rejected`() {
        val h = host()
        h.fling(100, 100, 100, 100, 100L, 0L)
        assertEquals(RuleDir.NONE, h.state.dir)
        assertEquals(RuleVerdict.IGNORE_IDLE, h.state.verdict)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reconfigured distance threshold rejects medium swipe`() {
        val h = host()
        h.configure(50, 500)
        h.fling(100, 200, 140, 200, 100L, 0L)
        assertEquals(RuleVerdict.IGNORE_SHORT, h.state.verdict)
        assertEquals(40, h.state.majorPx)
    }

    @Test
    fun `zero duration fails invalid`() {
        val h = host()
        h.fling(100, 100, 200, 100, 0L, 0L)
        assertEquals(RuleMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RuleStage.Failed, h.stage)
    }

    @Test
    fun `negative event time fails invalid`() {
        val h = host()
        h.fling(100, 100, 200, 100, 100L, -1L)
        assertEquals(RuleMark.INVALID, h.lastMark)
        assertEquals(RuleStage.Failed, h.stage)
    }

    @Test
    fun `negative min distance configure fails invalid`() {
        val h = host()
        h.configure(-1, 300)
        assertEquals(RuleMark.INVALID, h.lastMark)
        assertEquals(RuleStage.Failed, h.stage)
    }

    @Test
    fun `diag permille above range fails invalid`() {
        val h = host()
        h.configure(30, 1200)
        assertEquals(RuleMark.INVALID, h.lastMark)
        assertEquals(RuleStage.Failed, h.stage)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.fling(100, 100, 300, 100, 200L, 0L)
        h.dispatch(RuleEvent.Reset)
        assertEquals(RuleDir.NONE, h.state.dir)
        assertEquals(RuleStage.Empty, h.stage)
        // onReset 仅复位快照/阈值/标记，累计统计留存不清零；fling 命中有效路径 finishedCount=1（Host.kt:165,168 起）。
        assertEquals(1, h.stats.finishedCount)
    }

    // 主路径：主轴位移恰为最小距离 30 px 等号，不判短滑，构成有效翻页。
    @Test
    fun `major at min distance equal flips`() {
        val h = host()
        h.fling(100, 200, 130, 200, 100L, 0L)
        assertEquals(RuleVerdict.FLIP_PREV, h.state.verdict)
        assertTrue(h.state.effective)
        assertEquals(1, h.stats.finishedCount)
    }

    // 边界：次轴/主轴恰等于斜滑千分比等号，不判斜滑，按直向翻页。
    @Test
    fun `diagonal ratio equal boundary not diagonal`() {
        val h = host()
        h.fling(0, 0, 100, 30, 200L, 0L)
        assertFalse(h.state.verdict == RuleVerdict.IGNORE_DIAGONAL)
        assertTrue(h.state.effective)
    }
}
