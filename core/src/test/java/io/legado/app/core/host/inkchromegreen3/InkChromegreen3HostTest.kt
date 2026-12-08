package io.legado.app.core.host.inkchromegreen3

import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Event
import io.legado.app.core.host.inkchromegreen3.InkChromegreen3Host
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Mark
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Stage
import io.legado.app.core.host.inkchromegreen3.Inkchromegreen3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铬绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkChromegreen3HostTest {

    @Test
    fun `fresh host starts empty with zero emerald and not muddy`() {
        val h = InkChromegreen3Host()
        assertEquals(Inkchromegreen3Stage.Empty, h.stage)
        assertEquals(0f, h.state.emerald, 1e-6f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `eighteen frit and full chromium computes full emerald`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(18))
        h.dispatch(Inkchromegreen3Event.SetChromium(1f))
        assertEquals(1f, h.state.emerald, 1e-6f)
        // chromiumRatio=1 > 0.88 muddy 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkchromegreen3Stage.Degraded, h.stage)
    }

    @Test
    fun `zero frit and zero chromium computes zero emerald`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(0))
        h.dispatch(Inkchromegreen3Event.SetChromium(0f))
        assertEquals(0f, h.state.emerald, 1e-6f)
    }

    @Test
    fun `nine frit and half chromium computes half emerald`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(0.5f))
        assertEquals(0.5f, h.state.emerald, 1e-6f)
    }

    @Test
    fun `chromium ninety marks muddy and counts`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(0.9f))
        assertTrue(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
        assertEquals(Inkchromegreen3Mark.MUDDY, h.lastMark)
        assertEquals(Inkchromegreen3Stage.Degraded, h.stage)
    }

    @Test
    fun `chromium eighty eight stays not muddy`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(0.88f))
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
    }

    @Test
    fun `frit below zero clamps to zero`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(-3))
        assertEquals(0, h.state.spec.frit)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Inkchromegreen3Mark.CLAMPED, h.lastMark)
        assertEquals(Inkchromegreen3Stage.Degraded, h.stage)
    }

    @Test
    fun `frit above eighteen clamps to eighteen`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(20))
        assertEquals(18, h.state.spec.frit)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `chromium below zero clamps to zero`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(-0.2f))
        assertEquals(0f, h.state.spec.chromiumRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `chromium above one clamps to one`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(1.3f))
        assertEquals(1f, h.state.spec.chromiumRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting chromium before frit stays empty and rejected`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetChromium(0.5f))
        assertEquals(Inkchromegreen3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkchromegreen3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan chromium fails the host`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetChromium(Float.NaN))
        assertEquals(Inkchromegreen3Stage.Failed, h.stage)
        assertEquals(Inkchromegreen3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite chromium fails the host`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetChromium(Float.POSITIVE_INFINITY))
        assertEquals(Inkchromegreen3Stage.Failed, h.stage)
        assertEquals(Inkchromegreen3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetChromium(Float.NaN))
        h.dispatch(Inkchromegreen3Event.SetFrit(5))
        assertEquals(Inkchromegreen3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkchromegreen3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical chromium is idempotent`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(0.5f))
        h.dispatch(Inkchromegreen3Event.SetChromium(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkchromegreen3Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(20))
        h.dispatch(Inkchromegreen3Event.SetChromium(1.3f))
        h.dispatch(Inkchromegreen3Event.Reset)
        assertEquals(Inkchromegreen3Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkchromegreen3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names chromium field`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetChromium(Float.NaN))
        assertTrue(h.reason!!.contains("铬比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetChromium(Float.POSITIVE_INFINITY))
        h.dispatch(Inkchromegreen3Event.Reset)
        assertEquals(Inkchromegreen3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkchromegreen3Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second frit dispatch does not double count muddy`() {
        val h = InkChromegreen3Host()
        h.dispatch(Inkchromegreen3Event.SetFrit(9))
        h.dispatch(Inkchromegreen3Event.SetChromium(0.9f))
        assertEquals(1, h.stats.muddyCount)
        h.dispatch(Inkchromegreen3Event.SetFrit(12))
        assertEquals(1, h.stats.muddyCount)
    }
}
