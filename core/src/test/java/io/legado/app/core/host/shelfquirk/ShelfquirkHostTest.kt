package io.legado.app.core.host.shelfquirk

import io.legado.app.core.host.shelfquirk.ShelfquirkEvent
import io.legado.app.core.host.shelfquirk.ShelfquirkHost
import io.legado.app.core.host.shelfquirk.ShelfquirkMark
import io.legado.app.core.host.shelfquirk.ShelfquirkStage
import io.legado.app.core.host.shelfquirk.ShelfquirkStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架折角状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfquirkHostTest {

    @Test
    fun `fresh host starts empty with zero softening and no chip`() {
        val h = ShelfquirkHost()
        assertEquals(ShelfquirkStage.Empty, h.stage)
        assertEquals(0f, h.state.softening, 1e-4f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `set radius seeds condition and leaves host non empty`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        assertTrue(h.stage != ShelfquirkStage.Empty)
        assertEquals(12f, h.state.spec.filletRadiusMm, 1e-4f)
    }

    @Test
    fun `full radius and shallow angle reach high softening without chip`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(25f))
        h.dispatch(ShelfquirkEvent.SetAngle(30f))
        // 25/25×0.6 + (1−30/90)×0.4 = 0.6 + 0.2667 ≈ 0.8667，不判崩角。
        assertEquals(0.8667f, h.state.softening, 1e-3f)
        assertFalse(h.state.chipped)
        assertEquals(ShelfquirkStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `radius below zero clamps to zero and counts clamped`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(-5f))
        assertEquals(0f, h.state.spec.filletRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfquirkMark.CLAMPED, h.lastMark)
        assertEquals(ShelfquirkStage.Degraded, h.stage)
    }

    @Test
    fun `radius above twenty five clamps to twenty five`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(30f))
        assertEquals(25f, h.state.spec.filletRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `angle below thirty clamps to thirty`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        h.dispatch(ShelfquirkEvent.SetAngle(20f))
        assertEquals(30f, h.state.spec.cornerAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfquirkMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `angle above ninety clamps to ninety`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        h.dispatch(ShelfquirkEvent.SetAngle(95f))
        assertEquals(90f, h.state.spec.cornerAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tiny radius and steep angle chip and count chipped`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(0.5f))
        h.dispatch(ShelfquirkEvent.SetAngle(88f))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(ShelfquirkMark.CHIPPED, h.lastMark)
        assertEquals(ShelfquirkStage.Degraded, h.stage)
    }

    @Test
    fun `radius exactly one does not chip even at ninety`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(1f))
        h.dispatch(ShelfquirkEvent.SetAngle(90f))
        // 严格小于 1mm 才崩角，闸门等号不成立。
        assertEquals(0.024f, h.state.softening, 1e-3f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `radius just below one chips at steep angle`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(0.9f))
        h.dispatch(ShelfquirkEvent.SetAngle(86f))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
    }

    @Test
    fun `tiny radius alone does not chip before angle reported`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(0.5f))
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `repeating same radius and angle is idempotent`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        h.dispatch(ShelfquirkEvent.SetAngle(60f))
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        h.dispatch(ShelfquirkEvent.SetAngle(60f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ShelfquirkMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed radius is not idempotent`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        h.dispatch(ShelfquirkEvent.SetAngle(60f))
        h.dispatch(ShelfquirkEvent.SetRadius(18f))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `angle before radius is rejected and stays empty`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetAngle(60f))
        assertEquals(ShelfquirkStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfquirkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite radius enters failed and later events are rejected`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(12f))
        h.dispatch(ShelfquirkEvent.SetRadius(Float.NaN))
        assertEquals(ShelfquirkStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfquirkEvent.SetRadius(15f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfquirkMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(ShelfquirkStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(25f))
        h.dispatch(ShelfquirkEvent.SetAngle(30f))
        h.dispatch(ShelfquirkEvent.Reset)
        assertEquals(ShelfquirkStage.Empty, h.stage)
        assertEquals(0f, h.state.softening, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(-5f))
        h.dispatch(ShelfquirkEvent.SetRadius(25f))
        assertEquals(ShelfquirkStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfquirkHost()
        h.dispatch(ShelfquirkEvent.SetRadius(-5f))
        h.dispatch(ShelfquirkEvent.SetAngle(60f))
        h.dispatch(ShelfquirkEvent.SetAngle(60f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfquirkStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
