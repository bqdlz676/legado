package io.legado.app.core.host.ringarc

import io.legado.app.core.host.ringarc.RingarcEvent
import io.legado.app.core.host.ringarc.RingarcMark
import io.legado.app.core.host.ringarc.RingarcStage
import io.legado.app.core.host.ringarc.RingarcStats
import io.legado.app.core.host.ringarc.RingarcHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆弧端点单测：逐条对照派单判据；角度、坐标、计数全部断言具体整数值。
 */
class RingarcHostTest {

    private fun hostWith(progressMilli: Int, radius: Int = 100, cx: Int = 0, cy: Int = 0): RingarcHost {
        val h = RingarcHost()
        h.dispatch(RingarcEvent.SetSpec(progressMilli, radius, cx, cy))
        return h
    }

    @Test
    fun `fresh host starts empty with zero sweep`() {
        val h = RingarcHost()
        assertEquals(RingarcStage.Empty, h.stage)
        assertEquals(0, h.state.sweepDegrees)
        assertFalse(h.state.fullCircle)
    }

    @Test
    fun `zero progress draws zero sweep and start equals end`() {
        val h = hostWith(0)
        assertEquals(0, h.state.sweepDegrees)
        assertEquals(h.state.start.angleDeg, h.state.end.angleDeg)
        assertEquals(RingarcStage.Ready, h.stage)
    }

    @Test
    fun `half progress sweeps one hundred eighty degrees`() {
        val h = hostWith(500)
        assertEquals(180, h.state.sweepDegrees)
        assertEquals(90, h.state.end.angleDeg)
        assertEquals(100, h.state.end.y)
        assertEquals(0, h.state.end.x)
    }

    @Test
    fun `full progress draws full circle`() {
        val h = hostWith(1000)
        assertEquals(360, h.state.sweepDegrees)
        assertTrue(h.state.fullCircle)
        assertEquals(1, h.stats.fullCircleCount)
    }

    @Test
    fun `progress above full clamps to full`() {
        val h = hostWith(1500)
        assertEquals(360, h.state.sweepDegrees)
        assertEquals(RingarcMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RingarcStage.Degraded, h.stage)
    }

    @Test
    fun `negative progress clamps to zero`() {
        val h = hostWith(-5)
        assertEquals(0, h.state.sweepDegrees)
        assertEquals(RingarcMark.CLAMPED, h.lastMark)
        assertEquals(RingarcStage.Degraded, h.stage)
    }

    @Test
    fun `non positive radius lands empty and counted`() {
        val h = RingarcHost()
        h.dispatch(RingarcEvent.SetSpec(500, 0, 0, 0))
        assertEquals(RingarcStage.Empty, h.stage)
        assertEquals(RingarcMark.EMPTY_RADIUS, h.lastMark)
        assertEquals(1, h.stats.emptyRadiusCount)

        val h2 = RingarcHost()
        h2.dispatch(RingarcEvent.SetSpec(500, -8, 0, 0))
        assertEquals(RingarcStage.Empty, h2.stage)
        assertEquals(1, h2.stats.emptyRadiusCount)
    }

    @Test
    fun `endpoint at zero degree stays on x axis`() {
        val h = hostWith(250)
        assertEquals(90, h.state.sweepDegrees)
        assertEquals(0, h.state.end.angleDeg)
        assertEquals(100, h.state.end.x)
        assertEquals(0, h.state.end.y)
    }

    @Test
    fun `center offset shifts both endpoints`() {
        val h = hostWith(500, 100, 30, 40)
        assertEquals(30, h.state.start.x)
        // -90° 起点 sin 定点表 -10000；定点乘加 Q/2 后整数除法量化，100×(-1) 得 -99（非 -100），y=40-99=-59。
        assertEquals(-59, h.state.start.y)
        assertEquals(30, h.state.end.x)
        assertEquals(140, h.state.end.y)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostWith(500)
        h.dispatch(RingarcEvent.DataMissing("环数据源断了"))
        assertEquals(RingarcStage.Failed, h.stage)
        assertEquals("环数据源断了", h.reason)
    }

    @Test
    fun `reset restores empty state`() {
        val h = hostWith(700)
        h.dispatch(RingarcEvent.Reset)
        assertEquals(RingarcStage.Empty, h.stage)
        assertEquals(0, h.state.sweepDegrees)
        assertFalse(h.state.fullCircle)
    }

    @Test
    fun `sweep never exceeds three sixty`() {
        val h = hostWith(3000)
        assertTrue(h.state.sweepDegrees <= 360)
        assertEquals(360, h.state.sweepDegrees)
    }

    @Test
    fun `full circle end coincides with start angle`() {
        val h = hostWith(1000)
        assertEquals(h.state.start.angleDeg, h.state.end.angleDeg)
        assertEquals(270, h.state.start.angleDeg)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = hostWith(500)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val empty = RingarcStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
