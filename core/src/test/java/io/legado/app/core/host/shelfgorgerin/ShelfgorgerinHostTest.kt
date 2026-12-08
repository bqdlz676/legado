package io.legado.app.core.host.shelfgorgerin

import io.legado.app.core.host.shelfgorgerin.GorgerinSpec
import io.legado.app.core.host.shelfgorgerin.ShelfgorgerinEvent
import io.legado.app.core.host.shelfgorgerin.ShelfgorgerinHost
import io.legado.app.core.host.shelfgorgerin.ShelfgorgerinMark
import io.legado.app.core.host.shelfgorgerin.ShelfgorgerinStage
import io.legado.app.core.host.shelfgorgerin.ShelfgorgerinStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱颈带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfgorgerinHostTest {

    @Test
    fun `fresh host starts empty with zero support and no pinching`() {
        val h = ShelfgorgerinHost()
        assertEquals(ShelfgorgerinStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 1e-4f)
        assertFalse(h.state.pinched)
        assertEquals(1f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(0f, h.state.spec.neckRatio, 1e-4f)
    }

    @Test
    fun `set height seeds condition and lands ready`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        assertEquals(ShelfgorgerinStage.Ready, h.stage)
        assertEquals(30f, h.state.spec.bandHeightMm, 1e-4f)
    }

    @Test
    fun `neck blends into support`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.5f))
        assertEquals(0.5f, h.state.support, 1e-4f)
    }

    @Test
    fun `height out of range clamps to bounds`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(-5f))
        assertEquals(1f, h.state.spec.bandHeightMm, 1e-4f)
        h.dispatch(ShelfgorgerinEvent.SetHeight(100f))
        assertEquals(60f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfgorgerinMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `neck out of range clamps to bounds`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(-1f))
        assertEquals(0f, h.state.spec.neckRatio, 1e-4f)
        h.dispatch(ShelfgorgerinEvent.SetNeck(2f))
        assertEquals(1f, h.state.spec.neckRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high neck flags pinched and degrades`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.9f))
        assertTrue(h.state.pinched)
        assertEquals(1, h.stats.pinchedCount)
        assertEquals(ShelfgorgerinMark.PINCHED, h.lastMark)
        assertEquals(ShelfgorgerinStage.Degraded, h.stage)
    }

    @Test
    fun `set neck before height is rejected and stays empty`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.5f))
        assertEquals(ShelfgorgerinStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfgorgerinMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.neckRatio, 1e-4f)
    }

    @Test
    fun `repeating same height and neck is idempotent`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.5f))
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.5f))
        // 旧 was 为旧主件行为，当前实现已修正：两条重复事件各命中幂等（主件 ShelfgorgerinHost.kt:134-137、176-179），idempotentCount=2。
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfgorgerinMark.IDEMPOTENT, h.lastMark)
        assertEquals(30f, h.state.spec.bandHeightMm, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped height still counts clamped not idempotent`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(-5f))
        h.dispatch(ShelfgorgerinEvent.SetHeight(-5f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `neck exactly eighty five hundredths does not pinch`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.85f))
        assertFalse(h.state.pinched)
        assertEquals(0, h.stats.pinchedCount)
    }

    @Test
    fun `neck just above eighty five hundredths pinches`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.86f))
        assertTrue(h.state.pinched)
    }

    @Test
    fun `max terms reach full support`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(60f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(1f))
        assertEquals(1f, h.state.support, 1e-4f)
        assertTrue(h.state.pinched)
    }

    @Test
    fun `min terms keep minimal support`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(1f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0f))
        assertEquals(1f / 60f * 0.55f, h.state.support, 1e-4f)
        assertFalse(h.state.pinched)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(0.9f))
        h.dispatch(ShelfgorgerinEvent.Reset)
        assertEquals(ShelfgorgerinStage.Empty, h.stage)
        assertFalse(h.state.pinched)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(-5f))
        h.dispatch(ShelfgorgerinEvent.SetHeight(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfgorgerinStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(GorgerinSpec(1f, 0f), h.state.spec)
    }

    @Test
    fun `non-finite height lands failed and later events are rejected`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfgorgerinStage.Failed, h.stage)
        assertEquals(ShelfgorgerinMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(ShelfgorgerinEvent.SetHeight(0.5f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non-finite neck lands failed`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(Float.NaN))
        assertEquals(ShelfgorgerinStage.Failed, h.stage)
        assertEquals(ShelfgorgerinMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
    }

    @Test
    fun `clamped neck to upper bound still pinches`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(2f))
        assertEquals(1f, h.state.spec.neckRatio, 1e-4f)
        assertTrue(h.state.pinched)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.pinchedCount)
    }

    // 主路径：带高等于下限 1mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(1f))
        assertEquals(1f, h.state.spec.bandHeightMm, 1e-4f)
        assertEquals(ShelfgorgerinMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：收颈比等于上限 1 不钳制，不计 clamped。
    @Test
    fun `neck equal upper bound clamps neither`() {
        val h = ShelfgorgerinHost()
        h.dispatch(ShelfgorgerinEvent.SetHeight(30f))
        h.dispatch(ShelfgorgerinEvent.SetNeck(1f))
        assertEquals(1f, h.state.spec.neckRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
