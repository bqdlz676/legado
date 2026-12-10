package io.legado.app.core.textmetrics.speed

import io.legado.app.core.textmetrics.count.CountReport
import org.junit.Assert.assertEquals
import org.junit.Test

/** 速度子包验收：占比夹紧、零速度兜底、剩余时长两端夹紧、速度清洗上下限。 */
class EtaEstimatorTest {

    private fun report(chars: Int) = CountReport(chars = chars, words = 0, paragraphs = 0)

    @Test
    fun `估算按默认速度折算毫秒`() {
        // 300 中文 / 300 每分钟 = 1 分钟 = 60000ms
        assertEquals(60_000L, EtaEstimator.estimate(report(300), 1f, ReadSpeedModel.DEFAULT))
        // 200 拉丁 / 200 每分钟 = 1 分钟 = 60000ms
        assertEquals(60_000L, EtaEstimator.estimate(report(200), 0f, ReadSpeedModel.DEFAULT))
    }

    @Test
    fun `cjkRatio 上下夹紧`() {
        // 超 1 按 1 处理：300 中文 / 300 = 1 分钟
        assertEquals(60_000L, EtaEstimator.estimate(report(300), 2f, ReadSpeedModel.DEFAULT))
        // 负占比按 0 处理：300 全走拉丁 / 200 = 1.5 分钟 = 90000ms
        assertEquals(90_000L, EtaEstimator.estimate(report(300), -0.5f, ReadSpeedModel.DEFAULT))
    }

    @Test
    fun `模型速度为零按默认值兜底不除零`() {
        val zeroCjk = ReadSpeedModel(cjkPerMinute = 0, latinPerMinute = 200)
        assertEquals(60_000L, EtaEstimator.estimate(report(300), 1f, zeroCjk))
        val zeroLatin = ReadSpeedModel(cjkPerMinute = 300, latinPerMinute = 0)
        assertEquals(60_000L, EtaEstimator.estimate(report(200), 0f, zeroLatin))
        val zeroBoth = ReadSpeedModel(cjkPerMinute = 0, latinPerMinute = 0)
        assertEquals(60_000L, EtaEstimator.estimate(report(300), 1f, zeroBoth))
    }

    @Test
    fun `剩余时长 progress 两端夹紧`() {
        assertEquals(30_000L, ProgressEta.remaining(60_000L, 0.5f))
        assertEquals(60_000L, ProgressEta.remaining(60_000L, 0f))
        assertEquals(0L, ProgressEta.remaining(60_000L, 1f))
        assertEquals(0L, ProgressEta.remaining(60_000L, 1.5f)) // 超 1 夹紧到 1，剩余 0
        assertEquals(60_000L, ProgressEta.remaining(60_000L, -0.5f)) // 负进度夹紧到 0
        assertEquals(0L, ProgressEta.remaining(0L, 0.5f)) // 总时长为 0 直接回 0
    }

    @Test
    fun `速度清洗夹紧到 60 至 1500`() {
        val low = SpeedSanitizer.clamp(ReadSpeedModel(10, 10))
        assertEquals(60, low.cjkPerMinute) // 下限兜底
        assertEquals(60, low.latinPerMinute)
        val high = SpeedSanitizer.clamp(ReadSpeedModel(2000, 1800))
        assertEquals(1500, high.cjkPerMinute) // 上限截断
        assertEquals(1500, high.latinPerMinute)
        val mid = SpeedSanitizer.clamp(ReadSpeedModel(300, 200))
        assertEquals(300, mid.cjkPerMinute) // 区间内保持原值
        assertEquals(200, mid.latinPerMinute)
    }
}
