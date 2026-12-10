package io.legado.app.core.statweek.weekagg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 周聚合纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空样本空表、双样本日均、单样本中位、偶数样本中位、峰值与峰值日键、缺日不计分母、
 * 零样本不除零、零值日计入有效样本、负值剔除留痕、峰值并列取先出现、预期天数钳制、汇总总量。
 */
class WeekAggTestLegacy {

    private fun sample(dayKey: String, valueMs: Long) = DayStat(dayKey = dayKey, valueMs = valueMs)

    /** 取聚合成功分支；非 Aggregated 直接失败。 */
    private fun asAggregated(outcome: WeekAggregator.AggOutcome): WeekAggregator.AggOutcome.Aggregated =
        when (outcome) {
            is WeekAggregator.AggOutcome.Aggregated -> outcome
            else -> error("期望 Aggregated 分支，实际：${outcome::class.simpleName}")
        }

    @Test
    fun `空样本返回空聚合态`() {
        val outcome = WeekAggregator.aggregate(emptyList())
        assertTrue(outcome is WeekAggregator.AggOutcome.NoSamples)
    }

    @Test
    fun `双样本日均按有效天数计算`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", 1_000L), sample("d2", 3_000L)))
        )
        assertEquals(2, aggregated.aggregate.validDays)
        assertEquals(5, aggregated.aggregate.missingDays)
        assertEquals(2_000.0, aggregated.aggregate.avgMs, 1e-9)
    }

    @Test
    fun `单样本中位数等于样本值`() {
        val aggregated = asAggregated(WeekAggregator.aggregate(listOf(sample("d1", 1_500L))))
        assertEquals(1_500.0, aggregated.aggregate.medianMs, 1e-9)
    }

    @Test
    fun `偶数样本中位数取两中值平均`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", 1_000L), sample("d2", 3_000L)))
        )
        assertEquals(2_000.0, aggregated.aggregate.medianMs, 1e-9)
    }

    @Test
    fun `峰值取最大值并回写峰值日键`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", 1_000L), sample("d2", 3_000L)))
        )
        assertEquals(3_000L, aggregated.aggregate.peakMs)
        assertEquals("d2", aggregated.aggregate.peakDayKey)
    }

    @Test
    fun `缺日不计入分母只单列缺日数`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(
                listOf(sample("d1", 1_000L), sample("d2", 2_000L), sample("d3", 3_000L)),
                expectedDays = 7,
            )
        )
        assertEquals(4, aggregated.aggregate.missingDays)
        assertEquals(2_000.0, aggregated.aggregate.avgMs, 1e-9)
    }

    @Test
    fun `有效样本为零时均值中位峰值回零不除零`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", -500L), sample("d2", -1_000L)))
        )
        assertEquals(0, aggregated.aggregate.validDays)
        assertEquals(0.0, aggregated.aggregate.avgMs, 1e-9)
        assertEquals(0.0, aggregated.aggregate.medianMs, 1e-9)
        assertEquals(0L, aggregated.aggregate.peakMs)
        assertNull(aggregated.aggregate.peakDayKey)
    }

    @Test
    fun `零值日计入有效样本并单列零值计数`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", 0L), sample("d2", 2_000L)))
        )
        assertEquals(1, aggregated.aggregate.zeroValueDays)
        assertEquals(2, aggregated.aggregate.validDays)
        assertEquals(1_000.0, aggregated.aggregate.avgMs, 1e-9)
    }

    @Test
    fun `负值样本剔除留痕且不进分母`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", -500L), sample("d2", 1_000L)))
        )
        assertEquals(1, aggregated.aggregate.negativeSkipped)
        assertEquals(1, aggregated.aggregate.validDays)
        assertEquals(1_000.0, aggregated.aggregate.avgMs, 1e-9)
        assertTrue(aggregated.traces.any { it.reason == WeekAggregator.REASON_NEGATIVE_EXCLUDED })
    }

    @Test
    fun `峰值并列时取输入顺序最先出现的日`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", 2_000L), sample("d2", 2_000L)))
        )
        assertEquals("d1", aggregated.aggregate.peakDayKey)
    }

    @Test
    fun `预期天数越界钳制并留痕`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(
                listOf(sample("d1", 1_000L), sample("d2", 2_000L)),
                expectedDays = 99,
            )
        )
        assertTrue(aggregated.traces.any { it.reason == WeekAggregator.REASON_DAYS_CLAMPED })
        assertEquals(29, aggregated.aggregate.missingDays)
    }

    @Test
    fun `汇总总量为有效样本之和`() {
        val aggregated = asAggregated(
            WeekAggregator.aggregate(listOf(sample("d1", 1_000L), sample("d2", 2_000L)))
        )
        assertEquals(3_000L, aggregated.aggregate.totalMs)
    }
}
