package io.legado.app.core.host.shelfvoussoir

import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirEvent
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirHost
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirMark
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirStage
import io.legado.app.core.host.shelfvoussoir.ShelfvoussoirStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 楔拱石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfvoussoirHostTest {

    @Test
    fun `fresh host starts empty with zero tightness and no misalignment`() {
        val h = ShelfvoussoirHost()
        assertEquals(ShelfvoussoirStage.Empty, h.stage)
        assertEquals(0f, h.state.tightness, 1e-4f)
        assertFalse(h.state.misaligned)
    }

    @Test
    fun `set count seeds condition and leaves host non empty`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        assertTrue(h.stage != ShelfvoussoirStage.Empty)
        assertEquals(10, h.state.spec.voussoirCount)
    }

    @Test
    fun `compliant spec reaches ready stage`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(20))
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        assertEquals(ShelfvoussoirStage.Ready, h.stage)
        assertFalse(h.state.misaligned)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `tightness blends count and joint parts`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(15))
        h.dispatch(ShelfvoussoirEvent.SetJoint(10f))
        // 15/31×0.6 + (1 − 10/20)×0.4 ≈ 0.2903 + 0.2 = 0.4903。
        assertEquals(0.4903f, h.state.tightness, 1e-3f)
    }

    @Test
    fun `count below minimum clamps to three and counts clamped`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(0))
        assertEquals(3, h.state.spec.voussoirCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvoussoirMark.CLAMPED, h.lastMark)
        assertEquals(ShelfvoussoirStage.Degraded, h.stage)
    }

    @Test
    fun `count above maximum clamps to thirty one`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(40))
        assertEquals(31, h.state.spec.voussoirCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `joint below minimum clamps to one`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(-2f))
        assertEquals(1f, h.state.spec.jointMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvoussoirMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `joint above maximum clamps to twenty`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(30f))
        assertEquals(20f, h.state.spec.jointMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `joint above gate is flagged misaligned`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(16f))
        assertTrue(h.state.misaligned)
        assertEquals(1, h.stats.misalignedCount)
        assertEquals(ShelfvoussoirMark.MISALIGNED, h.lastMark)
        assertEquals(ShelfvoussoirStage.Degraded, h.stage)
    }

    @Test
    fun `joint exactly twelve does not go misaligned`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(12f))
        assertFalse(h.state.misaligned)
        assertEquals(0, h.stats.misalignedCount)
    }

    @Test
    fun `joint just above gate is misaligned`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(13f))
        assertTrue(h.state.misaligned)
    }

    @Test
    fun `repeating same count and joint is idempotent`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfvoussoirMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `joint before count is rejected and stays empty`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        assertEquals(ShelfvoussoirStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvoussoirMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite joint enters failed and later events are rejected`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        h.dispatch(ShelfvoussoirEvent.SetJoint(Float.NaN))
        assertEquals(ShelfvoussoirStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvoussoirMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite joint enters failed`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetJoint(Float.POSITIVE_INFINITY))
        assertEquals(ShelfvoussoirStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(20))
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        h.dispatch(ShelfvoussoirEvent.Reset)
        assertEquals(ShelfvoussoirStage.Empty, h.stage)
        assertEquals(0f, h.state.tightness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(40))
        h.dispatch(ShelfvoussoirEvent.SetCount(10))
        assertEquals(ShelfvoussoirStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(40))
        h.dispatch(ShelfvoussoirEvent.SetJoint(16f))
        h.dispatch(ShelfvoussoirEvent.SetJoint(16f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["misalignedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfvoussoirStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：楔数等于下限 3 不钳制，回读 3，clampedCount=0。
    @Test
    fun `count at lower bound stays three without clamp`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(3))
        h.dispatch(ShelfvoussoirEvent.SetJoint(6f))
        assertEquals(3, h.state.spec.voussoirCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：灰缝厚等于上限 20mm 不钳制，回读 20，clampedCount=0。
    @Test
    fun `joint at upper bound stays twenty without clamp`() {
        val h = ShelfvoussoirHost()
        h.dispatch(ShelfvoussoirEvent.SetCount(20))
        h.dispatch(ShelfvoussoirEvent.SetJoint(20f))
        assertEquals(20f, h.state.spec.jointMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
