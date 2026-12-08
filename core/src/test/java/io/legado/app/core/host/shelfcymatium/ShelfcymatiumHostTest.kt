package io.legado.app.core.host.shelfcymatium

import io.legado.app.core.host.shelfcymatium.ShelfcymatiumEvent
import io.legado.app.core.host.shelfcymatium.ShelfcymatiumHost
import io.legado.app.core.host.shelfcymatium.ShelfcymatiumMark
import io.legado.app.core.host.shelfcymatium.ShelfcymatiumStage
import io.legado.app.core.host.shelfcymatium.ShelfcymatiumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 反曲线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcymatiumHostTest {

    @Test
    fun `fresh host starts empty with zero wave and no fracture`() {
        val h = ShelfcymatiumHost()
        assertEquals(ShelfcymatiumStage.Empty, h.stage)
        assertEquals(0f, h.state.wave, 1e-4f)
        assertFalse(h.state.fractured)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        assertTrue(h.stage != ShelfcymatiumStage.Empty)
        assertEquals(30f, h.state.spec.ogeeHeightMm, 1e-4f)
    }

    @Test
    fun `full height and projection land ready without fracture`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(60f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(40f))
        // 60/60×0.6 + 40/40×0.4 = 0.6 + 0.4 = 1.0；挑檐 40×2 = 80 不小于弧背 60，不折损。
        assertEquals(1.0f, h.state.wave, 1e-4f)
        assertFalse(h.state.fractured)
        assertEquals(ShelfcymatiumStage.Ready, h.stage)
    }

    @Test
    fun `wave blends height and projection parts`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(20f))
        // 30/60×0.6 + 20/40×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.wave, 1e-4f)
    }

    @Test
    fun `height below four clamps to four and counts clamped`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(-10f))
        assertEquals(4f, h.state.spec.ogeeHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcymatiumMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcymatiumStage.Degraded, h.stage)
    }

    @Test
    fun `height above sixty clamps to sixty`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(70f))
        assertEquals(60f, h.state.spec.ogeeHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection below two clamps to two`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(0f))
        assertEquals(2f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcymatiumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `projection above forty clamps to forty`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(50f))
        assertEquals(40f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shallow projection relative to height is flagged fractured`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(5f))
        // 挑檐 5×2 = 10 < 弧背 30，判折损。
        assertTrue(h.state.fractured)
        assertEquals(1, h.stats.fracturedCount)
        assertEquals(ShelfcymatiumMark.FRACTURED, h.lastMark)
        assertEquals(ShelfcymatiumStage.Degraded, h.stage)
    }

    @Test
    fun `projection exactly twice height does not fracture`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(15f))
        // 挑檐 15×2 = 30，不满足严格小于 30，不判折损。
        assertFalse(h.state.fractured)
        assertEquals(0, h.stats.fracturedCount)
    }

    @Test
    fun `repeating same height and projection is idempotent`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(20f))
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcymatiumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.wave, 1e-4f)
    }

    @Test
    fun `projection before height is rejected and stays empty`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetProjection(20f))
        assertEquals(ShelfcymatiumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcymatiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(Float.NaN))
        assertEquals(ShelfcymatiumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcymatiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite height enters failed`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfcymatiumStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite projection enters failed and later events are rejected`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetProjection(Float.NaN))
        assertEquals(ShelfcymatiumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcymatiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(20f))
        h.dispatch(ShelfcymatiumEvent.Reset)
        assertEquals(ShelfcymatiumStage.Empty, h.stage)
        assertEquals(0f, h.state.wave, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(70f))
        h.dispatch(ShelfcymatiumEvent.SetHeight(30f))
        assertEquals(ShelfcymatiumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(70f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(5f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["fracturedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcymatiumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：弧背高等于下限 4mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(4f))
        assertEquals(4f, h.state.spec.ogeeHeightMm, 1e-4f)
        assertEquals(ShelfcymatiumMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：挑檐量等于上限 40mm 不钳制，不计 clamped。
    @Test
    fun `projection equal upper bound clamps neither`() {
        val h = ShelfcymatiumHost()
        h.dispatch(ShelfcymatiumEvent.SetHeight(60f))
        h.dispatch(ShelfcymatiumEvent.SetProjection(40f))
        assertEquals(40f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
