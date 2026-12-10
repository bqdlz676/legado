package io.legado.app.core.host.inkcerulean

import io.legado.app.core.host.inkcerulean.InkceruleanEvent
import io.legado.app.core.host.inkcerulean.InkceruleanHost
import io.legado.app.core.host.inkcerulean.InkceruleanMark
import io.legado.app.core.host.inkcerulean.InkceruleanStage
import io.legado.app.core.host.inkcerulean.InkceruleanStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 天青状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkceruleanHostTest {

    @Test
    fun `fresh host starts empty with zero sky and not flat`() {
        val h = InkceruleanHost()
        assertEquals(InkceruleanStage.Empty, h.stage)
        assertEquals(0f, h.state.sky, 1e-6f)
        assertFalse(h.state.flat)
    }

    @Test
    fun `full cobalt and no wax compute full sky`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(12))
        h.dispatch(InkceruleanEvent.SetWax(0f))
        assertEquals(1f, h.state.sky, 1e-6f)
        assertEquals(InkceruleanStage.Ready, h.stage)
    }

    @Test
    fun `zero cobalt and full wax compute zero sky`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(0))
        h.dispatch(InkceruleanEvent.SetWax(1f))
        assertEquals(0f, h.state.sky, 1e-6f)
    }

    @Test
    fun `mid values compute half sky`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(0.5f))
        assertEquals(0.5f, h.state.sky, 1e-6f)
    }

    @Test
    fun `cobalt below zero and above twelve both clamp`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(-2))
        assertEquals(0, h.state.spec.cobaltParts)
        h.dispatch(InkceruleanEvent.SetCobalt(16))
        assertEquals(12, h.state.spec.cobaltParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkceruleanStage.Degraded, h.stage)
    }

    @Test
    fun `wax below zero and above one both clamp`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(-0.2f))
        assertEquals(0f, h.state.spec.waxRatio, 1e-6f)
        h.dispatch(InkceruleanEvent.SetWax(1.3f))
        assertEquals(1f, h.state.spec.waxRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy wax marks flat and counts`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(0.8f))
        assertTrue(h.state.flat)
        assertEquals(1, h.stats.flatCount)
        assertEquals(InkceruleanStage.Degraded, h.stage)
        assertEquals(InkceruleanMark.FLAT, h.lastMark)
    }

    @Test
    fun `wax at seventy five stays not flat`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(0.75f))
        assertFalse(h.state.flat)
        assertEquals(0, h.stats.flatCount)
    }

    @Test
    fun `repeated same cobalt is idempotent and state unchanged`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        val before = h.state.sky
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkceruleanMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.sky, 1e-6f)
        assertEquals(6, h.state.spec.cobaltParts)
    }

    @Test
    fun `repeated same wax is idempotent`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(0.3f))
        h.dispatch(InkceruleanEvent.SetWax(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.waxRatio, 1e-6f)
    }

    @Test
    fun `wax before cobalt is rejected and stays empty`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetWax(0.3f))
        assertEquals(InkceruleanStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkceruleanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan wax fails the host and counts invalid`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(Float.NaN))
        assertEquals(InkceruleanStage.Failed, h.stage)
        assertEquals(InkceruleanMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite wax fails the host and counts invalid`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(Float.POSITIVE_INFINITY))
        assertEquals(InkceruleanStage.Failed, h.stage)
        assertEquals(InkceruleanMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(Float.NaN))
        h.dispatch(InkceruleanEvent.SetCobalt(9))
        assertEquals(InkceruleanStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkceruleanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(-2))
        h.dispatch(InkceruleanEvent.SetWax(1.3f))
        h.dispatch(InkceruleanEvent.Reset)
        assertEquals(InkceruleanStage.Empty, h.stage)
        assertEquals(0, h.state.spec.cobaltParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(-2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkceruleanStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names wax field`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(Float.NaN))
        assertTrue(h.reason!!.contains("蜡比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkceruleanHost()
        h.dispatch(InkceruleanEvent.SetCobalt(6))
        h.dispatch(InkceruleanEvent.SetWax(Float.POSITIVE_INFINITY))
        h.dispatch(InkceruleanEvent.Reset)
        assertEquals(InkceruleanStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkceruleanMark.PLAIN, h.lastMark)
    }
}
