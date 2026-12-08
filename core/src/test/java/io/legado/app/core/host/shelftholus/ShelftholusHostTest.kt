package io.legado.app.core.host.shelftholus

import io.legado.app.core.host.shelftholus.ShelftholusEvent
import io.legado.app.core.host.shelftholus.ShelftholusHost
import io.legado.app.core.host.shelftholus.ShelftholusMark
import io.legado.app.core.host.shelftholus.ShelftholusStage
import io.legado.app.core.host.shelftholus.ShelftholusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆顶饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelftholusHostTest {

    @Test
    fun `fresh host starts empty with zero convergence and no sinking`() {
        val h = ShelftholusHost()
        assertEquals(ShelftholusStage.Empty, h.stage)
        assertEquals(0f, h.state.convergence, 1e-4f)
        assertFalse(h.state.sunken)
    }

    @Test
    fun `set radius seeds condition and leaves host non empty`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        assertTrue(h.stage != ShelftholusStage.Empty)
        assertEquals(200f, h.state.spec.domeRadiusMm, 1e-4f)
    }

    @Test
    fun `full radius and ribs reach full convergence without sinking`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(400f))
        h.dispatch(ShelftholusEvent.SetRibs(24))
        // 400/400×0.5 + 24/24×0.5 = 0.5 + 0.5 = 1.0；400 < 192 不成立。
        assertEquals(1f, h.state.convergence, 1e-4f)
        assertFalse(h.state.sunken)
        assertEquals(ShelftholusStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `small dome on few ribs is flagged sunken`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(20f))
        h.dispatch(ShelftholusEvent.SetRibs(4))
        // 20/400×0.5 + 4/24×0.5 ≈ 0.025 + 0.08333；20 < 4×8=32 判凹陷。
        assertEquals(0.10833f, h.state.convergence, 1e-3f)
        assertTrue(h.state.sunken)
        assertEquals(1, h.stats.sunkenCount)
        assertEquals(ShelftholusMark.SUNKEN, h.lastMark)
        assertEquals(ShelftholusStage.Degraded, h.stage)
    }

    @Test
    fun `radius equal to ribs times eight does not sink`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(96f))
        h.dispatch(ShelftholusEvent.SetRibs(12))
        // 闸门严格小于：96 < 12×8=96 不成立。
        assertFalse(h.state.sunken)
    }

    @Test
    fun `ribs before radius are rejected and stay empty`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRibs(12))
        assertEquals(ShelftholusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftholusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `radius below twenty clamps to twenty and counts clamped`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(5f))
        assertEquals(20f, h.state.spec.domeRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftholusMark.CLAMPED, h.lastMark)
        assertEquals(ShelftholusStage.Degraded, h.stage)
    }

    @Test
    fun `radius above four hundred clamps to four hundred`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(500f))
        assertEquals(400f, h.state.spec.domeRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `ribs below four clamps to four`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        h.dispatch(ShelftholusEvent.SetRibs(2))
        assertEquals(4, h.state.spec.ribCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelftholusMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `ribs above twenty four clamps to twenty four`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        h.dispatch(ShelftholusEvent.SetRibs(30))
        assertEquals(24, h.state.spec.ribCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same radius and ribs is idempotent`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        h.dispatch(ShelftholusEvent.SetRibs(12))
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        h.dispatch(ShelftholusEvent.SetRibs(12))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelftholusMark.IDEMPOTENT, h.lastMark)
        // 200/400×0.5 + 12/24×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.convergence, 1e-3f)
    }

    @Test
    fun `non finite radius enters failed and later events are rejected`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        h.dispatch(ShelftholusEvent.SetRadius(Float.NaN))
        assertEquals(ShelftholusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelftholusEvent.SetRadius(300f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelftholusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(ShelftholusStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(400f))
        h.dispatch(ShelftholusEvent.SetRibs(24))
        h.dispatch(ShelftholusEvent.Reset)
        assertEquals(ShelftholusStage.Empty, h.stage)
        assertEquals(0f, h.state.convergence, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(5f))
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        assertEquals(ShelftholusStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(5f))
        h.dispatch(ShelftholusEvent.SetRibs(12))
        h.dispatch(ShelftholusEvent.SetRibs(12))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelftholusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：穹顶半径等于下限 20mm 不钳制，回读半径，不计 clamped。
    @Test
    fun `radius equal lower bound clamps neither`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(20f))
        assertEquals(20f, h.state.spec.domeRadiusMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：分肋数等于上限 24 不钳制，回读肋数，不计 clamped。
    @Test
    fun `ribs equal upper bound clamps neither`() {
        val h = ShelftholusHost()
        h.dispatch(ShelftholusEvent.SetRadius(200f))
        h.dispatch(ShelftholusEvent.SetRibs(24))
        assertEquals(24, h.state.spec.ribCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
