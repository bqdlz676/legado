package io.legado.app.core.host.readingtabularium3

import io.legado.app.core.host.readingtabularium3.Readingtabularium3Event
import io.legado.app.core.host.readingtabularium3.ReadingTabularium3Host
import io.legado.app.core.host.readingtabularium3.Readingtabularium3Mark
import io.legado.app.core.host.readingtabularium3.Readingtabularium3Stage
import io.legado.app.core.host.readingtabularium3.Readingtabularium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 档案库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingTabularium3HostTest {

    @Test
    fun `fresh host starts empty with zero order and not blocked`() {
        val h = ReadingTabularium3Host()
        assertEquals(Readingtabularium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-6f)
        assertFalse(h.state.blocked)
    }

    @Test
    fun `sixteen cabinets and twenty four hundred aisle computes full order`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(16))
        h.dispatch(Readingtabularium3Event.SetAisle(2400))
        assertEquals(1f, h.state.order, 1e-6f)
        assertEquals(Readingtabularium3Stage.Ready, h.stage)
    }

    @Test
    fun `two cabinets and six hundred aisle computes low order`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(2))
        h.dispatch(Readingtabularium3Event.SetAisle(600))
        assertEquals(0.1875f, h.state.order, 1e-3f)
    }

    @Test
    fun `eight cabinets and twelve hundred aisle computes half order`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        assertEquals(0.5f, h.state.order, 1e-6f)
    }

    @Test
    fun `aisle eight hundred marks blocked and counts`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(800))
        assertTrue(h.state.blocked)
        assertEquals(1, h.stats.blockedCount)
        assertEquals(Readingtabularium3Mark.BLOCKED, h.lastMark)
        assertEquals(Readingtabularium3Stage.Degraded, h.stage)
    }

    @Test
    fun `aisle nine hundred stays not blocked`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(900))
        assertFalse(h.state.blocked)
        assertEquals(0, h.stats.blockedCount)
    }

    @Test
    fun `cabinets below two clamp to two`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(1))
        assertEquals(2, h.state.spec.cabinets)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingtabularium3Mark.CLAMPED, h.lastMark)
        assertEquals(Readingtabularium3Stage.Degraded, h.stage)
    }

    @Test
    fun `cabinets above sixteen clamp to sixteen`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(20))
        assertEquals(16, h.state.spec.cabinets)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `aisle below six hundred clamp to six hundred`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(300))
        assertEquals(600, h.state.spec.aisleMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `aisle above twenty four hundred clamp to twenty four hundred`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(3000))
        assertEquals(2400, h.state.spec.aisleMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting aisle before cabinets stays empty and rejected`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        assertEquals(Readingtabularium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingtabularium3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `cabinets set alone does not misjudge blocked`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        assertFalse(h.state.blocked)
        assertEquals(0f, h.state.order, 1e-6f)
        assertEquals(Readingtabularium3Stage.Ready, h.stage)
    }

    @Test
    fun `repeated identical cabinets is idempotent`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingtabularium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical aisle is idempotent`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingtabularium3Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(20))
        h.dispatch(Readingtabularium3Event.SetAisle(3000))
        h.dispatch(Readingtabularium3Event.Reset)
        assertEquals(Readingtabularium3Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingtabularium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset retains rejected blocked idempotent counters`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(800))
        h.dispatch(Readingtabularium3Event.SetAisle(800))
        h.dispatch(Readingtabularium3Event.Reset)
        assertEquals(Readingtabularium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.blockedCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tallies event success clamped`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(1))
        h.dispatch(Readingtabularium3Event.SetAisle(300))
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 依同件多数用例口径：success 仅计非钳制、非壅塞的合规事件（idempotent 兄弟用例 success=2 同向）；两条钳制不入 success，仅末条合规计 1。
        assertEquals(1, snap["successCount"])
        assertEquals(2, snap["clampedCount"])
    }

    @Test
    fun `aisle before cabinets does not count as success`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat rejected aisle before cabinets keeps empty stage`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetAisle(1200))
        h.dispatch(Readingtabularium3Event.SetAisle(1500))
        assertEquals(Readingtabularium3Stage.Empty, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `later cabinets event keeps blocked count without double count`() {
        val h = ReadingTabularium3Host()
        h.dispatch(Readingtabularium3Event.SetCabinets(8))
        h.dispatch(Readingtabularium3Event.SetAisle(800))
        assertTrue(h.state.blocked)
        h.dispatch(Readingtabularium3Event.SetCabinets(10))
        assertTrue(h.state.blocked)
        assertEquals(1, h.stats.blockedCount)
    }
}
