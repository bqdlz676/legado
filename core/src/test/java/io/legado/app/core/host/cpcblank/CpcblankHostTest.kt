package io.legado.app.core.host.cpcblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态与非法态归因单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：非法落 Failed 不夹紧；三种空态各带文案键与建议键；过疏落 Degraded。
 */
class CpcblankHostTest {

    private fun inspect(
        events: Int,
        yearStart: Int,
        yearEnd: Int,
        segIndex: Int,
        segmentCount: Int,
        nowMs: Long = 0L,
    ): CpcblankHost {
        val h = CpcblankHost()
        h.dispatch(CpcblankEvent.Inspect(BlankQuery(events, yearStart, yearEnd, segIndex, segmentCount, nowMs)))
        return h
    }

    @Test
    fun `initial host sits in empty placeholder`() {
        val h = CpcblankHost()
        assertEquals("", h.resolution.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `healthy dataset settles ready`() {
        val h = inspect(50, 1921, 2021, 0, 17)
        assertEquals(BlankStage.Ready::class, h.stage::class)
        assertEquals(CpcblankHost.MSG_READY, h.resolution.messageKey)
        assertEquals(CpcblankHost.ADVICE_NONE, h.resolution.adviceKey)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `sparse dataset degrades with sparse keys`() {
        val h = inspect(5, 1921, 2021, 0, 17)
        assertEquals(BlankStage.Degraded::class, h.stage::class)
        assertEquals(CpcblankHost.MSG_SPARSE, h.resolution.messageKey)
        assertEquals(CpcblankHost.ADVICE_SPARSE_WIDEN, h.resolution.adviceKey)
        assertEquals(1, h.stats.sparseCount)
    }

    @Test
    fun `zero events settle events empty`() {
        val h = inspect(0, 1921, 2021, 0, 17)
        assertEquals(BlankStage.Empty::class, h.stage::class)
        assertEquals(CpcblankHost.MSG_EVENTS_EMPTY, h.resolution.messageKey)
        assertEquals(CpcblankHost.ADVICE_EVENTS_RELOAD, h.resolution.adviceKey)
        assertEquals(BlankMark.EMPTY_EVENTS, h.lastMark)
    }

    @Test
    fun `zero segment count settles segments empty`() {
        val h = inspect(10, 1921, 2021, 0, 0)
        assertEquals(BlankStage.Empty::class, h.stage::class)
        assertEquals(CpcblankHost.MSG_SEGMENTS_EMPTY, h.resolution.messageKey)
        assertEquals(CpcblankHost.ADVICE_SEGMENTS_RELOAD, h.resolution.adviceKey)
        assertEquals(BlankMark.EMPTY_SEGMENTS, h.lastMark)
    }

    @Test
    fun `single year range settles year empty`() {
        val h = inspect(10, 1935, 1935, 0, 17)
        assertEquals(BlankStage.Empty::class, h.stage::class)
        assertEquals(CpcblankHost.MSG_YEAR_SINGLE, h.resolution.messageKey)
        assertEquals(CpcblankHost.ADVICE_YEAR_WIDEN, h.resolution.adviceKey)
        assertEquals(BlankMark.EMPTY_YEAR, h.lastMark)
    }

    @Test
    fun `inverted year range fails without clamping`() {
        val h = inspect(10, 2021, 1921, 0, 17)
        assertEquals(BlankStage.Failed::class, h.stage::class)
        assertEquals(CpcblankHost.REASON_YEAR_INVERTED, h.reason)
        assertEquals(2021, h.resolution.yearStart)
        assertEquals(1921, h.resolution.yearEnd)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative segment index fails`() {
        val h = inspect(10, 1921, 2021, -1, 17)
        assertEquals(CpcblankHost.REASON_SEG_ILLEGAL, h.reason)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `index equal to segment count fails`() {
        val h = inspect(10, 1921, 2021, 17, 17)
        assertEquals(CpcblankHost.REASON_SEG_ILLEGAL, h.reason)
    }

    @Test
    fun `negative event count fails`() {
        val h = inspect(-3, 1921, 2021, 0, 17)
        assertEquals(CpcblankHost.REASON_COUNT_NEGATIVE, h.reason)
        assertEquals(-3, h.resolution.eventCount)
    }

    @Test
    fun `negative segment count fails`() {
        val h = inspect(10, 1921, 2021, 0, -4)
        assertEquals(CpcblankHost.REASON_SEG_COUNT_NEGATIVE, h.reason)
        assertEquals(-4, h.resolution.segmentCount)
    }

    @Test
    fun `empty count accumulates across inspections`() {
        val h = CpcblankHost()
        h.dispatch(CpcblankEvent.Inspect(BlankQuery(0, 1921, 2021, 0, 17, 0L)))
        h.dispatch(CpcblankEvent.Inspect(BlankQuery(10, 1935, 1935, 0, 17, 0L)))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.emptyCount)
    }

    @Test
    fun `resolution echoes raw inputs on ready`() {
        val h = inspect(50, 1921, 2021, 16, 17)
        assertEquals(50, h.resolution.eventCount)
        assertEquals(1921, h.resolution.yearStart)
        assertEquals(2021, h.resolution.yearEnd)
        assertEquals(16, h.resolution.segIndex)
        assertEquals(17, h.resolution.segmentCount)
    }

    @Test
    fun `last valid segment index passes`() {
        val h = inspect(30, 1921, 2021, 16, 17)
        assertEquals(BlankStage.Ready::class, h.stage::class)
        assertEquals(16, h.resolution.segIndex)
    }

    @Test
    fun `sparse boundary at ten events stays ready`() {
        val h = inspect(10, 1921, 2021, 0, 17)
        assertEquals(BlankStage.Ready::class, h.stage::class)
        assertEquals(CpcblankHost.MSG_READY, h.resolution.messageKey)
    }

    @Test
    fun `one below sparse limit still degrades`() {
        // 手算：SPARSE_LIMIT=10，9<10 判过疏；年份 1921..2021 非单年，段序号 0/17 合法，落 Degraded。
        val h = inspect(9, 1921, 2021, 0, 17)
        assertEquals(BlankStage.Degraded::class, h.stage::class)
        assertEquals(BlankMark.SPARSE, h.lastMark)
        assertEquals(CpcblankHost.MSG_SPARSE, h.resolution.messageKey)
    }

    @Test
    fun `zero events beats single year rule in priority`() {
        val h = inspect(0, 1935, 1935, 0, 17)
        assertEquals(BlankMark.EMPTY_EVENTS, h.lastMark)
        assertEquals(CpcblankHost.MSG_EVENTS_EMPTY, h.resolution.messageKey)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = inspect(50, 1921, 2021, 0, 17)
        h.dispatch(CpcblankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.resolution.messageKey)
    }

    @Test
    fun `now ms passes through on failed stage`() {
        val h = inspect(10, 2021, 1921, 0, 17, 1733500000000L)
        val failed = h.stage as BlankStage.Failed
        assertEquals(1733500000000L, failed.nowMs)
    }
}
