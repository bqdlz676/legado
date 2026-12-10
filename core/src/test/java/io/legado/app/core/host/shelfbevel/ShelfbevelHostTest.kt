package io.legado.app.core.host.shelfbevel

import io.legado.app.core.host.shelfbevel.ShelfbevelEvent
import io.legado.app.core.host.shelfbevel.ShelfbevelHost
import io.legado.app.core.host.shelfbevel.ShelfbevelMark
import io.legado.app.core.host.shelfbevel.ShelfbevelStage
import io.legado.app.core.host.shelfbevel.ShelfbevelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架斜边状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbevelHostTest {

    @Test
    fun `fresh host starts empty with zero lightness and no imbalance`() {
        val h = ShelfbevelHost()
        assertEquals(ShelfbevelStage.Empty, h.stage)
        assertEquals(0f, h.state.lightness, 1e-4f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        assertTrue(h.stage != ShelfbevelStage.Empty)
        assertEquals(12f, h.state.spec.bevelWidthMm, 1e-4f)
    }

    @Test
    fun `full width and full angle reach full lightness without imbalance`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(30f))
        h.dispatch(ShelfbevelEvent.SetAngle(80f))
        // 30/30×0.6 + 80/80×0.4 = 0.6 + 0.4 = 1.0，不判失衡。
        assertEquals(1f, h.state.lightness, 1e-4f)
        assertFalse(h.state.unbalanced)
        assertEquals(ShelfbevelStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `wide shallow bevel is flagged unbalanced`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(25f))
        h.dispatch(ShelfbevelEvent.SetAngle(20f))
        // 25/30×0.6 + 20/80×0.4 = 0.5 + 0.1 = 0.6；20 < 25 且 25 > 20 判失衡。
        assertEquals(0.6f, h.state.lightness, 1e-3f)
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
        assertEquals(ShelfbevelMark.UNBALANCED, h.lastMark)
        assertEquals(ShelfbevelStage.Degraded, h.stage)
    }

    @Test
    fun `angle event keeps imbalance without double count`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(25f))
        h.dispatch(ShelfbevelEvent.SetAngle(20f))
        assertTrue(h.state.unbalanced)
        h.dispatch(ShelfbevelEvent.SetAngle(18f))
        assertTrue(h.state.unbalanced)
        assertEquals(1, h.stats.unbalancedCount)
    }

    @Test
    fun `non finite angle enters failed`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetAngle(Float.NaN))
        assertEquals(ShelfbevelStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `angle exactly twenty five does not imbalance`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(25f))
        h.dispatch(ShelfbevelEvent.SetAngle(25f))
        // 25/30×0.6 + 25/80×0.4 = 0.5 + 0.125 = 0.625；闸门严格小于，等号不成立。
        assertEquals(0.625f, h.state.lightness, 1e-3f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `width exactly twenty does not imbalance`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(20f))
        h.dispatch(ShelfbevelEvent.SetAngle(20f))
        // 20/30×0.6 + 20/80×0.4 = 0.4 + 0.1 = 0.5；宽度闸门严格大于，等号不成立。
        assertEquals(0.5f, h.state.lightness, 1e-3f)
        assertFalse(h.state.unbalanced)
    }

    @Test
    fun `width below zero clamps to zero and counts clamped`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(-5f))
        assertEquals(0f, h.state.spec.bevelWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbevelMark.CLAMPED, h.lastMark)
        assertEquals(ShelfbevelStage.Degraded, h.stage)
    }

    @Test
    fun `width above thirty clamps to thirty`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(40f))
        assertEquals(30f, h.state.spec.bevelWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `angle below ten clamps to ten`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetAngle(5f))
        assertEquals(10f, h.state.spec.bevelAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbevelMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `angle above eighty clamps to eighty`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetAngle(90f))
        assertEquals(80f, h.state.spec.bevelAngleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same width and angle is idempotent`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetAngle(40f))
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetAngle(40f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfbevelMark.IDEMPOTENT, h.lastMark)
        // 12/30×0.6 + 40/80×0.4 = 0.24 + 0.2 = 0.44。
        assertEquals(0.44f, h.state.lightness, 1e-3f)
    }

    @Test
    fun `angle before width is rejected and stays empty`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetAngle(40f))
        assertEquals(ShelfbevelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbevelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetWidth(Float.NaN))
        assertEquals(ShelfbevelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfbevelEvent.SetWidth(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbevelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite width enters failed`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfbevelStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(30f))
        h.dispatch(ShelfbevelEvent.SetAngle(80f))
        h.dispatch(ShelfbevelEvent.Reset)
        assertEquals(ShelfbevelStage.Empty, h.stage)
        assertEquals(0f, h.state.lightness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(-5f))
        h.dispatch(ShelfbevelEvent.SetWidth(30f))
        assertEquals(ShelfbevelStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(-5f))
        h.dispatch(ShelfbevelEvent.SetAngle(40f))
        h.dispatch(ShelfbevelEvent.SetAngle(40f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfbevelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：斜边宽等于下限 0mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(0f))
        assertEquals(0f, h.state.spec.bevelWidthMm, 1e-4f)
        assertEquals(ShelfbevelMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：斜角等于上限 80 度不钳制，不计 clamped。
    @Test
    fun `angle equal upper bound clamps neither`() {
        val h = ShelfbevelHost()
        h.dispatch(ShelfbevelEvent.SetWidth(12f))
        h.dispatch(ShelfbevelEvent.SetAngle(80f))
        assertEquals(80f, h.state.spec.bevelAngleDeg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
