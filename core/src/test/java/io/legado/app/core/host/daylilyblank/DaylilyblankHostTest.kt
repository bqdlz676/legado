package io.legado.app.core.host.daylilyblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 萱草纹空态归因纯 JVM 单测：正例（三项为正可出纹）/ 边界（三类空态优先级、空态序号回传）/
 * 非法（任一入参为负）三类齐，断言均为具体值。
 */
class DaylilyblankHostTest {

    private fun host() = DaylilyblankHost()

    private fun inspect(h: DaylilyblankHost, flowers: Int, stem: Int, segments: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(flowerCount = flowers, stemLength = stem, segmentCount = segments, nowMs = nowMs))
    }

    @Test
    fun `ready with positive inputs`() {
        val h = host()
        inspect(h, 5, 30, 3)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("daylilyblank-ready", h.state.messageKey)
        assertEquals("daylilyblank-advice-none", h.state.adviceKey)
        assertTrue(h.state.resolved)
        assertFalse(h.state.blank)
        assertEquals(0, h.state.blankOrdinal)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `empty flower zero`() {
        val h = host()
        inspect(h, 0, 30, 3)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals("daylilyblank-flower-zero", h.state.messageKey)
        assertEquals("daylilyblank-advice-add-flower", h.state.adviceKey)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.flowerZeroCount)
    }

    @Test
    fun `empty stem illegal`() {
        val h = host()
        inspect(h, 5, 0, 3)
        assertEquals(BlankReason.STEM_ILLEGAL, h.state.reason)
        assertEquals("daylilyblank-stem-illegal", h.state.messageKey)
        assertEquals("daylilyblank-advice-fix-stem", h.state.adviceKey)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
        assertEquals(2, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.stemIllegalCount)
    }

    @Test
    fun `empty segment zero`() {
        val h = host()
        inspect(h, 5, 30, 0)
        assertEquals(BlankReason.SEGMENT_ZERO, h.state.reason)
        assertEquals("daylilyblank-segment-zero", h.state.messageKey)
        assertEquals("daylilyblank-advice-add-segment", h.state.adviceKey)
        assertFalse(h.state.resolved)
        assertTrue(h.state.blank)
        assertEquals(3, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.segmentZeroCount)
    }

    @Test
    fun `failed flower count negative`() {
        val h = host()
        inspect(h, -1, 30, 3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("daylilyblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stem length negative`() {
        val h = host()
        inspect(h, 5, -2, 3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed segment count negative`() {
        val h = host()
        inspect(h, 5, 30, -1)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stem illegal beats segment zero`() {
        val h = host()
        inspect(h, 5, 0, 0)
        assertEquals(BlankReason.STEM_ILLEGAL, h.state.reason)
        assertEquals(2, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `flower zero beats segment zero`() {
        val h = host()
        inspect(h, 0, 30, 0)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `flower zero reported first when both stem and flower zero`() {
        val h = host()
        inspect(h, 0, 0, 3)
        assertEquals(BlankReason.FLOWER_ZERO, h.state.reason)
        assertEquals(1, h.state.blankOrdinal)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `empty count accumulates on flower zero`() {
        val h = host()
        inspect(h, 0, 30, 3)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `stats stem illegal counted`() {
        val h = host()
        inspect(h, 5, 0, 3)
        assertEquals(1, h.stats.stemIllegalCount)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `stats segment zero counted`() {
        val h = host()
        inspect(h, 5, 30, 0)
        assertEquals(1, h.stats.segmentZeroCount)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `blank resolution carries input values`() {
        val h = host()
        inspect(h, 0, 30, 3)
        assertEquals(30, h.state.stemLength)
        assertEquals(3, h.state.segmentCount)
        assertEquals(0, h.state.flowerCount)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 5, 30, 3)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertFalse(h.state.blank)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `invalid input leaves prior state untouched`() {
        val h = host()
        inspect(h, 5, 30, 3)
        inspect(h, -4, 8, 2)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(5, h.state.flowerCount)
        assertEquals(30, h.state.stemLength)
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 5, 30, 3)
        h.dispatch(BlankEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    // 对账 · 三项同时为负仍归非法输入；非法计数进快照键。
    @Test
    fun `all three negative invalid and snapshot keys`() {
        val h = host()
        inspect(h, -1, -2, -3)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.snapshot()["invalidCount"])
        assertEquals(1, h.stats.snapshot()["eventTotal"])
    }
}
