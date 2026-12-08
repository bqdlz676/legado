package io.legado.app.core.host.shelfpedestal

import io.legado.app.core.host.shelfpedestal.ShelfpedestalEvent
import io.legado.app.core.host.shelfpedestal.ShelfpedestalHost
import io.legado.app.core.host.shelfpedestal.ShelfpedestalMark
import io.legado.app.core.host.shelfpedestal.ShelfpedestalStage
import io.legado.app.core.host.shelfpedestal.ShelfpedestalStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpedestalHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfpedestalHost()
        assertEquals(ShelfpedestalStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 1e-4f)
        assertFalse(h.state.anchorWall)
    }

    @Test
    fun `set base and weight yields ready stability zero five`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        assertEquals(ShelfpedestalStage.Ready, h.stage)
        assertEquals(0.5f, h.state.stability, 1e-4f)
        assertFalse(h.state.anchorWall)
    }

    @Test
    fun `stability caps at one`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(300f))
        h.dispatch(ShelfpedestalEvent.SetWeight(0f))
        assertEquals(1.0f, h.state.stability, 1e-4f)
        assertFalse(h.state.anchorWall)
    }

    @Test
    fun `base below min and above max are clamped and degraded`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(-5f))
        assertEquals(40f, h.state.spec.baseHeightMm, 1e-4f)
        h.dispatch(ShelfpedestalEvent.SetBase(301f))
        assertEquals(300f, h.state.spec.baseHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfpedestalStage.Degraded, h.stage)
    }

    @Test
    fun `weight below min and above max are clamped and degraded`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        h.dispatch(ShelfpedestalEvent.SetWeight(-1f))
        assertEquals(0f, h.state.spec.totalWeightKg, 1e-4f)
        h.dispatch(ShelfpedestalEvent.SetWeight(201f))
        assertEquals(200f, h.state.spec.totalWeightKg, 1e-4f)
        // 首次 -1 钳到下限 0，撞上初始总重 0，按主件幂等口径早退不计 clamp；仅第二次 201 计一次。
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfpedestalStage.Degraded, h.stage)
    }

    @Test
    fun `low stability anchors wall and degrades`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(40f))
        h.dispatch(ShelfpedestalEvent.SetWeight(200f))
        assertTrue(h.state.anchorWall)
        assertEquals(1, h.stats.anchorWallCount)
        assertEquals(ShelfpedestalMark.ANCHOR_WALL, h.lastMark)
        assertEquals(ShelfpedestalStage.Degraded, h.stage)
    }

    @Test
    fun `second base dispatch does not double count anchor wall`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(40f))
        h.dispatch(ShelfpedestalEvent.SetWeight(200f))
        assertEquals(1, h.stats.anchorWallCount)
        h.dispatch(ShelfpedestalEvent.SetBase(60f))
        assertEquals(1, h.stats.anchorWallCount)
    }

    @Test
    fun `anchor boundary excludes exactly zero four five stability`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(300f))
        h.dispatch(ShelfpedestalEvent.SetWeight(183.333f))
        assertEquals(0.45f, h.state.stability, 1e-3f)
        assertFalse(h.state.anchorWall)
    }

    @Test
    fun `repeated identical base is idempotent`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfpedestalMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical weight is idempotent`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfpedestalMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting weight before base stays empty`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        assertEquals(ShelfpedestalStage.Empty, h.stage)
        assertEquals(100f, h.state.spec.totalWeightKg, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        h.dispatch(ShelfpedestalEvent.Reset)
        assertEquals(ShelfpedestalStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite base enters failed and later events are rejected`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfpedestalStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpedestalMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite weight enters failed`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetWeight(Float.NaN))
        assertEquals(ShelfpedestalStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(301f))
        h.dispatch(ShelfpedestalEvent.SetWeight(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfpedestalStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：基座高等于下限 40mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `base equal lower bound clamps neither`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(40f))
        assertEquals(40f, h.state.spec.baseHeightMm, 1e-4f)
        assertEquals(ShelfpedestalMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：总重等于上限 200kg 不钳制，回读总重，不计 clamped。
    @Test
    fun `weight equal upper bound clamps neither`() {
        val h = ShelfpedestalHost()
        h.dispatch(ShelfpedestalEvent.SetBase(150f))
        h.dispatch(ShelfpedestalEvent.SetWeight(200f))
        assertEquals(200f, h.state.spec.totalWeightKg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
