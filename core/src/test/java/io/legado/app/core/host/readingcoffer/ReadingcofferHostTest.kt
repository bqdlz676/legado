package io.legado.app.core.host.readingcoffer

import io.legado.app.core.host.readingcoffer.ReadingcofferEvent
import io.legado.app.core.host.readingcoffer.ReadingcofferHost
import io.legado.app.core.host.readingcoffer.ReadingcofferMark
import io.legado.app.core.host.readingcoffer.ReadingcofferStage
import io.legado.app.core.host.readingcoffer.ReadingcofferStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读藻井状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcofferHostTest {

    @Test
    fun `fresh host is empty with zero reverberation`() {
        val h = ReadingcofferHost()
        assertEquals(ReadingcofferStage.Empty, h.stage)
        assertEquals(0f, h.state.reverberation, 1e-6f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `set cells lands ready with stored count`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        assertEquals(ReadingcofferStage.Ready, h.stage)
        assertEquals(16, h.state.spec.cofferCells)
    }

    @Test
    fun `depth before cells is rejected`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetDepth(150f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcofferMark.REJECTED, h.lastMark)
        assertEquals(ReadingcofferStage.Empty, h.stage)
    }

    @Test
    fun `cells below lower bound clamps to four`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(2))
        assertEquals(4, h.state.spec.cofferCells)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcofferMark.CLAMPED, h.lastMark)
        assertEquals(ReadingcofferStage.Degraded, h.stage)
    }

    @Test
    fun `cells above upper bound clamps to sixty four`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(100))
        assertEquals(64, h.state.spec.cofferCells)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below lower bound clamps to twenty`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(5f))
        assertEquals(20f, h.state.spec.cofferDepthDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingcofferMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `depth above upper bound clamps to three hundred`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(400f))
        assertEquals(300f, h.state.spec.cofferDepthDp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high reverberation flags noisy`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(64))
        h.dispatch(ReadingcofferEvent.SetDepth(300f))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(ReadingcofferMark.NOISY, h.lastMark)
        assertEquals(ReadingcofferStage.Degraded, h.stage)
    }

    @Test
    fun `reverberation at zero point eight is not noisy`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(32))
        h.dispatch(ReadingcofferEvent.SetDepth(300f))
        assertEquals(0.8f, h.state.reverberation, 1e-6f)
        assertFalse(h.state.noisy)
        assertEquals(0, h.stats.noisyCount)
        assertEquals(ReadingcofferStage.Ready, h.stage)
    }

    @Test
    fun `reverberation formula matches manual value`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(150f))
        assertEquals(0.4f, h.state.reverberation, 1e-6f)
    }

    @Test
    fun `reverberation caps at one`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(64))
        h.dispatch(ReadingcofferEvent.SetDepth(300f))
        assertEquals(1f, h.state.reverberation, 1e-6f)
    }

    @Test
    fun `same cells and depth repeated is idempotent`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(150f))
        h.dispatch(ReadingcofferEvent.SetCells(16))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingcofferMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite depth fails to failed`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(Float.NaN))
        assertEquals(ReadingcofferStage.Failed, h.stage)
        assertEquals(ReadingcofferMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(Float.NaN))
        h.dispatch(ReadingcofferEvent.SetDepth(120f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcofferMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(12))
        h.dispatch(ReadingcofferEvent.SetDepth(120f))
        h.dispatch(ReadingcofferEvent.Reset)
        assertEquals(ReadingcofferStage.Empty, h.stage)
        assertEquals(0, h.state.spec.cofferCells)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ReadingcofferStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(16))
        h.dispatch(ReadingcofferEvent.SetDepth(150f))
        assertEquals(2, h.stats.eventTotal)
    }

    // 边界：只设井格、井深未设取 0，回响度 = 0/300×0.6 + 64/64×0.4 = 0.4，不嘈杂。
    @Test
    fun `cells only blends zero depth part`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(64))
        assertEquals(0.4f, h.state.reverberation, 1e-6f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `repeated cells event does not re-count noisy`() {
        val h = ReadingcofferHost()
        h.dispatch(ReadingcofferEvent.SetCells(64))
        h.dispatch(ReadingcofferEvent.SetDepth(300f))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        h.dispatch(ReadingcofferEvent.SetCells(60))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
    }
}
