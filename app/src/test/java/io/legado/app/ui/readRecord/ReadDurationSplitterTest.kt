package io.legado.app.ui.readRecord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读时长跨天切分与丢弃判定纯函数单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：同日单段、跨零点切两段、恰落零点、跨多日逐日切段、单段超上限截断与截断计数、
 * 未超阈零截断、缺开始时间戳、偏移越界（上下界两侧）、时钟回拨、零时长、负时刻、
 * 合法边界偏移回带、同输入确定性、段序与非空不变量、时区偏移归日、跨日时长守恒、
 * 跨日场景逐段截断。断言落到段数、日序号、起止毫秒、时长、截断余量与拒绝原因枚举。
 */
class ReadDurationSplitterTest {

    private val hourMs: Long = 3_600_000L
    private val dayMs: Long = ReadDurationSplitter.DAY_MS
    private val capMs: Long = ReadDurationSplitter.DEFAULT_SEGMENT_CAP_MS

    private fun split(start: Long?, end: Long, offsetMinutes: Int = 0): ReadDurationState =
        ReadDurationSplitter.split(start, end, offsetMinutes)

    private fun asSplit(state: ReadDurationState): ReadDurationState.Split {
        assertTrue("期望切分成功态，实际 $state", state is ReadDurationState.Split)
        return state as ReadDurationState.Split
    }

    private fun asRejected(state: ReadDurationState): ReadDurationState.Rejected {
        assertTrue("期望拒绝态，实际 $state", state is ReadDurationState.Rejected)
        return state as ReadDurationState.Rejected
    }

    // ---------- 主路径 ----------

    @Test
    fun `same day interval keeps one segment`() {
        val twentyMinutes: Long = 20L * 60_000L
        val state = split(start = 10L * hourMs, end = 10L * hourMs + twentyMinutes)
        val result = asSplit(state)

        assertEquals(1, result.segments.size)
        assertEquals(0L, result.segments.first().dayIndex)
        assertEquals(twentyMinutes, result.segments.first().durationMs)
        assertEquals(0L, result.truncatedMs)
    }

    @Test
    fun `cross midnight splits into two day segments`() {
        val halfHour: Long = 30L * 60_000L
        val state = split(start = 23L * hourMs + halfHour, end = dayMs + halfHour)
        val result = asSplit(state)

        assertEquals(2, result.segments.size)
        assertEquals(listOf(0L, 1L), result.segments.map { it.dayIndex })
        assertEquals(dayMs, result.segments.first().endMs)
        assertEquals(dayMs, result.segments.last().startMs)
        assertEquals(capMs, result.segments.first().durationMs)
        assertEquals(capMs, result.segments.last().durationMs)
    }

    @Test
    fun `end exactly on midnight keeps one segment without zero tail`() {
        val halfHour: Long = 30L * 60_000L
        val state = split(start = 23L * hourMs + halfHour, end = dayMs)
        val result = asSplit(state)

        assertEquals(1, result.segments.size)
        assertEquals(capMs, result.segments.first().durationMs)
        assertEquals(dayMs, result.segments.first().endMs)
    }

    @Test
    fun `cross multiple days produces one segment per day`() {
        val state = split(start = dayMs + hourMs, end = 3L * dayMs + hourMs)
        val result = asSplit(state)

        assertEquals(3, result.segments.size)
        assertEquals(listOf(1L, 2L, 3L), result.segments.map { it.dayIndex })
        assertEquals(capMs, result.segments.first().durationMs)
        assertEquals(capMs, result.segments[1].durationMs)
        assertEquals(capMs, result.segments.last().durationMs)
    }

    @Test
    fun `segment over cap is truncated to cap and excess recorded`() {
        val state = split(start = 0L, end = 2L * hourMs)
        val result = asSplit(state)

        assertEquals(1, result.segments.size)
        assertEquals(capMs, result.segments.first().durationMs)
        assertEquals(2L * hourMs - capMs, result.truncatedMs)
    }

    @Test
    fun `under cap interval reports zero truncation`() {
        val twentyMinutes: Long = 20L * 60_000L
        val state = split(start = 0L, end = twentyMinutes)
        val result = asSplit(state)

        assertEquals(1, result.segments.size)
        assertEquals(twentyMinutes, result.segments.first().durationMs)
        assertEquals(0L, result.truncatedMs)
    }

    // ---------- 拒绝边界 ----------

    @Test
    fun `missing start timestamp rejected`() {
        val state = split(start = null, end = hourMs)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.MISSING_START, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `offset below lower bound rejected`() {
        val state = split(start = 0L, end = hourMs, offsetMinutes = -721)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.INVALID_OFFSET, rejected.reason)
    }

    @Test
    fun `offset above upper bound rejected`() {
        val state = split(start = 0L, end = hourMs, offsetMinutes = 841)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.INVALID_OFFSET, rejected.reason)
    }

    @Test
    fun `clock rollback end before start rejected`() {
        val state = split(start = 2L * hourMs, end = hourMs)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.END_BEFORE_START, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `zero duration rejected`() {
        val state = split(start = hourMs, end = hourMs)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.ZERO_DURATION, rejected.reason)
    }

    @Test
    fun `negative start timestamp rejected`() {
        val state = split(start = -1L, end = hourMs)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.NEGATIVE_TIMESTAMP, rejected.reason)
    }

    @Test
    fun `negative end timestamp rejected after rollback check`() {
        val state = split(start = -2L, end = -1L)
        val rejected = asRejected(state)

        assertEquals(ReadDurationRejectReason.NEGATIVE_TIMESTAMP, rejected.reason)
    }

    // ---------- 不变量与口径 ----------

    @Test
    fun `boundary offsets minus 720 and plus 840 accepted and echoed`() {
        val lower = asSplit(split(start = 0L, end = hourMs, offsetMinutes = -720))
        val upper = asSplit(split(start = 0L, end = hourMs, offsetMinutes = 840))

        assertEquals(-720, lower.zoneOffsetMinutes)
        assertEquals(840, upper.zoneOffsetMinutes)
    }

    @Test
    fun `same input splits deterministically`() {
        val first = split(start = 23L * hourMs, end = dayMs + hourMs)
        val second = split(start = 23L * hourMs, end = dayMs + hourMs)

        assertEquals(asSplit(first).segments, asSplit(second).segments)
    }

    @Test
    fun `segments are ascending non overlapping and non empty`() {
        val result = asSplit(split(start = dayMs + hourMs, end = 3L * dayMs + hourMs))

        for (segment in result.segments) {
            assertTrue(segment.endMs > segment.startMs)
            assertTrue(segment.durationMs > 0L)
        }
        for (index in 1 until result.segments.size) {
            assertTrue(result.segments[index - 1].endMs <= result.segments[index].startMs)
        }
    }

    @Test
    fun `offset shifts local day index`() {
        val utcPlusEight: Int = 480
        val state = split(
            start = dayMs - 2L * hourMs,
            end = dayMs - hourMs,
            offsetMinutes = utcPlusEight,
        )
        val result = asSplit(state)

        assertEquals(1, result.segments.size)
        assertEquals(1L, result.segments.first().dayIndex)
        assertEquals(utcPlusEight, result.zoneOffsetMinutes)
    }

    @Test
    fun `cross day durations sum to total before truncation`() {
        val halfHour: Long = 30L * 60_000L
        val state = split(start = 23L * hourMs + halfHour, end = dayMs + halfHour)
        val result = asSplit(state)

        val total: Long = result.segments.sumOf { it.durationMs }
        assertEquals(hourMs, total)
    }

    @Test
    fun `per day segment cap truncation leaves earlier short segment intact`() {
        val halfHour: Long = 30L * 60_000L
        val state = split(
            start = 23L * hourMs + halfHour,
            end = 2L * dayMs + 2L * hourMs,
        )
        val result = asSplit(state)

        assertEquals(3, result.segments.size)
        assertEquals(capMs, result.segments.first().durationMs)
        assertEquals(capMs, result.segments[1].durationMs)
        assertEquals(capMs, result.segments.last().durationMs)
        val expectedTruncated: Long = (dayMs - capMs) + (2L * hourMs - capMs)
        assertEquals(expectedTruncated, result.truncatedMs)
    }

    @Test
    fun `rejected rollback carries non blank message`() {
        val rejected = asRejected(split(start = 5L * hourMs, end = 1L * hourMs))

        assertTrue(rejected.message.contains("回拨") || rejected.message.isNotBlank())
    }
}
