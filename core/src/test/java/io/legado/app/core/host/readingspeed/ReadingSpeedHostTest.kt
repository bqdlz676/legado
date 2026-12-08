package io.legado.app.core.host.readingspeed

import io.legado.app.core.host.readingspeed.ReadingSpeedEvent
import io.legado.app.core.host.readingspeed.ReadingSpeedHost
import io.legado.app.core.host.readingspeed.ReadingSpeedMark
import io.legado.app.core.host.readingspeed.ReadingSpeedStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读速度状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 时间戳全部固定数值，不读系统时钟。
 */
class ReadingSpeedHostTest {

    @Test
    fun `fresh host starts empty with default window`() {
        val h = ReadingSpeedHost()
        assertEquals(ReadingSpeedStage.Empty, h.stage)
        assertEquals(60_000L, h.state.windowMs)
        assertEquals(0, h.state.lastCpm)
        assertTrue(h.state.samples.isEmpty())
    }

    @Test
    fun `valid sample retained and marks zero span`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(1_000L, 120))
        assertEquals(1, h.state.samples.size)
        assertEquals(ReadingSpeedStage.Degraded, h.stage)
    }

    @Test
    fun `non positive chars are dropped`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(1_000L, 0))
        h.dispatch(ReadingSpeedEvent.Sample(2_000L, -5))
        assertEquals(0, h.state.samples.size)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(ReadingSpeedMark.DROPPED, h.lastMark)
    }

    @Test
    fun `backwards timestamp sample is rejected`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(1_000L, 100))
        h.dispatch(ReadingSpeedEvent.Sample(500L, 100))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.state.samples.size)
        assertEquals(ReadingSpeedMark.REJECTED, h.lastMark)
    }

    @Test
    fun `out of window sample is pruned`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(0L, 120))
        h.dispatch(ReadingSpeedEvent.Sample(61_000L, 120))
        assertEquals(1, h.state.samples.size)
        assertEquals(1, h.stats.prunedCount)
    }

    @Test
    fun `single sample zero span yields zero cpm`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(3_000L, 200))
        assertEquals(0, h.state.lastCpm)
        assertEquals(1, h.stats.zeroSpanCount)
        assertEquals(ReadingSpeedStage.Degraded, h.stage)
    }

    @Test
    fun `cpm computed from total chars over actual span`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(0L, 120))
        h.dispatch(ReadingSpeedEvent.Sample(30_000L, 120))
        assertEquals(480, h.state.lastCpm)
    }

    @Test
    fun `window boundary inclusive keeps sample`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(0L, 120))
        h.dispatch(ReadingSpeedEvent.ComputeNow(60_000L))
        assertEquals(1, h.state.samples.size)
        assertEquals(0, h.stats.prunedCount)
    }

    @Test
    fun `compute now prunes samples outside new window`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(0L, 120))
        h.dispatch(ReadingSpeedEvent.ComputeNow(61_000L))
        assertTrue(h.state.samples.isEmpty())
        assertEquals(1, h.stats.prunedCount)
        assertEquals(0, h.state.lastCpm)
    }

    @Test
    fun `set window updates length and prunes`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(0L, 120))
        h.dispatch(ReadingSpeedEvent.Sample(20_000L, 120))
        h.dispatch(ReadingSpeedEvent.SetWindow(10_000L))
        assertEquals(10_000L, h.state.windowMs)
        assertEquals(1, h.state.samples.size)
    }

    @Test
    fun `non positive window is rejected`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.SetWindow(0L))
        h.dispatch(ReadingSpeedEvent.SetWindow(-1L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(60_000L, h.state.windowMs)
    }

    @Test
    fun `sample over two hundred forty trims oldest`() {
        val h = ReadingSpeedHost()
        for (i in 0 until 245) {
            h.dispatch(ReadingSpeedEvent.Sample(i.toLong(), 1))
        }
        assertEquals(240, h.state.samples.size)
        assertEquals(5, h.stats.trimmedCount)
        assertEquals(5L, h.state.samples.first().atMs)
    }

    @Test
    fun `dropped sample does not block later valid sample`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(1_000L, -100))
        h.dispatch(ReadingSpeedEvent.Sample(2_000L, 80))
        assertEquals(1, h.state.samples.size)
        assertEquals(1, h.stats.droppedCount)
    }

    @Test
    fun `negative timestamp enters failed`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(-5L, 100))
        assertEquals(ReadingSpeedStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset clears samples and restores default window`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(1_000L, 120))
        h.dispatch(ReadingSpeedEvent.SetWindow(30_000L))
        h.dispatch(ReadingSpeedEvent.Reset)
        assertTrue(h.state.samples.isEmpty())
        assertEquals(60_000L, h.state.windowMs)
        assertEquals(0, h.state.lastCpm)
        assertEquals(ReadingSpeedStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReadingSpeedHost()
        h.dispatch(ReadingSpeedEvent.Sample(1_000L, 120))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(0, snap["prunedCount"])
        assertEquals(0, snap["trimmedCount"])
        // 单条样本无前后期时间戳差，span=0，按判据③跨度 0 取 0 计 zeroSpan，故 zeroSpanCount=1。
        assertEquals(1, snap["zeroSpanCount"])
    }
}
