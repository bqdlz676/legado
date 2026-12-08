package io.legado.app.core.host.inkcinnabar4

import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Event
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Host
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Mark
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Stage
import io.legado.app.core.host.inkcinnabar4.Inkcinnabar4Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朱砂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkcinnabar4HostTest {

    @Test
    fun `fresh host starts empty with zero vermilion and not burnt`() {
        val h = Inkcinnabar4Host()
        assertEquals(Inkcinnabar4Stage.Empty, h.stage)
        assertEquals(0f, h.state.vermilion, 1e-6f)
        assertFalse(h.state.burnt)
    }

    @Test
    fun `set grade lands ready with configured grade`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        assertEquals(Inkcinnabar4Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.grade)
    }

    @Test
    fun `full grade and full temper computes full vermilion`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(12))
        h.dispatch(Inkcinnabar4Event.SetTemper(1f))
        assertEquals(1f, h.state.vermilion, 1e-6f)
        // temper=1 > 0.9 burnt 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkcinnabar4Stage.Degraded, h.stage)
    }

    @Test
    fun `zero grade and zero temper computes zero vermilion`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(0))
        h.dispatch(Inkcinnabar4Event.SetTemper(0f))
        assertEquals(0f, h.state.vermilion, 1e-6f)
    }

    @Test
    fun `mid values compute half vermilion`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.5f))
        assertEquals(0.5f, h.state.vermilion, 1e-6f)
    }

    @Test
    fun `grade below zero and above twelve both clamp`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(-1))
        assertEquals(0, h.state.spec.grade)
        h.dispatch(Inkcinnabar4Event.SetGrade(13))
        assertEquals(12, h.state.spec.grade)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkcinnabar4Stage.Degraded, h.stage)
    }

    @Test
    fun `temper below zero and above one both clamp`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(-0.2f))
        assertEquals(0f, h.state.spec.temper, 1e-6f)
        h.dispatch(Inkcinnabar4Event.SetTemper(1.2f))
        assertEquals(1f, h.state.spec.temper, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temper above ninety five marks burnt and counts`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(12))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.95f))
        assertTrue(h.state.burnt)
        assertEquals(1, h.stats.burntCount)
        assertEquals(Inkcinnabar4Stage.Degraded, h.stage)
        assertEquals(Inkcinnabar4Mark.BURNT, h.lastMark)
    }

    @Test
    fun `temper at ninety stays not burnt`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.9f))
        assertFalse(h.state.burnt)
        assertEquals(0, h.stats.burntCount)
    }

    @Test
    fun `NaN temper fails the host`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(Float.NaN))
        assertEquals(Inkcinnabar4Stage.Failed, h.stage)
        assertEquals(Inkcinnabar4Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite temper fails the host`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(Float.POSITIVE_INFINITY))
        assertEquals(Inkcinnabar4Stage.Failed, h.stage)
        assertEquals(Inkcinnabar4Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(Float.NaN))
        h.dispatch(Inkcinnabar4Event.SetGrade(5))
        assertEquals(Inkcinnabar4Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcinnabar4Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same grade is idempotent`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.5f))
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkcinnabar4Mark.IDEMPOTENT, h.lastMark)
        assertEquals(6, h.state.spec.grade)
    }

    @Test
    fun `repeated same temper is idempotent`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.5f))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.temper, 1e-6f)
    }

    @Test
    fun `temper before grade is rejected and stays empty`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetTemper(0.5f))
        assertEquals(Inkcinnabar4Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcinnabar4Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(-1))
        h.dispatch(Inkcinnabar4Event.SetTemper(1.2f))
        h.dispatch(Inkcinnabar4Event.Reset)
        assertEquals(Inkcinnabar4Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.grade)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkcinnabar4Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names temper field`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(Float.NaN))
        assertTrue(h.reason!!.contains("火候"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(6))
        h.dispatch(Inkcinnabar4Event.SetTemper(Float.POSITIVE_INFINITY))
        h.dispatch(Inkcinnabar4Event.Reset)
        assertEquals(Inkcinnabar4Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkcinnabar4Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second grade dispatch does not double count burnt`() {
        val h = Inkcinnabar4Host()
        h.dispatch(Inkcinnabar4Event.SetGrade(12))
        h.dispatch(Inkcinnabar4Event.SetTemper(0.95f))
        assertEquals(1, h.stats.burntCount)
        h.dispatch(Inkcinnabar4Event.SetGrade(10))
        assertEquals(1, h.stats.burntCount)
    }
}
