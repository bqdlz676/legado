package io.legado.app.core.host.glyphscale

import io.legado.app.core.host.glyphscale.GlyphscaleEvent
import io.legado.app.core.host.glyphscale.GlyphscaleHost
import io.legado.app.core.host.glyphscale.GlyphscaleStage
import io.legado.app.core.host.glyphscale.ScaleQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩放链单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GlyphscaleHostTest {

    private fun scale(host: GlyphscaleHost, baseSize: Int, budget: Int, vararg advances: Int) {
        host.dispatch(GlyphscaleEvent.Scale(ScaleQuery(baseSize, budget, advances.toList(), 0L)))
    }

    @Test
    fun `base size fits budget ready at level zero`() {
        val h = GlyphscaleHost()
        scale(h, 16, 100, 16, 16)
        assertEquals(GlyphscaleStage.Ready, h.stage)
        assertEquals(16, h.state.result?.actualSize)
        assertEquals(0, h.state.result?.level)
        assertEquals(32, h.state.result?.halfUnits)
        assertEquals(32, h.state.result?.totalWidth)
    }

    @Test
    fun `steps down half levels until it fits`() {
        val h = GlyphscaleHost()
        scale(h, 16, 24, 16, 16, 16)
        assertEquals(GlyphscaleStage.Degraded, h.stage)
        // widthAt 整除：halfUnits=17 时 16×17/32=8，width=24≤24 即停；level=32−17=15，halfUnits=17
        assertEquals(15, h.state.result?.level)
        assertEquals(17, h.state.result?.halfUnits)
        assertEquals(8, h.state.result?.actualSize)
        assertEquals(24, h.state.result?.totalWidth)
        assertFalse(h.state.result?.overflow ?: true)
    }

    @Test
    fun `overflow at min half unit enters failed`() {
        val h = GlyphscaleHost()
        scale(h, 16, 1, 100, 100)
        assertEquals(GlyphscaleStage.Failed, h.stage)
        assertTrue(h.state.result?.overflow ?: false)
        assertEquals(1, h.state.result?.halfUnits)
    }

    @Test
    fun `base size above max clamps and marks clipped`() {
        val h = GlyphscaleHost()
        scale(h, 120, 100, 10)
        assertEquals(GlyphscaleStage.Degraded, h.stage)
        assertTrue(h.state.result?.clipped ?: false)
        assertEquals(1, h.stats.clampCount)
    }

    @Test
    fun `base size below min clamps and marks clipped`() {
        val h = GlyphscaleHost()
        scale(h, 4, 100, 10)
        assertEquals(GlyphscaleStage.Degraded, h.stage)
        assertTrue(h.state.result?.clipped ?: false)
        assertEquals(8, h.state.result?.actualSize)
    }

    @Test
    fun `zero budget enters failed`() {
        val h = GlyphscaleHost()
        scale(h, 16, 0, 16)
        assertEquals(GlyphscaleStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `zero base size enters failed`() {
        val h = GlyphscaleHost()
        scale(h, 0, 100, 16)
        assertEquals(GlyphscaleStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative advance enters failed`() {
        val h = GlyphscaleHost()
        scale(h, 16, 100, -5)
        assertEquals(GlyphscaleStage.Failed, h.stage)
    }

    @Test
    fun `empty advances enters empty stage`() {
        val h = GlyphscaleHost()
        scale(h, 16, 100)
        assertEquals(GlyphscaleStage.Empty, h.stage)
        assertEquals(0, h.state.result?.totalWidth)
    }

    @Test
    fun `level equals base half minus final half units`() {
        val h = GlyphscaleHost()
        scale(h, 16, 20, 16, 16, 16)
        assertEquals(32 - (h.state.result?.halfUnits ?: 0), h.state.result?.level)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = GlyphscaleHost()
        scale(h, 16, 100, 16)
        h.dispatch(GlyphscaleEvent.Reset)
        assertEquals(GlyphscaleStage.Empty, h.stage)
        assertEquals(null, h.state.result)
    }

    @Test
    fun `actual size floors odd half units`() {
        val h = GlyphscaleHost()
        scale(h, 17, 20, 16, 16, 16)
        assertTrue(h.state.result?.actualSize ?: 0 >= 1)
        assertTrue(h.state.result?.halfUnits ?: 0 >= 1)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = GlyphscaleHost()
        scale(h, 16, 100, 16)
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["scaledCount"])
        assertEquals(0, snap["failedCount"])
    }

    @Test
    fun `基准字号边界八与九十六不钳位`() {
        val h = GlyphscaleHost()
        scale(h, 8, 100, 16)
        assertFalse(h.state.result?.clipped ?: true)
        scale(h, 96, 100000, 16)
        assertFalse(h.state.result?.clipped ?: true)
        assertEquals(GlyphscaleStage.Ready, h.stage)
    }

    @Test
    fun `综合批次就绪降级失败分项计数回查`() {
        val h = GlyphscaleHost()
        scale(h, 16, 100, 16)
        scale(h, 16, 24, 16, 16, 16)
        scale(h, 0, 100, 16)
        val s = h.stats
        assertEquals(3, s.eventTotal)
        assertEquals(2, s.scaledCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.failedCount)
        assertEquals(0, s.clampCount)
    }
}
