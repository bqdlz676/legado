package io.legado.app.core.host.readingperistylium3

import io.legado.app.core.host.readingperistylium3.Readingperistylium3Event
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Host
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Mark
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Stage
import io.legado.app.core.host.readingperistylium3.Readingperistylium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列柱回廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingperistylium3HostTest {

    @Test
    fun `fresh host starts empty with zero bound and not cramped`() {
        val h = Readingperistylium3Host()
        assertEquals(Readingperistylium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.bound, 1e-6f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set columns lands ready with configured columns`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        assertEquals(Readingperistylium3Stage.Ready, h.stage)
        assertEquals(16, h.state.spec.columns)
    }

    @Test
    fun `full columns and full walk computes full bound`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(28))
        h.dispatch(Readingperistylium3Event.SetWalk(3000))
        assertEquals(1f, h.state.bound, 1e-6f)
        assertEquals(Readingperistylium3Stage.Ready, h.stage)
    }

    @Test
    fun `min columns and min walk computes low bound`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(4))
        h.dispatch(Readingperistylium3Event.SetWalk(900))
        assertEquals(0.2293f, h.state.bound, 1e-3f)
    }

    @Test
    fun `mid values compute mid bound`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1950))
        assertEquals(0.6146f, h.state.bound, 1e-3f)
    }

    @Test
    fun `columns below four and above twenty eight both clamp`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(2))
        assertEquals(4, h.state.spec.columns)
        h.dispatch(Readingperistylium3Event.SetColumns(40))
        assertEquals(28, h.state.spec.columns)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingperistylium3Stage.Degraded, h.stage)
    }

    @Test
    fun `walk below nine hundred and above three thousand both clamp`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(600))
        assertEquals(900, h.state.spec.walkMm)
        h.dispatch(Readingperistylium3Event.SetWalk(4000))
        assertEquals(3000, h.state.spec.walkMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow walk below twelve hundred marks cramped and counts`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1100))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(Readingperistylium3Stage.Degraded, h.stage)
        assertEquals(Readingperistylium3Mark.CRAMPED, h.lastMark)
    }

    @Test
    fun `walk at twelve hundred stays not cramped`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1200))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `repeated same columns is idempotent`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1950))
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingperistylium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(16, h.state.spec.columns)
    }

    @Test
    fun `repeated same walk is idempotent`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1950))
        h.dispatch(Readingperistylium3Event.SetWalk(1950))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1950, h.state.spec.walkMm)
    }

    @Test
    fun `walk before columns is rejected and stays empty`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetWalk(1950))
        assertEquals(Readingperistylium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingperistylium3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(2))
        h.dispatch(Readingperistylium3Event.SetWalk(4000))
        h.dispatch(Readingperistylium3Event.Reset)
        assertEquals(Readingperistylium3Stage.Empty, h.stage)
        assertEquals(4, h.state.spec.columns)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingperistylium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柱数 + 设回廊宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1950))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满幅柱数 28、回廊宽未设取 900，围合 = 28/28×0.45 + 900/3000×0.55 = 0.615；回廊宽未设前不触发局促。
    @Test
    fun `columns only blends minimum walk part`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(28))
        assertEquals(0.615f, h.state.bound, 1e-3f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `repeated columns event does not re-count cramped`() {
        val h = Readingperistylium3Host()
        h.dispatch(Readingperistylium3Event.SetColumns(16))
        h.dispatch(Readingperistylium3Event.SetWalk(1100))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        h.dispatch(Readingperistylium3Event.SetColumns(20))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }
}
