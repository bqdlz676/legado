package io.legado.app.core.host.shelffillet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架圆角线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelffilletHostTest {

    @Test
    fun `fresh host starts empty with zero softness and no delamination`() {
        val h = ShelffilletHost()
        assertEquals(ShelffilletStage.Empty, h.stage)
        assertEquals(0f, h.state.softness, 1e-4f)
        assertFalse(h.state.delaminated)
    }

    @Test
    fun `set radius seeds condition and lands ready`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        assertEquals(ShelffilletStage.Ready, h.stage)
        assertEquals(15f, h.state.spec.radiusMm, 1e-4f)
    }

    @Test
    fun `standard radius and angle compute half softness without delamination`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(45))
        // 15/30×0.6 + 45/90×0.4 = 0.3 + 0.2 = 0.5，角数 45 不判脱层。
        assertEquals(0.5f, h.state.softness, 1e-4f)
        assertFalse(h.state.delaminated)
        assertEquals(ShelffilletStage.Ready, h.stage)
    }

    @Test
    fun `radius below one clamps to one and counts clamped`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(0.2f))
        assertEquals(1f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelffilletMark.CLAMPED, h.lastMark)
        assertEquals(ShelffilletStage.Degraded, h.stage)
    }

    @Test
    fun `radius above thirty clamps to thirty`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(48f))
        assertEquals(30f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `angle below ten clamps to ten and above ninety clamps to ninety`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(4))
        assertEquals(10, h.state.spec.transitionAngleDeg)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelffilletEvent.SetAngle(120))
        assertEquals(90, h.state.spec.transitionAngleDeg)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `angle below twenty five marks delaminated and degrades`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(24))
        assertTrue(h.state.delaminated)
        assertEquals(1, h.stats.delaminatedCount)
        assertEquals(ShelffilletMark.DELAMINATED, h.lastMark)
        assertEquals(ShelffilletStage.Degraded, h.stage)
    }

    @Test
    fun `angle exactly twenty five does not delaminate`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(25))
        assertFalse(h.state.delaminated)
        assertEquals(ShelffilletMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max radius and angle yield full softness`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(30f))
        h.dispatch(ShelffilletEvent.SetAngle(90))
        assertEquals(1f, h.state.softness, 1e-4f)
        assertFalse(h.state.delaminated)
    }

    @Test
    fun `repeating same radius and angle is idempotent`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(45))
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(45))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelffilletMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.softness, 1e-4f)
    }

    @Test
    fun `set angle before radius is rejected and stays empty`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetAngle(45))
        assertEquals(ShelffilletStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffilletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite radius enters failed and later events are rejected`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(Float.NaN))
        assertEquals(ShelffilletStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelffilletEvent.SetAngle(45))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelffilletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(15f))
        h.dispatch(ShelffilletEvent.SetAngle(45))
        h.dispatch(ShelffilletEvent.Reset)
        assertEquals(ShelffilletStage.Empty, h.stage)
        assertEquals(0f, h.state.softness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelffilletHost()
        h.dispatch(ShelffilletEvent.SetRadius(0.2f))
        h.dispatch(ShelffilletEvent.SetRadius(0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelffilletStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
