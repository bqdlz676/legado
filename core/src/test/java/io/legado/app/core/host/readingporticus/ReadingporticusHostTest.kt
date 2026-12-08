package io.legado.app.core.host.readingporticus

import io.legado.app.core.host.readingporticus.PorticusState
import io.legado.app.core.host.readingporticus.ReadingporticusEvent
import io.legado.app.core.host.readingporticus.ReadingporticusHost
import io.legado.app.core.host.readingporticus.ReadingporticusMark
import io.legado.app.core.host.readingporticus.ReadingporticusStage
import io.legado.app.core.host.readingporticus.ReadingporticusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱廊单测：逐条对照派单判据①–⑥，断言均为具体值——改坏行为即变红。
 */
class ReadingporticusHostTest {

    private fun host() = ReadingporticusHost()

    @Test
    fun `fresh host starts empty with zero shelter and no leaking`() {
        val h = host()
        assertEquals(ReadingporticusStage.Empty, h.stage)
        assertEquals(0f, h.state.shelter, 1e-4f)
        assertFalse(h.state.leaking)
        assertEquals(ReadingporticusStats.Empty, h.stats)
    }

    @Test
    fun `set span only lands ready with neutral shelter`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        assertEquals(ReadingporticusStage.Ready, h.stage)
        assertEquals(3000, h.state.spec.spanMm)
        // 柱距未设，间数折算守卫为中性值。
        assertEquals(0f, h.state.shelter, 1e-4f)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `three bays shelter at half four and stay dry`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        // 3000/1000 = 3 间；3×0.18 = 0.54，间数不小于 3，不漏雨。
        assertEquals(0.54f, h.state.shelter, 1e-4f)
        assertFalse(h.state.leaking)
        assertEquals(ReadingporticusStage.Ready, h.stage)
    }

    @Test
    fun `span below lower bound clamps to fifteen hundred`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(800))
        assertEquals(1500, h.state.spec.spanMm)
        assertEquals(ReadingporticusStage.Degraded, h.stage)
        assertEquals(ReadingporticusMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `span above upper bound clamps to nine thousand`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(12000))
        assertEquals(9000, h.state.spec.spanMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bay below lower bound clamps to six hundred`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(200))
        assertEquals(600, h.state.spec.bayMm)
        assertEquals(ReadingporticusStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bay above upper bound clamps to four thousand`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(6000))
        assertEquals(4000, h.state.spec.bayMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `one bay lands leaking`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(1800))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        // 1800/1000 = 1 间，小于 3，漏雨。
        assertTrue(h.state.leaking)
        assertEquals(ReadingporticusStage.Degraded, h.stage)
        assertEquals(ReadingporticusMark.LEAKING, h.lastMark)
        assertEquals(1, h.stats.leakingCount)
    }

    @Test
    fun `bays at gate boundary not leaking`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        // 间数 = 3，不满足严格小于 3。
        assertFalse(h.state.leaking)
    }

    @Test
    fun `span bay division truncates toward zero`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3500))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        // 3500/1000 整数除法 = 3，舍去 0.5 间。
        assertEquals(3, h.state.spec.spanMm / h.state.spec.bayMm)
        assertEquals(0.54f, h.state.shelter, 1e-4f)
    }

    @Test
    fun `division below one coerces to one bay`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(1500))
        h.dispatch(ReadingporticusEvent.SetBay(4000))
        // 1500/4000 = 0，间数至少抬到 1，仍漏雨。
        assertTrue(h.state.leaking)
        assertEquals(1, h.stats.leakingCount)
    }

    @Test
    fun `shelter caps at one`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(9000))
        h.dispatch(ReadingporticusEvent.SetBay(600))
        // 9000/600 = 15 间，遮蔽度封顶 1。
        assertEquals(1f, h.state.shelter, 1e-4f)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `repeat same span is idempotent without success count`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
        assertEquals(ReadingporticusMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same bay is idempotent`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `bay before span rejected and stays empty`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        assertEquals(ReadingporticusStage.Empty, h.stage)
        assertEquals(ReadingporticusMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.spec.bayMm)
    }

    @Test
    fun `reset returns to empty keeping accumulated stats`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        h.dispatch(ReadingporticusEvent.Reset)
        assertEquals(ReadingporticusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.spanMm)
        assertEquals(0, h.state.spec.bayMm)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `state snapshot carries spec and flags`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        val snapshot: PorticusState = h.state
        assertEquals(3000, snapshot.spec.spanMm)
        assertEquals(1000, snapshot.spec.bayMm)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        val snapshot = h.stats.snapshot()
        assertTrue(snapshot.containsKey("eventTotal"))
        assertTrue(snapshot.containsKey("clampedCount"))
        assertTrue(snapshot.containsKey("leakingCount"))
        assertTrue(snapshot.containsKey("idempotentCount"))
        assertTrue(snapshot.containsKey("successCount"))
    }

    // 主路径：设跨度 + 设柱距两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(3000))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设跨度下限 1500、柱距未设，间数折算守卫落中性值，shelter=0、不漏雨。
    @Test
    fun `span only keeps neutral shelter`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(1500))
        assertEquals(1500, h.state.spec.spanMm)
        assertEquals(0f, h.state.shelter, 1e-4f)
        assertFalse(h.state.leaking)
    }

    // 漏雨状态延续到跨度事件时，跨度事件只回读标记，不二次累计漏雨计数。
    @Test
    fun `remaining leaking on span event does not increment count again`() {
        val h = host()
        h.dispatch(ReadingporticusEvent.SetSpan(1800))
        h.dispatch(ReadingporticusEvent.SetBay(1000))
        assertTrue(h.state.leaking)
        assertEquals(1, h.stats.leakingCount)
        h.dispatch(ReadingporticusEvent.SetSpan(1600))
        assertTrue(h.state.leaking)
        assertEquals(1, h.stats.leakingCount)
    }
}
