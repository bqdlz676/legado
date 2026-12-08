package io.legado.app.core.host.shelfkeystone

import io.legado.app.core.host.shelfkeystone.ShelfkeystoneEvent
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneHost
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneMark
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneStage
import io.legado.app.core.host.shelfkeystone.ShelfkeystoneStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拱顶石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfkeystoneHostTest {

    @Test
    fun `fresh host starts empty with zero stress and no slip`() {
        val h = ShelfkeystoneHost()
        assertEquals(ShelfkeystoneStage.Empty, h.stage)
        assertEquals(0f, h.state.stressFit, 1e-4f)
        assertFalse(h.state.slipped)
    }

    @Test
    fun `set count seeds condition and leaves host non empty`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        assertTrue(h.stage != ShelfkeystoneStage.Empty)
        assertEquals(6, h.state.spec.stoneCount)
    }

    @Test
    fun `compliant spec reaches ready stage`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.7f))
        assertEquals(ShelfkeystoneStage.Ready, h.stage)
        assertFalse(h.state.slipped)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stress blends count and fit parts`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(5))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.5f))
        // 5/9×0.5 + 0.5×0.5 ≈ 0.2778 + 0.25 = 0.5278。
        assertEquals(0.5278f, h.state.stressFit, 1e-3f)
    }

    @Test
    fun `count below minimum clamps to one and counts clamped`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(0))
        assertEquals(1, h.state.spec.stoneCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfkeystoneMark.CLAMPED, h.lastMark)
        assertEquals(ShelfkeystoneStage.Degraded, h.stage)
    }

    @Test
    fun `count above maximum clamps to nine`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(40))
        assertEquals(9, h.state.spec.stoneCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `fit below minimum clamps to zero`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(-0.2f))
        assertEquals(0f, h.state.spec.wedgeFit, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfkeystoneMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `fit above maximum clamps to one`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(1.4f))
        assertEquals(1f, h.state.spec.wedgeFit, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `fit below gate is flagged slipped`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.3f))
        assertTrue(h.state.slipped)
        assertEquals(1, h.stats.slippedCount)
        assertEquals(ShelfkeystoneMark.SLIPPED, h.lastMark)
        assertEquals(ShelfkeystoneStage.Degraded, h.stage)
    }

    @Test
    fun `fit exactly thirty five hundredths does not slip`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.35f))
        assertFalse(h.state.slipped)
        assertEquals(0, h.stats.slippedCount)
    }

    @Test
    fun `fit just below gate slips`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.34f))
        assertTrue(h.state.slipped)
    }

    @Test
    fun `repeating same count and fit is idempotent`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.7f))
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.7f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfkeystoneMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `fit before count is rejected and stays empty`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetFit(0.7f))
        assertEquals(ShelfkeystoneStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfkeystoneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite fit enters failed and later events are rejected`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(Float.NaN))
        assertEquals(ShelfkeystoneStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfkeystoneEvent.SetFit(0.7f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfkeystoneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite fit enters failed`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetFit(Float.POSITIVE_INFINITY))
        assertEquals(ShelfkeystoneStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.7f))
        h.dispatch(ShelfkeystoneEvent.Reset)
        assertEquals(ShelfkeystoneStage.Empty, h.stage)
        assertEquals(0f, h.state.stressFit, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(40))
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        assertEquals(ShelfkeystoneStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(0))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.3f))
        h.dispatch(ShelfkeystoneEvent.SetFit(0.3f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["slippedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfkeystoneStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：石数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `count equal lower bound clamps neither`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(1))
        assertEquals(1, h.state.spec.stoneCount)
        assertEquals(ShelfkeystoneMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：嵌紧度等于上限 1 不钳制，不计 clamped。
    @Test
    fun `fit equal upper bound clamps neither`() {
        val h = ShelfkeystoneHost()
        h.dispatch(ShelfkeystoneEvent.SetCount(6))
        h.dispatch(ShelfkeystoneEvent.SetFit(1f))
        assertEquals(1f, h.state.spec.wedgeFit, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
