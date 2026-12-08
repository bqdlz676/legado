package io.legado.app.core.host.readingscriptorium

import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumEvent
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumHost
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumMark
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumStage
import io.legado.app.core.host.readingscriptorium.ReadingscriptoriumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缮写室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingscriptoriumHostTest {

    @Test
    fun `fresh host starts empty with zero throughput and no crowding`() {
        val h = ReadingscriptoriumHost()
        assertEquals(ReadingscriptoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.throughput, 1e-4f)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `set scribes seeds condition and leaves host non empty`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        assertTrue(h.stage != ReadingscriptoriumStage.Empty)
        assertEquals(6, h.state.spec.scribeCount)
    }

    @Test
    fun `full scribes and desk reach full throughput`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(24))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(4000f))
        assertEquals(1f, h.state.throughput, 1e-4f)
        // 人均案台长 4000/24≈166.7mm，严格小于拥挤闸门 800mm，满额产能仍判拥挤落 Degraded。
        assertTrue(h.state.crowded)
        assertEquals(ReadingscriptoriumStage.Degraded, h.stage)
    }

    @Test
    fun `throughput blends scribes and desk parts`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(1))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(600f))
        // 1/24×0.5 + 600/4000×0.5 ≈ 0.02083 + 0.075 = 0.09583。
        assertEquals(0.09583f, h.state.throughput, 1e-3f)
    }

    @Test
    fun `scribes below minimum clamp to one and count clamped`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(0))
        assertEquals(1, h.state.spec.scribeCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingscriptoriumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingscriptoriumStage.Degraded, h.stage)
    }

    @Test
    fun `scribes above maximum clamp to twenty four`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(30))
        assertEquals(24, h.state.spec.scribeCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `desk below minimum clamps to six hundred`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(500f))
        assertEquals(600f, h.state.spec.deskLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingscriptoriumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `desk above maximum clamps to four thousand`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(5000f))
        assertEquals(4000f, h.state.spec.deskLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `short desk per scribe is flagged crowded`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(2))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(800f))
        // 800 / 2 = 400 < 800，判拥挤。
        assertTrue(h.state.crowded)
        assertEquals(1, h.stats.crowdedCount)
        assertEquals(ReadingscriptoriumMark.CROWDED, h.lastMark)
        assertEquals(ReadingscriptoriumStage.Degraded, h.stage)
    }

    @Test
    fun `desk per scribe exactly eight hundred does not go crowded`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(1))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(800f))
        assertFalse(h.state.crowded)
        assertEquals(0, h.stats.crowdedCount)
    }

    @Test
    fun `desk just below eight hundred per scribe is crowded`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(1))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(799f))
        assertTrue(h.state.crowded)
    }

    @Test
    fun `repeating same scribes and desk is idempotent`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(2400f))
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(2400f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingscriptoriumMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `desk before scribes is rejected and stays empty`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetDesk(2400f))
        assertEquals(ReadingscriptoriumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingscriptoriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite desk enters failed and later events are rejected`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(Float.NaN))
        assertEquals(ReadingscriptoriumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingscriptoriumEvent.SetDesk(2400f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingscriptoriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite desk enters failed`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetDesk(Float.POSITIVE_INFINITY))
        assertEquals(ReadingscriptoriumStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(2400f))
        h.dispatch(ReadingscriptoriumEvent.Reset)
        assertEquals(ReadingscriptoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.throughput, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(30))
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        assertEquals(ReadingscriptoriumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(30))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(800f))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(800f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["crowdedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingscriptoriumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设抄手 + 设案台两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(6))
        h.dispatch(ReadingscriptoriumEvent.SetDesk(2400f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位抄手 12、案台未设取 600，产能 = 12/24×0.5 + 600/4000×0.5 = 0.25 + 0.075 = 0.325；案台未设前不判拥挤。
    @Test
    fun `scribes only blends minimum desk part`() {
        val h = ReadingscriptoriumHost()
        h.dispatch(ReadingscriptoriumEvent.SetScribes(12))
        assertEquals(0.325f, h.state.throughput, 1e-4f)
        assertFalse(h.state.crowded)
    }
}
