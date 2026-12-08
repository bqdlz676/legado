package io.legado.app.core.host.shelfcartouche

import io.legado.app.core.host.shelfcartouche.ShelfcartoucheEvent
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheHost
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheMark
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheStage
import io.legado.app.core.host.shelfcartouche.ShelfcartoucheStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷花饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcartoucheHostTest {

    @Test
    fun `fresh host starts empty with zero focus and no crush`() {
        val h = ShelfcartoucheHost()
        assertEquals(ShelfcartoucheStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-4f)
        assertFalse(h.state.crushed)
    }

    @Test
    fun `set width seeds condition and leaves host non empty`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        assertTrue(h.stage != ShelfcartoucheStage.Empty)
        assertEquals(120f, h.state.spec.frameWidthMm, 1e-4f)
    }

    @Test
    fun `moderate frame and curls land ready without crush`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        // (120+120)/600×0.6 = 0.24；4/8×0.4 = 0.2；focus = 0.44，不判挤压。
        assertEquals(0.44f, h.state.focus, 1e-4f)
        assertFalse(h.state.crushed)
        assertEquals(ShelfcartoucheStage.Ready, h.stage)
    }

    @Test
    fun `focus blends frame and curl parts`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(60f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(60f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(2))
        // 120/600×0.6 = 0.12；2/8×0.4 = 0.1；focus = 0.22。
        assertEquals(0.22f, h.state.focus, 1e-4f)
    }

    @Test
    fun `wide and tall frame with full curls caps focus at one`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(300f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(300f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(8))
        assertEquals(1f, h.state.focus, 1e-4f)
    }

    @Test
    fun `width below ten clamps to ten and counts clamped`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(-5f))
        assertEquals(10f, h.state.spec.frameWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcartoucheMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcartoucheStage.Degraded, h.stage)
    }

    @Test
    fun `width above three hundred clamps to three hundred`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(600f))
        assertEquals(300f, h.state.spec.frameWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below ten clamps to ten`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(-5f))
        assertEquals(10f, h.state.spec.frameHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcartoucheMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height above three hundred clamps to three hundred`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(600f))
        assertEquals(300f, h.state.spec.frameHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `curls below one clamps to one`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(-3))
        assertEquals(1, h.state.spec.curlTurns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcartoucheMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `curls above eight clamps to eight`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(20))
        assertEquals(8, h.state.spec.curlTurns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `short height under forty percent of width is flagged crushed`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(100f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(30f))
        assertTrue(h.state.crushed)
        assertEquals(1, h.stats.crushedCount)
        assertEquals(ShelfcartoucheMark.CRUSHED, h.lastMark)
        assertEquals(ShelfcartoucheStage.Degraded, h.stage)
    }

    @Test
    fun `height exactly forty percent of width does not crush`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(100f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(40f))
        assertFalse(h.state.crushed)
        assertEquals(0, h.stats.crushedCount)
    }

    @Test
    fun `repeating same width height and curls is idempotent`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        assertEquals(3, h.stats.idempotentCount)
        assertEquals(ShelfcartoucheMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.44f, h.state.focus, 1e-4f)
    }

    @Test
    fun `height before width is rejected and stays empty`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        assertEquals(ShelfcartoucheStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcartoucheMark.REJECTED, h.lastMark)
    }

    @Test
    fun `curls before width is rejected and stays empty`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        assertEquals(ShelfcartoucheStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetWidth(Float.NaN))
        assertEquals(ShelfcartoucheStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcartoucheMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite height enters failed`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfcartoucheStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        h.dispatch(ShelfcartoucheEvent.Reset)
        assertEquals(ShelfcartoucheStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(600f))
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        assertEquals(ShelfcartoucheStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(600f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcartoucheStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：外框宽等于下限 10mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(10f))
        assertEquals(10f, h.state.spec.frameWidthMm, 1e-4f)
        assertEquals(ShelfcartoucheMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：卷曲圈数等于上限 8 不钳制，不计 clamped。
    @Test
    fun `curls equal upper bound clamps neither`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(120f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(120f))
        h.dispatch(ShelfcartoucheEvent.SetCurls(8))
        assertEquals(8, h.state.spec.curlTurns)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining crushed on curls event does not increment count again`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(100f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(30f))
        assertEquals(1, h.stats.crushedCount)
        h.dispatch(ShelfcartoucheEvent.SetCurls(4))
        assertEquals(1, h.stats.crushedCount)
        assertTrue(h.state.crushed)
    }

    @Test
    fun `remaining crushed on width event does not increment count again`() {
        val h = ShelfcartoucheHost()
        h.dispatch(ShelfcartoucheEvent.SetWidth(100f))
        h.dispatch(ShelfcartoucheEvent.SetHeight(30f))
        assertEquals(1, h.stats.crushedCount)
        h.dispatch(ShelfcartoucheEvent.SetWidth(110f))
        assertEquals(1, h.stats.crushedCount)
        assertTrue(h.state.crushed)
    }
}
