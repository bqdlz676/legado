package io.legado.app.core.host.shelfpalmette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架棕叶饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpalmetteHostTest {

    @Test
    fun `fresh host starts empty with zero radiance and no fold`() {
        val h = ShelfpalmetteHost()
        assertEquals(ShelfpalmetteStage.Empty, h.stage)
        assertEquals(0f, h.state.radiance, 1e-4f)
        assertFalse(h.state.folded)
    }

    @Test
    fun `set leaves seeds condition and lands ready`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        assertEquals(ShelfpalmetteStage.Ready, h.stage)
        assertEquals(9, h.state.spec.leafCount)
    }

    @Test
    fun `standard leaves and spread compute radiance without fold`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(105f))
        // 9/15×0.5 + 105/180×0.5 = 0.30 + 0.29167 = 0.59167，不判折瓣。
        assertEquals(0.59167f, h.state.radiance, 1e-4f)
        assertFalse(h.state.folded)
        assertEquals(ShelfpalmetteStage.Ready, h.stage)
    }

    @Test
    fun `leaves below three clamps to three and above fifteen clamps to fifteen`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(-10))
        assertEquals(3, h.state.spec.leafCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfpalmetteMark.CLAMPED, h.lastMark)
        assertEquals(ShelfpalmetteStage.Degraded, h.stage)
        h.dispatch(ShelfpalmetteEvent.SetLeaves(80))
        assertEquals(15, h.state.spec.leafCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `spread below thirty clamps to thirty and above one eighty clamps to one eighty`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(-20f))
        assertEquals(30f, h.state.spec.spreadDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfpalmetteEvent.SetSpread(200f))
        assertEquals(180f, h.state.spec.spreadDeg, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `leaves below five marks folded and degrades`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(4))
        assertTrue(h.state.folded)
        assertEquals(1, h.stats.foldedCount)
        assertEquals(ShelfpalmetteMark.FOLDED, h.lastMark)
        assertEquals(ShelfpalmetteStage.Degraded, h.stage)
    }

    @Test
    fun `leaves exactly five does not fold`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(5))
        assertFalse(h.state.folded)
        assertEquals(ShelfpalmetteMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max leaves and full spread yield full radiance`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(15))
        h.dispatch(ShelfpalmetteEvent.SetSpread(180f))
        assertEquals(1f, h.state.radiance, 1e-4f)
        assertFalse(h.state.folded)
    }

    @Test
    fun `min leaves and narrow spread yield low radiance`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(3))
        h.dispatch(ShelfpalmetteEvent.SetSpread(30f))
        // 3/15×0.5 + 30/180×0.5 = 0.10 + 0.08333 = 0.18333。
        assertEquals(0.18333f, h.state.radiance, 1e-4f)
    }

    @Test
    fun `repeating same leaves and spread is idempotent`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(105f))
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(105f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfpalmetteMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.59167f, h.state.radiance, 1e-4f)
    }

    @Test
    fun `set spread before leaves is rejected and stays empty`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetSpread(105f))
        assertEquals(ShelfpalmetteStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpalmetteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite spread enters failed and later events are rejected`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(Float.NaN))
        assertEquals(ShelfpalmetteStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpalmetteMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(105f))
        h.dispatch(ShelfpalmetteEvent.Reset)
        assertEquals(ShelfpalmetteStage.Empty, h.stage)
        assertEquals(0f, h.state.radiance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(-10))
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfpalmetteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：叶瓣数等于下限 3 不钳制，回读规格值，不计 clamped（折瓣标记按在册闸门方向，不与 PLAIN 绑定）。
    @Test
    fun `leaves equal lower bound clamps neither`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(3))
        assertEquals(3, h.state.spec.leafCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：展开角等于上限 180° 不钳制，回读展开角，不计 clamped。
    @Test
    fun `spread equal upper bound clamps neither`() {
        val h = ShelfpalmetteHost()
        h.dispatch(ShelfpalmetteEvent.SetLeaves(9))
        h.dispatch(ShelfpalmetteEvent.SetSpread(180f))
        assertEquals(180f, h.state.spec.spreadDeg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
