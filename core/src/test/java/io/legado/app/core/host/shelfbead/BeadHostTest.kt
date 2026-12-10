package io.legado.app.core.host.shelfbead

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 串珠线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BeadHostTest {

    private fun fresh() = ShelfbeadHost(BeadSpec(beadPitch = 0.5f, beadSize = 4))

    @Test
    fun `判据6 初始为 Loose 且均匀度回读种子未串珠`() {
        val h = fresh()
        assertEquals(BeadStage.Loose, h.stage)
        // 0.5×0.66 + 0×0.03 = 0.33
        assertEquals(0.33f, h.state.evenly, 1e-6f)
        assertEquals(0, h.state.beads)
    }

    @Test
    fun `判据1 珠距小于零钳到零`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(-0.3f))
        assertEquals(0f, h.state.spec.beadPitch, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 珠距大于一钳到一`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(1.6f))
        assertEquals(1f, h.state.spec.beadPitch, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 珠数小于一钳到一`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetSize(0))
        assertEquals(1, h.state.spec.beadSize)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据2 珠数大于十二钳到十二`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetSize(15))
        assertEquals(12, h.state.spec.beadSize)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `判据1 构造珠距越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            BeadSpec(beadPitch = 1.2f, beadSize = 4)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据2 构造珠数越界抛 IllegalArgumentException`() {
        var thrown = false
        try {
            BeadSpec(beadPitch = 0.5f, beadSize = 13)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test
    fun `判据3 均匀度按公式折算`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(0.7f))
        h.dispatch(BeadEvent.Thread)
        // 0.7×0.66 + 1×0.03 = 0.462 + 0.03 = 0.492
        assertEquals(0.492f, h.state.evenly, 1e-6f)
    }

    @Test
    fun `判据3 均匀度不越上界`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(1f))
        h.dispatch(BeadEvent.SetSize(12))
        repeat(12) { h.dispatch(BeadEvent.Thread) }
        // 1×0.66 + 12×0.03 = 1.02，钳到 1。
        assertTrue(h.state.evenly <= 1f)
        assertTrue(h.state.evenly >= 0f)
        assertEquals(1f, h.state.evenly, 1e-6f)
    }

    @Test
    fun `判据4 穿串后均匀度过闸入 Even`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(1f))
        h.dispatch(BeadEvent.Thread)
        assertEquals(BeadStage.Even, h.stage)
        assertEquals(BeadMark.EVEN, h.lastMark)
        assertEquals(1, h.stats.evenCount)
    }

    @Test
    fun `判据4 均匀度未过闸穿串留 Threaded`() {
        val h = fresh()
        h.dispatch(BeadEvent.Thread)
        assertEquals(BeadStage.Threaded, h.stage)
        assertFalse(h.state.evenly > 0.62f)
    }

    @Test
    fun `判据5 连续同参幂等`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(0.4f))
        h.dispatch(BeadEvent.SetSize(3))
        h.dispatch(BeadEvent.SetPitch(0.4f))
        h.dispatch(BeadEvent.SetSize(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(BeadMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据5 珠数封顶后重复穿串幂等`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetSize(1))
        h.dispatch(BeadEvent.Thread)
        h.dispatch(BeadEvent.Thread)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BeadMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `判据6 状态路径覆盖 Loose Threaded Even Reset`() {
        val h = fresh()
        assertEquals(BeadStage.Loose, h.stage)
        h.dispatch(BeadEvent.Thread)
        assertEquals(BeadStage.Threaded, h.stage)
        h.dispatch(BeadEvent.SetPitch(1f))
        h.dispatch(BeadEvent.Thread)
        assertEquals(BeadStage.Even, h.stage)
        h.dispatch(BeadEvent.Reset)
        assertEquals(BeadStage.Reset, h.stage)
    }

    @Test
    fun `非有限珠距进 INVALID 且状态不变`() {
        val h = fresh()
        val before = h.state.evenly
        h.dispatch(BeadEvent.SetPitch(Float.NaN))
        assertEquals(BeadMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(before, h.state.evenly, 1e-6f)
    }

    @Test
    fun `Reset 回种子但保留累计统计`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(0.9f))
        h.dispatch(BeadEvent.SetSize(5))
        h.dispatch(BeadEvent.Reset)
        assertEquals(0.5f, h.state.spec.beadPitch, 1e-6f)
        assertEquals(4, h.state.spec.beadSize)
        assertEquals(0, h.state.beads)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `统计快照计数且空基线为零`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(-0.2f))
        h.dispatch(BeadEvent.SetPitch(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        assertTrue(ShelfbeadStats.Empty.snapshot().values.all { it == 0 })
        val merged = ShelfbeadStats.Empty.merge(h.stats)
        assertEquals(h.stats.eventTotal, merged.eventTotal)
    }

    // 主路径：珠距等于下限 0 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `珠距等于下限不钳制`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetPitch(0f))
        assertEquals(0f, h.state.spec.beadPitch, 1e-6f)
        assertEquals(BeadMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：珠数上限等于 12 不钳制，不计 clamped。
    @Test
    fun `珠数等于上限不钳制`() {
        val h = fresh()
        h.dispatch(BeadEvent.SetSize(12))
        assertEquals(12, h.state.spec.beadSize)
        assertEquals(0, h.stats.clampedCount)
    }
}
