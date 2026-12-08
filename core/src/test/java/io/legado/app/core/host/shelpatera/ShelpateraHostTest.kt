package io.legado.app.core.host.shelpatera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架盘饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelpateraHostTest {

    @Test
    fun `fresh host starts empty with zero relief and no grime`() {
        val h = ShelpateraHost()
        assertEquals(ShelpateraStage.Empty, h.stage)
        assertEquals(0f, h.state.relief, 1e-4f)
        assertFalse(h.state.grimed)
    }

    @Test
    fun `set diameter seeds condition and lands ready`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(120f))
        assertEquals(ShelpateraStage.Ready, h.stage)
        assertEquals(120f, h.state.spec.dishDiameterMm, 1e-4f)
    }

    @Test
    fun `standard diameter and depth compute half relief without grime`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(80f))
        h.dispatch(ShelpateraEvent.SetDepth(6f))
        // 80/160×0.5 + 6/12×0.5 = 0.25 + 0.25 = 0.5，不判积垢。
        assertEquals(0.5f, h.state.relief, 1e-4f)
        assertFalse(h.state.grimed)
        assertEquals(ShelpateraStage.Ready, h.stage)
    }

    @Test
    fun `diameter below twenty clamps to twenty and counts clamped`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(5f))
        assertEquals(20f, h.state.spec.dishDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelpateraMark.CLAMPED, h.lastMark)
        assertEquals(ShelpateraStage.Degraded, h.stage)
    }

    @Test
    fun `diameter above one sixty clamps to one sixty`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(200f))
        assertEquals(160f, h.state.spec.dishDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative depth clamps to zero and high depth clamps to twelve`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(120f))
        h.dispatch(ShelpateraEvent.SetDepth(-3f))
        assertEquals(0f, h.state.spec.intaglioDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelpateraEvent.SetDepth(20f))
        assertEquals(12f, h.state.spec.intaglioDepthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `depth above nine marks grimed and degrades`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(120f))
        h.dispatch(ShelpateraEvent.SetDepth(10f))
        assertTrue(h.state.grimed)
        assertEquals(1, h.stats.grimedCount)
        assertEquals(ShelpateraMark.GRIMED, h.lastMark)
        assertEquals(ShelpateraStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly nine does not grimed`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(120f))
        h.dispatch(ShelpateraEvent.SetDepth(9f))
        assertFalse(h.state.grimed)
        assertEquals(ShelpateraMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max diameter and depth yield full relief`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(160f))
        h.dispatch(ShelpateraEvent.SetDepth(12f))
        assertEquals(1f, h.state.relief, 1e-4f)
        // 刻深 12 > GRIME_THRESHOLD=9（Host.kt:173），grimed=true（非满浮雕无积垢）。
        assertTrue(h.state.grimed)
    }

    @Test
    fun `repeating same diameter and depth is idempotent`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(80f))
        h.dispatch(ShelpateraEvent.SetDepth(6f))
        h.dispatch(ShelpateraEvent.SetDiameter(80f))
        h.dispatch(ShelpateraEvent.SetDepth(6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelpateraMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.relief, 1e-4f)
    }

    @Test
    fun `set depth before diameter is rejected and stays empty`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDepth(6f))
        assertEquals(ShelpateraStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelpateraMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite diameter enters failed and later events are rejected`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(Float.POSITIVE_INFINITY))
        assertEquals(ShelpateraStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelpateraEvent.SetDepth(6f))
        // fail 分支本身已 rejected+1，后续 reject 再 +1，共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShelpateraMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(80f))
        h.dispatch(ShelpateraEvent.SetDepth(6f))
        h.dispatch(ShelpateraEvent.Reset)
        assertEquals(ShelpateraStage.Empty, h.stage)
        assertEquals(0f, h.state.relief, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(5f))
        h.dispatch(ShelpateraEvent.SetDiameter(120f))
        assertEquals(ShelpateraStage.Degraded, h.stage)
        assertTrue(h.state.spec.dishDiameterMm == 120f)
    }

    @Test
    fun `diameter event does not double count grime already flagged`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(120f))
        h.dispatch(ShelpateraEvent.SetDepth(10f))
        h.dispatch(ShelpateraEvent.SetDiameter(100f))
        assertEquals(1, h.stats.grimedCount)
        assertTrue(h.state.grimed)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(5f))
        h.dispatch(ShelpateraEvent.SetDiameter(5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelpateraStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `nan diameter enters failed`() {
        val h = ShelpateraHost()
        h.dispatch(ShelpateraEvent.SetDiameter(Float.NaN))
        assertEquals(ShelpateraStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }
}
