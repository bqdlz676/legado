package io.legado.app.core.host.shelfstile

import io.legado.app.core.host.shelfstile.ShelfstileEvent
import io.legado.app.core.host.shelfstile.ShelfstileHost
import io.legado.app.core.host.shelfstile.ShelfstileMark
import io.legado.app.core.host.shelfstile.ShelfstileStage
import io.legado.app.core.host.shelfstile.ShelfstileStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架槛阶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfstileHostTest {

    @Test
    fun `fresh host is empty with zero ease`() {
        val h = ShelfstileHost()
        assertEquals(ShelfstileStage.Empty, h.stage)
        assertEquals(0f, h.state.ease, 1e-6f)
        assertFalse(h.state.stubbed)
    }

    @Test
    fun `set height in range lands ready`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(40f))
        assertEquals(ShelfstileStage.Ready, h.stage)
        assertEquals(40f, h.state.spec.thresholdHeightMm, 1e-6f)
    }

    @Test
    fun `ease equals full mark at zero height and full tread`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(0f))
        h.dispatch(ShelfstileEvent.SetTread(400f))
        assertEquals(1.0f, h.state.ease, 1e-6f)
        assertFalse(h.state.stubbed)
    }

    @Test
    fun `ease blends half height and sixty percent tread`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(60f))
        h.dispatch(ShelfstileEvent.SetTread(240f))
        assertEquals(0.54f, h.state.ease, 1e-6f)
    }

    @Test
    fun `ease floors near zero at max height and min tread`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(120f))
        h.dispatch(ShelfstileEvent.SetTread(80f))
        assertEquals(0.08f, h.state.ease, 1e-6f)
    }

    @Test
    fun `height below lower bound clamps to zero`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(-10f))
        assertEquals(0f, h.state.spec.thresholdHeightMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfstileMark.CLAMPED, h.lastMark)
        assertEquals(ShelfstileStage.Degraded, h.stage)
    }

    @Test
    fun `height above upper bound clamps to one twenty`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(150f))
        assertEquals(120f, h.state.spec.thresholdHeightMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tread below lower bound clamps to eighty`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(40f))
        h.dispatch(ShelfstileEvent.SetTread(50f))
        assertEquals(80f, h.state.spec.treadDepthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfstileStage.Degraded, h.stage)
    }

    @Test
    fun `tread above upper bound clamps to four hundred`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(40f))
        h.dispatch(ShelfstileEvent.SetTread(500f))
        assertEquals(400f, h.state.spec.treadDepthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height above eighty marks stubbed`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(90f))
        assertTrue(h.state.stubbed)
        assertEquals(1, h.stats.stubbedCount)
        assertEquals(ShelfstileMark.STUBBED, h.lastMark)
        assertEquals(ShelfstileStage.Degraded, h.stage)
    }

    @Test
    fun `height exactly eighty is not stubbed`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(80f))
        assertFalse(h.state.stubbed)
        assertEquals(0, h.stats.stubbedCount)
        assertEquals(ShelfstileStage.Ready, h.stage)
    }

    @Test
    fun `tread before height set is rejected`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetTread(200f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfstileMark.REJECTED, h.lastMark)
        assertEquals(ShelfstileStage.Empty, h.stage)
    }

    @Test
    fun `repeat same height and tread is idempotent`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(60f))
        h.dispatch(ShelfstileEvent.SetTread(240f))
        h.dispatch(ShelfstileEvent.SetHeight(60f))
        assertEquals(1, h.stats.idempotentCount)
        h.dispatch(ShelfstileEvent.SetTread(240f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite height lands failed and later events rejected`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(Float.NaN))
        assertEquals(ShelfstileStage.Failed, h.stage)
        assertEquals(ShelfstileMark.INVALID, h.lastMark)
        h.dispatch(ShelfstileEvent.SetHeight(40f))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(40f))
        h.dispatch(ShelfstileEvent.Reset)
        assertEquals(ShelfstileStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.thresholdHeightMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfstileHost()
        h.dispatch(ShelfstileEvent.SetHeight(30f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ShelfstileStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `infinite height in either direction lands failed`() {
        val pos = ShelfstileHost()
        pos.dispatch(ShelfstileEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfstileStage.Failed, pos.stage)
        assertEquals(ShelfstileMark.INVALID, pos.lastMark)
        val neg = ShelfstileHost()
        neg.dispatch(ShelfstileEvent.SetHeight(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfstileStage.Failed, neg.stage)
        assertEquals(ShelfstileMark.INVALID, neg.lastMark)
    }
}
