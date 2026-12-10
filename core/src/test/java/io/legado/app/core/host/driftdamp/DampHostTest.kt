package io.legado.app.core.host.driftdamp

import io.legado.app.core.host.driftdamp.DampEvent
import io.legado.app.core.host.driftdamp.DampHost
import io.legado.app.core.host.driftdamp.DampStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阻尼推进单测：正例（合法阻尼出下一帧）/ 边界（满阻尼、零阻尼、残余 1 阈值、零位移）/
 * 非法（负阻尼、超量程阻尼钳制）三类齐，断言均为具体值。
 */
class DampHostTest {

    private fun host() = DampHost()

    @Test
    fun `full damping lands on target in one frame`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, 100, 0, 1000, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(100, h.state.nextX)
        assertEquals(0, h.state.nextY)
        assertEquals(0, h.state.residual)
        assertTrue(h.state.still)
    }

    @Test
    fun `half damping moves halfway to target`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, 100, 0, 500, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(50, h.state.nextX)
        assertEquals(50, h.state.residual)
        assertFalse(h.state.still)
    }

    @Test
    fun `quarter damping takes quarter of remaining gap`() {
        val h = host()
        h.dispatch(DampEvent.Damp(20, 0, 100, 0, 250, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(40, h.state.nextX)
        assertEquals(60, h.state.residual)
        assertFalse(h.state.still)
    }

    @Test
    fun `zero damping keeps current position`() {
        val h = host()
        h.dispatch(DampEvent.Damp(10, 0, 90, 0, 0, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(10, h.state.nextX)
        assertEquals(80, h.state.residual)
        assertFalse(h.state.still)
    }

    @Test
    fun `already at target stays still`() {
        val h = host()
        h.dispatch(DampEvent.Damp(30, 30, 30, 30, 500, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(0, h.state.residual)
        assertTrue(h.state.still)
    }

    @Test
    fun `residual one counts as still`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, 1, 0, 500, 1000L))
        assertEquals(0, h.state.nextX)
        assertEquals(1, h.state.residual)
        assertTrue(h.state.still)
    }

    @Test
    fun `residual two counts as active`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, 3, 0, 500, 1000L))
        assertEquals(1, h.state.nextX)
        assertEquals(2, h.state.residual)
        assertFalse(h.state.still)
    }

    @Test
    fun `negative damping is failed state`() {
        val h = host()
        h.dispatch(DampEvent.Damp(10, 0, 90, 0, -1, 1000L))
        assertEquals(DampStage.Failed, h.stage)
        assertEquals(10, h.state.nextX)
        assertFalse(h.state.still)
        assertEquals(-1, h.state.dampingPerMille)
    }

    @Test
    fun `over limit damping clamped to full damping`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, 80, 0, 1200, 1000L))
        assertEquals(DampStage.Degraded, h.stage)
        assertEquals(80, h.state.nextX)
        assertEquals(0, h.state.residual)
        assertTrue(h.state.still)
        assertEquals(1000, h.state.dampingPerMille)
    }

    @Test
    fun `zero current and target is empty state`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, 0, 0, 300, 1000L))
        assertEquals(DampStage.Empty, h.stage)
        assertEquals(0, h.state.residual)
        assertTrue(h.state.still)
    }

    @Test
    fun `negative target converges toward negative side`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 0, -100, 0, 500, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(-50, h.state.nextX)
        assertEquals(50, h.state.residual)
    }

    @Test
    fun `reset returns empty sentinel`() {
        val h = host()
        h.dispatch(DampEvent.Damp(10, 10, 90, 90, 500, 1000L))
        h.dispatch(DampEvent.Reset)
        assertEquals(DampStage.Empty, h.stage)
        assertEquals(0, h.state.nextX)
        assertEquals(0, h.state.nextY)
        assertEquals(0, h.state.residual)
    }

    @Test
    fun `large displacement delta keeps integer without overflow`() {
        val h = host()
        h.dispatch(DampEvent.Damp(1_000_000, 0, -1_000_000, 0, 500, 1000L))
        assertEquals(DampStage.Ready, h.stage)
        assertEquals(0, h.state.nextX)
        assertEquals(1_000_000, h.state.residual)
    }

    @Test
    fun `y axis steps independently of x axis`() {
        val h = host()
        h.dispatch(DampEvent.Damp(0, 10, 40, 60, 250, 1000L))
        assertEquals(10, h.state.nextX)
        assertEquals(22, h.state.nextY)
        assertEquals(68, h.state.residual)
        assertFalse(h.state.still)
    }

    @Test
    fun `stats count still frames and active frames`() {
        val h = host()
        h.dispatch(DampEvent.Damp(30, 30, 30, 30, 500, 1000L))
        h.dispatch(DampEvent.Damp(0, 0, 100, 0, 500, 1000L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.stillCount)
        assertEquals(1, h.stats.activeCount)
    }

    @Test
    fun `peak residual and total residual accumulate`() {
        val h = host()
        h.dispatch(DampEvent.Damp(20, 0, 100, 0, 250, 1000L))
        h.dispatch(DampEvent.Damp(0, 0, 100, 0, 500, 1000L))
        assertEquals(60, h.stats.peakResidual)
        assertEquals(110, h.stats.totalResidual)
    }

    // 对账 · 复位只清零帧面孔，累计事件量与推进条数保留。
    @Test
    fun `reset keeps cumulative counts`() {
        val h = host()
        h.dispatch(DampEvent.Damp(10, 10, 90, 90, 500, 1000L))
        h.dispatch(DampEvent.Damp(0, 0, 100, 0, 500, 1000L))
        h.dispatch(DampEvent.Reset)
        // Reset 本身计入事件总数（DampHost:52），两次 Damp + Reset 合计 3
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.dampCount)
    }

    // 对账 · 非法与越界分别进 failed / degraded 计数。
    @Test
    fun `failed and degraded counters are reported`() {
        val h = host()
        h.dispatch(DampEvent.Damp(10, 0, 90, 0, -1, 1000L))
        h.dispatch(DampEvent.Damp(0, 0, 80, 0, 1200, 1000L))
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.degradedCount)
    }
}
