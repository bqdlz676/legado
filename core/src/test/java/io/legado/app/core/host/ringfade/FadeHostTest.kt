package io.legado.app.core.host.ringfade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深递减单测：正例（线性递减齐备）/ 边界（末环等于 2、单环、整除步长）/
 * 非法（负数、事件缺失）三类齐，断言均为具体值。
 */
class FadeHostTest {

    private fun host() = FadeHost()

    @Test
    fun `ready depths decrease linearly`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(10, 5, 1000L))
        assertEquals(FadeStage.Ready, h.stage)
        assertEquals(listOf(10, 8, 6, 4, 2), h.state.depths)
        assertEquals(2, h.state.lastDepth)
        assertFalse(h.state.lastInsufficient)
        assertEquals(5, h.state.validRingCount)
    }

    @Test
    fun `last depth matches tail of depths`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(9, 5, 1001L))
        assertEquals(5, h.state.lastDepth)
        assertEquals(5, h.state.depths.last())
    }

    @Test
    fun `thin last ring marked insufficient`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(4, 4, 1002L))
        assertEquals(FadeStage.Degraded, h.stage)
        assertEquals(1, h.state.lastDepth)
        assertTrue(h.state.lastInsufficient)
        assertEquals(3, h.state.validRingCount)
        assertEquals(FadeMark.THIN, h.lastMark)
    }

    @Test
    fun `valid ring count counts depth at least two`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(4, 4, 1003L))
        assertEquals(listOf(4, 3, 2, 1), h.state.depths)
        assertEquals(3, h.state.validRingCount)
    }

    @Test
    fun `single ring degrades`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(8, 1, 1004L))
        assertEquals(FadeStage.Degraded, h.stage)
        assertEquals(listOf(8), h.state.depths)
        assertEquals(1, h.state.validRingCount)
    }

    @Test
    fun `zero ring count settles empty`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(8, 0, 1005L))
        assertEquals(FadeStage.Empty, h.stage)
        assertTrue(h.state.depths.isEmpty())
        assertEquals(0, h.state.lastDepth)
        assertEquals(FadeMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero start depth settles empty`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(0, 5, 1006L))
        assertEquals(FadeStage.Empty, h.stage)
        assertTrue(h.state.depths.isEmpty())
    }

    @Test
    fun `negative start depth settles failed`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(-1, 5, 1007L))
        assertEquals(FadeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(FadeMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative ring count settles failed`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(8, -2, 1008L))
        assertEquals(FadeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `depth never goes negative`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(3, 10, 1009L))
        assertTrue(h.state.depths.all { it >= 0 })
        assertEquals(10, h.state.depths.size)
    }

    @Test
    fun `reset clears snapshot to empty`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(10, 5, 1010L))
        h.dispatch(FadeEvent.Reset)
        assertEquals(FadeStage.Empty, h.stage)
        assertTrue(h.state.depths.isEmpty())
        assertEquals(0, h.state.validRingCount)
    }

    @Test
    fun `invalid event settles failed with reason`() {
        val h = host()
        h.dispatch(FadeEvent.Invalid("cast missing", 1011L))
        assertEquals(FadeStage.Failed, h.stage)
        assertEquals("cast missing", h.reason)
    }

    @Test
    fun `stats record cast and thin count`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(4, 4, 1012L))
        h.dispatch(FadeEvent.Cast(10, 5, 1013L))
        assertEquals(2, h.stats.castCount)
        assertEquals(1, h.stats.thinCount)
    }

    @Test
    fun `step uses floor integer division`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(9, 5, 1014L))
        assertEquals(listOf(9, 8, 7, 6, 5), h.state.depths)
    }

    @Test
    fun `depth list size equals ring count`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(12, 6, 1015L))
        assertEquals(6, h.state.depths.size)
    }

    @Test
    fun `last ms comes from event parameter`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(10, 5, 20240103L))
        assertEquals(20240103L, h.stats.lastMs)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(10, 5, 1016L))
        h.dispatch(FadeEvent.Reset)
        h.dispatch(FadeEvent.Invalid("x", 1017L))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `boundary depth equal two counts valid`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(10, 5, 1018L))
        assertEquals(2, h.state.depths.last())
        assertFalse(h.state.lastInsufficient)
    }

    @Test
    fun `stats depth sum accumulates`() {
        val h = host()
        h.dispatch(FadeEvent.Cast(10, 5, 1019L))
        h.dispatch(FadeEvent.Cast(9, 5, 1020L))
        assertEquals(19, h.stats.depthSum)
        assertEquals(10, h.stats.ringSum)
    }
}
