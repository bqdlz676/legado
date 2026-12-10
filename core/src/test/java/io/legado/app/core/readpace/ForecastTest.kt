package io.legado.app.core.readpace.forecast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 完成时刻估算纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：已读完、零字数 / 零时长 / 负时刻回落不确定、当日读完、跨日提示与天数、
 * 剩余耗时向上取整、完成时刻口径、节奏折算、不确定态字段归零。时刻由入参固定，不读系统钟。
 */
class ForecastTestLegacy {

    private val dayMs = ForecastEstimator.DAY_MS
    private val plusEight = 8L * 3_600L

    private fun request(
        remaining: Long,
        wordsToday: Long,
        elapsedMs: Long,
        nowMs: Long = 0L,
    ) = ForecastRequest(
        bookId = "b",
        remainingWords = remaining,
        readWordsToday = wordsToday,
        elapsedMsToday = elapsedMs,
        nowMs = nowMs,
        offsetSeconds = plusEight,
    )

    @Test
    fun `剩余字数为零判已读完`() {
        val result = ForecastEstimator.forecast(request(0, 600, 60_000, nowMs = 1_000L))
        assertTrue(result.status is ForecastStatus.Done)
        assertEquals(1_000L, result.finishAtMs)
        assertEquals(0L, result.remainingMs)
        assertEquals(0, result.daysAhead)
    }

    @Test
    fun `负剩余字数同样判已读完`() {
        val result = ForecastEstimator.forecast(request(-5, 600, 60_000))
        assertTrue(result.status is ForecastStatus.Done)
        assertEquals(0L, result.remainingMs)
    }

    @Test
    fun `今日零字数回落不确定态`() {
        val result = ForecastEstimator.forecast(request(600, 0, 60_000))
        assertTrue(result.status is ForecastStatus.Uncertain)
        assertEquals(ForecastEstimator.REASON_NO_WORDS, result.reason)
    }

    @Test
    fun `今日零时长回落不确定态`() {
        val result = ForecastEstimator.forecast(request(600, 600, 0))
        assertTrue(result.status is ForecastStatus.Uncertain)
        assertEquals(ForecastEstimator.REASON_NO_ELAPSED, result.reason)
    }

    @Test
    fun `负当前时刻回落不确定态`() {
        val result = ForecastEstimator.forecast(request(600, 600, 60_000, nowMs = -1L))
        assertTrue(result.status is ForecastStatus.Uncertain)
        assertEquals(ForecastEstimator.REASON_BAD_NOW, result.reason)
    }

    @Test
    fun `当日读完判 SameDay 且完成时刻为当前加剩余耗时`() {
        val result = ForecastEstimator.forecast(request(600, 600, 60_000, nowMs = 0L))
        assertTrue(result.status is ForecastStatus.SameDay)
        assertEquals(60_000L, result.remainingMs)
        assertEquals(60_000L, result.finishAtMs)
        assertEquals(0, result.daysAhead)
        assertEquals(600L, result.wordsPerMinute)
    }

    @Test
    fun `跨日读完判 CrossDay 并给出跨日天数`() {
        val result = ForecastEstimator.forecast(request(10_000_000, 600, 60_000, nowMs = 0L))
        assertTrue(result.status is ForecastStatus.CrossDay)
        assertTrue(result.daysAhead >= 1)
        val todayDay = (0L + plusEight * 1_000L).floorDiv(dayMs)
        val finishDay = (result.finishAtMs + plusEight * 1_000L).floorDiv(dayMs)
        assertEquals((finishDay - todayDay).toInt(), result.daysAhead)
    }

    @Test
    fun `剩余耗时按整数向上取整`() {
        // 600 字 × 60000ms / 601 字 = 59900.166…，向上取整为 59901ms。
        val result = ForecastEstimator.forecast(request(600, 601, 60_000))
        assertEquals(59_901L, result.remainingMs)
    }

    @Test
    fun `不确定态派生字段全部归零`() {
        val result = ForecastEstimator.forecast(request(600, 0, 60_000))
        assertEquals(0L, result.finishAtMs)
        assertEquals(0L, result.remainingMs)
        assertEquals(0, result.daysAhead)
        assertEquals(0L, result.wordsPerMinute)
    }

    @Test
    fun `节奏按今日样本折算字每分钟`() {
        val result = ForecastEstimator.forecast(request(100, 600, 60_000))
        // 600 字 / 60 秒 → 600 字 / 分钟。
        assertEquals(600L, result.wordsPerMinute)
    }

    @Test
    fun `完成时刻恒等于当前时刻加剩余耗时`() {
        val nowMs = 120_000L
        val result = ForecastEstimator.forecast(request(300, 600, 60_000, nowMs = nowMs))
        assertEquals(nowMs + result.remainingMs, result.finishAtMs)
    }

    @Test
    fun `负今日字数回落不确定态`() {
        val result = ForecastEstimator.forecast(request(600, -10, 60_000))
        assertTrue(result.status is ForecastStatus.Uncertain)
        assertEquals(ForecastEstimator.REASON_NO_WORDS, result.reason)
    }

    @Test
    fun `跨多日天数随剩余量增长`() {
        val first = ForecastEstimator.forecast(request(10_000_000, 600, 60_000, nowMs = 0L))
        val second = ForecastEstimator.forecast(request(30_000_000, 600, 60_000, nowMs = 0L))
        assertTrue(second.daysAhead > first.daysAhead)
    }
}
