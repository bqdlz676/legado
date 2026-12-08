package io.legado.app.core.host.readingparlour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 会客室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingparlourHostTest {

    @Test
    fun `fresh host starts empty with zero warmth and no chill`() {
        val h = ReadingparlourHost()
        assertEquals(ReadingparlourStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.chill)
        assertEquals(2, h.state.spec.chairs)
        assertEquals(0, h.state.spec.teaHours)
    }

    @Test
    fun `set chairs seeds condition and lands ready`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        assertEquals(ReadingparlourStage.Ready, h.stage)
        assertEquals(12, h.state.spec.chairs)
    }

    @Test
    fun `standard chairs and tea compute warmth without chill`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(3))
        // (24-12)/22×0.4 + 3/6×0.6 ≈ 0.218 + 0.3 = 0.518，茶叙 3 不判冷场。
        assertEquals(0.518f, h.state.warmth, 1e-3f)
        assertFalse(h.state.chill)
        assertEquals(ReadingparlourStage.Ready, h.stage)
    }

    @Test
    fun `chairs below two clamps to two and above twenty four clamps to twenty four`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(-1))
        assertEquals(2, h.state.spec.chairs)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingparlourEvent.SetChairs(40))
        assertEquals(24, h.state.spec.chairs)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `tea below zero clamps to zero and above six clamps to six`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(-2))
        assertEquals(0, h.state.spec.teaHours)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingparlourEvent.SetTea(9))
        assertEquals(6, h.state.spec.teaHours)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `tea below one marks chill and degrades`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(0))
        assertTrue(h.state.chill)
        assertEquals(1, h.stats.chillCount)
        assertEquals(ReadingparlourMark.CHILL, h.lastMark)
        assertEquals(ReadingparlourStage.Degraded, h.stage)
    }

    @Test
    fun `tea exactly one does not chill`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(1))
        assertFalse(h.state.chill)
    }

    @Test
    fun `chairs event reads back chill without double counting`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(0))
        h.dispatch(ReadingparlourEvent.SetChairs(14))
        assertTrue(h.state.chill)
        assertEquals(1, h.stats.chillCount)
        assertEquals(ReadingparlourMark.PLAIN, h.lastMark)
    }

    @Test
    fun `warmth reaches one at sparse chairs and full tea`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(2))
        h.dispatch(ReadingparlourEvent.SetTea(6))
        assertEquals(1f, h.state.warmth, 1e-4f)
        assertTrue(h.state.warmth <= 1f)
    }

    @Test
    fun `warmth stays within zero to one at bare extremes`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(24))
        h.dispatch(ReadingparlourEvent.SetTea(0))
        assertEquals(0f, h.state.warmth, 1e-3f)
        assertTrue(h.state.warmth >= 0f)
        assertTrue(h.state.warmth <= 1f)
    }

    @Test
    fun `repeating same chairs and tea is idempotent`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(3))
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingparlourMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.518f, h.state.warmth, 1e-3f)
    }

    @Test
    fun `set tea before chairs is rejected and stays empty`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetTea(3))
        assertEquals(ReadingparlourStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingparlourMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(3))
        h.dispatch(ReadingparlourEvent.Reset)
        assertEquals(ReadingparlourStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(-1))
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        assertEquals(ReadingparlourStage.Degraded, h.stage)
        assertEquals(12, h.state.spec.chairs)
    }

    @Test
    fun `clamped low tea still reads chill`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        // 原始 -1 夹回下限 0（仍 < 1），钳制归钳制、冷场归冷场，互不豁免。
        h.dispatch(ReadingparlourEvent.SetTea(-1))
        assertEquals(0, h.state.spec.teaHours)
        assertTrue(h.state.chill)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(-1))
        h.dispatch(ReadingparlourEvent.SetChairs(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingparlourStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设座椅 + 设茶叙两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(12))
        h.dispatch(ReadingparlourEvent.SetTea(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设座椅下限 2、茶叙未设取 0，谈兴 = (24−2)/22×0.4 + 0/6×0.6 = 0.4，未设茶叙不判冷场。
    @Test
    fun `chairs only blends zero tea part`() {
        val h = ReadingparlourHost()
        h.dispatch(ReadingparlourEvent.SetChairs(2))
        assertEquals(0.4f, h.state.warmth, 1e-4f)
        assertFalse(h.state.chill)
    }
}
