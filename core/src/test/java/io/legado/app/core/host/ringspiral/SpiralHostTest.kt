package io.legado.app.core.host.ringspiral

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环距展开单测：正例（环数 / 外径齐备）/ 边界（单环、整除取整、零环零外径）/
 * 非法（负数、事件缺失）三类齐，断言均为具体值。
 */
class SpiralHostTest {

    private fun host() = SpiralHost()

    @Test
    fun `ready three rings spacing and inner diameter`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 30, 1000L))
        assertEquals(SpiralStage.Ready, h.stage)
        assertEquals(10, h.state.spacing)
        assertEquals(10, h.state.innerDiameter)
        assertFalse(h.state.needReduce)
    }

    @Test
    fun `ready two rings even spacing`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(2, 18, 1001L))
        assertEquals(SpiralStage.Ready, h.stage)
        assertEquals(9, h.state.spacing)
        assertEquals(0, h.state.innerDiameter)
    }

    @Test
    fun `spacing below three needs reduce`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(10, 20, 1002L))
        assertEquals(SpiralStage.Degraded, h.stage)
        assertEquals(2, h.state.spacing)
        assertTrue(h.state.needReduce)
        assertEquals(SpiralMark.REDUCE, h.lastMark)
    }

    @Test
    fun `single ring degrades to inner zero`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(1, 10, 1003L))
        assertEquals(SpiralStage.Degraded, h.stage)
        assertEquals(10, h.state.spacing)
        assertEquals(0, h.state.innerDiameter)
    }

    @Test
    fun `zero rings settles empty`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(0, 20, 1004L))
        assertEquals(SpiralStage.Empty, h.stage)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.innerDiameter)
        assertEquals(SpiralMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero outer diameter settles empty`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 0, 1005L))
        assertEquals(SpiralStage.Empty, h.stage)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.innerDiameter)
    }

    @Test
    fun `negative rings settles failed`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(-1, 20, 1006L))
        assertEquals(SpiralStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(SpiralMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative outer diameter settles failed`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, -5, 1007L))
        assertEquals(SpiralStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `inner diameter follows outer minus twice spacing`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(4, 20, 1008L))
        assertEquals(5, h.state.spacing)
        assertEquals(10, h.state.innerDiameter)
    }

    @Test
    fun `inner diameter never goes negative`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(2, 3, 1009L))
        assertTrue(h.state.innerDiameter >= 0)
    }

    @Test
    fun `reset clears snapshot to empty`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 30, 1010L))
        h.dispatch(SpiralEvent.Reset)
        assertEquals(SpiralStage.Empty, h.stage)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.innerDiameter)
    }

    @Test
    fun `invalid event settles failed with reason`() {
        val h = host()
        h.dispatch(SpiralEvent.Invalid("body missing", 1011L))
        assertEquals(SpiralStage.Failed, h.stage)
        assertEquals("body missing", h.reason)
    }

    @Test
    fun `stats record measure count`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 30, 1012L))
        h.dispatch(SpiralEvent.Measure(2, 18, 1013L))
        assertEquals(2, h.stats.measureCount)
    }

    @Test
    fun `stats record reduce count`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(10, 20, 1014L))
        h.dispatch(SpiralEvent.Measure(3, 30, 1015L))
        assertEquals(1, h.stats.reduceCount)
    }

    @Test
    fun `large values stay deterministic`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(5, 100, 1016L))
        assertEquals(20, h.state.spacing)
        assertEquals(60, h.state.innerDiameter)
    }

    @Test
    fun `spacing uses floor integer division`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 20, 1017L))
        assertEquals(6, h.state.spacing)
        assertEquals(8, h.state.innerDiameter)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 30, 1018L))
        h.dispatch(SpiralEvent.Reset)
        h.dispatch(SpiralEvent.Invalid("x", 1019L))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `last ms comes from event parameter`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 30, 20240101L))
        assertEquals(20240101L, h.stats.lastMs)
    }

    @Test
    fun `stats rings sum accumulates`() {
        val h = host()
        h.dispatch(SpiralEvent.Measure(3, 30, 1020L))
        h.dispatch(SpiralEvent.Measure(4, 20, 1021L))
        assertEquals(7, h.stats.ringsSum)
        assertEquals(50, h.stats.diameterSum)
    }
}
