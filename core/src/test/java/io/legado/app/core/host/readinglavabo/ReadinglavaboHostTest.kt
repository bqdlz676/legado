package io.legado.app.core.host.readinglavabo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 洗手所状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinglavaboHostTest {

    @Test
    fun `fresh host starts empty with zero convenience and no pooling`() {
        val h = ReadinglavaboHost()
        assertEquals(ReadinglavaboStage.Empty, h.stage)
        assertEquals(0f, h.state.convenience, 1e-4f)
        assertFalse(h.state.pooling)
        assertEquals(1, h.state.spec.basins)
        assertEquals(0f, h.state.spec.flowRate, 1e-4f)
    }

    @Test
    fun `set basins seeds condition and lands ready`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        assertEquals(ReadinglavaboStage.Ready, h.stage)
        assertEquals(6, h.state.spec.basins)
    }

    @Test
    fun `standard basins and flow compute convenience without pooling`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(1.5f))
        // 6/12×0.4 + 1.5/3×0.6 = 0.2 + 0.3 = 0.5，流速 1.5 不判积水。
        assertEquals(0.5f, h.state.convenience, 1e-3f)
        assertFalse(h.state.pooling)
        assertEquals(ReadinglavaboStage.Ready, h.stage)
    }

    @Test
    fun `basins below one clamps to one and above twelve clamps to twelve`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(0))
        assertEquals(1, h.state.spec.basins)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinglavaboEvent.SetBasins(15))
        assertEquals(12, h.state.spec.basins)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `flow below zero clamps to zero and above three clamps to three`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(-0.5f))
        assertEquals(0f, h.state.spec.flowRate, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadinglavaboEvent.SetFlow(5f))
        assertEquals(3f, h.state.spec.flowRate, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low flow marks pooling and degrades`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(0.1f))
        assertTrue(h.state.pooling)
        assertEquals(1, h.stats.poolingCount)
        assertEquals(ReadinglavaboMark.POOLING, h.lastMark)
        assertEquals(ReadinglavaboStage.Degraded, h.stage)
    }

    @Test
    fun `flow exactly three tenth does not pooling`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(0.3f))
        // 严格小于 0.3 才判积水，临界值 0.3 不判。
        assertFalse(h.state.pooling)
    }

    @Test
    fun `flow two tenth pooling`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(0.2f))
        assertTrue(h.state.pooling)
    }

    @Test
    fun `basins event reads back pooling without double counting`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(0.1f))
        h.dispatch(ReadinglavaboEvent.SetBasins(8))
        assertTrue(h.state.pooling)
        assertEquals(1, h.stats.poolingCount)
        assertEquals(ReadinglavaboMark.PLAIN, h.lastMark)
    }

    @Test
    fun `convenience reaches one at full basins and widest flow`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(12))
        h.dispatch(ReadinglavaboEvent.SetFlow(3f))
        assertEquals(1f, h.state.convenience, 1e-4f)
        assertTrue(h.state.convenience <= 1f)
    }

    @Test
    fun `convenience stays low at bare basin and zero flow`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(1))
        h.dispatch(ReadinglavaboEvent.SetFlow(0f))
        // 1/12×0.4 ≈ 0.0333。
        assertEquals(0.0333f, h.state.convenience, 1e-3f)
        assertTrue(h.state.convenience >= 0f)
    }

    @Test
    fun `repeating same basins and flow is idempotent`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(1.5f))
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(1.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinglavaboMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.convenience, 1e-3f)
    }

    @Test
    fun `set flow before basins is rejected and stays empty`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetFlow(1.5f))
        assertEquals(ReadinglavaboStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglavaboMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan flow enters failed and later events are rejected`() {
        val h = ReadinglavaboHost()
        // 前置：先设盆位（主件 `onSetFlow` 未设盆位先拒，非有限值校验在闸门之后，ReadinglavaboHost.kt L160-164）。
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(Float.NaN))
        assertEquals(ReadinglavaboStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinglavaboMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite flow enters failed`() {
        val h = ReadinglavaboHost()
        // 前置：先设盆位，非有限流速校验在盆位闸门之后（ReadinglavaboHost.kt L160-164）。
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(Float.POSITIVE_INFINITY))
        assertEquals(ReadinglavaboStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(1.5f))
        h.dispatch(ReadinglavaboEvent.Reset)
        assertEquals(ReadinglavaboStage.Empty, h.stage)
        assertEquals(0f, h.state.convenience, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(0))
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        assertEquals(ReadinglavaboStage.Degraded, h.stage)
        assertEquals(6, h.state.spec.basins)
    }

    @Test
    fun `clamped low flow still reads pooling`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        // 原始 -1 夹回下限 0，0 < 0.3 仍判积水；钳制与积水两条判定独立。
        h.dispatch(ReadinglavaboEvent.SetFlow(-1f))
        assertEquals(0f, h.state.spec.flowRate, 1e-4f)
        assertTrue(h.state.pooling)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.poolingCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(0))
        h.dispatch(ReadinglavaboEvent.SetBasins(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinglavaboStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设盆位 + 设流速两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(6))
        h.dispatch(ReadinglavaboEvent.SetFlow(1.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设盆位 12、流速未设取 0，便利 = 12/12×0.4 + 0/3×0.6 = 0.4，不积水。
    @Test
    fun `basins only blends zero flow part`() {
        val h = ReadinglavaboHost()
        h.dispatch(ReadinglavaboEvent.SetBasins(12))
        assertEquals(0.4f, h.state.convenience, 1e-4f)
        assertFalse(h.state.pooling)
    }
}
