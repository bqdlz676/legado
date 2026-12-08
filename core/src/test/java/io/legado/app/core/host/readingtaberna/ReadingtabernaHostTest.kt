package io.legado.app.core.host.readingtaberna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读酒馆状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingtabernaHostTest {

    @Test
    fun `fresh host starts empty with zero liveliness and no noise`() {
        val h = ReadingtabernaHost()
        assertEquals(ReadingtabernaStage.Empty, h.stage)
        assertEquals(0f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `set seats seeds condition and lands ready`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        assertEquals(ReadingtabernaStage.Ready, h.stage)
        assertEquals(6, h.state.spec.counterSeats)
    }

    @Test
    fun `standard seats and amphorae compute half liveliness without noise`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        // 6/12×0.5 + 30/60×0.5 = 0.25 + 0.25 = 0.5，位 6 不判嘈杂。
        assertEquals(0.5f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
        assertEquals(ReadingtabernaStage.Ready, h.stage)
    }

    @Test
    fun `seats below one clamps to one and seats above twelve clamps`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(-4))
        assertEquals(1, h.state.spec.counterSeats)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingtabernaMark.CLAMPED, h.lastMark)
        h.dispatch(ReadingtabernaEvent.SetSeats(20))
        assertEquals(12, h.state.spec.counterSeats)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `amphorae below zero clamps to zero and above sixty clamps`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(-7))
        assertEquals(0, h.state.spec.amphoraCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingtabernaEvent.SetAmphorae(90))
        assertEquals(60, h.state.spec.amphoraCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `nine seats marks noisy and degrades`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(9))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(ReadingtabernaMark.NOISY, h.lastMark)
        assertEquals(ReadingtabernaStage.Degraded, h.stage)
    }

    @Test
    fun `eight seats does not make noise`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(8))
        assertFalse(h.state.noisy)
        assertEquals(ReadingtabernaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max seats and amphorae yield full liveliness`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(12))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(60))
        assertEquals(1f, h.state.liveliness, 1e-4f)
        // 判据④：柜台位严格大于 8 即判嘈杂，12>8 主件 noisy=true（主件 ReadingtabernaHost.kt:132、175）。
        assertTrue(h.state.noisy)
    }

    @Test
    fun `repeating same seats and amphorae is idempotent`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingtabernaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.liveliness, 1e-4f)
    }

    @Test
    fun `set amphorae before seats is rejected and stays empty`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        assertEquals(ReadingtabernaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingtabernaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        h.dispatch(ReadingtabernaEvent.Reset)
        assertEquals(ReadingtabernaStage.Empty, h.stage)
        assertEquals(0f, h.state.liveliness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `minimal seats and zero amphorae yield small liveliness`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(1))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(0))
        // 1/12×0.5 ≈ 0.04167，不判嘈杂。
        assertEquals(1f / 12f * 0.5f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(-4))
        h.dispatch(ReadingtabernaEvent.SetSeats(-4))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingtabernaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柜台位 + 设酒坛数两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位柜台位 6、酒坛未设取 0，热闹 = 6/12×0.5 + 0/60×0.5 = 0.25；位未越 8 不判嘈杂。
    @Test
    fun `seats only blends zero amphora part`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(6))
        assertEquals(0.25f, h.state.liveliness, 1e-4f)
        assertFalse(h.state.noisy)
    }

    // 嘈杂状态延续到酒坛事件时，酒坛事件只回读标记，不二次累计嘈杂计数。
    @Test
    fun `remaining noisy on amphora event does not increment count again`() {
        val h = ReadingtabernaHost()
        h.dispatch(ReadingtabernaEvent.SetSeats(9))
        h.dispatch(ReadingtabernaEvent.SetAmphorae(30))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        h.dispatch(ReadingtabernaEvent.SetAmphorae(20))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
    }
}
