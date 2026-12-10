package io.legado.app.core.host.shelfbeading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架串珠状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbeadingHostTest {

    @Test
    fun `fresh host starts empty with zero cadence and no broken`() {
        val h = ShelfbeadingHost()
        assertEquals(ShelfbeadingStage.Empty, h.stage)
        assertEquals(0f, h.state.cadence, 1e-4f)
        assertFalse(h.state.broken)
    }

    @Test
    fun `set diameter seeds condition and lands ready`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        assertEquals(ShelfbeadingStage.Ready, h.stage)
        assertEquals(10f, h.state.spec.beadDiameterMm, 1e-4f)
    }

    @Test
    fun `standard diameter and gap compute half cadence without broken`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        h.dispatch(ShelfbeadingEvent.SetGap(10f))
        // 10/20×0.5 + (1 - 10/20)×0.5 = 0.25 + 0.25 = 0.5，不判断线。
        assertEquals(0.5f, h.state.cadence, 1e-4f)
        assertFalse(h.state.broken)
        assertEquals(ShelfbeadingStage.Ready, h.stage)
    }

    @Test
    fun `diameter below two clamps to two and counts clamped`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(1f))
        assertEquals(2f, h.state.spec.beadDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbeadingMark.CLAMPED, h.lastMark)
        assertEquals(ShelfbeadingStage.Degraded, h.stage)
    }

    @Test
    fun `diameter above twenty clamps to twenty`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(30f))
        assertEquals(20f, h.state.spec.beadDiameterMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `gap below one clamps to one and above twenty clamps to twenty`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        h.dispatch(ShelfbeadingEvent.SetGap(0f))
        // 旧 was 为旧主件行为，当前实现已修正：珠距 0 越下限钳到 GAP_MIN=1（主件 ShelfbeadingHost.kt:172-173、判据②）。
        assertEquals(1f, h.state.spec.beadGapMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfbeadingEvent.SetGap(25f))
        assertEquals(20f, h.state.spec.beadGapMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wide gap marks broken and degrades`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(20f))
        h.dispatch(ShelfbeadingEvent.SetGap(16f))
        // 珠距 16 > 15 判断线；节奏 = 0.5 + (1 - 16/20)×0.5 = 0.6。
        assertTrue(h.state.broken)
        assertEquals(0.6f, h.state.cadence, 1e-4f)
        assertEquals(1, h.stats.brokenCount)
        assertEquals(ShelfbeadingMark.BROKEN, h.lastMark)
        assertEquals(ShelfbeadingStage.Degraded, h.stage)
    }

    @Test
    fun `gap exactly fifteen does not break`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(20f))
        h.dispatch(ShelfbeadingEvent.SetGap(15f))
        // 严格大于 15 才判断线，临界值 15 不判。
        assertFalse(h.state.broken)
        assertEquals(0.625f, h.state.cadence, 1e-4f)
    }

    @Test
    fun `tight gap and full diameter do not break`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(20f))
        h.dispatch(ShelfbeadingEvent.SetGap(1f))
        assertFalse(h.state.broken)
        assertEquals(ShelfbeadingMark.PLAIN, h.lastMark)
    }

    @Test
    fun `cadence never exceeds one even at full diameter and tightest gap`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(20f))
        h.dispatch(ShelfbeadingEvent.SetGap(1f))
        assertTrue(h.state.cadence <= 1f)
        assertTrue(h.state.cadence > 0.9f)
    }

    @Test
    fun `repeating same diameter and gap is idempotent`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        h.dispatch(ShelfbeadingEvent.SetGap(10f))
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        h.dispatch(ShelfbeadingEvent.SetGap(10f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfbeadingMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.cadence, 1e-4f)
    }

    @Test
    fun `set gap before diameter is rejected and stays empty`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetGap(10f))
        assertEquals(ShelfbeadingStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbeadingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite gap enters failed and later events are rejected`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetGap(Float.POSITIVE_INFINITY))
        assertEquals(ShelfbeadingStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbeadingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan diameter enters failed`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(Float.NaN))
        assertEquals(ShelfbeadingStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        h.dispatch(ShelfbeadingEvent.SetGap(10f))
        h.dispatch(ShelfbeadingEvent.Reset)
        assertEquals(ShelfbeadingStage.Empty, h.stage)
        assertEquals(0f, h.state.cadence, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(1f))
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        assertEquals(ShelfbeadingStage.Degraded, h.stage)
        assertEquals(10f, h.state.spec.beadDiameterMm, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(1f))
        h.dispatch(ShelfbeadingEvent.SetDiameter(1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfbeadingStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：珠径等于下限 2mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `diameter equal lower bound clamps neither`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(2f))
        assertEquals(2f, h.state.spec.beadDiameterMm, 1e-4f)
        assertEquals(ShelfbeadingMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：珠距等于上限 20mm 不钳制，不计 clamped。
    @Test
    fun `gap equal upper bound clamps neither`() {
        val h = ShelfbeadingHost()
        h.dispatch(ShelfbeadingEvent.SetDiameter(10f))
        h.dispatch(ShelfbeadingEvent.SetGap(20f))
        assertEquals(20f, h.state.spec.beadGapMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
