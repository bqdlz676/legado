package io.legado.app.core.host.latticedepth

import io.legado.app.core.host.latticedepth.DepthEvent
import io.legado.app.core.host.latticedepth.DepthStage
import io.legado.app.core.host.latticedepth.DepthVerdict
import io.legado.app.core.host.latticedepth.LatticedepthHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深测算单测：正例（未压穿、凸起与建议值）/ 边界（恰好阈值、超阈值压穿、压深取整）/
 * 非法（压深为 0、纸厚非正、压深为负、装载失败）三类齐，断言均为具体值。
 */
class LatticedepthHostTest {

    private fun host() = LatticedepthHost()

    @Test
    fun `moderate depth ready`() {
        val h = host()
        h.dispatch(DepthEvent.Press(6, 10, 3000L))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(DepthVerdict.PLAIN, h.lastMark)
        assertFalse(h.state.through)
        assertEquals(4, h.state.bumpHeight)
        assertEquals(6, h.state.suggestDepth)
        assertEquals(3000L, h.state.nowMs)
    }

    @Test
    fun `light depth ready small bump`() {
        val h = host()
        h.dispatch(DepthEvent.Press(4, 10, 3001L))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(2, h.state.bumpHeight)
        assertEquals(4, h.state.suggestDepth)
        assertFalse(h.state.through)
    }

    @Test
    fun `depth equal threshold not through`() {
        val h = host()
        h.dispatch(DepthEvent.Press(3, 5, 3002L))
        assertEquals(DepthStage.Ready, h.stage)
        assertFalse(h.state.through)
        assertEquals(2, h.state.bumpHeight)
        assertEquals(3, h.state.suggestDepth)
    }

    @Test
    fun `depth nine paper fifteen equal threshold`() {
        val h = host()
        h.dispatch(DepthEvent.Press(9, 15, 3003L))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(6, h.state.bumpHeight)
        assertEquals(9, h.state.suggestDepth)
    }

    @Test
    fun `over threshold through degraded`() {
        val h = host()
        h.dispatch(DepthEvent.Press(8, 10, 3004L))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(DepthVerdict.THROUGH, h.lastMark)
        assertTrue(h.state.through)
        assertEquals(5, h.state.bumpHeight)
        assertEquals(6, h.state.suggestDepth)
    }

    @Test
    fun `over threshold small paper through`() {
        val h = host()
        h.dispatch(DepthEvent.Press(4, 5, 3005L))
        assertEquals(DepthStage.Degraded, h.stage)
        assertTrue(h.state.through)
        assertEquals(2, h.state.bumpHeight)
        assertEquals(3, h.state.suggestDepth)
    }

    @Test
    fun `one unit depth bump floors to zero`() {
        val h = host()
        h.dispatch(DepthEvent.Press(1, 5, 3006L))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(0, h.state.bumpHeight)
        assertEquals(1, h.state.suggestDepth)
    }

    @Test
    fun `depth zero settles empty`() {
        val h = host()
        h.dispatch(DepthEvent.Press(0, 10, 3007L))
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(DepthVerdict.INVALID, h.lastMark)
        assertEquals(0, h.state.bumpHeight)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero paper settles failed`() {
        val h = host()
        h.dispatch(DepthEvent.Press(6, 0, 3008L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals("paper thickness non-positive or depth negative", h.reason)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative paper settles failed`() {
        val h = host()
        h.dispatch(DepthEvent.Press(6, -3, 3009L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(0, h.state.bumpHeight)
    }

    @Test
    fun `negative depth settles failed`() {
        val h = host()
        h.dispatch(DepthEvent.Press(-2, 10, 3010L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(DepthVerdict.INVALID, h.lastMark)
    }

    @Test
    fun `fault event carries reason`() {
        val h = host()
        h.dispatch(DepthEvent.Fault("paper gauge offline", 3011L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals("paper gauge offline", h.reason)
    }

    @Test
    fun `reset clears layout`() {
        val h = host()
        h.dispatch(DepthEvent.Press(8, 10, 3012L))
        h.dispatch(DepthEvent.Reset)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(0, h.state.bumpHeight)
        assertEquals(0, h.state.suggestDepth)
        assertFalse(h.state.through)
    }

    @Test
    fun `deep heavy paper ready`() {
        val h = host()
        h.dispatch(DepthEvent.Press(12, 25, 3013L))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(12, h.state.suggestDepth)
        assertEquals(8, h.state.bumpHeight)
    }

    @Test
    fun `stats record press and through counts`() {
        val h = host()
        h.dispatch(DepthEvent.Press(6, 10, 3014L))
        h.dispatch(DepthEvent.Press(8, 10, 3015L))
        h.dispatch(DepthEvent.Press(0, 10, 3016L))
        assertEquals(3, h.stats.pressCount)
        assertEquals(1, h.stats.throughCount)
        assertEquals(1, h.stats.emptyCount)
        assertTrue(h.stats.snapshot().containsKey("throughCount"))
    }
}
