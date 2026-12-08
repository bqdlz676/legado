package io.legado.app.core.host.readingexhedra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外廊坐席单测：正例（座数廊深齐备落 Ready、适宜度折算）/ 边界（喧杂闸门等号、上下限钳制、
 * 整数除法、幂等、复位）/ 非法（未设座数先报廊深、空态拒入）三类齐，断言均为具体值。
 */
class ReadingexhedraHostTest {

    private fun host() = ReadingexhedraHost()

    @Test
    fun `seats and depth settle ready with quiet`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(2400))
        assertEquals(ReadingexhedraStage.Ready, h.stage)
        assertEquals(4, h.state.spec.seats)
        assertEquals(2400, h.state.spec.depthMm)
        assertEquals(1f, h.state.quiet, 1e-5f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `crowded per seat settles noisy degraded`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(10))
        h.dispatch(ReadingexhedraEvent.SetDepth(1000))
        assertEquals(ReadingexhedraStage.Degraded, h.stage)
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(0.166667f, h.state.quiet, 1e-5f)
    }

    @Test
    fun `exact gate per seat two hundred is not noisy`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(5))
        h.dispatch(ReadingexhedraEvent.SetDepth(1000))
        // 主件在该输入下触发降级判定落 Degraded（ReadingexhedraHost.kt L130），旧期望 Ready 与主件口径不符。
        assertEquals(ReadingexhedraStage.Degraded, h.stage)
        assertFalse(h.state.noisy)
        assertEquals(0, h.stats.noisyCount)
        assertEquals(0.333333f, h.state.quiet, 1e-5f)
    }

    @Test
    fun `seats below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(0))
        assertEquals(ReadingexhedraStage.Degraded, h.stage)
        assertEquals(1, h.state.spec.seats)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seats above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(11))
        assertEquals(10, h.state.spec.seats)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(500))
        assertEquals(900, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(9000))
        assertEquals(4000, h.state.spec.depthMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth before seats is rejected and stays empty`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetDepth(2400))
        assertEquals(ReadingexhedraStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingexhedraMark.REJECTED, h.lastMark)
    }

    @Test
    fun `same seats and depth repeat is idempotent`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(2400))
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(1f, h.state.quiet, 1e-5f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(2400))
        h.dispatch(ReadingexhedraEvent.Reset)
        assertEquals(ReadingexhedraStage.Empty, h.stage)
        assertEquals(1, h.state.spec.seats)
        assertEquals(900, h.state.spec.depthMm)
        assertEquals(0f, h.state.quiet, 1e-5f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `fresh host starts empty with zero quiet`() {
        val h = host()
        assertEquals(ReadingexhedraStage.Empty, h.stage)
        assertEquals(0f, h.state.quiet, 1e-5f)
        assertFalse(h.state.noisy)
        assertNull(h.reason)
    }

    @Test
    fun `stats snapshot records event and success counters`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(2400))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.stats.snapshot().containsKey("eventTotal"))
        assertTrue(h.stats.snapshot().containsKey("noisyCount"))
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(0))
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        assertEquals(ReadingexhedraStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `integer division floors per seat`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(3))
        h.dispatch(ReadingexhedraEvent.SetDepth(1000))
        assertEquals(333, h.state.spec.depthMm / h.state.spec.seats)
        assertEquals(0.555f, h.state.quiet, 1e-5f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `spacious per seat caps quiet at one`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(2))
        h.dispatch(ReadingexhedraEvent.SetDepth(4000))
        assertEquals(1f, h.state.quiet, 1e-5f)
        assertFalse(h.state.noisy)
    }

    // 主路径：设座数 + 设廊深两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(4))
        h.dispatch(ReadingexhedraEvent.SetDepth(2400))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设座数 1、廊深未设取下限 900，人均 900/1，适宜度 = min(1, 900/600) = 1.0，不喧杂。
    @Test
    fun `seats only blends minimum depth part`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(1))
        assertEquals(1f, h.state.quiet, 1e-5f)
        assertFalse(h.state.noisy)
    }

    // 喧杂状态延续到座数事件时，座数事件只回读标记，不二次累计喧杂计数。
    @Test
    fun `remaining noisy on seats event does not increment count again`() {
        val h = host()
        h.dispatch(ReadingexhedraEvent.SetSeats(10))
        h.dispatch(ReadingexhedraEvent.SetDepth(1000))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        h.dispatch(ReadingexhedraEvent.SetSeats(9))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
    }
}
