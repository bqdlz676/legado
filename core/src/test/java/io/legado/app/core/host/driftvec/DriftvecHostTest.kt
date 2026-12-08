package io.legado.app.core.host.driftvec

import io.legado.app.core.host.driftvec.DriftvecHost
import io.legado.app.core.host.driftvec.VecEvent
import io.legado.app.core.host.driftvec.VecStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 矢量漂移单测：正例（合法倾角出位移）/ 边界（零角、±90、零量程、小量程截断）/
 * 非法（负量程、越界倾角钳制）三类齐，断言均为具体值。
 */
class DriftvecHostTest {

    private fun host() = DriftvecHost()

    @Test
    fun `zero angles yield zero displacement and ready`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, 0, 100, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(0, h.state.dx)
        assertEquals(0, h.state.dy)
        assertFalse(h.state.boundaryTouched)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `positive ninety degree x hits boundary`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(90, 0, 100, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(100, h.state.dx)
        assertEquals(0, h.state.dy)
        assertTrue(h.state.boundaryTouched)
    }

    @Test
    fun `negative ninety degree y hits boundary`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, -90, 100, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(0, h.state.dx)
        assertEquals(-100, h.state.dy)
        assertTrue(h.state.boundaryTouched)
    }

    @Test
    fun `half angle yields half displacement`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(45, 0, 100, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(50, h.state.dx)
        assertFalse(h.state.boundaryTouched)
    }

    @Test
    fun `thirty degree on ninety max gives proportional displacement`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, 30, 90, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(30, h.state.dy)
        assertFalse(h.state.boundaryTouched)
    }

    @Test
    fun `both axes mixed signs keep respective signs`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(30, -60, 90, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(30, h.state.dx)
        assertEquals(-60, h.state.dy)
        assertFalse(h.state.boundaryTouched)
    }

    @Test
    fun `max displacement zero is empty state`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(10, 10, 0, 1000L))
        assertEquals(VecStage.Empty, h.stage)
        assertEquals(0, h.state.dx)
        assertEquals(0, h.state.dy)
        assertFalse(h.state.boundaryTouched)
    }

    @Test
    fun `negative max displacement is failed state`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, 0, -5, 1000L))
        assertEquals(VecStage.Failed, h.stage)
        assertEquals(0, h.state.dx)
        assertEquals(0, h.state.dy)
    }

    @Test
    fun `over ninety angle clamped to ceiling and degraded`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(120, 0, 100, 1000L))
        assertEquals(VecStage.Degraded, h.stage)
        assertEquals(90, h.state.angleX)
        assertEquals(100, h.state.dx)
        assertTrue(h.state.clamped)
        assertTrue(h.state.boundaryTouched)
    }

    @Test
    fun `under negative ninety angle clamped and degraded`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, -130, 100, 1000L))
        assertEquals(VecStage.Degraded, h.stage)
        assertEquals(-90, h.state.angleY)
        assertEquals(-100, h.state.dy)
        assertTrue(h.state.clamped)
    }

    @Test
    fun `angle ninety one degraded after clamp`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(-91, 45, 90, 1000L))
        assertEquals(VecStage.Degraded, h.stage)
        assertEquals(-90, h.state.angleX)
        assertEquals(-90, h.state.dx)
        assertEquals(45, h.state.dy)
    }

    @Test
    fun `reset returns empty sentinel`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(90, 90, 80, 1000L))
        h.dispatch(VecEvent.Reset)
        assertEquals(VecStage.Empty, h.stage)
        assertEquals(0, h.state.dx)
        assertEquals(0, h.state.dy)
        assertEquals(0, h.state.maxDisplacement)
    }

    @Test
    fun `small max displacement rounds fractional displacement down`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(45, 0, 1, 1000L))
        assertEquals(VecStage.Ready, h.stage)
        assertEquals(0, h.state.dx)
    }

    @Test
    fun `boundary touched on y axis only`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, 90, 80, 1000L))
        assertEquals(0, h.state.dx)
        assertEquals(80, h.state.dy)
        assertTrue(h.state.boundaryTouched)
    }

    @Test
    fun `stats accumulate ready and boundary hits`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(90, 0, 100, 1000L))
        h.dispatch(VecEvent.Tilt(30, 30, 90, 1000L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.tiltCount)
        assertEquals(2, h.stats.readyCount)
        assertEquals(1, h.stats.boundaryHits)
        assertEquals(100, h.stats.peakAbsDx)
    }

    @Test
    fun `event timestamp is recorded without system clock`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(1, 1, 10, 1700000000000L))
        assertEquals(1700000000000L, h.lastEventMs)
    }

    // 对账 · 复位只清零矢量面孔，累计事件量与采样条数保留。
    @Test
    fun `reset keeps cumulative counts`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(90, 0, 100, 1000L))
        h.dispatch(VecEvent.Tilt(30, 30, 90, 1000L))
        h.dispatch(VecEvent.Reset)
        // Reset 本身计入事件总数（DriftvecHost:41），两次 Tilt + Reset 合计 3
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.tiltCount)
    }

    // 对账 · 非法量程与越界倾角分别进 failed / degraded 计数。
    @Test
    fun `failed and degraded counters are reported`() {
        val h = host()
        h.dispatch(VecEvent.Tilt(0, 0, -5, 1000L))
        h.dispatch(VecEvent.Tilt(120, 0, 100, 1000L))
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.degradedCount)
    }
}
