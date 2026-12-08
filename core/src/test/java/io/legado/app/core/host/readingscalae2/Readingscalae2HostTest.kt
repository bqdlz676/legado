package io.legado.app.core.host.readingscalae2

import io.legado.app.core.host.readingscalae2.Readingscalae2Event
import io.legado.app.core.host.readingscalae2.Readingscalae2Host
import io.legado.app.core.host.readingscalae2.Readingscalae2Mark
import io.legado.app.core.host.readingscalae2.Readingscalae2Stage
import io.legado.app.core.host.readingscalae2.Readingscalae2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梯级状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingscalae2HostTest {

    @Test
    fun `fresh host starts empty with zero climb and not steep`() {
        val h = Readingscalae2Host()
        assertEquals(Readingscalae2Stage.Empty, h.stage)
        assertEquals(0f, h.state.climb, 1e-6f)
        assertFalse(h.state.steep)
    }

    @Test
    fun `set risers lands ready with configured risers`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        assertEquals(Readingscalae2Stage.Ready, h.stage)
        assertEquals(10, h.state.spec.risers)
    }

    @Test
    fun `full risers and narrow tread computes full climb`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(18))
        h.dispatch(Readingscalae2Event.SetTread(200))
        assertEquals(1f, h.state.climb, 1e-6f)
        // 踏面 200 严格小于陡窄闸门 280，虽满额攀爬仍落 Degraded，不保持 Ready。
        assertTrue(h.state.steep)
        assertEquals(Readingscalae2Stage.Degraded, h.stage)
    }

    @Test
    fun `min risers and deep tread computes low climb`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(2))
        h.dispatch(Readingscalae2Event.SetTread(500))
        assertEquals(0.05f, h.state.climb, 1e-6f)
    }

    @Test
    fun `mid values compute climb near half`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(350))
        assertEquals(0.525f, h.state.climb, 1e-6f)
    }

    @Test
    fun `risers below two and above eighteen both clamp`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(1))
        assertEquals(2, h.state.spec.risers)
        h.dispatch(Readingscalae2Event.SetRisers(19))
        assertEquals(18, h.state.spec.risers)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingscalae2Stage.Degraded, h.stage)
    }

    @Test
    fun `tread below two hundred and above five hundred both clamp`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(190))
        assertEquals(200, h.state.spec.treadMm)
        h.dispatch(Readingscalae2Event.SetTread(510))
        assertEquals(500, h.state.spec.treadMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `tread below two eighty marks steep and counts`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(270))
        assertTrue(h.state.steep)
        assertEquals(1, h.stats.steepCount)
        assertEquals(Readingscalae2Stage.Degraded, h.stage)
        assertEquals(Readingscalae2Mark.STEEP, h.lastMark)
    }

    @Test
    fun `tread at two eighty stays not steep`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(280))
        assertFalse(h.state.steep)
        assertEquals(0, h.stats.steepCount)
    }

    @Test
    fun `repeated same risers is idempotent`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(350))
        h.dispatch(Readingscalae2Event.SetRisers(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingscalae2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(10, h.state.spec.risers)
    }

    @Test
    fun `repeated same tread is idempotent`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(350))
        h.dispatch(Readingscalae2Event.SetTread(350))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(350, h.state.spec.treadMm)
    }

    @Test
    fun `tread before risers is rejected and stays empty`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetTread(350))
        assertEquals(Readingscalae2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingscalae2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(1))
        h.dispatch(Readingscalae2Event.SetTread(510))
        h.dispatch(Readingscalae2Event.Reset)
        assertEquals(Readingscalae2Stage.Empty, h.stage)
        assertEquals(2, h.state.spec.risers)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingscalae2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设级数 + 设踏面两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(350))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位级数 9、踏面未设取 200，攀爬 = 9/18×0.45 + (500−200)/300×0.55 = 0.225 + 0.55 = 0.775；踏面未设前不判陡窄。
    @Test
    fun `risers only blends minimum tread part`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(9))
        assertEquals(0.775f, h.state.climb, 1e-4f)
        assertFalse(h.state.steep)
    }

    @Test
    fun `second risers dispatch does not double count steep`() {
        val h = Readingscalae2Host()
        h.dispatch(Readingscalae2Event.SetRisers(10))
        h.dispatch(Readingscalae2Event.SetTread(270))
        assertEquals(1, h.stats.steepCount)
        h.dispatch(Readingscalae2Event.SetRisers(8))
        assertEquals(1, h.stats.steepCount)
    }
}
