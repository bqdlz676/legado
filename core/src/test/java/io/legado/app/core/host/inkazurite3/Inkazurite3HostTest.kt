package io.legado.app.core.host.inkazurite3

import io.legado.app.core.host.inkazurite3.Inkazurite3Event
import io.legado.app.core.host.inkazurite3.Inkazurite3Host
import io.legado.app.core.host.inkazurite3.Inkazurite3Mark
import io.legado.app.core.host.inkazurite3.Inkazurite3Stage
import io.legado.app.core.host.inkazurite3.Inkazurite3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石青配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkazurite3HostTest {

    @Test
    fun `fresh host starts empty with zero depth blue and not powdery`() {
        val h = Inkazurite3Host()
        assertEquals(Inkazurite3Stage.Empty, h.stage)
        assertEquals(0f, h.state.depthBlue, 1e-6f)
        assertFalse(h.state.powdery)
    }

    @Test
    fun `set grit lands ready with configured grit`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        assertEquals(Inkazurite3Stage.Ready, h.stage)
        assertEquals(9, h.state.spec.grit)
    }

    @Test
    fun `full grit and full blue computes full depth blue`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(18))
        h.dispatch(Inkazurite3Event.SetBlue(1f))
        assertEquals(1f, h.state.depthBlue, 1e-6f)
        // blueRatio=1 > 0.88 浮粉闸门（判据④），powdery → Degraded（判据⑥）
        assertEquals(Inkazurite3Stage.Degraded, h.stage)
    }

    @Test
    fun `zero grit and zero blue computes zero depth blue`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(0))
        h.dispatch(Inkazurite3Event.SetBlue(0f))
        assertEquals(0f, h.state.depthBlue, 1e-6f)
    }

    @Test
    fun `mid values compute half depth blue`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(0.5f))
        assertEquals(0.5f, h.state.depthBlue, 1e-6f)
    }

    @Test
    fun `grit below zero and above eighteen both clamp`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(-1))
        assertEquals(0, h.state.spec.grit)
        h.dispatch(Inkazurite3Event.SetGrit(19))
        assertEquals(18, h.state.spec.grit)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkazurite3Stage.Degraded, h.stage)
    }

    @Test
    fun `blue below zero and above one both clamp`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(-0.2f))
        assertEquals(0f, h.state.spec.blueRatio, 1e-6f)
        h.dispatch(Inkazurite3Event.SetBlue(1.2f))
        assertEquals(1f, h.state.spec.blueRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `blue above eighty eight marks powdery and counts`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(18))
        h.dispatch(Inkazurite3Event.SetBlue(0.9f))
        assertTrue(h.state.powdery)
        assertEquals(1, h.stats.powderyCount)
        assertEquals(Inkazurite3Stage.Degraded, h.stage)
        assertEquals(Inkazurite3Mark.POWDERY, h.lastMark)
    }

    @Test
    fun `blue at eighty eight stays not powdery`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(0.88f))
        assertFalse(h.state.powdery)
        assertEquals(0, h.stats.powderyCount)
    }

    @Test
    fun `NaN blue fails the host`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(Float.NaN))
        assertEquals(Inkazurite3Stage.Failed, h.stage)
        assertEquals(Inkazurite3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite blue fails the host`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(Float.POSITIVE_INFINITY))
        assertEquals(Inkazurite3Stage.Failed, h.stage)
        assertEquals(Inkazurite3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(Float.NaN))
        h.dispatch(Inkazurite3Event.SetGrit(5))
        assertEquals(Inkazurite3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkazurite3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same grit is idempotent`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(0.5f))
        h.dispatch(Inkazurite3Event.SetGrit(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkazurite3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(9, h.state.spec.grit)
    }

    @Test
    fun `repeated same blue is idempotent`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(0.5f))
        h.dispatch(Inkazurite3Event.SetBlue(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.blueRatio, 1e-6f)
    }

    @Test
    fun `blue before grit is rejected and stays empty`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetBlue(0.5f))
        assertEquals(Inkazurite3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkazurite3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(-1))
        h.dispatch(Inkazurite3Event.SetBlue(1.2f))
        h.dispatch(Inkazurite3Event.Reset)
        assertEquals(Inkazurite3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.grit)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkazurite3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names blue field`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(Float.NaN))
        assertTrue(h.reason!!.contains("蓝比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(9))
        h.dispatch(Inkazurite3Event.SetBlue(Float.POSITIVE_INFINITY))
        h.dispatch(Inkazurite3Event.Reset)
        assertEquals(Inkazurite3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkazurite3Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second grit event while powdery does not recount`() {
        val h = Inkazurite3Host()
        h.dispatch(Inkazurite3Event.SetGrit(18))
        h.dispatch(Inkazurite3Event.SetBlue(0.9f))
        assertTrue(h.state.powdery)
        assertEquals(1, h.stats.powderyCount)
        // 二次下发研度另一值，蓝比仍在浮粉闸门之上，浮粉计数不再增加。
        h.dispatch(Inkazurite3Event.SetGrit(9))
        assertTrue(h.state.powdery)
        assertEquals(1, h.stats.powderyCount)
    }
}
