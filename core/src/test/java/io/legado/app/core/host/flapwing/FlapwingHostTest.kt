package io.legado.app.core.host.flapwing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 勒口排字单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FlapwingHostTest {

    @Test
    fun `fresh host starts empty with zero capacity`() {
        val h = FlapwingHost()
        assertEquals(FlapwingStage.Empty, h.stage)
        assertEquals(0, h.state.flapW)
        assertEquals(0, h.state.titleLen)
        assertEquals(0, h.state.capacityRows)
        assertEquals(0, h.state.capacityChars)
        assertEquals(0, h.state.overflowChars)
        assertFalse(h.state.shrinkNeeded)
    }

    @Test
    fun `set flap seeds ready with fitted title`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1000L))
        assertEquals(FlapwingStage.Ready, h.stage)
        assertEquals(4, h.state.capacityRows)
        assertEquals(8, h.state.capacityChars)
        assertEquals(2, h.state.rowsNeeded)
        assertEquals(0, h.state.overflowChars)
        assertFalse(h.state.shrinkNeeded)
    }

    @Test
    fun `capacity rows divide flap height by row height`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(48, 2, 1000L))
        assertEquals(3, h.state.capacityRows)
    }

    @Test
    fun `capacity chars equal rows times chars per row`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(48, 2, 1000L))
        assertEquals(6, h.state.capacityChars)
    }

    @Test
    fun `title within capacity reports no overflow`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, 8, 1000L))
        assertEquals(0, h.state.overflowChars)
        assertFalse(h.state.shrinkNeeded)
    }

    @Test
    fun `title over flap reports exact overflow chars`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(16, 5, 1000L))
        assertEquals(1, h.state.capacityRows)
        assertEquals(2, h.state.capacityChars)
        assertEquals(3, h.state.overflowChars)
        assertTrue(h.state.shrinkNeeded)
    }

    @Test
    fun `overflow moves host to degraded and marks overflow`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(16, 5, 1000L))
        assertEquals(FlapwingStage.Degraded, h.stage)
        assertEquals(FlapwingMark.OVERFLOW, h.lastMark)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `rows needed round title length up per row`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, 5, 1000L))
        assertEquals(3, h.state.rowsNeeded)
    }

    @Test
    fun `zero flap width lands empty`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(0, 5, 1000L))
        assertEquals(FlapwingStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(FlapwingMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative flap width enters failed`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(-4, 5, 1000L))
        assertEquals(FlapwingStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FlapwingMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative title length enters failed`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, -1, 1000L))
        assertEquals(FlapwingStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `repeated same pair is idempotent`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1000L))
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FlapwingMark.IDEMPOTENT, h.lastMark)
        assertEquals(8, h.state.capacityChars)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1000L))
        h.dispatch(FlapwingEvent.Reset)
        assertEquals(FlapwingStage.Empty, h.stage)
        assertEquals(0, h.state.flapW)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FlapwingMark.RESET, h.lastMark)
    }

    @Test
    fun `flap below row height holds no chars`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(8, 3, 1000L))
        assertEquals(0, h.state.capacityRows)
        assertEquals(0, h.state.capacityChars)
        assertEquals(3, h.state.overflowChars)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(-4, 5, 1000L))
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FlapwingMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(16, 5, 1000L))
        h.dispatch(FlapwingEvent.SetFlap(16, 5, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["overflowCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FlapwingStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `综合批次分项计数快照键与打点时间戳`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1000L))
        h.dispatch(FlapwingEvent.SetFlap(16, 5, 1001L))
        h.dispatch(FlapwingEvent.SetFlap(0, 5, 1002L))
        h.dispatch(FlapwingEvent.SetFlap(64, 4, 1003L))
        h.dispatch(FlapwingEvent.SetFlap(-4, 5, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        // success 落在第 1、2、4 条（第 4 条与第 3 条空条目不同参，非幂等），共 3 次；第 3 条记 empty，第 5 条非法
        assertEquals(3, s.successCount)
        assertEquals(1, s.overflowCount)
        assertEquals(1, s.emptyCount)
        // 依同件多数用例口径：幂等只认相邻（连续）重复；第 4 条与第 1 条非连续重复，不计幂等。
        assertEquals(0, s.idempotentCount)
        assertEquals(1, s.failedCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(1003L, s.lastSeenMs)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("overflowCount"))
        assertTrue(snap.containsKey("idempotentCount"))
    }

    @Test
    fun `书名恰满容不溢出复位保留计数挡回不改时间戳`() {
        val h = FlapwingHost()
        h.dispatch(FlapwingEvent.SetFlap(32, 4, 2000L))
        assertEquals(2, h.state.capacityRows)
        assertEquals(4, h.state.capacityChars)
        assertEquals(0, h.state.overflowChars)
        assertFalse(h.state.shrinkNeeded)
        h.dispatch(FlapwingEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
        assertEquals(2000L, h.stats.lastSeenMs)

        val h2 = FlapwingHost()
        h2.dispatch(FlapwingEvent.SetFlap(-4, 5, 3000L))
        h2.dispatch(FlapwingEvent.SetFlap(64, 4, 3001L))
        assertEquals(1, h2.stats.rejectedCount)
        assertEquals(FlapwingStage.Failed, h2.stage)
        assertEquals(0L, h2.stats.lastSeenMs)
    }
}
