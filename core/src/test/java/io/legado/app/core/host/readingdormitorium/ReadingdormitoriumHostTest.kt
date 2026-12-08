package io.legado.app.core.host.readingdormitorium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 寝阁状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingdormitoriumHostTest {

    @Test
    fun `fresh host starts empty with zero rest and no restless`() {
        val h = ReadingdormitoriumHost()
        assertEquals(ReadingdormitoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.rest, 1e-4f)
        assertFalse(h.state.restless)
        assertEquals(1, h.state.spec.cotCount)
        assertEquals(0, h.state.spec.darkHours)
    }

    @Test
    fun `set cots seeds condition and lands ready`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        assertEquals(ReadingdormitoriumStage.Ready, h.stage)
        assertEquals(20, h.state.spec.cotCount)
    }

    @Test
    fun `standard cots and dark compute rest without restless`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(6))
        // (40-20)/39×0.45 + 6/12×0.55 = 0.2308 + 0.275 = 0.5058，6 小时不判辗转。
        assertEquals(0.5058f, h.state.rest, 1e-3f)
        assertFalse(h.state.restless)
        assertEquals(ReadingdormitoriumStage.Ready, h.stage)
    }

    @Test
    fun `cots below one clamps to one and above forty clamps to forty`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(-1))
        assertEquals(1, h.state.spec.cotCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingdormitoriumEvent.SetCots(50))
        assertEquals(40, h.state.spec.cotCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `dark below zero clamps to zero and above twelve clamps to twelve`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(-2))
        assertEquals(0, h.state.spec.darkHours)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingdormitoriumEvent.SetDark(20))
        assertEquals(12, h.state.spec.darkHours)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short dark marks restless and degrades`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(4))
        assertTrue(h.state.restless)
        assertEquals(1, h.stats.restlessCount)
        assertEquals(ReadingdormitoriumMark.RESTLESS, h.lastMark)
        assertEquals(ReadingdormitoriumStage.Degraded, h.stage)
    }

    @Test
    fun `dark exactly five does not restless`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(5))
        // 严格小于 5 才判辗转，临界值 5 不判。
        assertFalse(h.state.restless)
    }

    @Test
    fun `dark four restless`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(4))
        assertTrue(h.state.restless)
    }

    @Test
    fun `cots event reads back restless without double counting`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(4))
        h.dispatch(ReadingdormitoriumEvent.SetCots(21))
        assertTrue(h.state.restless)
        assertEquals(1, h.stats.restlessCount)
        assertEquals(ReadingdormitoriumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `rest reaches one at single cot and full dark`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(1))
        h.dispatch(ReadingdormitoriumEvent.SetDark(12))
        assertEquals(1f, h.state.rest, 1e-4f)
        assertTrue(h.state.rest <= 1f)
    }

    @Test
    fun `rest stays zero at forty cots and bare dark`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(40))
        h.dispatch(ReadingdormitoriumEvent.SetDark(0))
        assertEquals(0f, h.state.rest, 1e-4f)
        assertTrue(h.state.rest >= 0f)
    }

    @Test
    fun `repeating same cots and dark is idempotent`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(6))
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingdormitoriumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5058f, h.state.rest, 1e-3f)
    }

    @Test
    fun `set dark before cots is rejected and stays empty`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetDark(6))
        assertEquals(ReadingdormitoriumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingdormitoriumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(6))
        h.dispatch(ReadingdormitoriumEvent.Reset)
        assertEquals(ReadingdormitoriumStage.Empty, h.stage)
        assertEquals(0f, h.state.rest, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(-1))
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        assertEquals(ReadingdormitoriumStage.Degraded, h.stage)
        assertEquals(20, h.state.spec.cotCount)
    }

    @Test
    fun `clamped low dark still reads restless`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        // 原始 -2 夹回下限 0，0 < 5 仍判辗转；钳制与辗转两条判定独立。
        h.dispatch(ReadingdormitoriumEvent.SetDark(-2))
        assertEquals(0, h.state.spec.darkHours)
        assertTrue(h.state.restless)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(-1))
        h.dispatch(ReadingdormitoriumEvent.SetCots(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingdormitoriumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设铺位 + 设熄灯两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(20))
        h.dispatch(ReadingdormitoriumEvent.SetDark(6))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设铺位 1、熄灯未设取 0，安睡 = (40−1)/39×0.45 + 0/12×0.55 = 0.45。
    @Test
    fun `cots only blends zero dark part`() {
        val h = ReadingdormitoriumHost()
        h.dispatch(ReadingdormitoriumEvent.SetCots(1))
        assertEquals(0.45f, h.state.rest, 1e-4f)
    }
}
