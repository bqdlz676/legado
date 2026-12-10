package io.legado.app.core.host.shelfpost

import io.legado.app.core.host.shelfpost.ShelfpostEvent
import io.legado.app.core.host.shelfpost.ShelfpostHost
import io.legado.app.core.host.shelfpost.ShelfpostMark
import io.legado.app.core.host.shelfpost.ShelfpostStage
import io.legado.app.core.host.shelfpost.ShelfpostStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架侧柱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpostHostTest {

    @Test
    fun `fresh host starts empty with zero stability`() {
        val h = ShelfpostHost()
        assertEquals(ShelfpostStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 0.0001f)
        assertFalse(h.state.needsBrace)
    }

    @Test
    fun `moderate diameter and depth lands ready with computed stability`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(300f))
        assertEquals(ShelfpostStage.Ready, h.stage)
        assertEquals(0.5833f, h.state.stability, 0.0001f)
        assertFalse(h.state.needsBrace)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `diameter above one twenty clamps to max`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(900f))
        assertEquals(120f, h.state.spec.postDiameterMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfpostStage.Degraded, h.stage)
    }

    @Test
    fun `diameter below twenty clamps to min`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(10f))
        assertEquals(20f, h.state.spec.postDiameterMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above six hundred clamps to max`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(700f))
        assertEquals(600f, h.state.spec.sideDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below one fifty clamps to min`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(100f))
        assertEquals(150f, h.state.spec.sideDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slender post on deep side marks needs brace`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(20f))
        h.dispatch(ShelfpostEvent.SetDepth(600f))
        assertEquals(0.0833f, h.state.stability, 0.0001f)
        assertTrue(h.state.needsBrace)
        assertEquals(1, h.stats.needsBraceCount)
        assertEquals(ShelfpostStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing depth after brace does not double count`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(20f))
        h.dispatch(ShelfpostEvent.SetDepth(600f))
        assertEquals(1, h.stats.needsBraceCount)
        // 同态再发进深：加撑仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfpostEvent.SetDepth(520f))
        assertTrue(h.state.needsBrace)
        assertEquals(1, h.stats.needsBraceCount)
    }

    @Test
    fun `repeated diameter event is idempotent`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(300f))
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfpostMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated depth event is idempotent`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(300f))
        val before = h.stats.successCount
        h.dispatch(ShelfpostEvent.SetDepth(300f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfpostMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(300f))
        h.dispatch(ShelfpostEvent.Reset)
        assertEquals(ShelfpostStage.Empty, h.stage)
        assertEquals(0f, h.state.stability, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(900f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfpostStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `depth event before diameter is rejected`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDepth(300f))
        assertEquals(ShelfpostStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpostMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite diameter lands failed and rejected`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(Float.NaN))
        assertEquals(ShelfpostStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        assertEquals(ShelfpostStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stability just above threshold does not need brace`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(85f))
        h.dispatch(ShelfpostEvent.SetDepth(600f))
        assertEquals(0.3542f, h.state.stability, 0.0001f)
        assertFalse(h.state.needsBrace)
        assertEquals(0, h.stats.needsBraceCount)
    }

    @Test
    fun `stability just below threshold marks brace`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(83f))
        h.dispatch(ShelfpostEvent.SetDepth(600f))
        assertTrue(h.state.needsBrace)
        assertEquals(1, h.stats.needsBraceCount)
    }

    @Test
    fun `non finite depth lands failed`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(80f))
        h.dispatch(ShelfpostEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfpostStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    // 主路径：柱径等于下限 20mm 不钳制，回读规格值，标记 PLAIN，不计 clamped。
    @Test
    fun `diameter equal lower bound clamps neither`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(20f))
        assertEquals(20f, h.state.spec.postDiameterMm, 0.0001f)
        assertEquals(ShelfpostMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：进深等于上限 600mm 不钳制，回读进深，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelfpostHost()
        h.dispatch(ShelfpostEvent.SetDiameter(120f))
        h.dispatch(ShelfpostEvent.SetDepth(600f))
        assertEquals(600f, h.state.spec.sideDepthMm, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
    }
}
