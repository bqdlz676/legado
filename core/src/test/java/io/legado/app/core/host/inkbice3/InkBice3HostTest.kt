package io.legado.app.core.host.inkbice3

import io.legado.app.core.host.inkbice3.InkBice3Host
import io.legado.app.core.host.inkbice3.InkBice3Mark
import io.legado.app.core.host.inkbice3.InkBice3Stage
import io.legado.app.core.host.inkbice3.InkBice3Stats
import io.legado.app.core.host.inkbice3.Inkbice3Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石绿蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkBice3HostTest {

    @Test
    fun `fresh host starts empty with zero cerulean and not coarse`() {
        val h = InkBice3Host()
        assertEquals(InkBice3Stage.Empty, h.stage)
        assertEquals(0f, h.state.cerulean, 1e-6f)
        assertFalse(h.state.coarse)
    }

    @Test
    fun `full grind and full azurite computes full cerulean`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(20))
        h.dispatch(Inkbice3Event.SetAzurite(1f))
        assertEquals(1f, h.state.cerulean, 1e-6f)
        assertEquals(InkBice3Stage.Ready, h.stage)
    }

    @Test
    fun `zero grind and zero azurite computes zero cerulean`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(0))
        h.dispatch(Inkbice3Event.SetAzurite(0f))
        assertEquals(0f, h.state.cerulean, 1e-6f)
    }

    @Test
    fun `mid grind and half azurite computes half cerulean`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(0.5f))
        assertEquals(0.5f, h.state.cerulean, 1e-3f)
    }

    @Test
    fun `grind five marks coarse and counts`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(5))
        assertTrue(h.state.coarse)
        assertEquals(1, h.stats.coarseCount)
        assertEquals(InkBice3Mark.COARSE, h.lastMark)
        assertEquals(InkBice3Stage.Degraded, h.stage)
    }

    @Test
    fun `grind six stays not coarse`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(6))
        assertFalse(h.state.coarse)
        assertEquals(0, h.stats.coarseCount)
    }

    @Test
    fun `grind below zero and above twenty both clamp`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(-3))
        assertEquals(0, h.state.spec.grind)
        h.dispatch(Inkbice3Event.SetGrind(26))
        assertEquals(20, h.state.spec.grind)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkBice3Stage.Degraded, h.stage)
    }

    @Test
    fun `azurite below zero and above one both clamp`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(-0.2f))
        assertEquals(0f, h.state.spec.azuriteRatio, 1e-6f)
        h.dispatch(Inkbice3Event.SetAzurite(1.4f))
        assertEquals(1f, h.state.spec.azuriteRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting azurite before grind stays empty and rejected`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetAzurite(0.5f))
        assertEquals(InkBice3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkBice3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical grind is idempotent`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(0.5f))
        h.dispatch(Inkbice3Event.SetGrind(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkBice3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical azurite is idempotent`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(0.5f))
        h.dispatch(Inkbice3Event.SetAzurite(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkBice3Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `nan azurite enters failed and counts invalid`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(Float.NaN))
        assertEquals(InkBice3Stage.Failed, h.stage)
        assertEquals(InkBice3Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite azurite enters failed and counts invalid`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(Float.POSITIVE_INFINITY))
        assertEquals(InkBice3Stage.Failed, h.stage)
        assertEquals(InkBice3Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(Float.NaN))
        h.dispatch(Inkbice3Event.SetGrind(12))
        assertEquals(InkBice3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkBice3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `coarse clears after grind rises above threshold`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(5))
        assertTrue(h.state.coarse)
        h.dispatch(Inkbice3Event.SetGrind(10))
        assertFalse(h.state.coarse)
        assertEquals(1, h.stats.coarseCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(26))
        h.dispatch(Inkbice3Event.SetAzurite(1.4f))
        h.dispatch(Inkbice3Event.Reset)
        assertEquals(InkBice3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.grind)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(26))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkBice3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted events increment success count`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(0.5f))
        assertEquals(2, h.stats.successCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `failed reason names azurite field`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(Float.NaN))
        assertTrue(h.reason!!.contains("石青比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkBice3Host()
        h.dispatch(Inkbice3Event.SetGrind(10))
        h.dispatch(Inkbice3Event.SetAzurite(Float.POSITIVE_INFINITY))
        h.dispatch(Inkbice3Event.Reset)
        assertEquals(InkBice3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkBice3Mark.PLAIN, h.lastMark)
    }
}
