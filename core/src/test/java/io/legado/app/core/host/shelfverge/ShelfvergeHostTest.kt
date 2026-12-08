package io.legado.app.core.host.shelfverge

import io.legado.app.core.host.shelfverge.ShelfvergeEvent
import io.legado.app.core.host.shelfverge.ShelfvergeHost
import io.legado.app.core.host.shelfverge.ShelfvergeMark
import io.legado.app.core.host.shelfverge.ShelfvergeStage
import io.legado.app.core.host.shelfverge.ShelfvergeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐口滴水线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfvergeHostTest {

    @Test
    fun `fresh host starts empty with zero shedding and no backflow`() {
        val h = ShelfvergeHost()
        assertEquals(ShelfvergeStage.Empty, h.stage)
        assertEquals(0f, h.state.shedding, 1e-4f)
        assertFalse(h.state.backflow)
    }

    @Test
    fun `normal overhang and four corners land ready without backflow`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        // 150/300×0.7 + 4/8×0.3 = 0.35 + 0.15 = 0.5，不倒流。
        assertEquals(0.5f, h.state.shedding, 1e-4f)
        assertFalse(h.state.backflow)
        assertEquals(ShelfvergeStage.Ready, h.stage)
    }

    @Test
    fun `overhang below minimum clamps to ten`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(5f))
        assertEquals(10f, h.state.spec.overhangMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvergeMark.CLAMPED, h.lastMark)
        assertEquals(ShelfvergeStage.Degraded, h.stage)
    }

    @Test
    fun `overhang above maximum clamps to three hundred`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(400f))
        assertEquals(300f, h.state.spec.overhangMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertFalse(h.state.backflow)
    }

    @Test
    fun `corners below zero clamps to zero`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(-1))
        assertEquals(0, h.state.spec.cornerCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvergeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `corners above eight clamps to eight`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(9))
        assertEquals(8, h.state.spec.cornerCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `short overhang below forty triggers backflow and degrades`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(20f))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        assertTrue(h.state.backflow)
        // 两条成功事件均处于倒流态，按「 exhibit 坏标记的成功事件」口径各计一次。
        assertEquals(2, h.stats.backflowCount)
        assertEquals(ShelfvergeMark.BACKFLOW, h.lastMark)
        assertEquals(ShelfvergeStage.Degraded, h.stage)
    }

    @Test
    fun `overhang exactly forty is not backflow`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(40f))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        assertFalse(h.state.backflow)
        assertEquals(0, h.stats.backflowCount)
    }

    @Test
    fun `repeating same overhang is idempotent`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfvergeMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeating same corners is idempotent`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfvergeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `corners before overhang stays empty and rejected`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetCorners(2))
        assertEquals(ShelfvergeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvergeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite overhang enters failed and later events are rejected`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(Float.NaN))
        assertEquals(ShelfvergeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvergeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(4))
        h.dispatch(ShelfvergeEvent.Reset)
        assertEquals(ShelfvergeStage.Empty, h.stage)
        assertEquals(0f, h.state.shedding, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `shedding saturates at one for widest overhang and eight corners`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(300f))
        h.dispatch(ShelfvergeEvent.SetCorners(8))
        assertEquals(1f, h.state.shedding, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(400f))
        h.dispatch(ShelfvergeEvent.SetCorners(0))
        h.dispatch(ShelfvergeEvent.SetCorners(0))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfvergeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：出檐量等于下限 10mm 不钳制，回读 10，clampedCount=0。
    @Test
    fun `overhang at lower bound stays ten without clamp`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(10f))
        assertEquals(10f, h.state.spec.overhangMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：转角数等于上限 8 不钳制，回读 8，clampedCount=0。
    @Test
    fun `corners at upper bound stays eight without clamp`() {
        val h = ShelfvergeHost()
        h.dispatch(ShelfvergeEvent.SetOverhang(150f))
        h.dispatch(ShelfvergeEvent.SetCorners(8))
        assertEquals(8, h.state.spec.cornerCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
