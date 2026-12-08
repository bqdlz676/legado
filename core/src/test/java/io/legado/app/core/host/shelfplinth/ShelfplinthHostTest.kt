package io.legado.app.core.host.shelfplinth

import io.legado.app.core.host.shelfplinth.ShelfplinthEvent
import io.legado.app.core.host.shelfplinth.ShelfplinthHost
import io.legado.app.core.host.shelfplinth.ShelfplinthMark
import io.legado.app.core.host.shelfplinth.ShelfplinthStage
import io.legado.app.core.host.shelfplinth.ShelfplinthStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架踢脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfplinthHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfplinthHost()
        assertEquals(ShelfplinthStage.Empty, h.stage)
        assertEquals(0f, h.state.dampMargin, 1e-4f)
        assertFalse(h.state.snugAgainstWall)
    }

    @Test
    fun `set height and gap yields ready margin zero five`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertEquals(ShelfplinthStage.Ready, h.stage)
        assertEquals(0.5f, h.state.dampMargin, 1e-4f)
        assertFalse(h.state.snugAgainstWall)
    }

    @Test
    fun `margin caps at one`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(0f))
        assertEquals(1.0f, h.state.dampMargin, 1e-4f)
        assertFalse(h.state.snugAgainstWall)
    }

    @Test
    fun `height below min and above max are clamped and degraded`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(-5f))
        assertEquals(0f, h.state.spec.plinthHeightMm, 1e-4f)
        h.dispatch(ShelfplinthEvent.SetHeight(151f))
        assertEquals(150f, h.state.spec.plinthHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfplinthStage.Degraded, h.stage)
    }

    @Test
    fun `gap below min and above max are clamped and degraded`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(-1f))
        assertEquals(0f, h.state.spec.wallGapMm, 1e-4f)
        h.dispatch(ShelfplinthEvent.SetGap(61f))
        assertEquals(60f, h.state.spec.wallGapMm, 1e-4f)
        // 首条 -1 归一到 0 撞初始 wallGapMm=0，规格相同走幂等早退不计 clamp；仅 61→60 计 1。
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfplinthStage.Degraded, h.stage)
    }

    @Test
    fun `low margin snug against wall and degrades`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(0f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertTrue(h.state.snugAgainstWall)
        assertEquals(1, h.stats.snugAgainstWallCount)
        assertEquals(ShelfplinthMark.SNUG_AGAINST_WALL, h.lastMark)
        assertEquals(ShelfplinthStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing gap after snug does not double count`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(0f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertEquals(1, h.stats.snugAgainstWallCount)
        // 同态再发离墙距：贴墙仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfplinthEvent.SetGap(50f))
        assertTrue(h.state.snugAgainstWall)
        assertEquals(1, h.stats.snugAgainstWallCount)
    }

    @Test
    fun `snug boundary excludes exactly zero three margin`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(90f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertEquals(0.3f, h.state.dampMargin, 1e-3f)
        assertFalse(h.state.snugAgainstWall)
    }

    @Test
    fun `repeated identical height is idempotent`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfplinthMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical gap is idempotent`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfplinthMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting gap before height stays empty`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertEquals(ShelfplinthStage.Empty, h.stage)
        assertEquals(60f, h.state.spec.wallGapMm, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        h.dispatch(ShelfplinthEvent.Reset)
        assertEquals(ShelfplinthStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfplinthStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfplinthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetGap(Float.NaN))
        assertEquals(ShelfplinthStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(151f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfplinthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：踢脚高等于下限 0mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(0f))
        assertEquals(0f, h.state.spec.plinthHeightMm, 1e-4f)
        assertEquals(ShelfplinthMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：离墙距等于上限 60mm 不钳制，回读离墙距，不计 clamped。
    @Test
    fun `gap equal upper bound clamps neither`() {
        val h = ShelfplinthHost()
        h.dispatch(ShelfplinthEvent.SetHeight(150f))
        h.dispatch(ShelfplinthEvent.SetGap(60f))
        assertEquals(60f, h.state.spec.wallGapMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
