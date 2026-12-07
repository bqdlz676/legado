package io.legado.app.core.host.shadowwipe

import io.legado.app.core.host.shadowwipe.WipeEvent
import io.legado.app.core.host.shadowwipe.WipeMark
import io.legado.app.core.host.shadowwipe.WipeStage
import io.legado.app.core.host.shadowwipe.ShadowwipeHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页扫影单测：正例（未过中线 / 已过中线）/ 边界（进度界、残余归零、历史上限）/
 * 非法（负带宽、负时间戳），断言均为具体值。
 */
class ShadowwipeHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShadowwipeHost()
        assertEquals(WipeStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertFalse(h.state.crossedMid)
    }

    @Test
    fun `sweep three hundred leaves midline and eighty four residual`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 120, 1000L))
        assertEquals(WipeStage.Ready, h.stage)
        assertEquals(300, h.state.bands[0].position)
        assertFalse(h.state.crossedMid)
        assertEquals(84, h.state.bands[0].residualWidth)
    }

    @Test
    fun `sweep seven hundred crosses midline with thirty six residual`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(700, 120, 1000L))
        assertTrue(h.state.crossedMid)
        assertEquals(36, h.state.bands[0].residualWidth)
        assertEquals(1, h.stats.crossedCount)
    }

    @Test
    fun `negative progress is clamped to zero`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(-50, 120, 1000L))
        assertEquals(0, h.state.progress)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(120, h.state.bands[0].residualWidth)
    }

    @Test
    fun `progress above thousand is clamped to thousand`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(1200, 120, 1000L))
        assertEquals(1000, h.state.progress)
        assertEquals(0, h.state.bands[0].residualWidth)
    }

    @Test
    fun `negative band width is rejected`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, -1, 1000L))
        assertEquals(WipeMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.bands.isEmpty())
    }

    @Test
    fun `band width above thousand is clamped`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 1500, 1000L))
        assertEquals(1000, h.state.bandWidth)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `progress exactly five hundred does not cross`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(500, 120, 1000L))
        assertFalse(h.state.crossedMid)
        assertEquals(WipeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `residual width vanishes at full progress`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(1000, 120, 1000L))
        assertEquals(0, h.state.bands[0].residualWidth)
    }

    @Test
    fun `residual width keeps full band at zero progress`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(0, 120, 1000L))
        assertEquals(120, h.state.bands[0].residualWidth)
    }

    @Test
    fun `residual integer division drops fraction`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 121, 1000L))
        assertEquals(84, h.state.bands[0].residualWidth)
    }

    @Test
    fun `positive residual narrows band and residual`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 120, 1000L))
        h.dispatch(WipeEvent.Residual(30, 1001L))
        assertEquals(90, h.state.bandWidth)
        assertEquals(63, h.state.bands[0].residualWidth)
    }

    @Test
    fun `zero residual delta is rejected`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 120, 1000L))
        h.dispatch(WipeEvent.Residual(0, 1001L))
        assertEquals(WipeMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(120, h.state.bandWidth)
    }

    @Test
    fun `negative timestamp puts host into failed`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 120, -1L))
        assertEquals(WipeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 120, 1000L))
        h.dispatch(WipeEvent.Reset(1001L))
        assertEquals(WipeStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertEquals("", h.reason)
    }

    @Test
    fun `sweep after failed is rejected`() {
        val h = ShadowwipeHost()
        h.dispatch(WipeEvent.Sweep(300, 120, -1L))
        h.dispatch(WipeEvent.Sweep(400, 100, 1001L))
        assertEquals(WipeStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `history keeps at most four sweeps`() {
        val h = ShadowwipeHost()
        for (i in 1..5) {
            h.dispatch(WipeEvent.Sweep(i * 100, 120, 1000L + i))
        }
        assertEquals(4, h.state.bands.size)
        assertEquals(200, h.state.bands[0].progress)
        assertEquals(500, h.state.bands[3].progress)
    }
}
