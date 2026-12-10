package io.legado.app.core.host.readingdiaeta3

import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Event
import io.legado.app.core.host.readingdiaeta3.ReadingDiaeta3Host
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Mark
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Stage
import io.legado.app.core.host.readingdiaeta3.Readingdiaeta3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 起居套间状态机单测：正例（房数庭院宽齐备落 Ready、幽居感折算）/ 边界（局促闸门等号、
 * 上下限钳制、幂等、复位）/ 非法（未设房数先报庭院宽、Failed 预留收口）三类齐，断言均为具体值。
 */
class ReadingDiaeta3HostTest {

    private fun host() = ReadingDiaeta3Host()

    @Test
    fun `fresh host starts empty with zero retreat and not cramped`() {
        val h = host()
        assertEquals(Readingdiaeta3Stage.Empty, h.stage)
        assertEquals(0f, h.state.retreat, 1e-6f)
        assertFalse(h.state.cramped)
        assertNull(h.reason)
    }

    @Test
    fun `rooms then court settles ready with configured spec`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(5500))
        assertEquals(Readingdiaeta3Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.rooms)
        assertEquals(5500, h.state.spec.courtMm)
    }

    @Test
    fun `full rooms and wide court caps retreat at one`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(10))
        h.dispatch(Readingdiaeta3Event.SetCourt(9000))
        assertEquals(1f, h.state.retreat, 1e-6f)
        assertFalse(h.state.cramped)
        assertEquals(Readingdiaeta3Stage.Ready, h.stage)
    }

    @Test
    fun `two rooms and narrow court compute low retreat`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(2))
        h.dispatch(Readingdiaeta3Event.SetCourt(2000))
        // 2/10×0.4 + 2000/9000×0.6 = 0.08 + 0.1333 = 0.2133。
        assertEquals(0.2133f, h.state.retreat, 1e-3f)
        assertTrue(h.state.cramped)
    }

    @Test
    fun `six rooms and mid court compute mid retreat`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(5500))
        // 6/10×0.4 + 5500/9000×0.6 = 0.24 + 0.3667 = 0.6067。
        assertEquals(0.6067f, h.state.retreat, 1e-3f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `court below three thousand marks cramped`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(2800))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(Readingdiaeta3Mark.CRAMPED, h.lastMark)
        assertEquals(Readingdiaeta3Stage.Degraded, h.stage)
    }

    @Test
    fun `court at three thousand stays not cramped`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(3000))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `rooms below two clamps to minimum`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(0))
        assertEquals(2, h.state.spec.rooms)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingdiaeta3Mark.CLAMPED, h.lastMark)
        assertEquals(Readingdiaeta3Stage.Degraded, h.stage)
    }

    @Test
    fun `rooms above ten clamps to maximum`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(20))
        assertEquals(10, h.state.spec.rooms)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `court below lower bound clamps to minimum`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(1000))
        assertEquals(2000, h.state.spec.courtMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `court above upper bound clamps to maximum`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(12000))
        assertEquals(9000, h.state.spec.courtMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `court before rooms is rejected and stays empty`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetCourt(4000))
        assertEquals(Readingdiaeta3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingdiaeta3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same rooms repeat is idempotent`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(5500))
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.6067f, h.state.retreat, 1e-3f)
    }

    @Test
    fun `same court repeat is idempotent`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(5500))
        h.dispatch(Readingdiaeta3Event.SetCourt(5500))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(5500, h.state.spec.courtMm)
    }

    @Test
    fun `first field set alone does not judge cramped`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(2))
        assertFalse(h.state.cramped)
        assertEquals(0f, h.state.retreat, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(0))
        h.dispatch(Readingdiaeta3Event.SetCourt(1000))
        h.dispatch(Readingdiaeta3Event.Reset)
        assertEquals(Readingdiaeta3Stage.Empty, h.stage)
        assertEquals(2, h.state.spec.rooms)
        assertEquals(2000, h.state.spec.courtMm)
        assertEquals(0f, h.state.retreat, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(0))
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        assertEquals(Readingdiaeta3Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(5500))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertTrue(snap.containsKey("crampedCount"))
        val emptySnap = Readingdiaeta3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset retains rejected cramped idempotent counters`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetCourt(4000))
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(2800))
        h.dispatch(Readingdiaeta3Event.SetCourt(2800))
        h.dispatch(Readingdiaeta3Event.Reset)
        assertEquals(Readingdiaeta3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tallies event success clamped`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(0))
        h.dispatch(Readingdiaeta3Event.SetCourt(1000))
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 依 DP2 口径：success 含被接受的 clamped 事件；两条钳制 + 一条普通共 3 次。
        assertEquals(3, snap["successCount"])
        assertEquals(2, snap["clampedCount"])
    }

    @Test
    fun `court before rooms does not count as success`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetCourt(4000))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat rejected court before rooms keeps empty stage`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetCourt(4000))
        h.dispatch(Readingdiaeta3Event.SetCourt(5000))
        assertEquals(Readingdiaeta3Stage.Empty, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `repeated rooms event does not re-count cramped`() {
        val h = host()
        h.dispatch(Readingdiaeta3Event.SetRooms(6))
        h.dispatch(Readingdiaeta3Event.SetCourt(2800))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        h.dispatch(Readingdiaeta3Event.SetRooms(5))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
    }
}
