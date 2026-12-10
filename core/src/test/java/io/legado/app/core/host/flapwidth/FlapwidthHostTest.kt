package io.legado.app.core.host.flapwidth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折口加宽单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FlapwidthHostTest {

    @Test
    fun `fresh host starts empty with zero suggestion`() {
        val h = FlapwidthHost()
        assertEquals(FlapwidthStage.Empty, h.stage)
        assertEquals(0, h.state.spineT)
        assertEquals(0, h.state.paperT)
        assertEquals(0, h.state.sheets)
        assertEquals(0, h.state.minFlapW)
        assertFalse(h.state.widen)
        assertFalse(h.state.bySpine)
    }

    @Test
    fun `thin booklet stays ready with computed suggestion`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1000L))
        assertEquals(FlapwidthStage.Ready, h.stage)
        assertEquals(5, h.state.sheets)
        assertEquals(21, h.state.minFlapW)
        assertFalse(h.state.widen)
        assertFalse(h.state.bySpine)
    }

    @Test
    fun `sheets divide spine by paper thickness`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(36, 3, 1000L))
        assertEquals(12, h.state.sheets)
    }

    @Test
    fun `minimum flap width follows half spine plus paper factor`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(12, 3, 1000L))
        // sheets = 书脊厚 / 纸厚 = 12 / 3 = 4（纸厚为除数，先判零）
        assertEquals(4, h.state.sheets)
        assertEquals(12 / 2 + 3 * 8, h.state.minFlapW)
        assertEquals(30, h.state.minFlapW)
    }

    @Test
    fun `thick spine triggers widen by spine`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(70, 2, 1000L))
        assertTrue(h.state.bySpine)
        assertTrue(h.state.widen)
        assertEquals(FlapwidthStage.Degraded, h.stage)
        assertEquals(FlapwidthMark.WIDEN, h.lastMark)
        assertEquals(1, h.stats.widenCount)
    }

    @Test
    fun `large minimum flap triggers widen by flap only`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(4, 5, 1000L))
        assertFalse(h.state.bySpine)
        assertTrue(h.state.widen)
        assertEquals(42, h.state.minFlapW)
    }

    @Test
    fun `zero paper thickness enters failed`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, 0, 1000L))
        assertEquals(FlapwidthStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FlapwidthMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative spine enters failed`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(-1, 2, 1000L))
        assertEquals(FlapwidthStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative paper enters failed`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, -2, 1000L))
        assertEquals(FlapwidthStage.Failed, h.stage)
    }

    @Test
    fun `zero spine with valid paper stays ready`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(0, 2, 1000L))
        assertEquals(FlapwidthStage.Ready, h.stage)
        assertEquals(0, h.state.sheets)
        assertEquals(16, h.state.minFlapW)
        assertFalse(h.state.widen)
    }

    @Test
    fun `minimum flap at threshold triggers widen`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(0, 5, 1000L))
        assertEquals(40, h.state.minFlapW)
        assertTrue(h.state.widen)
    }

    @Test
    fun `minimum flap below threshold stays ready`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(0, 4, 1000L))
        assertEquals(32, h.state.minFlapW)
        assertFalse(h.state.widen)
        assertEquals(FlapwidthStage.Ready, h.stage)
    }

    @Test
    fun `repeated same thickness is idempotent`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1000L))
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FlapwidthMark.IDEMPOTENT, h.lastMark)
        assertEquals(21, h.state.minFlapW)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1000L))
        h.dispatch(FlapwidthEvent.Reset)
        assertEquals(FlapwidthStage.Empty, h.stage)
        assertEquals(0, h.state.spineT)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FlapwidthMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, 0, 1000L))
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FlapwidthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(70, 2, 1000L))
        h.dispatch(FlapwidthEvent.SetThickness(70, 2, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["widenCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FlapwidthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `综合批次分项计数快照键与打点时间戳`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1000L))
        h.dispatch(FlapwidthEvent.SetThickness(70, 2, 1001L))
        h.dispatch(FlapwidthEvent.SetThickness(0, 2, 1002L))
        h.dispatch(FlapwidthEvent.SetThickness(10, 2, 1003L))
        h.dispatch(FlapwidthEvent.SetThickness(10, 0, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        // success 落在合法且非幂等的第 1、2、3、4 条，共 4 次；第 5 条 paper=0 进 Failed
        assertEquals(4, s.successCount)
        assertEquals(1, s.widenCount)
        // 依同件多数用例口径：幂等只认相邻（连续）重复；第 4 条与第 1 条非连续重复，不计幂等。
        assertEquals(0, s.idempotentCount)
        assertEquals(1, s.failedCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(1003L, s.lastSeenMs)
        val snap = s.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("widenCount"))
        assertTrue(snap.containsKey("idempotentCount"))
    }

    @Test
    fun `脊厚阈值恰六十触发复位保留计数挡回不改时间戳`() {
        val h = FlapwidthHost()
        h.dispatch(FlapwidthEvent.SetThickness(60, 2, 2000L))
        assertTrue(h.state.bySpine)
        assertTrue(h.state.widen)
        h.dispatch(FlapwidthEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
        assertEquals(2000L, h.stats.lastSeenMs)

        val h2 = FlapwidthHost()
        h2.dispatch(FlapwidthEvent.SetThickness(10, 0, 3000L))
        h2.dispatch(FlapwidthEvent.SetThickness(10, 2, 3001L))
        assertEquals(1, h2.stats.rejectedCount)
        assertEquals(FlapwidthStage.Failed, h2.stage)
        assertEquals(0L, h2.stats.lastSeenMs)
    }
}
