package io.legado.app.core.host.shelfledgebeam

import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamEvent
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamHost
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamMark
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamStage
import io.legado.app.core.host.shelfledgebeam.ShelfledgebeamStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架搁梁状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfledgebeamHostTest {

    @Test
    fun `fresh host starts empty with zero deflection and no prop`() {
        val h = ShelfledgebeamHost()
        assertEquals(ShelfledgebeamStage.Empty, h.stage)
        assertEquals(0f, h.state.deflection, 1e-4f)
        assertFalse(h.state.needsProp)
        assertEquals(12f, h.state.spec.beamDepthMm, 1e-4f)
        assertEquals(300f, h.state.spec.spanMm, 1e-4f)
    }

    @Test
    fun `set depth seeds condition and lands ready`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(30f))
        assertEquals(ShelfledgebeamStage.Ready, h.stage)
        assertEquals(30f, h.state.spec.beamDepthMm, 1e-4f)
        assertEquals(0.3f, h.state.deflection, 1e-4f)
    }

    @Test
    fun `depth out of range clamps to bounds`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(0f))
        assertEquals(12f, h.state.spec.beamDepthMm, 1e-4f)
        h.dispatch(ShelfledgebeamEvent.SetDepth(90f))
        assertEquals(60f, h.state.spec.beamDepthMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfledgebeamMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `span out of range clamps to bounds`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(30f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(100f))
        assertEquals(300f, h.state.spec.spanMm, 1e-4f)
        h.dispatch(ShelfledgebeamEvent.SetSpan(2400f))
        assertEquals(1800f, h.state.spec.spanMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `thin beam on long span flags prop and counts it`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(12f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(1800f))
        assertEquals(0.92f, h.state.deflection, 1e-4f)
        assertTrue(h.state.needsProp)
        assertEquals(1, h.stats.needsPropCount)
        assertEquals(ShelfledgebeamMark.NEEDS_PROP, h.lastMark)
        assertEquals(ShelfledgebeamStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing span after prop does not double count`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(12f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(1800f))
        assertEquals(1, h.stats.needsPropCount)
        // 同态再发跨距：加撑仍成立，边沿不翻转，计数不再增加。
        h.dispatch(ShelfledgebeamEvent.SetSpan(1600f))
        assertTrue(h.state.needsProp)
        assertEquals(1, h.stats.needsPropCount)
    }

    @Test
    fun `set span before depth set is rejected and stays empty`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetSpan(900f))
        assertEquals(ShelfledgebeamStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfledgebeamMark.REJECTED, h.lastMark)
        assertEquals(300f, h.state.spec.spanMm, 1e-4f)
    }

    @Test
    fun `repeating same depth and span is idempotent and keeps state`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(30f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(900f))
        h.dispatch(ShelfledgebeamEvent.SetDepth(30f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(900f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfledgebeamMark.IDEMPOTENT, h.lastMark)
        assertEquals(900f, h.state.spec.spanMm, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(0f))
        h.dispatch(ShelfledgebeamEvent.SetDepth(0f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `deflection at exactly fifty percent does not add prop`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(60f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(1500f))
        assertEquals(0.5f, h.state.deflection, 1e-4f)
        assertFalse(h.state.needsProp)
        assertEquals(0, h.stats.needsPropCount)
    }

    @Test
    fun `deflection blends span and depth terms`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(36f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(900f))
        assertEquals(0.46f, h.state.deflection, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(12f))
        h.dispatch(ShelfledgebeamEvent.SetSpan(1800f))
        h.dispatch(ShelfledgebeamEvent.Reset)
        assertEquals(ShelfledgebeamStage.Empty, h.stage)
        assertFalse(h.state.needsProp)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfledgebeamStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfledgebeamEvent.SetSpan(900f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfledgebeamMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfledgebeamHost()
        h.dispatch(ShelfledgebeamEvent.SetDepth(0f))
        h.dispatch(ShelfledgebeamEvent.SetDepth(0f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfledgebeamStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
