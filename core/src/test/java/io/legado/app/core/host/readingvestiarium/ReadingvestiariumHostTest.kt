package io.legado.app.core.host.readingvestiarium

import io.legado.app.core.host.readingvestiarium.ReadingvestiariumEvent
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumHost
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumMark
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumStage
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藏书前室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingvestiariumHostTest {

    @Test
    fun `fresh host starts empty with zero flow and no backlog`() {
        val h = ReadingvestiariumHost()
        assertEquals(ReadingvestiariumStage.Empty, h.stage)
        assertEquals(0f, h.state.flow, 1e-4f)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `set hooks seeds condition and leaves host non empty`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        assertTrue(h.stage != ReadingvestiariumStage.Empty)
        assertEquals(60, h.state.spec.hooks)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `full hooks with moderate turnover stays ready at seven tenths flow`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(120))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        // 120/120×0.4 + 20/40×0.6 = 0.4 + 0.3 = 0.7；20 不高于阈值，不积压。
        assertEquals(0.7f, h.state.flow, 1e-4f)
        assertFalse(h.state.backlogged)
        assertEquals(ReadingvestiariumStage.Ready, h.stage)
    }

    @Test
    fun `half hooks and half turnover land at half flow`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        // 60/120×0.4 + 20/40×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.flow, 1e-4f)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `turnover above thirty backlogs while thirty does not`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(31))
        assertTrue(h.state.backlogged)
        h.dispatch(ReadingvestiariumEvent.SetTurnover(30))
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `hooks below one clamp to one and counts clamped`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(-5))
        assertEquals(1, h.state.spec.hooks)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestiariumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingvestiariumStage.Degraded, h.stage)
    }

    @Test
    fun `hooks above one twenty clamp to one twenty`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(200))
        assertEquals(120, h.state.spec.hooks)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turnover below zero clamps to zero`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(-3))
        assertEquals(0, h.state.spec.turnoverPerDay)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingvestiariumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `turnover above forty clamps to forty`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(99))
        assertEquals(40, h.state.spec.turnoverPerDay)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same hooks and turnover is idempotent`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingvestiariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.flow, 1e-4f)
    }

    @Test
    fun `turnover before hooks is rejected and stays empty`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        assertEquals(ReadingvestiariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingvestiariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(120))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        h.dispatch(ReadingvestiariumEvent.Reset)
        assertEquals(ReadingvestiariumStage.Empty, h.stage)
        assertEquals(0f, h.state.flow, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(200))
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        assertEquals(ReadingvestiariumStage.Degraded, h.stage)
        h.dispatch(ReadingvestiariumEvent.Reset)
        assertEquals(ReadingvestiariumStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(2, snap["idempotentCount"])
        val emptySnap = ReadingvestiariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped high turnover still reads backlogged`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(99))
        assertEquals(40, h.state.spec.turnoverPerDay)
        assertTrue(h.state.backlogged)
    }

    @Test
    fun `lowering turnover below gate clears backlog flag`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(35))
        assertTrue(h.state.backlogged)
        h.dispatch(ReadingvestiariumEvent.SetTurnover(15))
        assertFalse(h.state.backlogged)
        // 降级锁存粘性：即便参数回到良好区间，阶段仍为 Degraded。
        assertEquals(ReadingvestiariumStage.Degraded, h.stage)
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(20))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位挂架 60、周转未设取 0，顺畅度 = 60/120×0.4 + 0/40×0.6 = 0.2；周转未超 30 不积压。
    @Test
    fun `hooks only blends zero turnover part`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        assertEquals(0.2f, h.state.flow, 1e-4f)
        assertFalse(h.state.backlogged)
    }

    @Test
    fun `second hooks dispatch does not double count backlogged`() {
        val h = ReadingvestiariumHost()
        h.dispatch(ReadingvestiariumEvent.SetHooks(60))
        h.dispatch(ReadingvestiariumEvent.SetTurnover(35))
        assertEquals(1, h.stats.backloggedCount)
        h.dispatch(ReadingvestiariumEvent.SetHooks(40))
        assertEquals(1, h.stats.backloggedCount)
    }
}
