package io.legado.app.core.host.shadowedge

import io.legado.app.core.host.shadowedge.Corner
import io.legado.app.core.host.shadowedge.EdgeEvent
import io.legado.app.core.host.shadowedge.EdgeMark
import io.legado.app.core.host.shadowedge.EdgeStage
import io.legado.app.core.host.shadowedge.ShadowedgeHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆角边影单测：正例（合法页宽与半径）/ 边界（零宽、半宽半径、收窄归零）/
 * 非法（负页宽、负时间戳），断言均为具体值。
 */
class ShadowedgeHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShadowedgeHost()
        assertEquals(EdgeStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertFalse(h.state.clipRequired)
    }

    @Test
    fun `measure eight hundred width forty radius yields twenty four band`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        assertEquals(EdgeStage.Ready, h.stage)
        assertEquals(4, h.state.bands.size)
        assertEquals(24, h.state.bands[0].bandWidth)
        assertEquals(24, h.state.bands[0].innerStart)
        assertEquals(776, h.state.bands[1].innerStart)
    }

    @Test
    fun `radius above half width is clamped`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 500, 1000L))
        assertEquals(400, h.state.cornerRadius)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(204, h.state.bands[0].bandWidth)
    }

    @Test
    fun `negative radius clamped to zero marks clipped and degraded`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, -10, 1000L))
        assertEquals(0, h.state.cornerRadius)
        assertEquals(4, h.state.bands[0].bandWidth)
        assertTrue(h.state.bands[0].clipped)
        assertTrue(h.state.clipRequired)
        assertEquals(EdgeStage.Degraded, h.stage)
    }

    @Test
    fun `zero width lands in empty state without bands`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(0, 20, 1000L))
        assertEquals(EdgeStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertFalse(h.state.clipRequired)
    }

    @Test
    fun `negative width puts host into failed`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(-8, 20, 1000L))
        assertEquals(EdgeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `max radius band does not clip`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 400, 1000L))
        assertFalse(h.state.bands[0].clipped)
        assertFalse(h.state.clipRequired)
    }

    @Test
    fun `positive shrink narrows radius and band`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        h.dispatch(EdgeEvent.Shrink(10, 1001L))
        assertEquals(30, h.state.cornerRadius)
        assertEquals(19, h.state.bands[0].bandWidth)
    }

    @Test
    fun `zero shrink is rejected`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        h.dispatch(EdgeEvent.Shrink(0, 1001L))
        assertEquals(EdgeMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(40, h.state.cornerRadius)
    }

    @Test
    fun `negative shrink is rejected`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        h.dispatch(EdgeEvent.Shrink(-5, 1001L))
        assertEquals(EdgeMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `corners follow fixed order`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        assertEquals(Corner.TopLeft, h.state.bands[0].corner)
        assertEquals(Corner.TopRight, h.state.bands[1].corner)
        assertEquals(Corner.BottomLeft, h.state.bands[2].corner)
        assertEquals(Corner.BottomRight, h.state.bands[3].corner)
    }

    @Test
    fun `right corners inner start sits at width minus band`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        assertEquals(776, h.state.bands[1].innerStart)
        assertEquals(776, h.state.bands[3].innerStart)
    }

    @Test
    fun `negative timestamp puts host into failed`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, -1L))
        assertEquals(EdgeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(800, 40, 1000L))
        h.dispatch(EdgeEvent.Reset(1001L))
        assertEquals(EdgeStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertEquals("", h.reason)
    }

    @Test
    fun `measure after failed is rejected`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(-8, 20, 1000L))
        h.dispatch(EdgeEvent.Measure(800, 40, 1001L))
        assertEquals(EdgeStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `clip required flag aggregates clipped corners`() {
        val h = ShadowedgeHost()
        h.dispatch(EdgeEvent.Measure(120, 6, 1000L))
        assertTrue(h.state.clipRequired)
        assertEquals(1, h.stats.clippedCount)
    }
}
