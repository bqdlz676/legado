package io.legado.app.core.host.shelfcolumn

import io.legado.app.core.host.shelfcolumn.ShelfcolumnEvent
import io.legado.app.core.host.shelfcolumn.ShelfcolumnHost
import io.legado.app.core.host.shelfcolumn.ShelfcolumnMark
import io.legado.app.core.host.shelfcolumn.ShelfcolumnStage
import io.legado.app.core.host.shelfcolumn.ShelfcolumnStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架立柱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcolumnHostTest {

    @Test
    fun `fresh host starts empty with zero capacity and no double column`() {
        val h = ShelfcolumnHost()
        assertEquals(ShelfcolumnStage.Empty, h.stage)
        assertEquals(0f, h.state.capacityKg, 1e-4f)
        assertFalse(h.state.doubleColumn)
    }

    @Test
    fun `set section seeds condition and leaves host non empty`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        assertTrue(h.stage != ShelfcolumnStage.Empty)
        assertEquals(200f, h.state.spec.sectionMm, 1e-4f)
    }

    @Test
    fun `wide short column computes ninety kilograms without double column`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        // 200²/1000 × 450/200 = 40 × 2.25 = 90.0，不判双柱。
        assertEquals(90f, h.state.capacityKg, 1e-1f)
        assertFalse(h.state.doubleColumn)
        assertEquals(ShelfcolumnStage.Ready, h.stage)
    }

    @Test
    fun `slender tall column yields low capacity and needs double column`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(60f))
        h.dispatch(ShelfcolumnEvent.SetTier(300f))
        // 60²/1000 × 450/300 = 3.6 × 1.5 = 5.4，低于 60kg 判双柱。
        assertEquals(5.4f, h.state.capacityKg, 1e-1f)
        assertTrue(h.state.doubleColumn)
        assertEquals(1, h.stats.doubleColumnCount)
        assertEquals(ShelfcolumnMark.DOUBLE, h.lastMark)
        assertEquals(ShelfcolumnStage.Degraded, h.stage)
    }

    @Test
    fun `capacity exactly sixty does not double but below sixty does`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(300f))
        // 40 × 1.5 = 60.0，严格小于才判双柱。
        assertFalse(h.state.doubleColumn)
        assertEquals(60f, h.state.capacityKg, 1e-1f)
        h.dispatch(ShelfcolumnEvent.SetSection(190f))
        assertTrue(h.state.doubleColumn)
        assertEquals(54.2f, h.state.capacityKg, 1e-1f)
    }

    @Test
    fun `section below thirty clamps to thirty and counts clamped`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(20f))
        assertEquals(30f, h.state.spec.sectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcolumnMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcolumnStage.Degraded, h.stage)
    }

    @Test
    fun `section above two hundred clamps to two hundred`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(220f))
        assertEquals(200f, h.state.spec.sectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tier below two hundred clamps to two hundred`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(100f))
        assertEquals(200f, h.state.spec.tierHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcolumnMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tier above four hundred fifty clamps to four hundred fifty`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(500f))
        assertEquals(450f, h.state.spec.tierHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same section and tier is idempotent`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcolumnMark.IDEMPOTENT, h.lastMark)
        assertEquals(90f, h.state.capacityKg, 1e-1f)
    }

    @Test
    fun `tier before section is rejected and stays empty`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetTier(300f))
        assertEquals(ShelfcolumnStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcolumnMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite section enters failed and later events are rejected`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(Float.NaN))
        assertEquals(ShelfcolumnStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcolumnMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        h.dispatch(ShelfcolumnEvent.Reset)
        assertEquals(ShelfcolumnStage.Empty, h.stage)
        assertEquals(0f, h.state.capacityKg, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(20f))
        h.dispatch(ShelfcolumnEvent.SetSection(20f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcolumnStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：层高等于下限 200mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `tier equal lower bound clamps neither`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        assertEquals(200f, h.state.spec.tierHeightMm, 1e-4f)
        assertEquals(ShelfcolumnMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：截面等于上限 200mm 不钳制，不计 clamped。
    @Test
    fun `section equal upper bound clamps neither`() {
        val h = ShelfcolumnHost()
        h.dispatch(ShelfcolumnEvent.SetSection(200f))
        h.dispatch(ShelfcolumnEvent.SetTier(200f))
        assertEquals(200f, h.state.spec.sectionMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
