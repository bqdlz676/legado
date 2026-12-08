package io.legado.app.core.host.peonyweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 牡丹纹压印·压深纸厚纯 JVM 单测：正例（未压穿）/ 边界（临界深度、薄纸零深）/
 * 非法（压深为负、纸厚为负、纸厚为零）三类齐，断言均为具体值。
 */
class PeonyweightHostTest {

    private fun host() = PeonyweightHost()

    private fun press(h: PeonyweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Press(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
    }

    @Test
    fun `ready when shallow press stays under the pierce threshold`() {
        val h = host()
        press(h, 5, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(3, h.state.convexHeight)
        assertEquals(5, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded when press depth pierces the paper`() {
        val h = host()
        press(h, 7, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(5, h.state.convexHeight)
        assertEquals(6, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals("peonyweight-pierce", h.lastHint)
        assertEquals(1, h.stats.pierceCount)
    }

    @Test
    fun `depth equal to threshold does not pierce`() {
        val h = host()
        press(h, 3, 5)
        assertEquals(3, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(2, h.state.convexHeight)
        assertEquals(3, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `one pixel deep pierces a one pixel thin paper`() {
        val h = host()
        press(h, 1, 1)
        assertEquals(0, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(0, h.state.convexHeight)
        assertEquals(1, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `six depth on ten paper stays ready at the bound`() {
        val h = host()
        press(h, 6, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.convexHeight)
        assertEquals(6, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `shallow press on thick paper keeps a ready convex`() {
        val h = host()
        press(h, 10, 20)
        assertEquals(12, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(7, h.state.convexHeight)
        assertEquals(10, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep press on thick paper pierces and suggests threshold`() {
        val h = host()
        press(h, 15, 20)
        assertEquals(12, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(11, h.state.convexHeight)
        assertEquals(12, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `empty when paper thickness is zero`() {
        val h = host()
        press(h, 5, 0)
        assertEquals(WeightMark.PAPER_ZERO, h.lastMark)
        assertEquals("peonyweight-paper-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `failed when press depth is negative`() {
        val h = host()
        press(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("peonyweight-invalid-input", h.lastHint)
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
    fun `reset clears result but keeps cumulative stats`() {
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
    fun `four depth on eight paper sits on the threshold`() {
        val h = host()
        press(h, 4, 8)
        assertEquals(4, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(3, h.state.convexHeight)
        assertEquals(4, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `ten depth on fifteen paper pierces the mid band`() {
        val h = host()
        press(h, 10, 15)
        assertEquals(9, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(7, h.state.convexHeight)
        assertEquals(9, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero depth on two paper stays ready`() {
        val h = host()
        press(h, 0, 2)
        // why：临界深度由纸厚决定（PaperThickness × PIERCE_NUM3 / PIERCE_DEN5，整数整除），2×3/5=1，与压深无关；压深 0 未穿、凸高与建议压深仍为 0。
        assertEquals(1, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(0, h.state.convexHeight)
        assertEquals(0, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `negative depth beats zero paper into failed`() {
        val h = host()
        press(h, -3, 0)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
    }

    @Test
    fun `nine depth on ten paper pierces to a six pixel suggestion`() {
        val h = host()
        press(h, 9, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(6, h.state.convexHeight)
        assertEquals(6, h.state.suggestedPressDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }
}
