package io.legado.app.core.host.readingschola

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 学园状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingscholaHostTest {

    @Test
    fun `fresh host starts empty with zero order and no noisy`() {
        val h = ReadingscholaHost()
        assertEquals(ReadingscholaStage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-4f)
        assertFalse(h.state.noisy)
        assertEquals(1, h.state.spec.lecterns)
        assertEquals(0, h.state.spec.sweepingRounds)
    }

    @Test
    fun `set lecterns seeds condition and lands ready`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        assertEquals(ReadingscholaStage.Ready, h.stage)
        assertEquals(30, h.state.spec.lecterns)
    }

    @Test
    fun `standard lecterns and sweeps compute half order without noisy`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        h.dispatch(ReadingscholaEvent.SetSweeps(6))
        // 30/60×0.4 + 6/12×0.6 = 0.2 + 0.3 = 0.5，不判嘈杂。
        assertEquals(0.5f, h.state.order, 1e-4f)
        assertFalse(h.state.noisy)
        assertEquals(ReadingscholaStage.Ready, h.stage)
    }

    @Test
    fun `lecterns below one clamps to one and above sixty clamps to sixty`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(-5))
        assertEquals(1, h.state.spec.lecterns)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingscholaEvent.SetLecterns(80))
        assertEquals(60, h.state.spec.lecterns)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `sweeps below zero clamps to zero and above twelve clamps to twelve`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        h.dispatch(ReadingscholaEvent.SetSweeps(-2))
        assertEquals(0, h.state.spec.sweepingRounds)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingscholaEvent.SetSweeps(20))
        assertEquals(12, h.state.spec.sweepingRounds)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `many lecterns marks noisy and degrades`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(50))
        h.dispatch(ReadingscholaEvent.SetSweeps(3))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        // lastMark 只记最近一条事件处置：轮次 3 合规落地后覆盖上一条讲席的 NOISY 标记；
        // 嘈杂状态仍由 state.noisy 回读保持，阶段仍 Degraded。
        assertEquals(ReadingscholaMark.PLAIN, h.lastMark)
        assertEquals(ReadingscholaStage.Degraded, h.stage)
    }

    @Test
    fun `lecterns exactly forty five does not noisy`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(45))
        // 严格大于 45 才判嘈杂，临界值 45 不判。
        assertFalse(h.state.noisy)
    }

    @Test
    fun `lecterns forty six is noisy`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(46))
        assertTrue(h.state.noisy)
    }

    @Test
    fun `sweeps event reads back noisy without double counting`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(50))
        h.dispatch(ReadingscholaEvent.SetSweeps(3))
        h.dispatch(ReadingscholaEvent.SetSweeps(4))
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.noisyCount)
        assertEquals(ReadingscholaMark.PLAIN, h.lastMark)
    }

    @Test
    fun `order reaches one at sixty lecterns and twelve sweeps`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(60))
        h.dispatch(ReadingscholaEvent.SetSweeps(12))
        assertEquals(1f, h.state.order, 1e-4f)
        assertTrue(h.state.order <= 1f)
    }

    @Test
    fun `order stays low at one lectern and zero sweeps`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(1))
        h.dispatch(ReadingscholaEvent.SetSweeps(0))
        // 1/60×0.4 ≈ 0.00667。
        assertEquals(0.00667f, h.state.order, 1e-3f)
        assertTrue(h.state.order >= 0f)
    }

    @Test
    fun `repeating same lecterns and sweeps is idempotent`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        h.dispatch(ReadingscholaEvent.SetSweeps(6))
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        h.dispatch(ReadingscholaEvent.SetSweeps(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingscholaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.order, 1e-4f)
    }

    @Test
    fun `set sweeps before lecterns is rejected and stays empty`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetSweeps(6))
        assertEquals(ReadingscholaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingscholaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `high lecterns clamped to sixty still noisy`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(80))
        // 钳制归钳制、嘈杂归嘈杂：钳回 60 仍 > 45，嘈杂标记保留。
        assertEquals(60, h.state.spec.lecterns)
        assertTrue(h.state.noisy)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        h.dispatch(ReadingscholaEvent.SetSweeps(6))
        h.dispatch(ReadingscholaEvent.Reset)
        assertEquals(ReadingscholaStage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(-5))
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        assertEquals(ReadingscholaStage.Degraded, h.stage)
        assertEquals(30, h.state.spec.lecterns)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(-5))
        h.dispatch(ReadingscholaEvent.SetLecterns(-5))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingscholaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设讲席 + 设轮次两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        h.dispatch(ReadingscholaEvent.SetSweeps(6))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位讲席 30、轮次未设取 0，秩序 = 30/60×0.4 + 0/12×0.6 = 0.2；讲席未越 45 不判嘈杂。
    @Test
    fun `lecterns only blends zero sweep part`() {
        val h = ReadingscholaHost()
        h.dispatch(ReadingscholaEvent.SetLecterns(30))
        assertEquals(0.2f, h.state.order, 1e-4f)
        assertFalse(h.state.noisy)
    }
}
