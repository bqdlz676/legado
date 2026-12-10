package io.legado.app.core.host.shelfcrepidoma2

import io.legado.app.core.host.shelfcrepidoma2.Shelfcrepidoma2Event
import io.legado.app.core.host.shelfcrepidoma2.ShelfCrepidoma2Host
import io.legado.app.core.host.shelfcrepidoma2.Shelfcrepidoma2Mark
import io.legado.app.core.host.shelfcrepidoma2.Shelfcrepidoma2Stage
import io.legado.app.core.host.shelfcrepidoma2.ShelfCrepidoma2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 台基座状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfCrepidoma2HostTest {

    @Test
    fun `fresh host starts empty with zero podium and not buried`() {
        val h = ShelfCrepidoma2Host()
        assertEquals(Shelfcrepidoma2Stage.Empty, h.stage)
        assertEquals(0f, h.state.podium, 1e-6f)
        assertFalse(h.state.buried)
    }

    @Test
    fun `full steps and full platform computes full podium`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(7))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(900))
        assertEquals(1f, h.state.podium, 1e-6f)
        assertEquals(Shelfcrepidoma2Stage.Ready, h.stage)
    }

    @Test
    fun `min steps and min platform computes low podium`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(1))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(150))
        assertEquals(0.156f, h.state.podium, 1e-3f)
    }

    @Test
    fun `mid steps and mid platform computes middle podium`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(525))
        assertEquals(0.5779f, h.state.podium, 1e-3f)
    }

    @Test
    fun `platform two hundred is buried and two fifty is not`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(200))
        assertTrue(h.state.buried)
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(250))
        assertFalse(h.state.buried)
    }

    @Test
    fun `steps below one and above seven both clamp`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(-3))
        assertEquals(1, h.state.spec.steps)
        h.dispatch(Shelfcrepidoma2Event.SetSteps(12))
        assertEquals(7, h.state.spec.steps)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfcrepidoma2Stage.Degraded, h.stage)
    }

    @Test
    fun `platform below one fifty and above nine hundred both clamp`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(80))
        assertEquals(150, h.state.spec.platformMm)
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(1200))
        assertEquals(900, h.state.spec.platformMm)
        // 旧 was 为旧主件行为，当前实现已修正：两条越界台座宽各钳一次（主件 ShelfCrepidoma2Host.kt:170-173），clampedCount=2。
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting platform before steps stays empty and rejected`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(300))
        assertEquals(Shelfcrepidoma2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfcrepidoma2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical steps is idempotent`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(525))
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfcrepidoma2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical platform is idempotent`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(525))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(525))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfcrepidoma2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `low platform marks buried and counts`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(200))
        assertTrue(h.state.buried)
        assertEquals(1, h.stats.buriedCount)
        assertEquals(Shelfcrepidoma2Mark.BURIED, h.lastMark)
        assertEquals(Shelfcrepidoma2Stage.Degraded, h.stage)
    }

    @Test
    fun `platform two forty nine is buried and two fifty stays open`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(249))
        assertTrue(h.state.buried)
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(250))
        assertFalse(h.state.buried)
        assertEquals(1, h.stats.buriedCount)
    }

    @Test
    fun `clamped steps marks clamped and degrades`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(12))
        assertEquals(Shelfcrepidoma2Mark.CLAMPED, h.lastMark)
        assertEquals(Shelfcrepidoma2Stage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(12))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(1200))
        h.dispatch(Shelfcrepidoma2Event.Reset)
        assertEquals(Shelfcrepidoma2Stage.Empty, h.stage)
        assertEquals(1, h.state.spec.steps)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(12))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfCrepidoma2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `buried flag does not fire before platform is set`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        assertFalse(h.state.buried)
        assertEquals(0, h.stats.buriedCount)
    }

    @Test
    fun `reset retains rejected buried idempotent counters`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(300))
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(200))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(200))
        h.dispatch(Shelfcrepidoma2Event.Reset)
        assertEquals(Shelfcrepidoma2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.buriedCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tallies event success clamped`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(-3))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(80))
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 依 DP2 口径：success 含被接受的 clamped 事件；两条钳制 + 一条普通共 3 次。
        assertEquals(3, snap["successCount"])
        assertEquals(2, snap["clampedCount"])
    }

    @Test
    fun `platform before steps does not count as success`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(300))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat rejected platform before steps keeps empty stage`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(300))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(400))
        assertEquals(Shelfcrepidoma2Stage.Empty, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `repeated steps event does not re-count buried`() {
        val h = ShelfCrepidoma2Host()
        h.dispatch(Shelfcrepidoma2Event.SetSteps(4))
        h.dispatch(Shelfcrepidoma2Event.SetPlatform(200))
        assertTrue(h.state.buried)
        assertEquals(1, h.stats.buriedCount)
        h.dispatch(Shelfcrepidoma2Event.SetSteps(5))
        assertTrue(h.state.buried)
        assertEquals(1, h.stats.buriedCount)
    }
}
