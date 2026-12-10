package io.legado.app.core.host.shelfproscaenium3

import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Event
import io.legado.app.core.host.shelfproscaenium3.ShelfProscaenium3Host
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Mark
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Stage
import io.legado.app.core.host.shelfproscaenium3.Shelfproscaenium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台口状态机单测：正例（柱数台深齐备落 Ready、宽感折算）/ 边界（逼仄闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设柱数先报台深、Failed 预留收口）三类齐，断言均为具体值。
 */
class ShelfProscaenium3HostTest {

    private fun host() = ShelfProscaenium3Host()

    @Test
    fun `fresh host starts empty with zero frontage and not narrow`() {
        val h = host()
        assertEquals(Shelfproscaenium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.frontage, 1e-6f)
        assertFalse(h.state.narrow)
        assertNull(h.reason)
    }

    @Test
    fun `columns then stage settles ready with configured spec`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(3500))
        assertEquals(Shelfproscaenium3Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.columns)
        assertEquals(3500, h.state.spec.stageMm)
    }

    @Test
    fun `full columns and deep stage caps frontage at one`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(15))
        h.dispatch(Shelfproscaenium3Event.SetStage(6000))
        assertEquals(1f, h.state.frontage, 1e-6f)
        assertFalse(h.state.narrow)
        assertEquals(Shelfproscaenium3Stage.Ready, h.stage)
    }

    @Test
    fun `three columns and shallow stage compute low frontage`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(3))
        h.dispatch(Shelfproscaenium3Event.SetStage(1500))
        // 3/15×0.45 + 1500/6000×0.55 = 0.09 + 0.1375 = 0.2275。
        assertEquals(0.2275f, h.state.frontage, 1e-3f)
        assertTrue(h.state.narrow)
    }

    @Test
    fun `eight columns and mid stage compute mid frontage`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(3500))
        // 8/15×0.45 + 3500/6000×0.55 = 0.24 + 0.3208 = 0.5608。
        assertEquals(0.5608f, h.state.frontage, 1e-3f)
        assertFalse(h.state.narrow)
    }

    @Test
    fun `stage below two thousand two hundred marks narrow`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(2000))
        assertTrue(h.state.narrow)
        assertEquals(1, h.stats.narrowCount)
        assertEquals(Shelfproscaenium3Mark.NARROW, h.lastMark)
        assertEquals(Shelfproscaenium3Stage.Degraded, h.stage)
    }

    @Test
    fun `second columns dispatch does not double count narrow`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(2000))
        assertEquals(1, h.stats.narrowCount)
        h.dispatch(Shelfproscaenium3Event.SetColumns(5))
        assertEquals(1, h.stats.narrowCount)
    }

    @Test
    fun `stage at two thousand two hundred stays not narrow`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(2200))
        assertFalse(h.state.narrow)
        assertEquals(0, h.stats.narrowCount)
    }

    @Test
    fun `columns below three clamps to minimum`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(0))
        assertEquals(3, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Shelfproscaenium3Mark.CLAMPED, h.lastMark)
        assertEquals(Shelfproscaenium3Stage.Degraded, h.stage)
    }

    @Test
    fun `columns above fifteen clamps to maximum`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(30))
        assertEquals(15, h.state.spec.columns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stage below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(800))
        assertEquals(1500, h.state.spec.stageMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stage above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(9000))
        assertEquals(6000, h.state.spec.stageMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stage before columns is rejected and stays empty`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetStage(3000))
        assertEquals(Shelfproscaenium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfproscaenium3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same columns repeat is idempotent`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(3500))
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5608f, h.state.frontage, 1e-3f)
    }

    @Test
    fun `same stage repeat is idempotent`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(3500))
        h.dispatch(Shelfproscaenium3Event.SetStage(3500))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3500, h.state.spec.stageMm)
    }

    @Test
    fun `first field set alone does not judge narrow`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(3))
        assertFalse(h.state.narrow)
        assertEquals(0f, h.state.frontage, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(0))
        h.dispatch(Shelfproscaenium3Event.SetStage(800))
        h.dispatch(Shelfproscaenium3Event.Reset)
        assertEquals(Shelfproscaenium3Stage.Empty, h.stage)
        assertEquals(3, h.state.spec.columns)
        assertEquals(1500, h.state.spec.stageMm)
        assertEquals(0f, h.state.frontage, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(0))
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        assertEquals(Shelfproscaenium3Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(3500))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertTrue(snap.containsKey("narrowCount"))
        val emptySnap = Shelfproscaenium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset retains rejected narrow idempotent counters`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetStage(3000))
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        h.dispatch(Shelfproscaenium3Event.SetStage(2000))
        h.dispatch(Shelfproscaenium3Event.SetStage(2000))
        h.dispatch(Shelfproscaenium3Event.Reset)
        assertEquals(Shelfproscaenium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.narrowCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tallies event success clamped`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetColumns(0))
        h.dispatch(Shelfproscaenium3Event.SetStage(800))
        h.dispatch(Shelfproscaenium3Event.SetColumns(8))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 依同件多数用例口径：非幂等派发即计 success（含 clamped），与 degraded-sticky 用例一致。
        assertEquals(3, snap["successCount"])
        assertEquals(2, snap["clampedCount"])
    }

    @Test
    fun `stage before columns does not count as success`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetStage(3000))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat rejected stage before columns keeps empty stage`() {
        val h = host()
        h.dispatch(Shelfproscaenium3Event.SetStage(3000))
        h.dispatch(Shelfproscaenium3Event.SetStage(4000))
        assertEquals(Shelfproscaenium3Stage.Empty, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
