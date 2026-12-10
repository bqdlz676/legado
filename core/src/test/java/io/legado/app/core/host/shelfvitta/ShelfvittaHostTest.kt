package io.legado.app.core.host.shelfvitta

import io.legado.app.core.host.shelfvitta.ShelfvittaHost
import io.legado.app.core.host.shelfvitta.ShelfvittaMark
import io.legado.app.core.host.shelfvitta.ShelfvittaStage
import io.legado.app.core.host.shelfvitta.ShelfvittaStats
import io.legado.app.core.host.shelfvitta.VittaEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 束带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfvittaHostTest {

    @Test
    fun `fresh host starts empty with zero binding and not fraying`() {
        val h = ShelfvittaHost()
        assertEquals(ShelfvittaStage.Empty, h.stage)
        assertEquals(0f, h.state.binding, 1e-6f)
        assertFalse(h.state.fraying)
    }

    @Test
    fun `full band and full ties compute full binding`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(200))
        h.dispatch(VittaEvent.SetTies(8))
        assertEquals(1f, h.state.binding, 1e-6f)
        assertEquals(ShelfvittaStage.Ready, h.stage)
    }

    @Test
    fun `min band and min ties compute low binding`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(20))
        h.dispatch(VittaEvent.SetTies(1))
        assertEquals(0.1138f, h.state.binding, 1e-3f)
    }

    @Test
    fun `mid values compute half binding`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(100))
        h.dispatch(VittaEvent.SetTies(4))
        assertEquals(0.5f, h.state.binding, 1e-6f)
    }

    @Test
    fun `band below twenty and above two hundred both clamp`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(10))
        assertEquals(20, h.state.spec.bandMm)
        h.dispatch(VittaEvent.SetBand(260))
        assertEquals(200, h.state.spec.bandMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfvittaStage.Degraded, h.stage)
    }

    @Test
    fun `ties below one and above eight both clamp`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(100))
        h.dispatch(VittaEvent.SetTies(0))
        assertEquals(1, h.state.spec.ties)
        h.dispatch(VittaEvent.SetTies(12))
        assertEquals(8, h.state.spec.ties)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `thin band marks fraying and counts`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(30))
        assertTrue(h.state.fraying)
        assertEquals(1, h.stats.frayingCount)
        assertEquals(ShelfvittaStage.Degraded, h.stage)
        assertEquals(ShelfvittaMark.FRAYING, h.lastMark)
    }

    @Test
    fun `band at forty stays not fraying`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(40))
        assertFalse(h.state.fraying)
        assertEquals(0, h.stats.frayingCount)
    }

    @Test
    fun `repeated same band is idempotent and state unchanged`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(100))
        val before = h.state.binding
        h.dispatch(VittaEvent.SetBand(100))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfvittaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.binding, 1e-6f)
        assertEquals(100, h.state.spec.bandMm)
    }

    @Test
    fun `repeated same ties is idempotent`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(100))
        h.dispatch(VittaEvent.SetTies(4))
        h.dispatch(VittaEvent.SetTies(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(4, h.state.spec.ties)
    }

    @Test
    fun `ties before band is rejected and stays empty`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetTies(5))
        assertEquals(ShelfvittaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvittaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(10))
        h.dispatch(VittaEvent.SetTies(12))
        h.dispatch(VittaEvent.Reset)
        assertEquals(ShelfvittaStage.Empty, h.stage)
        assertEquals(0, h.state.spec.bandMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(10))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfvittaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：带宽等于下限 20mm 不钳制，回读 20，clampedCount=0。
    @Test
    fun `band at lower bound stays twenty without clamp`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(20))
        assertEquals(20, h.state.spec.bandMm)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：系结数等于上限 8 不钳制，回读 8，clampedCount=0。
    @Test
    fun `ties at upper bound stays eight without clamp`() {
        val h = ShelfvittaHost()
        h.dispatch(VittaEvent.SetBand(100))
        h.dispatch(VittaEvent.SetTies(8))
        assertEquals(8, h.state.spec.ties)
        assertEquals(0, h.stats.clampedCount)
    }
}
