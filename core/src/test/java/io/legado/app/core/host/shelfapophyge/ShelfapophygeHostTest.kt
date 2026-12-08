package io.legado.app.core.host.shelfapophyge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱脚起弧状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfapophygeHostTest {

    @Test
    fun `fresh host starts empty with zero cushion and no broken`() {
        val h = ShelfapophygeHost()
        assertEquals(ShelfapophygeStage.Empty, h.stage)
        assertEquals(0f, h.state.cushion, 1e-4f)
        assertFalse(h.state.broken)
        assertEquals(2f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(0f, h.state.spec.transitionRatio, 1e-4f)
    }

    @Test
    fun `set radius seeds condition and lands ready`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        assertEquals(ShelfapophygeStage.Ready, h.stage)
        assertEquals(10f, h.state.spec.radiusMm, 1e-4f)
    }

    @Test
    fun `standard radius and transition compute cushion without broken`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.5f))
        // 10/50×0.5 + 0.5×0.5 = 0.10 + 0.25 = 0.35，不判断弧。
        assertEquals(0.35f, h.state.cushion, 1e-3f)
        assertFalse(h.state.broken)
        assertEquals(ShelfapophygeStage.Ready, h.stage)
    }

    @Test
    fun `radius below two clamps to two and above fifty clamps to fifty`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(-1f))
        assertEquals(2f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfapophygeEvent.SetRadius(80f))
        assertEquals(50f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `transition below zero clamps to zero and above one clamps to one`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(-0.3f))
        assertEquals(0f, h.state.spec.transitionRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfapophygeEvent.SetTransition(1.6f))
        assertEquals(1f, h.state.spec.transitionRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low transition marks broken and degrades`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.05f))
        assertTrue(h.state.broken)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfapophygeMark.BROKEN, h.lastMark)
        assertEquals(ShelfapophygeStage.Degraded, h.stage)
    }

    @Test
    fun `transition exactly fifteen hundredths does not break`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.15f))
        // 严格小于 0.15 才判断弧，临界值 0.15 不判。
        assertFalse(h.state.broken)
    }

    @Test
    fun `transition fourteen hundredths breaks`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.14f))
        assertTrue(h.state.broken)
    }

    @Test
    fun `radius event reads back broken without double counting`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.05f))
        h.dispatch(ShelfapophygeEvent.SetRadius(12f))
        assertTrue(h.state.broken)
        // 旧 was 为旧主件行为，当前实现已修正：半径分支只回读 broken 标记、不重复累计断弧计数（主件 ShelfapophygeHost.kt:156-159），brokenCount=1。
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfapophygeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `cushion reaches one at largest radius and full transition`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(50f))
        h.dispatch(ShelfapophygeEvent.SetTransition(1f))
        assertEquals(1f, h.state.cushion, 1e-4f)
        assertTrue(h.state.cushion <= 1f)
    }

    @Test
    fun `cushion stays low at smallest radius and bare transition`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(2f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0f))
        assertEquals(0.02f, h.state.cushion, 1e-3f)
        assertTrue(h.state.cushion >= 0f)
    }

    @Test
    fun `repeating same radius and transition is idempotent`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.5f))
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfapophygeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.35f, h.state.cushion, 1e-3f)
    }

    @Test
    fun `set transition before radius is rejected and stays empty`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetTransition(0.5f))
        assertEquals(ShelfapophygeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfapophygeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan radius enters failed and later events are rejected`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(Float.NaN))
        assertEquals(ShelfapophygeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfapophygeEvent.SetTransition(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfapophygeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(ShelfapophygeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `nan transition enters failed`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(Float.NaN))
        assertEquals(ShelfapophygeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(0.5f))
        h.dispatch(ShelfapophygeEvent.Reset)
        assertEquals(ShelfapophygeStage.Empty, h.stage)
        assertEquals(0f, h.state.cushion, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(-1f))
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        assertEquals(ShelfapophygeStage.Degraded, h.stage)
        assertEquals(10f, h.state.spec.radiusMm, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(-1f))
        h.dispatch(ShelfapophygeEvent.SetRadius(-1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfapophygeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：起弧半径等于下限 2 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `radius equal lower bound clamps neither`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(2f))
        assertEquals(2f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(ShelfapophygeMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：过渡比等于上限 1 不钳制，不计 clamped。
    @Test
    fun `transition equal upper bound clamps neither`() {
        val h = ShelfapophygeHost()
        h.dispatch(ShelfapophygeEvent.SetRadius(10f))
        h.dispatch(ShelfapophygeEvent.SetTransition(1f))
        assertEquals(1f, h.state.spec.transitionRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
