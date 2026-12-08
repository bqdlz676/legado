package io.legado.app.core.host.gooseweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雁阵纹压印·压深纸厚纯 JVM 单测：正例（压深合规）/ 边界（恰抵五分之三、纸厚极薄）/
 * 非法（压深为负、纸厚为负、纸厚为零）三类齐，断言均为具体值。
 */
class GooseweightHostTest {

    private fun host() = GooseweightHost()

    private fun press(h: GooseweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Press(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
    }

    @Test
    fun `ready when depth meets three fifths of paper`() {
        val h = host()
        press(h, 6, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.convexHeight)
        assertEquals(6, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `degraded when depth pierces through the paper`() {
        val h = host()
        press(h, 7, 10)
        assertTrue(h.state.pierced)
        assertEquals(4, h.state.convexHeight)
        assertEquals(6, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals("gooseweight-pierce", h.lastHint)
        assertEquals(1, h.stats.pierceCount)
    }

    @Test
    fun `ready on small paper depth exactly at threshold`() {
        val h = host()
        press(h, 3, 5)
        assertEquals(3, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(2, h.state.convexHeight)
        assertEquals(3, h.state.suggestedPressDepth)
    }

    @Test
    fun `degraded when depth exceeds small paper threshold`() {
        val h = host()
        press(h, 4, 5)
        assertTrue(h.state.pierced)
        assertEquals(2, h.state.convexHeight)
        assertEquals(3, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `empty when paper thickness is zero`() {
        val h = host()
        press(h, 4, 0)
        assertEquals(WeightMark.PAPER_ZERO, h.lastMark)
        assertEquals("gooseweight-paper-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `failed when press depth is negative`() {
        val h = host()
        press(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("gooseweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when paper thickness is negative`() {
        val h = host()
        press(h, 5, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `zero depth leaves flat ready impression`() {
        val h = host()
        press(h, 0, 10)
        assertFalse(h.state.pierced)
        assertEquals(0, h.state.convexHeight)
        assertEquals(0, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `ready on fifteen paper depth nine at threshold`() {
        val h = host()
        press(h, 9, 15)
        assertEquals(9, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(6, h.state.convexHeight)
        assertEquals(9, h.state.suggestedPressDepth)
    }

    @Test
    fun `degraded on fifteen paper depth ten`() {
        val h = host()
        press(h, 10, 15)
        assertTrue(h.state.pierced)
        assertEquals(6, h.state.convexHeight)
        assertEquals(9, h.state.suggestedPressDepth)
    }

    @Test
    fun `tiny paper one pixel still clamps suggestion to one`() {
        val h = host()
        press(h, 1, 1)
        assertEquals(0, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(0, h.state.convexHeight)
        assertEquals(1, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `ready on twenty paper depth eleven`() {
        val h = host()
        press(h, 11, 20)
        assertEquals(12, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(7, h.state.convexHeight)
        assertEquals(11, h.state.suggestedPressDepth)
    }

    @Test
    fun `degraded on twenty paper depth thirteen`() {
        val h = host()
        press(h, 13, 20)
        assertTrue(h.state.pierced)
        assertEquals(12, h.state.thresholdDepth)
        assertEquals(8, h.state.convexHeight)
        assertEquals(12, h.state.suggestedPressDepth)
    }

    @Test
    fun `negative depth beats zero paper into failed`() {
        val h = host()
        press(h, -3, 0)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
    }

    @Test
    fun `ready on eight paper depth four at threshold`() {
        val h = host()
        press(h, 4, 8)
        assertEquals(4, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(2, h.state.convexHeight)
        assertEquals(4, h.state.suggestedPressDepth)
    }

    @Test
    fun `degraded on eight paper depth five`() {
        val h = host()
        press(h, 5, 8)
        assertTrue(h.state.pierced)
        assertEquals(4, h.state.thresholdDepth)
        assertEquals(3, h.state.convexHeight)
        assertEquals(4, h.state.suggestedPressDepth)
    }

    @Test
    fun `ready on thirty paper depth seventeen`() {
        val h = host()
        press(h, 17, 30)
        assertEquals(18, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(11, h.state.convexHeight)
        assertEquals(17, h.state.suggestedPressDepth)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        press(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.state.convexHeight)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(7, h.stats.depthTotal)
        assertEquals(10, h.stats.paperTotal)
    }

    @Test
    fun `压穿空态非法分项计数回查`() {
        val h = host()
        press(h, 7, 10)
        press(h, 4, 0)
        press(h, -1, 10)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `两条合规压深纸厚合计回查`() {
        val h = host()
        press(h, 6, 10)
        press(h, 9, 15)
        assertEquals(15, h.stats.depthTotal)
        assertEquals(25, h.stats.paperTotal)
    }
}
