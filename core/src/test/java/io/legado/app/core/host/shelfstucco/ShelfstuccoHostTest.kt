package io.legado.app.core.host.shelfstucco

import io.legado.app.core.host.shelfstucco.ShelfstuccoEvent
import io.legado.app.core.host.shelfstucco.ShelfstuccoHost
import io.legado.app.core.host.shelfstucco.ShelfstuccoMark
import io.legado.app.core.host.shelfstucco.ShelfstuccoStage
import io.legado.app.core.host.shelfstucco.ShelfstuccoStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灰泥饰面状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfstuccoHostTest {

    @Test
    fun `fresh host starts empty with zero adhesion and no shelling`() {
        val h = ShelfstuccoHost()
        assertEquals(ShelfstuccoStage.Empty, h.stage)
        assertEquals(0f, h.state.adhesion, 1e-4f)
        assertFalse(h.state.shelling)
    }

    @Test
    fun `set thickness condition leaves host non empty`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        assertTrue(h.stage != ShelfstuccoStage.Empty)
        assertEquals(15f, h.state.spec.plasterThicknessMm, 1e-4f)
    }

    @Test
    fun `full thickness and balanced sand reach full adhesion`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(30f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        assertEquals(1f, h.state.adhesion, 1e-4f)
        // 厚度 30>24 起壳闸门，shelling=true 并置 degraded。
        assertTrue(h.state.shelling)
        assertEquals(ShelfstuccoStage.Degraded, h.stage)
    }

    @Test
    fun `adhesion blends thickness and sand parts`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        // 15/30×0.4 + 1×0.6 = 0.2 + 0.6 = 0.8。
        assertEquals(0.8f, h.state.adhesion, 1e-4f)
    }

    @Test
    fun `off balance sand drops the sand part by half`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(0f))
        // 15/30×0.4 + (1−0.5)×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.adhesion, 1e-4f)
    }

    @Test
    fun `thickness below one clamps to one and counts clamped`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(-2f))
        assertEquals(1f, h.state.spec.plasterThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfstuccoMark.CLAMPED, h.lastMark)
        assertEquals(ShelfstuccoStage.Degraded, h.stage)
    }

    @Test
    fun `thickness above thirty clamps to thirty`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(40f))
        assertEquals(30f, h.state.spec.plasterThicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sand below zero clamps to zero`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(-0.2f))
        assertEquals(0f, h.state.spec.sandRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfstuccoMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `sand above one clamps to one`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(1.3f))
        assertEquals(1f, h.state.spec.sandRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thickness above twenty four is flagged shelling`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(25f))
        assertTrue(h.state.shelling)
        assertEquals(1, h.stats.shellingCount)
        assertEquals(ShelfstuccoMark.SHELLING, h.lastMark)
        assertEquals(ShelfstuccoStage.Degraded, h.stage)
    }

    @Test
    fun `thickness exactly twenty four does not shelling`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(24f))
        assertFalse(h.state.shelling)
        assertEquals(0, h.stats.shellingCount)
    }

    @Test
    fun `repeating same thickness and sand is idempotent`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfstuccoMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `sand before thickness is rejected and stays empty`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        assertEquals(ShelfstuccoStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfstuccoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite thickness enters failed and later events are rejected`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetThickness(Float.NaN))
        assertEquals(ShelfstuccoStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfstuccoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite sand enters failed`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(Float.POSITIVE_INFINITY))
        assertEquals(ShelfstuccoStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        h.dispatch(ShelfstuccoEvent.Reset)
        assertEquals(ShelfstuccoStage.Empty, h.stage)
        assertEquals(0f, h.state.adhesion, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(40f))
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        assertEquals(ShelfstuccoStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(25f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        h.dispatch(ShelfstuccoEvent.SetSand(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["shellingCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfstuccoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：灰浆厚度等于下限 1mm 不钳制，回读厚度，不计 clamped。
    @Test
    fun `thickness equal lower bound clamps neither`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(1f))
        assertEquals(1f, h.state.spec.plasterThicknessMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：砂灰比等于上限 1 不钳制，回读砂灰比，不计 clamped。
    @Test
    fun `sand equal upper bound clamps neither`() {
        val h = ShelfstuccoHost()
        h.dispatch(ShelfstuccoEvent.SetThickness(15f))
        h.dispatch(ShelfstuccoEvent.SetSand(1f))
        assertEquals(1f, h.state.spec.sandRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
