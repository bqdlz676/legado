package io.legado.app.core.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剩余时长推算与预计读完时刻纯函数单测：锁定剩余量、区间上下界、读完毫秒、置信档、
 * 离群剔除、跨日加权、分段日程、各类不可受理 / 数据不足 / 已完成边界。纯 JVM，单测只写不跑。
 */
class ReadingEtaEstimatorTest {

    private companion object {
        const val START: Long = 1796176800000L // 2026-12-02 10:00:00 UTC+8 纪元毫秒
        const val DAY2: Long = 1796263200000L // 次日同时刻 UTC+8
        const val DAY_PLUS_31: Long = 1798855200000L // 第 31 天后同时刻 UTC+8
        const val PLUS_EIGHT: Int = 480
        const val DAY_MS: Long = 86_400_000L
    }

    private fun params(
        total: Long, position: Long, start: Long = START, offset: Int = PLUS_EIGHT,
        segmented: Boolean = false, daily: Long? = null, unit: ReadingUnit = ReadingUnit.CHARS,
    ) = EtaParams(total, position, unit, start, offset, segmented, daily)

    private fun sample(speed: Double, dayMs: Long = START) = SpeedSample(speed, dayMs)

    private fun estimateOf(outcome: EtaOutcome): EtaEstimate = when (outcome) {
        is EtaOutcome.Estimated -> outcome.estimate
        is EtaOutcome.SparseSamples -> outcome.estimate
        else -> error("期望 Estimated / SparseSamples 分支，实际：${outcome::class.simpleName}")
    }

    private fun insufficientOf(outcome: EtaOutcome) = outcome as EtaOutcome.InsufficientData

    @Test
    fun `five steady samples 高置信且完成日落在当天`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(10_000L, 0L),
            listOf(sample(100.0), sample(101.0), sample(99.0), sample(100.0), sample(102.0)),
        )
        val e = estimateOf(outcome)
        assertEquals(10_000L, e.remainingAmount)
        assertEquals(EtaConfidence.HIGH, e.confidence)
        assertTrue(e.lowMinutes < e.pointMinutes && e.pointMinutes < e.highMinutes)
        assertTrue(e.finishEpochMs > START && e.finishEpochMs < START + DAY_MS)
        assertEquals("2026-12-02", e.completionDateKey)
        assertFalse(e.crossDay || e.dateOnly)
    }

    @Test
    fun `three samples 中置信`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(3_000L, 0L), listOf(sample(100.0), sample(100.0), sample(101.0)),
        )
        assertEquals(EtaConfidence.MEDIUM, estimateOf(outcome).confidence)
    }

    @Test
    fun `跨日加权取每日均值再平均`() {
        // 首日两条均 100，次日一条 200；日均值 100 与 200，名义速度 150。
        val outcome = ReadingEtaEstimator.estimate(
            params(1_500L, 0L), listOf(sample(100.0, START), sample(100.0, START), sample(200.0, DAY2)),
        )
        val e = estimateOf(outcome)
        assertEquals(10.0, e.pointMinutes, 0.01)
        assertEquals(2, e.sampleDayCount)
    }

    @Test
    fun `离群样本被剔除并留痕，名义速度贴近中位`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(5_000L, 0L),
            listOf(sample(100.0), sample(101.0), sample(99.0), sample(100.0), sample(1_000.0)),
        )
        val e = estimateOf(outcome)
        assertEquals(5, e.validSampleCount)
        assertEquals(4, e.cleanedSampleCount)
        assertTrue(e.traces.any { it.kind == "outlier" })
        assertTrue(e.pointMinutes > 40.0 && e.pointMinutes < 60.0)
    }

    @Test
    fun `MAD 为 0 时不离群剔除并留痕`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(5_000L, 0L), listOf(sample(100.0), sample(100.0), sample(100.0), sample(100.0), sample(100.0)),
        )
        val e = estimateOf(outcome)
        assertEquals(5, e.cleanedSampleCount)
        assertTrue(e.traces.any { it.kind == "mad-degenerate" })
    }

    @Test
    fun `区间下界不超过点估计不超过上界`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(8_000L, 1_000L),
            listOf(sample(120.0), sample(118.0), sample(122.0), sample(120.0), sample(119.0)),
        )
        val e = estimateOf(outcome)
        assertTrue(e.lowMinutes <= e.pointMinutes && e.pointMinutes <= e.highMinutes)
        assertTrue(e.highMinutes >= e.lowMinutes)
    }

    @Test
    fun `页口径单位随结果回传`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(200L, 20L, unit = ReadingUnit.PAGES),
            listOf(sample(5.0), sample(5.0), sample(5.0), sample(5.0), sample(5.0)),
        )
        val e = estimateOf(outcome)
        assertEquals(ReadingUnit.PAGES, e.unit)
        assertEquals(180L, e.remainingAmount)
    }

    @Test
    fun `单样本落样本不足且低置信`() {
        val outcome = ReadingEtaEstimator.estimate(params(2_000L, 0L), listOf(sample(100.0)))
        assertEquals(true, outcome is EtaOutcome.SparseSamples)
        val e = estimateOf(outcome)
        assertEquals(EtaConfidence.LOW, e.confidence)
        assertTrue(e.lowMinutes > 0.0)
    }

    @Test
    fun `双样本落样本不足`() {
        val outcome = ReadingEtaEstimator.estimate(params(2_000L, 0L), listOf(sample(100.0), sample(102.0)))
        assertEquals(true, outcome is EtaOutcome.SparseSamples)
    }

    @Test
    fun `样本不足绝不出 0 分钟假确定`() {
        val outcome = ReadingEtaEstimator.estimate(params(10L, 0L), listOf(sample(500.0)))
        val e = estimateOf(outcome)
        assertTrue(e.lowMinutes >= ReadingEtaEstimator.MIN_ESTIMATE_MINUTES)
        assertTrue(e.highMinutes >= e.lowMinutes)
    }

    @Test
    fun `空样本序列落数据不足`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, 0L), emptyList())
        assertEquals(true, outcome is EtaOutcome.InsufficientData)
    }

    @Test
    fun `样本全 0 速度落数据不足并留痕`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(1_000L, 0L), listOf(sample(0.0), sample(0.0), sample(0.0)),
        )
        assertEquals(3, insufficientOf(outcome).traces.count { it.kind == "invalid-speed" })
    }

    @Test
    fun `负速度落数据不足`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, 0L), listOf(sample(-5.0)))
        assertEquals(true, outcome is EtaOutcome.InsufficientData)
    }

    @Test
    fun `NaN 与无穷速度落数据不足并留痕`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(1_000L, 0L), listOf(sample(Double.NaN), sample(Double.POSITIVE_INFINITY)),
        )
        assertEquals(2, insufficientOf(outcome).traces.count { it.kind == "not-finite" })
    }

    @Test
    fun `样本日为负落数据不足并留痕`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, 0L), listOf(sample(100.0, -1L)))
        assertTrue(insufficientOf(outcome).traces.any { it.kind == "invalid-day" })
    }

    @Test
    fun `总量为 0 落数据不足`() {
        val outcome = ReadingEtaEstimator.estimate(params(0L, 0L), listOf(sample(100.0)))
        assertEquals(true, outcome is EtaOutcome.InsufficientData)
    }

    @Test
    fun `总量为负不可受理`() {
        val outcome = ReadingEtaEstimator.estimate(params(-1L, 0L), listOf(sample(100.0)))
        assertEquals(true, outcome is EtaOutcome.Rejected)
    }

    @Test
    fun `当前位置为负不可受理`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, -1L), listOf(sample(100.0)))
        assertEquals(true, outcome is EtaOutcome.Rejected)
    }

    @Test
    fun `起点时刻为负不可受理`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, 0L, start = -1L), listOf(sample(100.0)))
        assertEquals(true, outcome is EtaOutcome.Rejected)
    }

    @Test
    fun `偏移 -721 与 +841 不可受理`() {
        val low = ReadingEtaEstimator.estimate(params(1_000L, 0L, offset = -721), listOf(sample(100.0)))
        val high = ReadingEtaEstimator.estimate(params(1_000L, 0L, offset = 841), listOf(sample(100.0)))
        assertTrue(low is EtaOutcome.Rejected && high is EtaOutcome.Rejected)
    }

    @Test
    fun `偏移 -720 与 +840 边界可受理`() {
        val low = ReadingEtaEstimator.estimate(params(1_000L, 0L, offset = -720), listOf(sample(100.0)))
        val high = ReadingEtaEstimator.estimate(params(1_000L, 0L, offset = 840), listOf(sample(100.0)))
        assertFalse(low is EtaOutcome.Rejected || high is EtaOutcome.Rejected)
    }

    @Test
    fun `分段阅读缺每日分钟数不可受理`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(1_000L, 0L, segmented = true, daily = null), listOf(sample(100.0)),
        )
        assertEquals(true, outcome is EtaOutcome.Rejected)
    }

    @Test
    fun `分段阅读每日分钟数非正不可受理`() {
        val zero = ReadingEtaEstimator.estimate(
            params(1_000L, 0L, segmented = true, daily = 0L), listOf(sample(100.0)),
        )
        val negative = ReadingEtaEstimator.estimate(
            params(1_000L, 0L, segmented = true, daily = -2L), listOf(sample(100.0)),
        )
        assertTrue(zero is EtaOutcome.Rejected && negative is EtaOutcome.Rejected)
    }

    @Test
    fun `位置等于总量判已完成`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, 1_000L), listOf(sample(100.0)))
        val e = estimateOf(outcome)
        assertEquals(true, e.isCompleted)
        assertEquals(0L, e.remainingAmount)
        assertEquals(0.0, e.pointMinutes, 0.0)
        assertEquals(0.0, e.lowMinutes, 0.0)
        assertEquals(0.0, e.highMinutes, 0.0)
        assertEquals(START, e.finishEpochMs)
    }

    @Test
    fun `位置超过总量判已完成并留痕超量`() {
        val outcome = ReadingEtaEstimator.estimate(params(1_000L, 1_200L), emptyList())
        val e = estimateOf(outcome)
        assertEquals(true, e.isCompleted)
        assertTrue(e.traces.any { it.kind == "overshoot" })
    }

    @Test
    fun `分段阅读只给日期且完成日跨到次日`() {
        // 剩余 6000 字、速度 100 字/分 = 60 分钟；每天 30 分钟，需 2 个会话，次日完成。
        val outcome = ReadingEtaEstimator.estimate(
            params(6_000L, 0L, segmented = true, daily = 30L),
            listOf(sample(100.0), sample(100.0), sample(100.0), sample(100.0), sample(100.0)),
        )
        val e = estimateOf(outcome)
        assertTrue(e.dateOnly && e.crossDay)
        assertEquals("2026-12-03", e.completionDateKey)
    }

    @Test
    fun `分段每天只读 1 分钟多会话排到后续日期`() {
        // 剩余 300 字、速度 100 字/分 = 3 分钟；每天 1 分钟，需 3 个会话。
        val outcome = ReadingEtaEstimator.estimate(
            params(300L, 0L, segmented = true, daily = 1L),
            listOf(sample(100.0), sample(100.0), sample(100.0), sample(100.0), sample(100.0)),
        )
        val e = estimateOf(outcome)
        assertTrue(e.dateOnly && e.crossDay)
        assertEquals("2026-12-04", e.completionDateKey)
    }

    @Test
    fun `分段阅读当天读完不跨天`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(100L, 0L, segmented = true, daily = 60L),
            listOf(sample(100.0), sample(100.0), sample(100.0), sample(100.0), sample(100.0)),
        )
        assertEquals(false, estimateOf(outcome).crossDay)
        assertEquals("2026-12-02", estimateOf(outcome).completionDateKey)
    }

    @Test
    fun `起点时刻为 0 可受理`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(1_000L, 0L, start = 0L), listOf(sample(100.0), sample(100.0), sample(100.0)),
        )
        assertEquals(false, outcome is EtaOutcome.Rejected)
    }

    @Test
    fun `剩余量极小仍给正区间`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(1L, 0L, unit = ReadingUnit.PAGES), listOf(sample(50.0), sample(50.0), sample(50.0)),
        )
        val e = estimateOf(outcome)
        assertEquals(1L, e.remainingAmount)
        assertTrue(e.lowMinutes > 0.0 && e.highMinutes > 0.0)
    }

    @Test
    fun `样本跨 31 天置信降一档并留痕`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(3_000L, 0L), listOf(sample(100.0, START), sample(100.0, START), sample(100.0, DAY_PLUS_31)),
        )
        val e = estimateOf(outcome)
        assertTrue(e.traces.any { it.kind == "span-wide" })
        assertEquals(EtaConfidence.LOW, e.confidence)
    }

    @Test
    fun `样本全极大速度产出有限估值不崩`() {
        val outcome = ReadingEtaEstimator.estimate(
            params(100L, 0L), listOf(sample(50_000.0), sample(50_000.0), sample(50_000.0)),
        )
        val e = estimateOf(outcome)
        assertTrue(e.highMinutes.isFinite() && e.lowMinutes.isFinite())
    }

    @Test
    fun `负时区偏移日期键折算正确`() {
        // 2026-12-02 10:00:00 UTC-5，本地日仍为 2026-12-02。
        val outcome = ReadingEtaEstimator.estimate(
            params(1_000L, 0L, start = 1796223600000L, offset = -300),
            listOf(sample(100.0), sample(100.0), sample(100.0)),
        )
        assertEquals("2026-12-02", estimateOf(outcome).completionDateKey)
    }

    @Test
    fun `连续阅读长时长完成日跨天`() {
        // 剩余 60 万字、速度 100 字/分 = 6000 分钟 ≈ 4.17 天，必跨天。
        val outcome = ReadingEtaEstimator.estimate(
            params(600_000L, 0L), listOf(sample(100.0), sample(100.0), sample(100.0), sample(100.0), sample(100.0)),
        )
        val e = estimateOf(outcome)
        assertTrue(e.crossDay && e.finishEpochMs > START + DAY_MS)
    }
}
