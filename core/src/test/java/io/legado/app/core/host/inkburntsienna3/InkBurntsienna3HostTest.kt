package io.legado.app.core.host.inkburntsienna3

import io.legado.app.core.host.inkburntsienna3.InkBurntsienna3Host
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Event
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Mark
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Stage
import io.legado.app.core.host.inkburntsienna3.Inkburntsienna3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 熟赭配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkBurntsienna3HostTest {

    @Test
    fun `fresh host starts empty with zero russet and not chalky`() {
        val h = InkBurntsienna3Host()
        assertEquals(Inkburntsienna3Stage.Empty, h.stage)
        assertEquals(0f, h.state.russet, 1e-6f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `set sinter only lands ready with sinter stored`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        assertEquals(Inkburntsienna3Stage.Ready, h.stage)
        assertEquals(9, h.state.spec.sinter)
        assertEquals(0f, h.state.russet, 1e-6f)
    }

    @Test
    fun `full sinter and full iron computes full russet`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(15))
        h.dispatch(Inkburntsienna3Event.SetIron(1f))
        assertEquals(1f, h.state.russet, 1e-6f)
        assertEquals(Inkburntsienna3Stage.Ready, h.stage)
    }

    @Test
    fun `zero sinter and zero iron computes zero russet`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(0))
        h.dispatch(Inkburntsienna3Event.SetIron(0f))
        assertEquals(0f, h.state.russet, 1e-6f)
    }

    @Test
    fun `mid sinter and mid iron computes half russet`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(0.5f))
        assertEquals(0.56f, h.state.russet, 1e-6f)
    }

    @Test
    fun `iron below quarter marks chalky and counts`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(0.2f))
        assertTrue(h.state.chalky)
        assertEquals(1, h.stats.chalkyCount)
        assertEquals(Inkburntsienna3Stage.Degraded, h.stage)
        assertEquals(Inkburntsienna3Mark.CHALKY, h.lastMark)
    }

    @Test
    fun `iron at quarter stays not chalky`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(0.25f))
        assertFalse(h.state.chalky)
        assertEquals(0, h.stats.chalkyCount)
    }

    @Test
    fun `sinter below zero and above fifteen both clamp`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(-3))
        assertEquals(0, h.state.spec.sinter)
        h.dispatch(Inkburntsienna3Event.SetSinter(18))
        assertEquals(15, h.state.spec.sinter)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkburntsienna3Stage.Degraded, h.stage)
    }

    @Test
    fun `iron below zero and above one both clamp`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironRatio, 1e-6f)
        h.dispatch(Inkburntsienna3Event.SetIron(1.3f))
        assertEquals(1f, h.state.spec.ironRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `iron before sinter is rejected and stays empty`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetIron(0.5f))
        assertEquals(Inkburntsienna3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkburntsienna3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `nan iron fails the host`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetIron(Float.NaN))
        assertEquals(Inkburntsienna3Stage.Failed, h.stage)
        assertEquals(Inkburntsienna3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite iron fails the host`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(Inkburntsienna3Stage.Failed, h.stage)
        assertEquals(Inkburntsienna3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetIron(Float.NaN))
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        assertEquals(Inkburntsienna3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkburntsienna3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same sinter is idempotent and state unchanged`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        val before = h.state.russet
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkburntsienna3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.russet, 1e-6f)
        assertEquals(9, h.state.spec.sinter)
    }

    @Test
    fun `repeated same iron is idempotent`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(0.5f))
        h.dispatch(Inkburntsienna3Event.SetIron(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.ironRatio, 1e-6f)
    }

    @Test
    fun `sinter set alone does not misjudge chalky from default iron`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(0))
        assertFalse(h.state.chalky)
        assertEquals(0, h.stats.chalkyCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(-3))
        h.dispatch(Inkburntsienna3Event.SetIron(1.3f))
        h.dispatch(Inkburntsienna3Event.Reset)
        assertEquals(Inkburntsienna3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.sinter)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkburntsienna3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("铁比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(Float.POSITIVE_INFINITY))
        h.dispatch(Inkburntsienna3Event.Reset)
        assertEquals(Inkburntsienna3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkburntsienna3Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second sinter dispatch does not double count chalky`() {
        val h = InkBurntsienna3Host()
        h.dispatch(Inkburntsienna3Event.SetSinter(9))
        h.dispatch(Inkburntsienna3Event.SetIron(0.2f))
        assertEquals(1, h.stats.chalkyCount)
        h.dispatch(Inkburntsienna3Event.SetSinter(12))
        assertEquals(1, h.stats.chalkyCount)
    }
}
