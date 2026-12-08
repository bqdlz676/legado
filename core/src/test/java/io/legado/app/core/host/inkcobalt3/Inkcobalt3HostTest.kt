package io.legado.app.core.host.inkcobalt3

import io.legado.app.core.host.inkcobalt3.Inkcobalt3Event
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Host
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Mark
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Stage
import io.legado.app.core.host.inkcobalt3.Inkcobalt3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钴蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkcobalt3HostTest {

    @Test
    fun `fresh host starts empty with zero royal blue and not streaky`() {
        val h = Inkcobalt3Host()
        assertEquals(Inkcobalt3Stage.Empty, h.stage)
        assertEquals(0f, h.state.royalBlue, 1e-6f)
        assertFalse(h.state.streaky)
    }

    @Test
    fun `set frit lands ready with configured frit`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        assertEquals(Inkcobalt3Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.frit)
    }

    @Test
    fun `full frit and full cobalt computes full royal blue`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(16))
        h.dispatch(Inkcobalt3Event.SetCobalt(1f))
        assertEquals(1f, h.state.royalBlue, 1e-6f)
        // cobaltRatio=1 > 0.92 streaky 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkcobalt3Stage.Degraded, h.stage)
    }

    @Test
    fun `zero frit and zero cobalt computes zero royal blue`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(0))
        h.dispatch(Inkcobalt3Event.SetCobalt(0f))
        assertEquals(0f, h.state.royalBlue, 1e-6f)
    }

    @Test
    fun `mid values compute half royal blue`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(0.5f))
        assertEquals(0.5f, h.state.royalBlue, 1e-6f)
    }

    @Test
    fun `frit below zero and above sixteen both clamp`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(-1))
        assertEquals(0, h.state.spec.frit)
        h.dispatch(Inkcobalt3Event.SetFrit(17))
        assertEquals(16, h.state.spec.frit)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkcobalt3Stage.Degraded, h.stage)
    }

    @Test
    fun `cobalt below zero and above one both clamp`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(-0.2f))
        assertEquals(0f, h.state.spec.cobaltRatio, 1e-6f)
        h.dispatch(Inkcobalt3Event.SetCobalt(1.2f))
        assertEquals(1f, h.state.spec.cobaltRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `cobalt above ninety two marks streaky and counts`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(16))
        h.dispatch(Inkcobalt3Event.SetCobalt(0.95f))
        assertTrue(h.state.streaky)
        assertEquals(1, h.stats.streakyCount)
        assertEquals(Inkcobalt3Stage.Degraded, h.stage)
        assertEquals(Inkcobalt3Mark.STREAKY, h.lastMark)
    }

    @Test
    fun `cobalt at ninety two stays not streaky`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(0.92f))
        assertFalse(h.state.streaky)
        assertEquals(0, h.stats.streakyCount)
    }

    @Test
    fun `NaN cobalt fails the host`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(Float.NaN))
        assertEquals(Inkcobalt3Stage.Failed, h.stage)
        assertEquals(Inkcobalt3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite cobalt fails the host`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(Float.POSITIVE_INFINITY))
        assertEquals(Inkcobalt3Stage.Failed, h.stage)
        assertEquals(Inkcobalt3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(Float.NaN))
        h.dispatch(Inkcobalt3Event.SetFrit(5))
        assertEquals(Inkcobalt3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcobalt3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same frit is idempotent`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(0.5f))
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkcobalt3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(8, h.state.spec.frit)
    }

    @Test
    fun `repeated same cobalt is idempotent`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(0.5f))
        h.dispatch(Inkcobalt3Event.SetCobalt(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.cobaltRatio, 1e-6f)
    }

    @Test
    fun `cobalt before frit is rejected and stays empty`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetCobalt(0.5f))
        assertEquals(Inkcobalt3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcobalt3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(-1))
        h.dispatch(Inkcobalt3Event.SetCobalt(1.2f))
        h.dispatch(Inkcobalt3Event.Reset)
        assertEquals(Inkcobalt3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.frit)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkcobalt3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names cobalt field`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(Float.NaN))
        assertTrue(h.reason!!.contains("钴比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkcobalt3Host()
        h.dispatch(Inkcobalt3Event.SetFrit(8))
        h.dispatch(Inkcobalt3Event.SetCobalt(Float.POSITIVE_INFINITY))
        h.dispatch(Inkcobalt3Event.Reset)
        assertEquals(Inkcobalt3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkcobalt3Mark.PLAIN, h.lastMark)
    }
}
