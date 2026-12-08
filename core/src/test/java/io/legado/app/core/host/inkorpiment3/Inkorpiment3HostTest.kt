package io.legado.app.core.host.inkorpiment3

import io.legado.app.core.host.inkorpiment3.Inkorpiment3Event
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Host
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Mark
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Stage
import io.legado.app.core.host.inkorpiment3.Inkorpiment3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雌黄状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkorpiment3HostTest {

    @Test
    fun `fresh host starts empty with zero gold and not grimy`() {
        val h = Inkorpiment3Host()
        assertEquals(Inkorpiment3Stage.Empty, h.stage)
        assertEquals(0f, h.state.gold, 1e-6f)
        assertFalse(h.state.grimy)
    }

    @Test
    fun `full grain and full sulfur computes full gold`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(20))
        h.dispatch(Inkorpiment3Event.SetSulfur(1f))
        assertEquals(1f, h.state.gold, 1e-6f)
        // sulfurRatio=1 > 0.75 grimy 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkorpiment3Stage.Degraded, h.stage)
    }

    @Test
    fun `zero grain and zero sulfur computes zero gold`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(0))
        h.dispatch(Inkorpiment3Event.SetSulfur(0f))
        assertEquals(0f, h.state.gold, 1e-6f)
    }

    @Test
    fun `half grain and half sulfur computes half gold`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.5f))
        assertEquals(0.5f, h.state.gold, 1e-6f)
    }

    @Test
    fun `sulfur eighty marks grimy and counts`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.8f))
        assertTrue(h.state.grimy)
        assertEquals(1, h.stats.grimyCount)
        assertEquals(Inkorpiment3Mark.GRIMY, h.lastMark)
        assertEquals(Inkorpiment3Stage.Degraded, h.stage)
    }

    @Test
    fun `sulfur seventy five stays not grimy`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.75f))
        assertFalse(h.state.grimy)
        assertEquals(0, h.stats.grimyCount)
    }

    @Test
    fun `grain below zero clamps to zero`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(-1))
        assertEquals(0, h.state.spec.grain)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Inkorpiment3Mark.CLAMPED, h.lastMark)
        assertEquals(Inkorpiment3Stage.Degraded, h.stage)
    }

    @Test
    fun `grain above twenty clamps to twenty`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(21))
        assertEquals(20, h.state.spec.grain)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sulfur below zero clamps to zero`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(-0.2f))
        assertEquals(0f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sulfur above one clamps to one`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(1.2f))
        assertEquals(1f, h.state.spec.sulfurRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting sulfur before grain stays empty and rejected`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetSulfur(0.5f))
        assertEquals(Inkorpiment3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkorpiment3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical grain is idempotent`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.5f))
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkorpiment3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical sulfur is idempotent`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.5f))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkorpiment3Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `non finite NaN sulfur fails the host`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetSulfur(Float.NaN))
        assertEquals(Inkorpiment3Stage.Failed, h.stage)
        assertEquals(Inkorpiment3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite sulfur fails the host`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetSulfur(Float.POSITIVE_INFINITY))
        assertEquals(Inkorpiment3Stage.Failed, h.stage)
        assertEquals(Inkorpiment3Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetSulfur(Float.NaN))
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        assertEquals(Inkorpiment3Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkorpiment3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(-1))
        h.dispatch(Inkorpiment3Event.SetSulfur(1.2f))
        h.dispatch(Inkorpiment3Event.Reset)
        assertEquals(Inkorpiment3Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(21))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkorpiment3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names sulfur field`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetSulfur(Float.NaN))
        assertTrue(h.reason!!.contains("硫比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetSulfur(Float.POSITIVE_INFINITY))
        h.dispatch(Inkorpiment3Event.Reset)
        assertEquals(Inkorpiment3Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkorpiment3Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second grain dispatch does not double count grimy`() {
        val h = Inkorpiment3Host()
        h.dispatch(Inkorpiment3Event.SetGrain(10))
        h.dispatch(Inkorpiment3Event.SetSulfur(0.8f))
        assertEquals(1, h.stats.grimyCount)
        h.dispatch(Inkorpiment3Event.SetGrain(12))
        assertEquals(1, h.stats.grimyCount)
    }
}
