package io.legado.app.core.host.shelfglow

import io.legado.app.core.host.shelfglow.ShelfglowEvent
import io.legado.app.core.host.shelfglow.ShelfglowHost
import io.legado.app.core.host.shelfglow.ShelfglowMark
import io.legado.app.core.host.shelfglow.ShelfglowStage
import io.legado.app.core.host.shelfglow.ShelfglowStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 书架柔光单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfglowHostTest {

    private fun host() = ShelfglowHost()

    @Test
    fun `initial state is empty with no selection`() {
        val h = host()
        assertEquals(0, h.state.spots.size)
        assertEquals(-1, h.state.selectedIndex)
        assertEquals(ShelfglowStage.Empty, h.stage)
    }

    @Test
    fun `data ready builds spots with unit radius`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        assertEquals(3, h.state.spots.size)
        assertEquals(0, h.state.selectedIndex)
        h.state.spots.forEach { spot -> assertEquals(1.0f, spot.radius, 0.0001f) }
        assertEquals(ShelfglowStage.Ready, h.stage)
    }

    @Test
    fun `zero count rejected and leaves empty`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(0))
        assertEquals(0, h.state.spots.size)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfglowMark.REJECTED, h.lastMark)
        assertEquals(ShelfglowStage.Empty, h.stage)
    }

    @Test
    fun `negative count rejected`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(-4))
        assertEquals(0, h.state.spots.size)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `select valid index reflows intensities`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(1))
        assertEquals(1, h.state.selectedIndex)
        assertEquals(1, h.stats.reflowedCount)
        assertEquals(ShelfglowMark.REFLOWED, h.lastMark)
        assertEquals(0.5f, h.state.spots[1].intensity, 0.0001f)
        assertEquals(0.25f, h.state.spots[0].intensity, 0.0001f)
        assertEquals(ShelfglowStage.Degraded, h.stage)
    }

    @Test
    fun `select out of upper bound rejected`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(9))
        assertEquals(0, h.state.selectedIndex)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfglowMark.REJECTED, h.lastMark)
    }

    @Test
    fun `select negative index rejected`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(-1))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `selected spot reaches full intensity`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        assertEquals(0.5f, h.state.spots[0].intensity, 0.0001f)
    }

    @Test
    fun `distance one spot decays to half intensity`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        assertEquals(0.25f, h.state.spots[1].intensity, 0.0001f)
    }

    @Test
    fun `data ready keeps selection still in range`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(2))
        h.dispatch(ShelfglowEvent.DataReady(5))
        assertEquals(2, h.state.selectedIndex)
        assertEquals(5, h.state.spots.size)
    }

    @Test
    fun `select same index does not reflow`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(0))
        assertEquals(0, h.stats.reflowedCount)
        assertEquals(ShelfglowMark.PLAIN, h.lastMark)
    }

    @Test
    fun `reset restores empty shelf`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(1))
        h.dispatch(ShelfglowEvent.Reset)
        assertEquals(0, h.state.spots.size)
        assertEquals(-1, h.state.selectedIndex)
        assertEquals(ShelfglowStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot keys and empty companion`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = ShelfglowStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `shrinking shelf clamps selection to first`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(2))
        h.dispatch(ShelfglowEvent.DataReady(1))
        assertEquals(0, h.state.selectedIndex)
        assertEquals(1, h.state.spots.size)
    }

    // 主路径：书数等于下限 1（count > 0 即放行），铺出单光斑，不计 rejected。
    @Test
    fun `one count at lower bound builds one spot and accepts`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(1))
        assertEquals(1, h.state.spots.size)
        assertEquals(0, h.state.selectedIndex)
        assertEquals(ShelfglowMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    // 边界：选中下标等于 size-1（2 对 3 条）不越界，不计 rejected。
    @Test
    fun `select index equal last bound is not rejected`() {
        val h = host()
        h.dispatch(ShelfglowEvent.DataReady(3))
        h.dispatch(ShelfglowEvent.Select(2))
        assertEquals(2, h.state.selectedIndex)
        assertEquals(0, h.stats.rejectedCount)
        assertEquals(ShelfglowMark.REFLOWED, h.lastMark)
    }
}
