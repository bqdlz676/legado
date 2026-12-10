package io.legado.app.core.host.readingmodius

import io.legado.app.core.host.readingmodius.ReadingmodiusEvent
import io.legado.app.core.host.readingmodius.ReadingmodiusHost
import io.legado.app.core.host.readingmodius.ReadingmodiusMark
import io.legado.app.core.host.readingmodius.ReadingmodiusStage
import io.legado.app.core.host.readingmodius.ReadingmodiusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 量斗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingmodiusHostTest {

    @Test
    fun `fresh host starts empty with zero fullness and not spilling`() {
        val h = ReadingmodiusHost()
        assertEquals(ReadingmodiusStage.Empty, h.stage)
        assertEquals(0f, h.state.fullness, 1e-6f)
        assertFalse(h.state.spilling)
    }

    @Test
    fun `set scoops lands ready with configured scoops`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        assertEquals(ReadingmodiusStage.Ready, h.stage)
        assertEquals(6, h.state.spec.scoops)
    }

    @Test
    fun `full scoops and full bin compute full fullness`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(12))
        h.dispatch(ReadingmodiusEvent.SetBin(1600))
        assertEquals(1f, h.state.fullness, 1e-6f)
    }

    @Test
    fun `zero scoops and min bin compute small fullness`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(0))
        h.dispatch(ReadingmodiusEvent.SetBin(200))
        assertEquals(0.05f, h.state.fullness, 1e-3f)
    }

    @Test
    fun `mid scoops and mid bin compute half fullness`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        h.dispatch(ReadingmodiusEvent.SetBin(900))
        assertEquals(0.525f, h.state.fullness, 1e-3f)
    }

    @Test
    fun `scoops below min and above max both clamp`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(-2))
        assertEquals(0, h.state.spec.scoops)
        h.dispatch(ReadingmodiusEvent.SetScoops(16))
        assertEquals(12, h.state.spec.scoops)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `bin below min and above max both clamp`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        h.dispatch(ReadingmodiusEvent.SetBin(100))
        assertEquals(200, h.state.spec.binMm)
        h.dispatch(ReadingmodiusEvent.SetBin(2000))
        assertEquals(1600, h.state.spec.binMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `overfull host marks spilling and counts`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(12))
        h.dispatch(ReadingmodiusEvent.SetBin(1600))
        assertTrue(h.state.spilling)
        assertEquals(1, h.stats.spillingCount)
        assertEquals(ReadingmodiusStage.Degraded, h.stage)
        assertEquals(ReadingmodiusMark.SPILLING, h.lastMark)
    }

    @Test
    fun `six scoops and full bin stay not spilling`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        h.dispatch(ReadingmodiusEvent.SetBin(1600))
        assertFalse(h.state.spilling)
        assertEquals(0, h.stats.spillingCount)
        assertEquals(0.7f, h.state.fullness, 1e-6f)
    }

    @Test
    fun `repeated same scoops is idempotent and state unchanged`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        val before = h.state.fullness
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingmodiusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.fullness, 1e-6f)
        assertEquals(6, h.state.spec.scoops)
    }

    @Test
    fun `repeated same bin is idempotent`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        h.dispatch(ReadingmodiusEvent.SetBin(900))
        h.dispatch(ReadingmodiusEvent.SetBin(900))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(900, h.state.spec.binMm)
    }

    @Test
    fun `bin before scoops is rejected`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetBin(900))
        assertEquals(ReadingmodiusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmodiusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(-2))
        h.dispatch(ReadingmodiusEvent.SetBin(2000))
        h.dispatch(ReadingmodiusEvent.Reset)
        assertEquals(ReadingmodiusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.scoops)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(-2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingmodiusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设斗数 + 设斗宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(6))
        h.dispatch(ReadingmodiusEvent.SetBin(900))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满斗数 12、斗宽未设取 200，充盈度 = 12/12×0.6 + 200/1600×0.4 = 0.65，不溢出。
    @Test
    fun `scoops only blends minimum bin part`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(12))
        assertEquals(0.65f, h.state.fullness, 1e-3f)
        assertFalse(h.state.spilling)
    }

    @Test
    fun `second scoops dispatch does not double count spilling`() {
        val h = ReadingmodiusHost()
        h.dispatch(ReadingmodiusEvent.SetScoops(12))
        h.dispatch(ReadingmodiusEvent.SetBin(1600))
        assertEquals(1, h.stats.spillingCount)
        h.dispatch(ReadingmodiusEvent.SetScoops(10))
        assertEquals(1, h.stats.spillingCount)
    }
}
