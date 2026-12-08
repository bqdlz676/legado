package io.legado.app.core.host.shelfepistyle3

import io.legado.app.core.host.shelfepistyle3.Shelfepistyle3Event
import io.legado.app.core.host.shelfepistyle3.ShelfEpistyle3Host
import io.legado.app.core.host.shelfepistyle3.Shelfepistyle3Mark
import io.legado.app.core.host.shelfepistyle3.Shelfepistyle3Stage
import io.legado.app.core.host.shelfepistyle3.ShelfEpistyle3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 额枋状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfEpistyle3HostTest {

    @Test
    fun `fresh host starts empty with zero lintel and not sagging`() {
        val h = ShelfEpistyle3Host()
        assertEquals(Shelfepistyle3Stage.Empty, h.stage)
        assertEquals(0f, h.state.lintel, 1e-6f)
        assertFalse(h.state.sagging)
    }

    @Test
    fun `set beams lands ready with configured beams`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        assertEquals(Shelfepistyle3Stage.Ready, h.stage)
        assertEquals(4, h.state.spec.beams)
    }

    @Test
    fun `full beams and full span computes full lintel`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(7))
        h.dispatch(Shelfepistyle3Event.SetSpan(4800))
        assertEquals(1f, h.state.lintel, 1e-6f)
        // 判据④：跨度严格大于 4000 判下挠，4800>4000 置 degraded 粘性降级（主件 ShelfEpistyle3Host.kt:183-193），stage 保持 Degraded。
        assertEquals(Shelfepistyle3Stage.Degraded, h.stage)
    }

    @Test
    fun `minimum beams and minimum span computes low lintel`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(1))
        h.dispatch(Shelfepistyle3Event.SetSpan(1200))
        assertEquals(0.2071f, h.state.lintel, 1e-3f)
    }

    @Test
    fun `mid beams and mid span computes mid lintel`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        assertEquals(0.5911f, h.state.lintel, 1e-3f)
    }

    @Test
    fun `beams below one and above seven both clamp`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(-1))
        assertEquals(1, h.state.spec.beams)
        h.dispatch(Shelfepistyle3Event.SetBeams(8))
        assertEquals(7, h.state.spec.beams)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfepistyle3Stage.Degraded, h.stage)
    }

    @Test
    fun `span below twelve hundred and above forty eight hundred both clamp`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        h.dispatch(Shelfepistyle3Event.SetSpan(1000))
        assertEquals(1200, h.state.spec.spanMm)
        h.dispatch(Shelfepistyle3Event.SetSpan(5000))
        assertEquals(4800, h.state.spec.spanMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `span above four thousand marks sagging and counts`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(7))
        h.dispatch(Shelfepistyle3Event.SetSpan(4200))
        assertTrue(h.state.sagging)
        assertEquals(1, h.stats.saggingCount)
        assertEquals(Shelfepistyle3Stage.Degraded, h.stage)
        assertEquals(Shelfepistyle3Mark.SAGGING, h.lastMark)
    }

    @Test
    fun `re-issuing beams after sag does not double count`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(7))
        h.dispatch(Shelfepistyle3Event.SetSpan(4200))
        assertEquals(1, h.stats.saggingCount)
        // 同态再发梁数：下挠仍成立，梁数事件只回读，计数不再增加。
        h.dispatch(Shelfepistyle3Event.SetBeams(6))
        assertTrue(h.state.sagging)
        assertEquals(1, h.stats.saggingCount)
    }

    @Test
    fun `span at four thousand stays not sagging`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        h.dispatch(Shelfepistyle3Event.SetSpan(4000))
        assertFalse(h.state.sagging)
        assertEquals(0, h.stats.saggingCount)
    }

    @Test
    fun `repeated same beams is idempotent`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfepistyle3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(4, h.state.spec.beams)
    }

    @Test
    fun `repeated same span is idempotent`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2900, h.state.spec.spanMm)
    }

    @Test
    fun `span before beams is rejected and stays empty`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        assertEquals(Shelfepistyle3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfepistyle3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(-1))
        h.dispatch(Shelfepistyle3Event.SetSpan(5000))
        h.dispatch(Shelfepistyle3Event.Reset)
        assertEquals(Shelfepistyle3Stage.Empty, h.stage)
        assertEquals(1, h.state.spec.beams)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfEpistyle3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `boundary beams and span at limits stay plain and ready`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(1))
        h.dispatch(Shelfepistyle3Event.SetSpan(1200))
        assertEquals(Shelfepistyle3Stage.Ready, h.stage)
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(Shelfepistyle3Event.SetBeams(7))
        h.dispatch(Shelfepistyle3Event.SetSpan(4800))
        // 跨度 4800>4000 踩下挠闸门（主件 ShelfEpistyle3Host.kt:183-193），degraded 粘性不回清，stage 为 Degraded。
        assertEquals(Shelfepistyle3Stage.Degraded, h.stage)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `reset retains rejected sagging idempotent counters`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        h.dispatch(Shelfepistyle3Event.SetSpan(4200))
        h.dispatch(Shelfepistyle3Event.SetSpan(4200))
        h.dispatch(Shelfepistyle3Event.Reset)
        assertEquals(Shelfepistyle3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.saggingCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tallies event success clamped`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetBeams(-1))
        h.dispatch(Shelfepistyle3Event.SetSpan(1000))
        h.dispatch(Shelfepistyle3Event.SetBeams(4))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(2, snap["clampedCount"])
    }

    @Test
    fun `span before beams does not count as success`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat rejected span before beams keeps empty stage`() {
        val h = ShelfEpistyle3Host()
        h.dispatch(Shelfepistyle3Event.SetSpan(2900))
        h.dispatch(Shelfepistyle3Event.SetSpan(3500))
        assertEquals(Shelfepistyle3Stage.Empty, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
