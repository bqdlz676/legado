package io.legado.app.core.host.shelfantefix

import io.legado.app.core.host.shelfantefix.ShelfantefixEvent
import io.legado.app.core.host.shelfantefix.ShelfantefixHost
import io.legado.app.core.host.shelfantefix.ShelfantefixMark
import io.legado.app.core.host.shelfantefix.ShelfantefixStage
import io.legado.app.core.host.shelfantefix.ShelfantefixStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架瓦檐尖饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfantefixHostTest {

    @Test
    fun `fresh host starts empty with zero skyline and no ridge break`() {
        val h = ShelfantefixHost()
        assertEquals(ShelfantefixStage.Empty, h.stage)
        assertEquals(0f, h.state.skyline, 1e-4f)
        assertFalse(h.state.ridgeBroken)
    }

    @Test
    fun `set finials seeds condition and leaves host non empty`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        assertTrue(h.stage != ShelfantefixStage.Empty)
        assertEquals(24, h.state.spec.finialCount)
    }

    @Test
    fun `plentiful finials and moderate tilt land ready without ridge break`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        // 24/24×0.6 + 30/60×0.4 = 0.6 + 0.2 = 0.8，不判断脊。
        assertEquals(0.8f, h.state.skyline, 1e-4f)
        assertFalse(h.state.ridgeBroken)
        assertEquals(ShelfantefixStage.Ready, h.stage)
    }

    @Test
    fun `skyline blends finials and tilt parts`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(12))
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        // 12/24×0.6 + 30/60×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.skyline, 1e-4f)
    }

    @Test
    fun `finials below one clamps to one and counts clamped`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(0))
        assertEquals(1, h.state.spec.finialCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfantefixMark.CLAMPED, h.lastMark)
        assertEquals(ShelfantefixStage.Degraded, h.stage)
    }

    @Test
    fun `finials above twenty four clamps to twenty four`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(30))
        assertEquals(24, h.state.spec.finialCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt below zero clamps to zero`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(-5f))
        assertEquals(0f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfantefixMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tilt above sixty clamps to sixty`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(70f))
        assertEquals(60f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tilt over forty five is flagged ridge broken`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(50f))
        // 0.6 + 50/60×0.4 = 0.6 + 0.3333 = 0.9333。
        assertTrue(h.state.ridgeBroken)
        assertEquals(1, h.stats.ridgeBrokenCount)
        assertEquals(ShelfantefixMark.RIDGE_BROKEN, h.lastMark)
        assertEquals(ShelfantefixStage.Degraded, h.stage)
    }

    @Test
    fun `tilt exactly forty five does not break ridge`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(45f))
        // 0.6 + 45/60×0.4 = 0.6 + 0.3 = 0.9，严格大于才判断脊。
        assertEquals(0.9f, h.state.skyline, 1e-4f)
        assertFalse(h.state.ridgeBroken)
        assertEquals(0, h.stats.ridgeBrokenCount)
    }

    @Test
    fun `repeating same finials and tilt is idempotent`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(12))
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        h.dispatch(ShelfantefixEvent.SetFinials(12))
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfantefixMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.skyline, 1e-4f)
    }

    @Test
    fun `tilt before finials is rejected and stays empty`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        assertEquals(ShelfantefixStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfantefixMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite tilt enters failed and later events are rejected`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(Float.NaN))
        assertEquals(ShelfantefixStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfantefixMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite tilt enters failed`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(Float.POSITIVE_INFINITY))
        assertEquals(ShelfantefixStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(30f))
        h.dispatch(ShelfantefixEvent.Reset)
        assertEquals(ShelfantefixStage.Empty, h.stage)
        assertEquals(0f, h.state.skyline, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(30))
        h.dispatch(ShelfantefixEvent.SetFinials(12))
        assertEquals(ShelfantefixStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(30))
        h.dispatch(ShelfantefixEvent.SetTilt(50f))
        h.dispatch(ShelfantefixEvent.SetTilt(50f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["ridgeBrokenCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfantefixStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：尖饰数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `finials equal lower bound clamps neither`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(1))
        assertEquals(1, h.state.spec.finialCount)
        assertEquals(ShelfantefixMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：仰角等于上限 60 度不钳制，不计 clamped。
    @Test
    fun `tilt equal upper bound clamps neither`() {
        val h = ShelfantefixHost()
        h.dispatch(ShelfantefixEvent.SetFinials(24))
        h.dispatch(ShelfantefixEvent.SetTilt(60f))
        assertEquals(60f, h.state.spec.tiltDeg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
