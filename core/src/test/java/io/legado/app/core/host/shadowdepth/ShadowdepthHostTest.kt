package io.legado.app.core.host.shadowdepth

import io.legado.app.core.host.shadowdepth.DepthEvent
import io.legado.app.core.host.shadowdepth.DepthMark
import io.legado.app.core.host.shadowdepth.DepthStage
import io.legado.app.core.host.shadowdepth.LightDirection
import io.legado.app.core.host.shadowdepth.ShadowdepthHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 层深投影单测：正例（合法层深与四向光照）/ 边界（0–3 界、压淡归零）/
 * 非法（负层深、越界层深、负时间戳），断言均为具体值。
 */
class ShadowdepthHostTest {

    @Test
    fun `fresh host starts empty with missing direction`() {
        val h = ShadowdepthHost()
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(LightDirection.Missing, h.state.direction)
        assertTrue(h.state.shadows.isEmpty())
        assertEquals(0L, h.state.lastMs)
    }

    @Test
    fun `profile depth three bottom right yields three rising shadows`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(3, LightDirection.RightBottom, 1000L))
        assertEquals(DepthStage.Ready, h.stage)
        assertEquals(3, h.state.shadows.size)
        assertEquals(4, h.state.shadows[0].offsetX)
        assertEquals(4, h.state.shadows[0].offsetY)
        assertEquals(8, h.state.shadows[1].offsetX)
        assertEquals(12, h.state.shadows[2].offsetX)
    }

    @Test
    fun `negative depth is clamped to zero and marked degraded`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(-2, LightDirection.RightBottom, 1000L))
        assertEquals(0, h.state.depth)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(DepthStage.Degraded, h.stage)
    }

    @Test
    fun `depth above three is clamped to three`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(9, LightDirection.RightBottom, 1000L))
        assertEquals(3, h.state.depth)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(3, h.state.shadows.size)
    }

    @Test
    fun `missing direction neutralizes offsets and degrades`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(2, LightDirection.Missing, 1000L))
        assertEquals(DepthStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(0, h.state.shadows[0].offsetX)
        assertEquals(0, h.state.shadows[0].offsetY)
    }

    @Test
    fun `left top direction yields negative x and y`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(1, LightDirection.LeftTop, 1000L))
        assertEquals(-4, h.state.shadows[0].offsetX)
        assertEquals(-4, h.state.shadows[0].offsetY)
    }

    @Test
    fun `right top and left bottom carry opposite signs`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(1, LightDirection.RightTop, 1000L))
        assertEquals(4, h.state.shadows[0].offsetX)
        assertEquals(-4, h.state.shadows[0].offsetY)
        h.dispatch(DepthEvent.Profile(1, LightDirection.LeftBottom, 1001L))
        assertEquals(-4, h.state.shadows[0].offsetX)
        assertEquals(4, h.state.shadows[0].offsetY)
    }

    @Test
    fun `warm gold tone dilutes opacity by eight tenths`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(3, LightDirection.RightBottom, 1000L))
        assertEquals(144, h.state.shadows[0].opacity)
        assertEquals(288, h.state.shadows[1].opacity)
        assertEquals(432, h.state.shadows[2].opacity)
    }

    @Test
    fun `blur radius rises by three per layer`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(3, LightDirection.RightBottom, 1000L))
        assertEquals(5, h.state.shadows[0].blurRadius)
        assertEquals(8, h.state.shadows[1].blurRadius)
        assertEquals(11, h.state.shadows[2].blurRadius)
    }

    @Test
    fun `positive fade lowers every layer opacity`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(2, LightDirection.RightBottom, 1000L))
        h.dispatch(DepthEvent.Fade(100, 1001L))
        assertEquals(44, h.state.shadows[0].opacity)
        assertEquals(188, h.state.shadows[1].opacity)
    }

    @Test
    fun `zero fade is rejected and leaves state unchanged`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(2, LightDirection.RightBottom, 1000L))
        h.dispatch(DepthEvent.Fade(0, 1001L))
        assertEquals(DepthMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(288, h.state.shadows[1].opacity)
    }

    @Test
    fun `negative fade is rejected`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(2, LightDirection.RightBottom, 1000L))
        h.dispatch(DepthEvent.Fade(-30, 1001L))
        assertEquals(DepthMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative timestamp puts host into failed`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(2, LightDirection.RightBottom, -1L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset returns to empty and clears fade carry`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(3, LightDirection.RightBottom, 1000L))
        h.dispatch(DepthEvent.Fade(120, 1001L))
        h.dispatch(DepthEvent.Reset(1002L))
        assertEquals(DepthStage.Empty, h.stage)
        assertTrue(h.state.shadows.isEmpty())
        assertEquals("", h.reason)
    }

    @Test
    fun `events after failed are rejected`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(2, LightDirection.RightBottom, -1L))
        h.dispatch(DepthEvent.Profile(3, LightDirection.LeftTop, 1000L))
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `heavy fade clamps opacity at zero`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(3, LightDirection.RightBottom, 1000L))
        h.dispatch(DepthEvent.Fade(1000, 1001L))
        assertEquals(0, h.state.shadows[0].opacity)
        assertEquals(0, h.state.shadows[1].opacity)
        assertEquals(0, h.state.shadows[2].opacity)
    }

    @Test
    fun `snapshot exposes stable count keys`() {
        val h = ShadowdepthHost()
        h.dispatch(DepthEvent.Profile(3, LightDirection.RightBottom, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        assertFalse(snap.containsKey("unknownKey"))
    }
}
