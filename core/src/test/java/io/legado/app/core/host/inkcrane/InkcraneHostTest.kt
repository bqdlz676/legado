package io.legado.app.core.host.inkcrane

import io.legado.app.core.host.inkcrane.InkcraneEvent
import io.legado.app.core.host.inkcrane.InkcraneHost
import io.legado.app.core.host.inkcrane.InkcraneMark
import io.legado.app.core.host.inkcrane.InkcraneStage
import io.legado.app.core.host.inkcrane.InkcraneStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨鹤状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcraneHostTest {

    @Test
    fun `fresh host starts empty with zero elegance and no distortion`() {
        val h = InkcraneHost()
        assertEquals(InkcraneStage.Empty, h.stage)
        assertEquals(0f, h.state.elegance, 1e-4f)
        assertFalse(h.state.distorted)
    }

    @Test
    fun `set neck seeds condition and leaves host non empty`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        assertTrue(h.stage != InkcraneStage.Empty)
        assertEquals(50f, h.state.spec.neckAngleDeg, 1e-4f)
    }

    @Test
    fun `upright neck and half ink density compute point eight elegance without distortion`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(0.5f))
        // 颈角项 1×0.6 + 墨浓项 0.5×0.4 = 0.8，不判走形。
        assertEquals(0.8f, h.state.elegance, 1e-4f)
        assertFalse(h.state.distorted)
        assertEquals(InkcraneStage.Ready, h.stage)
    }

    @Test
    fun `drooped neck and heavy ink yield zero elegance and distortion`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(0f))
        h.dispatch(InkcraneEvent.SetDensity(1f))
        // 颈角项 0×0.6 + 墨浓项 0×0.4 = 0.0，低于 0.3 判走形。
        assertEquals(0f, h.state.elegance, 1e-4f)
        assertTrue(h.state.distorted)
        assertEquals(1, h.stats.distortedCount)
        assertEquals(InkcraneMark.DISTORTED, h.lastMark)
        assertEquals(InkcraneStage.Degraded, h.stage)
    }

    @Test
    fun `elegance exactly point three does not distort but below does`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(25f))
        h.dispatch(InkcraneEvent.SetDensity(1f))
        // (1 - 25/50)×0.6 = 0.3，严格小于才判走形。
        assertFalse(h.state.distorted)
        assertEquals(0.3f, h.state.elegance, 1e-4f)
        h.dispatch(InkcraneEvent.SetNeck(15f))
        assertTrue(h.state.distorted)
        assertEquals(0.18f, h.state.elegance, 1e-4f)
    }

    @Test
    fun `neck below zero clamps to zero and counts clamped`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(-10f))
        assertEquals(0f, h.state.spec.neckAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcraneMark.CLAMPED, h.lastMark)
        assertEquals(InkcraneStage.Degraded, h.stage)
    }

    @Test
    fun `neck above ninety clamps to ninety`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(120f))
        assertEquals(90f, h.state.spec.neckAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `density below zero clamps to zero`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(-0.2f))
        assertEquals(0f, h.state.spec.inkDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcraneMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `density above one clamps to one`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(1.5f))
        assertEquals(1f, h.state.spec.inkDensity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same neck and density is idempotent`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(0.5f))
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkcraneMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.8f, h.state.elegance, 1e-4f)
    }

    @Test
    fun `density before neck is rejected and stays empty`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetDensity(0.5f))
        assertEquals(InkcraneStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcraneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite neck enters failed and later events are rejected`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(Float.POSITIVE_INFINITY))
        assertEquals(InkcraneStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcraneEvent.SetDensity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcraneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(0.5f))
        h.dispatch(InkcraneEvent.Reset)
        assertEquals(InkcraneStage.Empty, h.stage)
        assertEquals(0f, h.state.elegance, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(-10f))
        h.dispatch(InkcraneEvent.SetNeck(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkcraneStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `non finite density enters failed and later events are rejected`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(50f))
        h.dispatch(InkcraneEvent.SetDensity(Float.POSITIVE_INFINITY))
        assertEquals(InkcraneStage.Failed, h.stage)
        val reason = requireNotNull(h.reason) { "non finite density 用例应产出 reason" }
        assertTrue(reason.contains("墨浓"))
        h.dispatch(InkcraneEvent.SetNeck(50f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcraneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `failed reason names neck field`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(Float.NaN))
        assertTrue(h.reason!!.contains("颈角"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcraneHost()
        h.dispatch(InkcraneEvent.SetNeck(Float.POSITIVE_INFINITY))
        h.dispatch(InkcraneEvent.Reset)
        assertEquals(InkcraneStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcraneMark.PLAIN, h.lastMark)
    }
}
