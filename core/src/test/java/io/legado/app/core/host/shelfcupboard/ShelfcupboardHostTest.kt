package io.legado.app.core.host.shelfcupboard

import io.legado.app.core.host.shelfcupboard.ShelfcupboardEvent
import io.legado.app.core.host.shelfcupboard.ShelfcupboardHost
import io.legado.app.core.host.shelfcupboard.ShelfcupboardMark
import io.legado.app.core.host.shelfcupboard.ShelfcupboardStage
import io.legado.app.core.host.shelfcupboard.ShelfcupboardStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架柜状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcupboardHostTest {

    @Test
    fun `fresh host starts empty with zero leaves and not double`() {
        val h = ShelfcupboardHost()
        assertEquals(ShelfcupboardStage.Empty, h.stage)
        assertEquals(0, h.state.doorLeaves)
        assertFalse(h.state.doubleDoor)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        assertEquals(ShelfcupboardStage.Ready, h.stage)
        assertEquals(400f, h.state.spec.widthMm, 1e-4f)
    }

    @Test
    fun `width five hundred yields one leaf not double`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(500f))
        assertEquals(1, h.state.doorLeaves)
        assertFalse(h.state.doubleDoor)
    }

    @Test
    fun `width nine hundred yields two leaves not double`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(900f))
        assertEquals(2, h.state.doorLeaves)
        assertFalse(h.state.doubleDoor)
    }

    @Test
    fun `width fifteen hundred yields four leaves double and counts double`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(1500f))
        assertEquals(4, h.state.doorLeaves)
        assertTrue(h.state.doubleDoor)
        assertEquals(1, h.stats.doubleDoorCount)
        assertEquals(ShelfcupboardMark.DOOR_DOUBLE, h.lastMark)
        assertEquals(ShelfcupboardStage.Degraded, h.stage)
    }

    @Test
    fun `width below three hundred clamps to three hundred and counts clamped`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(100f))
        assertEquals(300f, h.state.spec.widthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcupboardMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcupboardStage.Degraded, h.stage)
    }

    @Test
    fun `width above two thousand four hundred clamps to two thousand four hundred`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(3000f))
        assertEquals(2400f, h.state.spec.widthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shelf below one clamps to one`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        h.dispatch(ShelfcupboardEvent.DataReady(0))
        assertEquals(1, h.state.spec.shelfCount)
        // 旧 was 为旧主件行为，当前实现已修正：层数 0<1 钳到 1 计一次 clamped（主件 ShelfcupboardHost.kt:161-171）。
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shelf above ten clamps to ten`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        h.dispatch(ShelfcupboardEvent.DataReady(12))
        assertEquals(10, h.state.spec.shelfCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcupboardMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `boundary six hundred is one leaf and twelve hundred is two`() {
        val one = ShelfcupboardHost()
        one.dispatch(ShelfcupboardEvent.SetWidth(600f))
        assertEquals(1, one.state.doorLeaves)
        val two = ShelfcupboardHost()
        two.dispatch(ShelfcupboardEvent.SetWidth(1200f))
        assertEquals(2, two.state.doorLeaves)
    }

    @Test
    fun `repeating same width and shelf is idempotent`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        h.dispatch(ShelfcupboardEvent.DataReady(4))
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        h.dispatch(ShelfcupboardEvent.DataReady(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcupboardMark.IDEMPOTENT, h.lastMark)
        assertEquals(4, h.state.spec.shelfCount)
    }

    @Test
    fun `shelf before width is rejected and stays empty`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.DataReady(4))
        assertEquals(ShelfcupboardStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcupboardMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(Float.NaN))
        assertEquals(ShelfcupboardStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcupboardEvent.DataReady(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcupboardMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        h.dispatch(ShelfcupboardEvent.DataReady(4))
        h.dispatch(ShelfcupboardEvent.Reset)
        assertEquals(ShelfcupboardStage.Empty, h.stage)
        assertEquals(0, h.state.doorLeaves)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(100f))
        h.dispatch(ShelfcupboardEvent.SetWidth(100f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcupboardStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：柜宽等于下限 300mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(300f))
        assertEquals(300f, h.state.spec.widthMm, 1e-4f)
        assertEquals(ShelfcupboardMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：层数等于上限 10 不钳制，不计 clamped。
    @Test
    fun `shelf equal upper bound clamps neither`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(400f))
        h.dispatch(ShelfcupboardEvent.DataReady(10))
        assertEquals(10, h.state.spec.shelfCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining double door on shelf event does not increment count again`() {
        val h = ShelfcupboardHost()
        h.dispatch(ShelfcupboardEvent.SetWidth(1500f))
        assertEquals(1, h.stats.doubleDoorCount)
        h.dispatch(ShelfcupboardEvent.DataReady(5))
        assertEquals(1, h.stats.doubleDoorCount)
        assertTrue(h.state.doubleDoor)
    }
}
