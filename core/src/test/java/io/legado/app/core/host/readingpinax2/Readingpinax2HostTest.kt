package io.legado.app.core.host.readingpinax2

import io.legado.app.core.host.readingpinax2.Readingpinax2Event
import io.legado.app.core.host.readingpinax2.Readingpinax2Host
import io.legado.app.core.host.readingpinax2.Readingpinax2Mark
import io.legado.app.core.host.readingpinax2.Readingpinax2Stage
import io.legado.app.core.host.readingpinax2.Readingpinax2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版牍架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingpinax2HostTest {

    @Test
    fun `fresh host starts empty with zero reach and not cramped`() {
        val h = Readingpinax2Host()
        assertEquals(Readingpinax2Stage.Empty, h.stage)
        assertEquals(0f, h.state.reach, 1e-6f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `widest rail and fewest tablets compute full reach`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(1))
        h.dispatch(Readingpinax2Event.SetRail(2000))
        assertEquals(1f, h.state.reach, 1e-6f)
        assertFalse(h.state.cramped)
        assertEquals(Readingpinax2Stage.Ready, h.stage)
    }

    @Test
    fun `narrowest rail and most tablets compute floor reach`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(10))
        h.dispatch(Readingpinax2Event.SetRail(500))
        assertEquals(0.15f, h.state.reach, 1e-3f)
        assertTrue(h.state.cramped)
    }

    @Test
    fun `mid tablets and mid rail compute middle reach`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(1250))
        assertEquals(0.5972f, h.state.reach, 1e-3f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `rail below seven hundred marks cramped`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(600))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(Readingpinax2Mark.CRAMPED, h.lastMark)
        assertEquals(Readingpinax2Stage.Degraded, h.stage)
    }

    @Test
    fun `rail at seven hundred stays not cramped`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(700))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `tablets below one and above ten both clamp`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(0))
        assertEquals(1, h.state.spec.tablets)
        h.dispatch(Readingpinax2Event.SetTablets(11))
        assertEquals(10, h.state.spec.tablets)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingpinax2Stage.Degraded, h.stage)
    }

    @Test
    fun `rail below five hundred and above two thousand both clamp`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(400))
        assertEquals(500, h.state.spec.railMm)
        h.dispatch(Readingpinax2Event.SetRail(2200))
        assertEquals(2000, h.state.spec.railMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `rail before tablets is rejected and stays empty`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetRail(1250))
        assertEquals(Readingpinax2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingpinax2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same tablets and rail are idempotent`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(1250))
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(1250))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(5, h.state.spec.tablets)
        assertEquals(1250, h.state.spec.railMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(0))
        h.dispatch(Readingpinax2Event.SetRail(400))
        h.dispatch(Readingpinax2Event.Reset)
        assertEquals(Readingpinax2Stage.Empty, h.stage)
        assertEquals(1, h.state.spec.tablets)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `switching tablets recomputes reach`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(1))
        h.dispatch(Readingpinax2Event.SetRail(2000))
        h.dispatch(Readingpinax2Event.SetTablets(10))
        assertEquals(0.6f, h.state.reach, 1e-6f)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingpinax2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设版数 + 设架宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(5))
        h.dispatch(Readingpinax2Event.SetRail(1250))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设版数下限 1、架宽未设取 500，顺手 = 500/2000×0.6 + (10-1)/9×0.4 = 0.55；默认架宽 500 落 700 闸门内。
    @Test
    fun `tablets only blends minimum rail part`() {
        val h = Readingpinax2Host()
        h.dispatch(Readingpinax2Event.SetTablets(1))
        assertEquals(0.55f, h.state.reach, 1e-3f)
        assertTrue(h.state.cramped)
    }
}
