package io.legado.app.core.host.shelfspan

import io.legado.app.core.host.shelfspan.ShelfspanEvent
import io.legado.app.core.host.shelfspan.ShelfspanHost
import io.legado.app.core.host.shelfspan.ShelfspanMark
import io.legado.app.core.host.shelfspan.ShelfspanStage
import io.legado.app.core.host.shelfspan.ShelfspanStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架层板跨距状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfspanHostTest {

    @Test
    fun `fresh host starts empty with zero deflection and no prop`() {
        val h = ShelfspanHost()
        assertEquals(ShelfspanStage.Empty, h.stage)
        assertEquals(0f, h.state.deflection, 1e-4f)
        assertFalse(h.state.needProp)
    }

    @Test
    fun `set span seeds condition and lands ready`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        assertEquals(ShelfspanStage.Ready, h.stage)
        assertEquals(900f, h.state.spec.spanMm, 1e-4f)
    }

    @Test
    fun `load on standard span computes half deflection without prop`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(20f))
        // 20/40 × (900/900)² = 0.5，不判需中撑。
        assertEquals(0.5f, h.state.deflection, 1e-4f)
        assertFalse(h.state.needProp)
        assertEquals(ShelfspanStage.Ready, h.stage)
    }

    @Test
    fun `span below two hundred clamps to two hundred and counts clamped`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(120f))
        assertEquals(200f, h.state.spec.spanMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfspanMark.CLAMPED, h.lastMark)
        assertEquals(ShelfspanStage.Degraded, h.stage)
    }

    @Test
    fun `span above twelve hundred clamps to twelve hundred`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(1500f))
        assertEquals(1200f, h.state.spec.spanMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative load clamps to zero and counts clamped`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(-5f))
        assertEquals(0f, h.state.spec.loadKg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfspanMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `load above sixty clamps to sixty`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(90f))
        assertEquals(60f, h.state.spec.loadKg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy wide board yields full deflection and prop`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(1200f))
        h.dispatch(ShelfspanEvent.SetLoad(60f))
        assertTrue(h.state.needProp)
        assertEquals(1f, h.state.deflection, 1e-4f)
        assertEquals(1, h.stats.propCount)
        assertEquals(ShelfspanMark.NEED_PROP, h.lastMark)
        assertEquals(ShelfspanStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing load after prop does not double count`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(1200f))
        h.dispatch(ShelfspanEvent.SetLoad(60f))
        assertEquals(1, h.stats.propCount)
        // 同态再发载重：中撑仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfspanEvent.SetLoad(50f))
        assertTrue(h.state.needProp)
        assertEquals(1, h.stats.propCount)
    }

    @Test
    fun `deflection exactly point six does not need prop but above does`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(24f))
        assertFalse(h.state.needProp)
        assertEquals(0.6f, h.state.deflection, 1e-4f)
        h.dispatch(ShelfspanEvent.SetLoad(25f))
        assertTrue(h.state.needProp)
        assertEquals(0.625f, h.state.deflection, 1e-4f)
    }

    @Test
    fun `repeating same span and load is idempotent`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(20f))
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfspanMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.deflection, 1e-4f)
    }

    @Test
    fun `load before span is rejected and stays empty`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetLoad(20f))
        assertEquals(ShelfspanStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfspanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite span enters failed and later events are rejected`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(Float.POSITIVE_INFINITY))
        assertEquals(ShelfspanStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfspanEvent.SetLoad(20f))
        // fail 分支本身已 rejected+1，后续 reject 再 +1，共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShelfspanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(900f))
        h.dispatch(ShelfspanEvent.SetLoad(20f))
        h.dispatch(ShelfspanEvent.Reset)
        assertEquals(ShelfspanStage.Empty, h.stage)
        assertEquals(0f, h.state.deflection, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(120f))
        h.dispatch(ShelfspanEvent.SetSpan(120f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfspanStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `nan span enters failed`() {
        val h = ShelfspanHost()
        h.dispatch(ShelfspanEvent.SetSpan(Float.NaN))
        assertEquals(ShelfspanStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }
}
