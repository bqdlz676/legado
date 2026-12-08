package io.legado.app.core.host.springmotion

import io.legado.app.core.host.springmotion.SpringMotionEvent
import io.legado.app.core.host.springmotion.SpringMotionHost
import io.legado.app.core.host.springmotion.SpringMotionMark
import io.legado.app.core.host.springmotion.SpringMotionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 弹簧动效状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 帧间隔用固定毫秒，不读系统时钟；积分结果不依赖线性缓动。
 */
class SpringMotionHostTest {

    @Test
    fun `fresh host starts empty with default silk spec`() {
        val h = SpringMotionHost()
        assertEquals(SpringMotionStage.Empty, h.stage)
        assertEquals(SpringSpec.DEFAULT_STIFFNESS, h.state.spec.stiffness, 0.0001f)
        assertEquals(SpringSpec.DEFAULT_DAMPING, h.state.spec.damping, 0.0001f)
        assertEquals(SpringSpec.DEFAULT_MASS, h.state.spec.mass, 0.0001f)
        assertFalse(h.state.settled)
    }

    @Test
    fun `configure in range keeps plain and ready`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.Configure(SpringSpec(120f, 18f, 1.0f)))
        assertEquals(SpringMotionStage.Ready, h.stage)
        assertEquals(SpringMotionMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `stiffness below lower bound is clamped`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.Configure(SpringSpec(5f, 22f, 1.0f)))
        assertEquals(SpringSpec.STIFFNESS_MIN, h.state.spec.stiffness)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SpringMotionStage.Degraded, h.stage)
    }

    @Test
    fun `stiffness above upper bound is clamped`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.Configure(SpringSpec(900f, 22f, 1.0f)))
        assertEquals(SpringSpec.STIFFNESS_MAX, h.state.spec.stiffness)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `damping below lower bound is clamped`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.Configure(SpringSpec(180f, 0.5f, 1.0f)))
        assertEquals(SpringSpec.DAMPING_MIN, h.state.spec.damping)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `mass above upper bound is clamped`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.Configure(SpringSpec(180f, 22f, 9.0f)))
        assertEquals(SpringSpec.MASS_MAX, h.state.spec.mass)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `step with non positive dt is rejected`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(10f))
        val before = h.state.position
        h.dispatch(SpringMotionEvent.Step(0f))
        h.dispatch(SpringMotionEvent.Step(-16f))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(before, h.state.position, 0.0001f)
    }

    @Test
    fun `step pulls position toward target`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(100f))
        h.dispatch(SpringMotionEvent.Step(16f))
        assertTrue(h.state.position > 0f)
        assertTrue(h.state.position < 100f)
    }

    @Test
    fun `motion settles onto target and zeroes velocity`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(100f))
        var guard = 0
        while (!h.state.settled && guard < 500) {
            h.dispatch(SpringMotionEvent.Step(16f))
            guard += 1
        }
        assertTrue(h.state.settled)
        assertEquals(100f, h.state.position, 0.0001f)
        assertEquals(0f, h.state.velocity, 0.0001f)
        assertEquals(1, h.stats.settledCount)
    }

    @Test
    fun `retarget keeps current position and velocity instead of zeroing`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(100f))
        h.dispatch(SpringMotionEvent.Step(16f))
        val keptPosition = h.state.position
        val keptVelocity = h.state.velocity
        h.dispatch(SpringMotionEvent.To(40f))
        assertEquals(keptPosition, h.state.position, 0.0001f)
        assertEquals(keptVelocity, h.state.velocity, 0.0001f)
        assertEquals(1, h.stats.retargetCount)
        assertEquals(SpringMotionMark.RETARGET, h.lastMark)
    }

    @Test
    fun `snap freezes at current target without integration`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(77f))
        h.dispatch(SpringMotionEvent.Snap)
        assertEquals(77f, h.state.position, 0.0001f)
        assertEquals(0f, h.state.velocity, 0.0001f)
        assertTrue(h.state.settled)
    }

    @Test
    fun `reset returns to empty defaults`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(50f))
        h.dispatch(SpringMotionEvent.Step(16f))
        h.dispatch(SpringMotionEvent.Reset)
        assertEquals(SpringMotionStage.Empty, h.stage)
        assertEquals(0f, h.state.position, 0.0001f)
        assertEquals(0f, h.state.velocity, 0.0001f)
        assertEquals(0f, h.state.to, 0.0001f)
    }

    @Test
    fun `positiveInf target enters failed without polluting snapshot`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(Float.POSITIVE_INFINITY))
        assertEquals(SpringMotionStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.position.isFinite())
        assertTrue(h.state.velocity.isFinite())
        assertFalse(h.state.position.isNaN())
        assertFalse(h.state.velocity.isNaN())
    }

    @Test
    fun `negativeInf step rejected keeps position finite`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(10f))
        h.dispatch(SpringMotionEvent.Step(Float.NEGATIVE_INFINITY))
        assertEquals(SpringMotionStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(SpringMotionMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.position.isFinite())
        assertFalse(h.state.position.isNaN())
    }

    @Test
    fun `non finite target enters failed`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(Float.NaN))
        assertEquals(SpringMotionStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = SpringMotionHost()
        h.dispatch(SpringMotionEvent.To(10f))
        h.dispatch(SpringMotionEvent.Step(16f))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["retargetCount"])
    }
}
