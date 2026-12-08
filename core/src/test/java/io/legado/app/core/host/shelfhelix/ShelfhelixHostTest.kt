package io.legado.app.core.host.shelfhelix

import io.legado.app.core.host.shelfhelix.ShelfhelixEvent
import io.legado.app.core.host.shelfhelix.ShelfhelixHost
import io.legado.app.core.host.shelfhelix.ShelfhelixMark
import io.legado.app.core.host.shelfhelix.ShelfhelixStage
import io.legado.app.core.host.shelfhelix.ShelfhelixStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 涡卷饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfhelixHostTest {

    @Test
    fun `fresh host starts empty with zero density and no tangle`() {
        val h = ShelfhelixHost()
        assertEquals(ShelfhelixStage.Empty, h.stage)
        assertEquals(0f, h.state.coilDensity, 1e-4f)
        assertFalse(h.state.tangled)
    }

    @Test
    fun `set pitch seeds condition and leaves host non empty`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        assertTrue(h.stage != ShelfhelixStage.Empty)
        assertEquals(20f, h.state.spec.pitchMm, 1e-4f)
    }

    @Test
    fun `moderate pitch and turns land ready without tangle`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(6))
        // (1 − 20/40)×0.5 + 6/12×0.5 = 0.25 + 0.25 = 0.5，不判纠缠。
        assertEquals(0.5f, h.state.coilDensity, 1e-4f)
        assertFalse(h.state.tangled)
        assertEquals(ShelfhelixStage.Ready, h.stage)
    }

    @Test
    fun `density blends pitch and turn parts`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(30f))
        h.dispatch(ShelfhelixEvent.SetTurns(3))
        // (1 − 30/40)×0.5 + 3/12×0.5 = 0.125 + 0.125 = 0.25。
        assertEquals(0.25f, h.state.coilDensity, 1e-4f)
    }

    @Test
    fun `pitch below two clamps to two and counts clamped`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(-5f))
        assertEquals(2f, h.state.spec.pitchMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfhelixMark.CLAMPED, h.lastMark)
        assertEquals(ShelfhelixStage.Degraded, h.stage)
    }

    @Test
    fun `pitch above forty clamps to forty`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(60f))
        assertEquals(40f, h.state.spec.pitchMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `turns below one clamps to one`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(-3))
        assertEquals(1, h.state.spec.turnCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfhelixMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `turns above twelve clamps to twelve`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(20))
        assertEquals(12, h.state.spec.turnCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density over eighty five is flagged tangled`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(2f))
        h.dispatch(ShelfhelixEvent.SetTurns(12))
        assertTrue(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
        assertEquals(ShelfhelixMark.TANGLED, h.lastMark)
        assertEquals(ShelfhelixStage.Degraded, h.stage)
    }

    @Test
    fun `density exactly eighty five does not tangle`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(12f))
        h.dispatch(ShelfhelixEvent.SetTurns(12))
        assertFalse(h.state.tangled)
        assertEquals(0, h.stats.tangledCount)
    }

    @Test
    fun `density just over eighty five tangles`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(11f))
        h.dispatch(ShelfhelixEvent.SetTurns(12))
        assertTrue(h.state.tangled)
        assertEquals(1, h.stats.tangledCount)
    }

    @Test
    fun `repeating same pitch and turns is idempotent`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(6))
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfhelixMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.coilDensity, 1e-4f)
    }

    @Test
    fun `turns before pitch is rejected and stays empty`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetTurns(6))
        assertEquals(ShelfhelixStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhelixMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite pitch enters failed and later events are rejected`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetPitch(Float.NaN))
        assertEquals(ShelfhelixStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfhelixEvent.SetTurns(6))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfhelixMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite pitch enters failed`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(Float.POSITIVE_INFINITY))
        assertEquals(ShelfhelixStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(6))
        h.dispatch(ShelfhelixEvent.Reset)
        assertEquals(ShelfhelixStage.Empty, h.stage)
        assertEquals(0f, h.state.coilDensity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(60f))
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        assertEquals(ShelfhelixStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(60f))
        h.dispatch(ShelfhelixEvent.SetTurns(12))
        h.dispatch(ShelfhelixEvent.SetTurns(12))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfhelixStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：螺距等于下限 2mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `pitch equal lower bound clamps neither`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(2f))
        assertEquals(2f, h.state.spec.pitchMm, 1e-4f)
        assertEquals(ShelfhelixMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：卷数等于上限 12 卷不钳制，不计 clamped。
    @Test
    fun `turns equal upper bound clamps neither`() {
        val h = ShelfhelixHost()
        h.dispatch(ShelfhelixEvent.SetPitch(20f))
        h.dispatch(ShelfhelixEvent.SetTurns(12))
        assertEquals(12, h.state.spec.turnCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
