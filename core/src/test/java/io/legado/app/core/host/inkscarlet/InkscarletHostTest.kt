package io.legado.app.core.host.inkscarlet

import io.legado.app.core.host.inkscarlet.InkscarletEvent
import io.legado.app.core.host.inkscarlet.InkscarletHost
import io.legado.app.core.host.inkscarlet.InkscarletMark
import io.legado.app.core.host.inkscarlet.InkscarletStage
import io.legado.app.core.host.inkscarlet.InkscarletStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 猩红状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkscarletHostTest {

    @Test
    fun `fresh host starts empty with zero chroma and not darkened`() {
        val h = InkscarletHost()
        assertEquals(InkscarletStage.Empty, h.stage)
        assertEquals(0f, h.state.chroma, 1e-6f)
        assertFalse(h.state.darkened)
    }

    @Test
    fun `set vermilion lands ready with configured parts`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        assertEquals(InkscarletStage.Ready, h.stage)
        assertEquals(10, h.state.spec.vermilionParts)
    }

    @Test
    fun `full vermilion and no binder computes full chroma`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(15))
        h.dispatch(InkscarletEvent.SetBinder(0f))
        assertEquals(1f, h.state.chroma, 1e-6f)
        assertEquals(InkscarletStage.Ready, h.stage)
    }

    @Test
    fun `zero vermilion and full binder computes zero chroma`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(0))
        h.dispatch(InkscarletEvent.SetBinder(1f))
        assertEquals(0f, h.state.chroma, 1e-6f)
    }

    @Test
    fun `ten vermilion and half binder computes six point three three`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(0.5f))
        assertEquals(0.6333f, h.state.chroma, 1e-4f)
    }

    @Test
    fun `binder above seventy five marks darkened`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(0.8f))
        assertTrue(h.state.darkened)
        assertEquals(1, h.stats.darkenedCount)
        assertEquals(InkscarletStage.Degraded, h.stage)
        assertEquals(InkscarletMark.DARKENED, h.lastMark)
    }

    @Test
    fun `binder at seventy five stays not darkened`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(0.75f))
        assertFalse(h.state.darkened)
        assertEquals(0, h.stats.darkenedCount)
    }

    @Test
    fun `vermilion below zero and above fifteen both clamp`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(-3))
        assertEquals(0, h.state.spec.vermilionParts)
        h.dispatch(InkscarletEvent.SetVermilion(20))
        assertEquals(15, h.state.spec.vermilionParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkscarletStage.Degraded, h.stage)
    }

    @Test
    fun `binder below zero and above one both clamp`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(-0.2f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-6f)
        h.dispatch(InkscarletEvent.SetBinder(1.3f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `binder before vermilion is rejected and stays empty`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetBinder(0.3f))
        assertEquals(InkscarletStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkscarletMark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `non finite NaN binder fails the host`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(Float.NaN))
        assertEquals(InkscarletStage.Failed, h.stage)
        assertEquals(InkscarletMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite binder fails the host`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(Float.POSITIVE_INFINITY))
        assertEquals(InkscarletStage.Failed, h.stage)
        assertEquals(InkscarletMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(Float.NaN))
        h.dispatch(InkscarletEvent.SetVermilion(12))
        assertEquals(InkscarletStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkscarletMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same vermilion and binder are idempotent`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(0.5f))
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(-3))
        h.dispatch(InkscarletEvent.SetBinder(1.3f))
        h.dispatch(InkscarletEvent.Reset)
        assertEquals(InkscarletStage.Empty, h.stage)
        assertEquals(0, h.state.spec.vermilionParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkscarletStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names binder field`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(Float.NaN))
        assertTrue(h.reason!!.contains("胶水比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkscarletHost()
        h.dispatch(InkscarletEvent.SetVermilion(10))
        h.dispatch(InkscarletEvent.SetBinder(Float.POSITIVE_INFINITY))
        h.dispatch(InkscarletEvent.Reset)
        assertEquals(InkscarletStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkscarletMark.PLAIN, h.lastMark)
    }
}
