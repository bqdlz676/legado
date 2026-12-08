package io.legado.app.core.host.sealcase

import io.legado.app.core.host.sealcase.SealcaseEvent
import io.legado.app.core.host.sealcase.SealcaseHost
import io.legado.app.core.host.sealcase.SealcaseMark
import io.legado.app.core.host.sealcase.SealcaseStage
import io.legado.app.core.host.sealcase.SealSlot
import io.legado.app.core.host.sealcase.SealcaseStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印匣抽屉状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SealcaseHostTest {

    @Test
    fun `fresh host starts empty and closed`() {
        val h = SealcaseHost()
        assertEquals(SealcaseStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
        assertFalse(h.state.opened)
    }

    @Test
    fun `data ready with one seal becomes ready closed`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(SealSlot(index = 0, sealName = "藏书印", sizeMm = 12f))))
        assertEquals(SealcaseStage.Ready, h.stage)
        assertEquals(1, h.state.slots.size)
        assertFalse(h.state.opened)
    }

    @Test
    fun `blank seal name falls back to anonymous and degrades`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(SealSlot(index = 0, sealName = "   ", sizeMm = 12f))))
        assertEquals("无名章", h.state.slots[0].sealName)
        assertEquals(1, h.stats.filledCount)
        assertEquals(SealcaseMark.FILLED, h.lastMark)
        assertEquals(SealcaseStage.Degraded, h.stage)
    }

    @Test
    fun `size below eight and above forty are clamped`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(
            SealSlot(index = 0, sealName = "小印", sizeMm = 3f),
            SealSlot(index = 1, sealName = "大印", sizeMm = 55f),
        )))
        assertEquals(8f, h.state.slots[0].sizeMm, 1e-4f)
        assertEquals(40f, h.state.slots[1].sizeMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(SealcaseStage.Degraded, h.stage)
    }

    @Test
    fun `duplicate index keeps the first arrival`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(
            SealSlot(index = 2, sealName = "先到", sizeMm = 15f),
            SealSlot(index = 2, sealName = "后到", sizeMm = 30f),
        )))
        assertEquals(1, h.state.slots.size)
        assertEquals("先到", h.state.slots[0].sealName)
        assertEquals(15f, h.state.slots[0].sizeMm, 1e-4f)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(SealcaseMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `nine seals trim to eight keeping largest`() {
        val list = (0 until 9).map {
            SealSlot(index = it, sealName = "印$it", sizeMm = 10f + it)
        }
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(list))
        assertEquals(8, h.state.slots.size)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(SealcaseMark.TRIMMED, h.lastMark)
        assertTrue(h.state.slots.none { it.sizeMm == 10f })
        assertTrue(h.state.slots.any { it.sizeMm == 18f })
    }

    @Test
    fun `toggle case opens then closes`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(SealSlot(index = 0, sealName = "印", sizeMm = 12f))))
        h.dispatch(SealcaseEvent.ToggleCase)
        assertTrue(h.state.opened)
        h.dispatch(SealcaseEvent.ToggleCase)
        assertFalse(h.state.opened)
    }

    @Test
    fun `toggle on empty case is rejected`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.ToggleCase)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SealcaseMark.REJECTED, h.lastMark)
        assertFalse(h.state.opened)
    }

    @Test
    fun `mixed batch accumulates filled clamped and deduped`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(
            SealSlot(index = 0, sealName = "", sizeMm = 2f),
            SealSlot(index = 0, sealName = "重复", sizeMm = 20f),
            SealSlot(index = 1, sealName = "正常", sizeMm = 25f),
        )))
        assertEquals(1, h.stats.filledCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(SealcaseStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears slots opened flag and degradation`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(SealSlot(index = 0, sealName = "", sizeMm = 2f))))
        h.dispatch(SealcaseEvent.ToggleCase)
        h.dispatch(SealcaseEvent.Reset)
        assertEquals(SealcaseStage.Empty, h.stage)
        assertTrue(h.state.slots.isEmpty())
        assertFalse(h.state.opened)
    }

    @Test
    fun `non finite size enters failed with reason`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(
            SealSlot(index = 0, sealName = "坏印", sizeMm = Float.NaN),
        )))
        assertEquals(SealcaseStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = SealcaseHost()
        h.dispatch(SealcaseEvent.DataReady(listOf(SealSlot(index = 0, sealName = "印", sizeMm = 12f))))
        h.dispatch(SealcaseEvent.ToggleCase)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 成功数=被接受并改了状态的事件：DataReady 装载与 ToggleCase 开合各改一次状态，共 2。
        assertEquals(2, snap["successCount"])
        val emptySnap = SealcaseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
