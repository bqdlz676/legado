package io.legado.app.core.host.readingpyx

import io.legado.app.core.host.readingpyx.PyxSpec
import io.legado.app.core.host.readingpyx.ReadingpyxEvent
import io.legado.app.core.host.readingpyx.ReadingpyxHost
import io.legado.app.core.host.readingpyx.ReadingpyxMark
import io.legado.app.core.host.readingpyx.ReadingpyxStage
import io.legado.app.core.host.readingpyx.ReadingpyxStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读圣饼匣柜状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpyxHostTest {

    @Test
    fun `fresh host starts empty with zero solemnity and no sticking`() {
        val h = ReadingpyxHost()
        assertEquals(ReadingpyxStage.Empty, h.stage)
        assertEquals(0f, h.state.solemnity, 1e-4f)
        assertFalse(h.state.sticking)
        assertEquals(1, h.state.spec.compartmentCount)
        assertEquals(1, h.state.spec.latchCount)
    }

    @Test
    fun `set compartments seeds condition and lands ready`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(6))
        assertEquals(ReadingpyxStage.Ready, h.stage)
        assertEquals(6, h.state.spec.compartmentCount)
        // 锁舌未设时取初值下限 1（非 0 回填），庄重 = 6/12×0.5 + 1/6×0.5 ≈ 0.3333。
        assertEquals(0.3333f, h.state.solemnity, 1e-4f)
    }

    @Test
    fun `latches blend into solemnity`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(6))
        h.dispatch(ReadingpyxEvent.SetLatches(3))
        assertEquals(0.5f, h.state.solemnity, 1e-4f)
    }

    @Test
    fun `compartments out of range clamp to bounds`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(0))
        assertEquals(1, h.state.spec.compartmentCount)
        h.dispatch(ReadingpyxEvent.SetCompartments(20))
        assertEquals(12, h.state.spec.compartmentCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingpyxMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `latches out of range clamp to bounds`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(6))
        h.dispatch(ReadingpyxEvent.SetLatches(0))
        assertEquals(1, h.state.spec.latchCount)
        h.dispatch(ReadingpyxEvent.SetLatches(10))
        assertEquals(6, h.state.spec.latchCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `five latches over eight compartments flag sticking`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(9))
        h.dispatch(ReadingpyxEvent.SetLatches(5))
        assertEquals(0.7917f, h.state.solemnity, 1e-4f)
        assertTrue(h.state.sticking)
        assertEquals(1, h.stats.stickingCount)
        assertEquals(ReadingpyxMark.STICKING, h.lastMark)
        assertEquals(ReadingpyxStage.Degraded, h.stage)
    }

    @Test
    fun `set latches before compartments is rejected and stays empty`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetLatches(3))
        assertEquals(ReadingpyxStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpyxMark.REJECTED, h.lastMark)
        assertEquals(1, h.state.spec.latchCount)
    }

    @Test
    fun `repeating same compartments and latches is idempotent`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(6))
        h.dispatch(ReadingpyxEvent.SetLatches(3))
        h.dispatch(ReadingpyxEvent.SetCompartments(6))
        h.dispatch(ReadingpyxEvent.SetLatches(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpyxMark.IDEMPOTENT, h.lastMark)
        assertEquals(3, h.state.spec.latchCount)
    }

    @Test
    fun `resubmitting a clamped compartment still counts clamped not idempotent`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(0))
        h.dispatch(ReadingpyxEvent.SetCompartments(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `eight compartments with five latches does not stick`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(8))
        h.dispatch(ReadingpyxEvent.SetLatches(5))
        assertFalse(h.state.sticking)
        assertEquals(0, h.stats.stickingCount)
    }

    @Test
    fun `nine compartments with four latches does not stick`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(9))
        h.dispatch(ReadingpyxEvent.SetLatches(4))
        assertFalse(h.state.sticking)
        assertEquals(0, h.stats.stickingCount)
    }

    @Test
    fun `max terms reach full solemnity and cross sticking gate`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(12))
        h.dispatch(ReadingpyxEvent.SetLatches(6))
        assertEquals(1f, h.state.solemnity, 1e-4f)
        assertTrue(h.state.sticking)
        assertEquals(ReadingpyxStage.Degraded, h.stage)
    }

    @Test
    fun `min terms keep minimal solemnity`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(1))
        h.dispatch(ReadingpyxEvent.SetLatches(1))
        assertEquals(0.125f, h.state.solemnity, 1e-4f)
        assertFalse(h.state.sticking)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(9))
        h.dispatch(ReadingpyxEvent.SetLatches(5))
        h.dispatch(ReadingpyxEvent.Reset)
        assertEquals(ReadingpyxStage.Empty, h.stage)
        assertFalse(h.state.sticking)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(0))
        h.dispatch(ReadingpyxEvent.SetCompartments(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingpyxStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(PyxSpec(1, 1), h.state.spec)
    }

    // 主路径：设匣格 + 设锁舌两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(6))
        h.dispatch(ReadingpyxEvent.SetLatches(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅匣格 12、锁舌未设取 1，庄重 = 12/12×0.5 + 1/6×0.5 ≈ 0.5833；锁舌未到 5 不判卡涩。
    @Test
    fun `compartments only blends minimum latch part`() {
        val h = ReadingpyxHost()
        h.dispatch(ReadingpyxEvent.SetCompartments(12))
        assertEquals(0.5833f, h.state.solemnity, 1e-3f)
        assertFalse(h.state.sticking)
    }
}
