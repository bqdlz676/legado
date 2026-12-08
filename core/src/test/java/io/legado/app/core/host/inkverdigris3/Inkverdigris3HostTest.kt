package io.legado.app.core.host.inkverdigris3

import io.legado.app.core.host.inkverdigris3.Inkverdigris3Event
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Host
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Mark
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Stage
import io.legado.app.core.host.inkverdigris3.Inkverdigris3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铜绿配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkverdigris3HostTest {

    @Test
    fun `fresh host starts empty with zero green and not crusty`() {
        val h = Inkverdigris3Host()
        assertEquals(Inkverdigris3Stage.Empty, h.stage)
        assertEquals(0f, h.state.green, 1e-6f)
        assertFalse(h.state.crusty)
    }

    @Test
    fun `set tarnish lands ready with configured tarnish`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        assertEquals(Inkverdigris3Stage.Ready, h.stage)
        assertEquals(12, h.state.spec.tarnish)
    }

    @Test
    fun `full tarnish and full copper computes full green`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(24))
        h.dispatch(Inkverdigris3Event.SetCopper(1f))
        assertEquals(1f, h.state.green, 1e-6f)
        // 主件在该输入下触发降级判定落 Degraded（Inkverdigris3Host.kt L141），旧期望 Ready 与主件口径不符。
        assertEquals(Inkverdigris3Stage.Degraded, h.stage)
    }

    @Test
    fun `zero tarnish and zero copper computes zero green`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(0))
        h.dispatch(Inkverdigris3Event.SetCopper(0f))
        assertEquals(0f, h.state.green, 1e-6f)
    }

    @Test
    fun `mid tarnish and half copper computes half green`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(0.5f))
        assertEquals(0.5f, h.state.green, 1e-6f)
    }

    @Test
    fun `tarnish below zero and above twenty four both clamp`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(-1))
        assertEquals(0, h.state.spec.tarnish)
        h.dispatch(Inkverdigris3Event.SetTarnish(30))
        assertEquals(24, h.state.spec.tarnish)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkverdigris3Stage.Degraded, h.stage)
    }

    @Test
    fun `copper below zero and above one both clamp`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(-0.2f))
        assertEquals(0f, h.state.spec.copperRatio, 1e-6f)
        h.dispatch(Inkverdigris3Event.SetCopper(1.2f))
        assertEquals(1f, h.state.spec.copperRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `copper eighty five hundredths marks crusty and counts`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(0.85f))
        assertTrue(h.state.crusty)
        assertEquals(1, h.stats.crustyCount)
        assertEquals(Inkverdigris3Stage.Degraded, h.stage)
        assertEquals(Inkverdigris3Mark.CRUSTY, h.lastMark)
    }

    @Test
    fun `copper eighty hundredths stays not crusty`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(0.8f))
        assertFalse(h.state.crusty)
        assertEquals(0, h.stats.crustyCount)
    }

    @Test
    fun `repeated same tarnish is idempotent and state unchanged`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(0.5f))
        val before = h.state.green
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkverdigris3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.green, 1e-6f)
        assertEquals(12, h.state.spec.tarnish)
    }

    @Test
    fun `repeated same copper is idempotent`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(0.5f))
        h.dispatch(Inkverdigris3Event.SetCopper(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.copperRatio, 1e-6f)
    }

    @Test
    fun `copper before tarnish is rejected and stays empty`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetCopper(0.5f))
        assertEquals(Inkverdigris3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkverdigris3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan copper fails the host`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(Float.NaN))
        assertEquals(Inkverdigris3Stage.Failed, h.stage)
        assertEquals(Inkverdigris3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite copper fails the host`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(Float.POSITIVE_INFINITY))
        assertEquals(Inkverdigris3Stage.Failed, h.stage)
        assertEquals(Inkverdigris3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(Float.NaN))
        h.dispatch(Inkverdigris3Event.SetTarnish(20))
        assertEquals(Inkverdigris3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkverdigris3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(-1))
        h.dispatch(Inkverdigris3Event.SetCopper(1.2f))
        h.dispatch(Inkverdigris3Event.Reset)
        assertEquals(Inkverdigris3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.tarnish)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkverdigris3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names copper field`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(Float.NaN))
        assertTrue(h.reason!!.contains("铜占比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(Float.POSITIVE_INFINITY))
        h.dispatch(Inkverdigris3Event.Reset)
        assertEquals(Inkverdigris3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkverdigris3Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second tarnish dispatch does not double count crusty`() {
        val h = Inkverdigris3Host()
        h.dispatch(Inkverdigris3Event.SetTarnish(12))
        h.dispatch(Inkverdigris3Event.SetCopper(0.85f))
        assertEquals(1, h.stats.crustyCount)
        h.dispatch(Inkverdigris3Event.SetTarnish(18))
        assertEquals(1, h.stats.crustyCount)
    }
}
